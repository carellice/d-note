package app.dnote

import org.junit.Assert.*
import org.junit.Test

class NotebookTest {
    @Test fun noEmptyNote() {
        assertTrue(Note(text="  ").blank)
        assertTrue(Note(sheets=listOf(emptyList())).blank)
        assertFalse(Note(sheets=listOf(listOf(Stroke(1,floatArrayOf(.5f,.5f))))).blank)
    }

    @Test fun dictationPunctuation(){
        assertEquals("Ricordati il pane.",sentence("  ricordati   il pane  "))
        assertEquals("È domani?",sentence("è domani?"))
        assertEquals("",sentence("  "))
    }

    @Test fun keepsSheetsAndColors(){
        val points=floatArrayOf(0f,.3f,.6f,1f)
        val restored=unpack(pack(listOf(emptyList(),listOf(Stroke(-145678,points)))))
        assertEquals(2,restored.size)
        assertTrue(restored.first().isEmpty())
        assertEquals(-145678,restored.last().single().color)
        assertArrayEquals(points,restored.last().single().points,.00002f)
    }

    @Test fun incompleteStrokeRejected(){
        val packed=pack(listOf(listOf(Stroke(3,floatArrayOf(0f,.2f)))))
        assertTrue(runCatching { unpack(packed.copyOf(packed.size-1)) }.isFailure)
    }
}
