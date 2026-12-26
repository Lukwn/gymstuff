package dev.appgym.domain

private val VERSION = Regex("""v?(\d{1,9}(?:\.\d{1,9})*)""")

private fun versionParts(version: String): List<Int>? =
    VERSION.matchEntire(version.trim())?.groupValues?.get(1)?.split('.')?.map { it.toInt() }

/** Compara "x.y.z", con o sin `v`; null si alguna no es un número de versión. */
fun compareVersions(a: String, b: String): Int? {
    val x = versionParts(a) ?: return null
    val y = versionParts(b) ?: return null
    for (i in 0 until maxOf(x.size, y.size)) {
        val order = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
        if (order != 0) return order
    }
    return 0
}

fun isNewerVersion(candidate: String, current: String): Boolean = (compareVersions(candidate, current) ?: 0) > 0

data class NoteSpan(val text: String, val bold: Boolean = false)

enum class NoteKind { HEADING, PARAGRAPH, BULLET }

data class NoteBlock(val kind: NoteKind, val spans: List<NoteSpan>)

private val HEADING = Regex("""#{1,6}\s+(.*)""")
private val BULLET = Regex("""[-*+]\s+(.*)""")

/** El Markdown sencillo de las notas de versión. Lo que no reconoce se queda como texto. */
fun parseNotes(markdown: String): List<NoteBlock> {
    val blocks = mutableListOf<NoteBlock>()
    var kind: NoteKind? = null
    val text = StringBuilder()
    fun flush() {
        val spans = spans(text.toString().trim())
        kind?.let { if (spans.isNotEmpty()) blocks += NoteBlock(it, spans) }
        kind = null
        text.clear()
    }
    for (raw in markdown.lines()) {
        val line = raw.trim()
        val heading = HEADING.matchEntire(line)
        val bullet = BULLET.matchEntire(line)
        when {
            line.isEmpty() -> flush()
            heading != null -> {
                flush()
                kind = NoteKind.HEADING
                text.append(heading.groupValues[1])
                flush()
            }
            bullet != null -> {
                flush()
                kind = NoteKind.BULLET
                text.append(bullet.groupValues[1])
            }
            else -> {
                if (kind == null) kind = NoteKind.PARAGRAPH else text.append(' ')
                text.append(line)
            }
        }
    }
    flush()
    return blocks
}

private fun spans(text: String): List<NoteSpan> {
    val parts = text.split("**").toMutableList()
    // Un ** sin pareja se deja escrito.
    if (parts.size % 2 == 0) {
        val last = parts.removeAt(parts.lastIndex)
        parts[parts.lastIndex] = parts.last() + "**" + last
    }
    return parts.mapIndexed { i, part -> NoteSpan(part, bold = i % 2 == 1) }.filter { it.text.isNotEmpty() }
}
