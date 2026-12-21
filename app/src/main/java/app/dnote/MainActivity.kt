package app.dnote

import android.Manifest
import android.content.*
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import java.io.File
import java.util.concurrent.Executors

private val disk=Executors.newSingleThreadExecutor()

class MainActivity:ComponentActivity(){
    private lateinit var db:Notebook
    private var notes by mutableStateOf(listOf<Note>())
    private var archive by mutableStateOf(listOf<OldPage>())
    private var draft by mutableStateOf<Note?>(null)
    private var previous by mutableStateOf<OldPage?>(null)
    private var showArchive by mutableStateOf(false)
    private var ready by mutableStateOf(false)
    private var problem by mutableStateOf("")
    private var session by mutableStateOf<Dictation?>(null)
    private var status by mutableStateOf("")
    private var level by mutableFloatStateOf(0f)
    private var pending:Job?=null
    private var leaving=false
    private var micDenied=false
    private var returnToEditor:String?=null
    private val requestMic=registerForActivityResult(ActivityResultContracts.RequestPermission()){ granted ->
        micDenied=!granted
        if(granted && draft?.ink==false)listen()
        else if(!granted)status="Consenti il microfono per dettare. Puoi anche correggere il testo a mano."
    }

    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.light(Paper.toArgb(),Paper.toArgb()),
            SystemBarStyle.light(Paper.toArgb(),Paper.toArgb()))
        db=Notebook(applicationContext)
        returnToEditor=savedInstanceState?.getString("open")
        disk.execute {
            runCatching { db.load() }.onSuccess { saved ->
                val old=runCatching { oldPages(applicationContext) }
                runOnUiThread {
                    notes=saved
                    archive=old.getOrDefault(emptyList())
                    if(old.isFailure)problem="Impossibile leggere l’archivio precedente. I file sono ancora sul dispositivo."
                    ready=true
                    saved.find { it.id==returnToEditor }?.let { edit(it) }
                }
            }.onFailure { runOnUiThread { problem="Impossibile aprire il quaderno. Verifica lo spazio libero e riapri D Note." } }
        }
        // Prepare the model without opening the microphone.
        val app=applicationContext
        Italian.worker.execute { runCatching { Italian.model(app) } }
        val prefs=getSharedPreferences("introduction",MODE_PRIVATE)
        setContent {
            var guide by androidx.compose.runtime.saveable.rememberSaveable {
                mutableStateOf(!prefs.getBoolean("seen",false))
            }
            MaterialTheme(colorScheme=lightColorScheme(primary=Ink,onPrimary=Paper,background=Paper,
                surface=Paper,onSurface=Ink,surfaceContainerHigh=CardPaper)){
                Surface(color=Paper, modifier=Modifier.fillMaxSize()){
                    Box(Modifier.safeDrawingPadding().imePadding()){
                        val note=draft
                        BackHandler(note!=null || previous!=null || showArchive){ back() }
                        when{
                            note!=null -> key(note.id){
                                Editor(note,session!=null,status,level,::change,::back,::speak,::share,::delete)
                            }
                            previous!=null -> LegacyPage(previous!!,::back,::openFile)
                            showArchive -> Archive(archive,::back){ previous=it }
                            !ready -> Box(Modifier.fillMaxSize(),contentAlignment=androidx.compose.ui.Alignment.Center){
                                if(problem.isBlank()) CircularProgressIndicator() else Text(problem,Modifier.padding(24.dp))
                            }
                            guide -> Introduction {
                                prefs.edit().putBoolean("seen",true).apply()
                                guide=false
                            }
                            else -> Home(notes,archive.size,problem,open={edit(it)},
                                dictate={edit(Note());speak()}, draw={edit(Note(sheets=listOf(emptyList())))},
                                old={showArchive=true},guide={guide=true})
                        }
                    }
                }
            }
        }
    }

    private fun edit(note:Note){
        leaving=false; status=""; level=0f
        draft=note
        if(note.ink) requestedOrientation=ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    private fun change(note:Note){
        draft=note.copy(modified=System.currentTimeMillis())
        pending?.cancel()
        if(note.ink)flush() else pending=lifecycleScope.launch { delay(300); flush() }
    }

    private fun flush(){
        val item=draft ?: return
        disk.execute {
            try { db.save(item) }
            catch(_:Exception){runOnUiThread {
                problem="Salvataggio non riuscito. Controlla lo spazio libero."
                toast(problem)
            }}
        }
    }

    private fun back(){
        if(previous!=null){previous=null;return}
        if(showArchive){showArchive=false;return}
        if(session!=null){ leaving=true; finishSpeech(); return }
        val item=draft ?: return
        pending?.cancel()
        flush()
        notes=(notes.filterNot { it.id==item.id }+listOfNotNull(item.takeUnless { it.blank })).sortedByDescending { it.modified }
        draft=null
        if(item.ink)requestedOrientation=ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    private fun delete(){
        draft=draft?.copy(text="",sheets=if(draft?.ink==true)listOf(emptyList()) else emptyList())
        back()
    }

    private fun speak(){
        if(session!=null){ finishSpeech();return }
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)listen()
        else if(micDenied && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)){
            startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:$packageName")))
        }else requestMic.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun finishSpeech(){
        status="Completo la nota…"
        session?.stop()
    }

    private fun listen(){
        val start=draft ?: return
        if(session!=null || start.ink)return
        val before=start.text.trimEnd()
        val recording=Dictation(this)
        session=recording; status="Preparo la dettatura…"
        fun append(words:String){
            if(words.isNotBlank()){
                val joined=if(before.isBlank())words else before+"\n"+words
                if(joined!=draft?.text)change(start.copy(text=joined))
            }
        }
        recording.start({ words, amplitude ->
            if(!isDestroyed && session===recording){
                level=amplitude
                if(!leaving)status="In ascolto"
                append(words)
            }
        },{ words,error ->
            if(!isDestroyed && session===recording){
                session=null; level=0f
                append(words)
                status=error ?: if(words.isBlank())"Non ho sentito parole. Tocca il microfono per riprovare." else ""
                flush()
                if(leaving)back()
            }
        })
    }

    private fun share(){
        val item=draft ?: return
        if(item.blank)return
        if(item.ink)shareDrawing(this,item)
        else startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT,item.text),"Condividi nota"))
    }

    private fun openFile(file:File){
        val uri=FileProvider.getUriForFile(this,"$packageName.files",file)
        try {startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,contentResolver.getType(uri)?:"*/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))}
        catch(_:ActivityNotFoundException){toast("Nessuna app per questo allegato")}
    }

    private fun toast(message:String)=Toast.makeText(this,message,Toast.LENGTH_LONG).show()
    override fun onSaveInstanceState(outState:Bundle){
        outState.putString("open",draft?.id); super.onSaveInstanceState(outState)
    }
    override fun onPause(){
        session?.let { finishSpeech() }
        flush()
        super.onPause()
    }
    override fun onDestroy(){
        session?.stop()
        disk.execute { db.close() }
        super.onDestroy()
    }
}
