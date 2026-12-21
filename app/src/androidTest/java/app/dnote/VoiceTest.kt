package app.dnote

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.vosk.Recognizer
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class VoiceTest {
    @Test fun modelOpensOffline(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        Recognizer(Italian.model(ctx),16000f).use {
            it.acceptWaveForm(ShortArray(1600),1600)
            assertTrue(JSONObject(it.finalResult).optString("text").isBlank())
        }
    }

    // Optional fixture in the test device's private cache: Italian, mono S16LE, 16 kHz.
    @Test fun decodeItalian(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File(ctx.cacheDir,"prova.pcm")
        assumeTrue(file.isFile)
        val samples=ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val words=mutableListOf<String>()
        Recognizer(Italian.model(ctx),16000f).use { r ->
            while(samples.hasRemaining()){
                val buffer=ShortArray(minOf(1600,samples.remaining()))
                samples.get(buffer)
                if(r.acceptWaveForm(buffer,buffer.size))words.add(JSONObject(r.result).optString("text"))
            }
            words.add(JSONObject(r.finalResult).optString("text"))
        }
        val text=sentence(words.joinToString(" "))
        Log.i("DNoteTest",text)
        assertTrue(text,text.contains("pane") && text.contains("latte"))
    }
}
