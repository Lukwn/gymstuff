package dev.appgym.export

import dev.appgym.data.export.ExportFormat
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element

class XlsxExportTest {
    private fun xml(text: String): Document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        .newDocumentBuilder().parse(text.byteInputStream())

    private fun Document.elements(name: String): List<Element> =
        getElementsByTagName(name).let { list -> List(list.length) { list.item(it) as Element } }

    private fun Document.cell(ref: String) = elements("c").first { it.getAttribute("r") == ref }

    private val parts = unzip(hostileHistory().bytes(ExportFormat.XLSX))

    @Test
    fun `every part is well formed xml`() {
        assertTrue(
            parts.keys.containsAll(
                listOf("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels", "xl/styles.xml"),
            )
        )
        parts.values.forEach { xml(it) }
        assertEquals(
            listOf("Entrenos", "Series", "Ejercicios", "Medidas", "Notas"),
            xml(parts.getValue("xl/workbook.xml")).elements("sheet").map { it.getAttribute("name") },
        )
    }

    @Test
    fun `user text starting with equals is an inline string`() {
        val cell = xml(parts.getValue("xl/worksheets/sheet2.xml")).cell("C2")
        assertEquals("inlineStr", cell.getAttribute("t"))
        assertTrue(cell.textContent.startsWith("=1+1 "))
        assertTrue(cell.textContent.contains("_x005F_x0041_"))
        assertTrue(cell.textContent.contains("\uD83C\uDFCB"))
        assertFalse(cell.textContent.contains('\r'))
        assertFalse(cell.textContent.contains('\u0001'))
        parts.values.forEach { assertFalse(it.contains("<f>")) }
    }

    @Test
    fun `numbers and dates are typed`() {
        val sheet = xml(parts.getValue("xl/worksheets/sheet2.xml"))
        val weight = sheet.cell("G2")
        assertFalse(weight.hasAttribute("t"))
        assertEquals("60", weight.textContent)
        assertEquals("46381.75", sheet.cell("A2").textContent)
        assertEquals("2", sheet.cell("A2").getAttribute("s"))
    }

    @Test
    fun `header is frozen and filtered over the real range in schema order`() {
        val sheet = xml(parts.getValue("xl/worksheets/sheet2.xml"))
        assertEquals("A1:O2", sheet.elements("autoFilter").single().getAttribute("ref"))
        assertEquals("frozen", sheet.elements("pane").single().getAttribute("state"))
        val children = sheet.documentElement.childNodes
        assertEquals(
            listOf("sheetViews", "sheetFormatPr", "cols", "sheetData", "autoFilter"),
            List(children.length) { children.item(it).nodeName },
        )
    }

    @Test
    fun `long text is cut without splitting a surrogate pair`() {
        val long = history(
            listOf(workout(TODAY, entry(bench, set(note = "a".repeat(32766) + "\uD83C\uDFCB"))) ),
            workoutNotes = true,
        )
        val sheet = xml(unzip(long.bytes(ExportFormat.XLSX)).getValue("xl/worksheets/sheet2.xml"))
        assertEquals(32766, sheet.cell("O2").textContent.length)
    }
}
