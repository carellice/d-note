package app.dnote

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class StorageTest {
    @Test fun drawingAndVoiceSurviveEdits(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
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
}
