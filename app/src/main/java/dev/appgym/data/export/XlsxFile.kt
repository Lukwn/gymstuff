package dev.appgym.data.export

import java.io.OutputStream
import java.io.Writer
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** [width] en caracteres; [wrap] parte el texto largo en varias líneas. */
class XlsxColumn(val title: String, val width: Int, val wrap: Boolean = false)

/** Cada celda es String, Number, LocalDate, LocalDateTime o null (vacía). */
class XlsxSheet(val name: String, val columns: List<XlsxColumn>, val rows: Sequence<List<Any?>>)

private const val XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>"""
private const val MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
private const val OFFICE_RELS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
private const val PACKAGE_RELS = "http://schemas.openxmlformats.org/package/2006/relationships"
private const val CONTENT = "application/vnd.openxmlformats-officedocument.spreadsheetml"
private const val MAX_TEXT = 32767

// Posiciones en cellXfs.
private const val HEADER_STYLE = 1
private const val DATE_STYLE = 2
private const val WRAP_STYLE = 3
private const val DAY_STYLE = 4

private val STYLES = """<styleSheet xmlns="$MAIN">
<numFmts count="2"><numFmt numFmtId="164" formatCode="dd/mm/yyyy\ hh:mm"/><numFmt numFmtId="165" formatCode="dd/mm/yyyy"/></numFmts>
<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>
<fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill>
<fill><patternFill patternType="solid"><fgColor rgb="FFDFE4FF"/><bgColor indexed="64"/></patternFill></fill></fills>
<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
<cellXfs count="5">
<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyAlignment="1"><alignment vertical="top"/></xf>
<xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
<xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyAlignment="1"><alignment horizontal="left" vertical="top"/></xf>
<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyAlignment="1"><alignment vertical="top" wrapText="1"/></xf>
<xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyAlignment="1"><alignment horizontal="left" vertical="top"/></xf>
</cellXfs>
<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>
</styleSheet>"""

/** Escribe un .xlsx mínimo; no cierra [stream]. */
fun writeXlsx(stream: OutputStream, sheets: List<XlsxSheet>) {
    val zip = ZipOutputStream(stream)
    val out = zip.bufferedWriter(Charsets.UTF_8)
    fun part(name: String, content: Writer.() -> Unit) {
        zip.putNextEntry(ZipEntry(name))
        out.write(XML)
        out.content()
        out.flush()
        zip.closeEntry()
    }
    part("[Content_Types].xml") {
        write("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        write("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        write("""<Default Extension="xml" ContentType="application/xml"/>""")
        write("""<Override PartName="/xl/workbook.xml" ContentType="$CONTENT.sheet.main+xml"/>""")
        write("""<Override PartName="/xl/styles.xml" ContentType="$CONTENT.styles+xml"/>""")
        sheets.indices.forEach {
            write("""<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="$CONTENT.worksheet+xml"/>""")
        }
        write("</Types>")
    }
    part("_rels/.rels") {
        write("""<Relationships xmlns="$PACKAGE_RELS">""")
        write("""<Relationship Id="rId1" Type="$OFFICE_RELS/officeDocument" Target="xl/workbook.xml"/>""")
        write("</Relationships>")
    }
    part("xl/workbook.xml") {
        write("""<workbook xmlns="$MAIN" xmlns:r="$OFFICE_RELS"><sheets>""")
        sheets.forEachIndexed { i, sheet ->
            write("""<sheet name="${xml(sheet.name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""")
        }
        write("</sheets></workbook>")
    }
    part("xl/_rels/workbook.xml.rels") {
        write("""<Relationships xmlns="$PACKAGE_RELS">""")
        sheets.indices.forEach {
            write("""<Relationship Id="rId${it + 1}" Type="$OFFICE_RELS/worksheet" Target="worksheets/sheet${it + 1}.xml"/>""")
        }
        write("""<Relationship Id="rId${sheets.size + 1}" Type="$OFFICE_RELS/styles" Target="styles.xml"/>""")
        write("</Relationships>")
    }
    part("xl/styles.xml") { write(STYLES) }
    sheets.forEachIndexed { i, sheet -> part("xl/worksheets/sheet${i + 1}.xml") { worksheet(sheet) } }
    zip.finish()
}

private fun Writer.worksheet(sheet: XlsxSheet) {
    write("""<worksheet xmlns="$MAIN"><sheetViews><sheetView workbookViewId="0">""")
    write("""<pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/>""")
    write("""</sheetView></sheetViews><sheetFormatPr defaultRowHeight="15"/><cols>""")
    sheet.columns.forEachIndexed { i, column ->
        write("""<col min="${i + 1}" max="${i + 1}" width="${column.width}" customWidth="1"/>""")
    }
    write("</cols><sheetData>")
    val letters = List(sheet.columns.size, ::letter)
    var row = 1
    write("""<row r="1">""")
    sheet.columns.forEachIndexed { i, column -> textCell("${letters[i]}1", column.title, HEADER_STYLE) }
    write("</row>")
    sheet.rows.forEach { cells ->
        row++
        write("""<row r="$row">""")
        cells.forEachIndexed { i, value ->
            val ref = "${letters[i]}$row"
            when (value) {
                null -> Unit
                is String -> if (value.isNotEmpty()) textCell(ref, value, if (sheet.columns[i].wrap) WRAP_STYLE else 0)
                is Number -> number(value.toDouble(), 2)?.let { write("""<c r="$ref"><v>$it</v></c>""") }
                is LocalDateTime -> write("""<c r="$ref" s="$DATE_STYLE"><v>${number(serial(value), 10)}</v></c>""")
                is LocalDate -> write("""<c r="$ref" s="$DAY_STYLE"><v>${ChronoUnit.DAYS.between(EPOCH, value)}</v></c>""")
                else -> error("Tipo de celda no admitido")
            }
        }
        write("</row>")
    }
    write("""</sheetData><autoFilter ref="A1:${letters.last()}$row"/></worksheet>""")
}

private fun Writer.textCell(ref: String, value: String, style: Int) {
    var text = validText(value)
    if (text.length > MAX_TEXT) {
        text = text.substring(0, if (text[MAX_TEXT - 1].isHighSurrogate()) MAX_TEXT - 1 else MAX_TEXT)
    }
    // Excel lee "_x0041_" como un carácter escapado; se protege el guion bajo inicial.
    text = text.replace(ESCAPE_LIKE, "_x005F_")
    write("""<c r="$ref" t="inlineStr"""")
    if (style != 0) write(""" s="$style"""")
    write("""><is><t xml:space="preserve">""")
    write(xml(text))
    write("</t></is></c>")
}

private val ESCAPE_LIKE = Regex("_(?=x[0-9A-Fa-f]{4}_)")

private fun xml(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

private fun number(value: Double, decimals: Int): String? =
    if (!value.isFinite()) null
    else BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

private val EPOCH = LocalDate.of(1899, 12, 30)

/** Número de serie de Excel: días desde 1899-12-30, con la hora como fracción. */
private fun serial(value: LocalDateTime): Double =
    ChronoUnit.DAYS.between(EPOCH, value.toLocalDate()) + value.toLocalTime().toSecondOfDay() / 86400.0

private fun letter(index: Int): String =
    if (index < 26) "${'A' + index}" else letter(index / 26 - 1) + letter(index % 26)
