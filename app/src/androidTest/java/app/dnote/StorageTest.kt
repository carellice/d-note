package app.dnote

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class StorageTest {
    private val ctx=InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun drawingAndVoiceSurviveEdits(){
        Notebook(ctx,null).use { db ->
            val text=Note(text="Appuntamento alle nove")
            val stroke=Stroke(-1,FloatArray(160000){ (it%100)/100f })
            val drawing=Note(sheets=listOf(listOf(stroke),emptyList(),listOf(stroke)))
            db.save(text)
            db.save(drawing)
            val items=db.load()
            assertEquals(2,items.size)
            val pages=items.first { it.ink }.sheets
            assertEquals(3,pages.size)
            assertTrue(pages[1].isEmpty())
            assertArrayEquals(stroke.points,pages[2].single().points,.00002f)
            db.save(drawing.copy(sheets=emptyList()))
            assertEquals(text,db.load().single())
        }
    }

    @Test fun whatChangesHereWaitsForTheServer(){
        Notebook(ctx,null).use { db ->
            db.save(Note("solo-telefono","a",modified=5))
            assertTrue(db.pending().isEmpty())
            db.save(Note("vecchia-qui","qui",modified=5))
            db.save(Note("nuova-qui","qui",modified=50))
            // First connection: both sides together.
            assertTrue(db.receive(listOf(Note("vecchia-qui","server",modified=10),Note("nuova-qui","server",modified=10),Note("solo-server","b",modified=1)),true))
            assertEquals(mapOf("solo-telefono" to "a","vecchia-qui" to "server","nuova-qui" to "qui","solo-server" to "b"),
                db.load().associate { it.id to it.text })
            assertEquals(setOf("solo-telefono","nuova-qui"),db.pending().toSet())

            // Changed again while it was on its way: it still waits.
            val old=db.load("nuova-qui").single()
            db.save(old.copy(text="ancora",modified=60),true)
            db.sent(old)
            assertTrue("nuova-qui" in db.pending())
            // What waits wins over the server, even over a deletion.
            assertFalse(db.receive(listOf(Note("nuova-qui","server",modified=99)),false))
            assertEquals("ancora",db.load("nuova-qui").single().text)
            db.sent(db.load("nuova-qui").single())
            db.sent(db.load("solo-telefono").single())
            assertTrue(db.pending().isEmpty())

            // Deleted here: it waits until the server knows.
            db.save(Note("solo-server"),true)
            assertEquals(listOf("solo-server"),db.pending())
            db.sent(Note("solo-server"))
            assertTrue(db.pending().isEmpty())
            assertTrue(db.receive(listOf(Note("solo-telefono")),false)) // deleted elsewhere
            assertEquals(setOf("nuova-qui","vecchia-qui"),db.load().map { it.id }.toSet())
            // A server that starts again without data takes the notes back instead of emptying the phone.
            assertFalse(db.receive(emptyList(),true))
            assertEquals(2,db.load().size)
            assertEquals(setOf("nuova-qui","vecchia-qui"),db.pending().toSet())
        }
    }

    @Test fun notesOfTheVersionBeforeStay(){
        ctx.deleteDatabase("prova.db")
        ctx.openOrCreateDatabase("prova.db",0,null).use { old ->
            old.execSQL("CREATE TABLE notes(id TEXT PRIMARY KEY, body TEXT, modified INTEGER)")
            old.execSQL("CREATE TABLE sheets(note TEXT, pos INTEGER, part INTEGER, data BLOB, PRIMARY KEY(note,pos,part))")
            old.execSQL("INSERT INTO notes VALUES('a','Prima',7)")
            old.version=1
        }
        Notebook(ctx,"prova.db").use { db ->
            assertEquals(Note("a","Prima",modified=7),db.load().single())
            assertTrue(db.pending().isEmpty())
        }
        ctx.deleteDatabase("prova.db")
    }
}
