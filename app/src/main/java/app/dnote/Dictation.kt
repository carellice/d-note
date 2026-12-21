package app.dnote

import android.annotation.SuppressLint
import android.content.Context
import android.media.*
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.util.concurrent.Executors
import java.util.zip.ZipInputStream
import kotlin.math.*

private const val RATE=16000
private const val MODEL="vosk-model-small-it-0.22"

internal fun sentence(raw:String):String {
    val cleaned=raw.trim().replace(Regex("\\s+")," ")
    if(cleaned.isEmpty())return ""
    return cleaned.replaceFirstChar { it.uppercase() } + if(cleaned.last() in ".?!") "" else "."
}

/** Serialized model loading and recording. No audio files or network requests. */
object Italian {
    val worker=Executors.newSingleThreadExecutor()
    private var loaded: Model?=null
    fun model(context:Context):Model {
        loaded?.let { return it }
        val root=context.noBackupFilesDir
        val dest=File(root,MODEL)
        if(!dest.isDirectory){
            val temp=File(root,"unpacking")
            temp.mkdirs()
            ZipInputStream(context.assets.open("$MODEL.zip").buffered()).use { input ->
                while(true){
                    val entry=input.nextEntry ?: break
                    require(entry.name.startsWith("$MODEL/"))
                    if(entry.isDirectory)continue
                    val file=File(temp,entry.name.removePrefix("$MODEL/"))
                    require(file.canonicalPath.startsWith(temp.canonicalPath+File.separator))
                    file.parentFile?.mkdirs()
                    file.outputStream().buffered().use { input.copyTo(it) }
                }
            }
            check(temp.renameTo(dest))
        }
        return Model(dest.path).also { loaded=it }
    }
}

class Dictation(context:Context) {
    private val app=context.applicationContext
    private val main=Handler(Looper.getMainLooper())
    @Volatile private var stopRequested=false

    fun stop(){ stopRequested=true }

    @SuppressLint("MissingPermission")
    fun start(onWords:(String,Float)->Unit, onEnd:(String,String?)->Unit){
        Italian.worker.execute {
            val words=mutableListOf<String>()
            var partial=""
            var failure:String?=null
            try {
                val model=Italian.model(app)
                if(!stopRequested)Recognizer(model,RATE.toFloat()).use { recognizer ->
                    val min=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT)
                    check(min>0)
                    val mic=AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,RATE,
                        AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,max(min*2,16000))
                    try {
                        check(mic.state==AudioRecord.STATE_INITIALIZED)
                        if(stopRequested)return@use
                        mic.startRecording()
                        check(mic.recordingState==AudioRecord.RECORDSTATE_RECORDING)
                        main.post { onWords("",0f) }
                        val buffer=ShortArray(1600)
                        while(!stopRequested){
                            val n=mic.read(buffer,0,buffer.size)
                            check(n>0)
                            if(recognizer.acceptWaveForm(buffer,n)){
                                val text=sentence(JSONObject(recognizer.result).optString("text"))
                                if(text.isNotEmpty())words.add(text)
                                partial=""
                            } else partial=JSONObject(recognizer.partialResult).optString("partial")
                            val preview=(words+partial.replaceFirstChar { it.uppercase() }).joinToString(" ").trim()
                            val peak=(0 until n).maxOf { abs(buffer[it].toInt()) }
                            val level=sqrt(peak/16000f).coerceIn(0f,1f)
                            main.post { onWords(preview,level) }
                        }
                    } finally {
                        try { if(mic.recordingState==AudioRecord.RECORDSTATE_RECORDING)mic.stop() }
                        finally { mic.release() }
                    }
                    val end=sentence(JSONObject(recognizer.finalResult).optString("text").ifBlank { partial })
                    if(end.isNotEmpty())words.add(end)
                }
            } catch(e:Exception) {
                failure="Dettatura interrotta. Controlla il microfono e lo spazio libero."
                if(partial.isNotBlank())words.add(sentence(partial))
            } catch(e:LinkageError) {
                failure="Modello vocale non disponibile su questo dispositivo."
            }
            main.post { onEnd(words.joinToString(" "),failure) }
        }
    }
}
