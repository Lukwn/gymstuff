package dev.appgym

import dev.appgym.domain.NoteBlock
import dev.appgym.domain.NoteKind
import dev.appgym.domain.NoteSpan
import dev.appgym.domain.compareVersions
import dev.appgym.domain.isNewerVersion
import dev.appgym.domain.parseNotes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    @Test
    fun `versions compare by number`() {
        assertTrue(isNewerVersion("0.10.0", "0.9.1"))
        assertTrue(isNewerVersion("v0.3.1", "0.3.0"))
        assertTrue(isNewerVersion("1.0", "v0.99.99"))
        assertFalse(isNewerVersion("0.2.9", "0.3.0"))
        assertEquals(0, compareVersions("0.3", "v0.3.0"))
    }

    @Test
    fun `invalid versions are never newer`() {
        listOf("", "v", "latest", "1.2-beta", "1..2", "99999999999").forEach {
            assertNull(it, compareVersions(it, "0.3.0"))
            assertFalse(it, isNewerVersion(it, "0.3.0"))
        }
    }

    @Test
    fun `notes keep paragraphs, bullets, headings and bold`() {
        val notes = "## Cambios\r\n\r\nUna línea\r\nque sigue.\r\n\r\n- **Nuevo:** algo\r\n- Otra\r\n  más larga\r\n"
        assertEquals(
            listOf(
                NoteBlock(NoteKind.HEADING, listOf(NoteSpan("Cambios"))),
                NoteBlock(NoteKind.PARAGRAPH, listOf(NoteSpan("Una línea que sigue."))),
                NoteBlock(NoteKind.BULLET, listOf(NoteSpan("Nuevo:", bold = true), NoteSpan(" algo"))),
                NoteBlock(NoteKind.BULLET, listOf(NoteSpan("Otra más larga"))),
            ),
            parseNotes(notes),
        )
    }

    @Test
    fun `odd text does not fail`() {
        assertEquals(emptyList<NoteBlock>(), parseNotes(""))
        assertEquals(emptyList<NoteBlock>(), parseNotes("****"))
        assertEquals(listOf(NoteSpan("a ** b")), parseNotes("a ** b").single().spans)
        assertEquals(listOf(NoteSpan("a", bold = true), NoteSpan(" **b")), parseNotes("**a** **b").single().spans)
        listOf("**", "#", "-", "- **", "***\n\n# \n-  ").forEach { parseNotes(it) }
    }
}
