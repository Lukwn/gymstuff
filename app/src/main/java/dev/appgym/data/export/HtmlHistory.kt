package dev.appgym.data.export

import dev.appgym.domain.Fmt
import dev.appgym.domain.bySeries
import dev.appgym.domain.isWork
import java.io.OutputStream
import java.io.Writer
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// Azul cobalto como único acento; el resto, neutro. Al imprimir, siempre en claro.
private val CSS = """
:root{color-scheme:light dark;--bg:#f3f4f8;--card:#fff;--text:#14172a;--muted:#575e75;--line:#d5d9e5;--accent:#2f4be0}
@media (prefers-color-scheme:dark){:root{--bg:#10121b;--card:#191c28;--text:#e5e7f0;--muted:#a3a9bd;--line:#333849;--accent:#9aaaff}}
*{box-sizing:border-box}
body{margin:0;background:var(--bg);color:var(--text);font:1rem/1.5 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif}
main{max-width:920px;margin:0 auto;padding:24px 16px}
h1{margin:0;font-size:1.8rem}h2{margin:32px 0 8px;font-size:1.3rem}h3{margin:0;font-size:1.05rem}
h2::first-letter{text-transform:uppercase}
a{color:var(--accent)}
.muted{color:var(--muted);margin:4px 0}
.figures{display:grid;grid-template-columns:repeat(auto-fit,minmax(170px,1fr));gap:8px;margin:16px 0}
.figures div,article{background:var(--card);border-radius:12px;padding:14px 16px}
.figures strong{display:block;font-size:1.6rem}
.scroll{overflow-x:auto;background:var(--card);border-radius:12px}
table{width:100%;border-collapse:collapse;font-size:.9rem}
th,td{padding:8px 12px;text-align:left;white-space:nowrap;border-bottom:1px solid var(--line)}
tr:last-child td{border-bottom:0}
th:first-child,td:first-child{white-space:normal;min-width:10rem}
.num{text-align:right;font-variant-numeric:tabular-nums}
nav{margin-top:24px}
nav a{display:inline-block;margin:0 12px 6px 0}
article{margin:8px 0}
ul{list-style:none;padding:0;margin:8px 0 0}li{margin:6px 0;overflow-wrap:anywhere}
.sets{display:block}
.set{display:inline-block;margin-right:14px}
.w{color:var(--muted)}
.tag{color:var(--accent);font-size:.8rem;font-weight:600}
.note{white-space:pre-wrap;overflow-wrap:anywhere;margin:6px 0 0}
@media print{
:root{color-scheme:light;--bg:#fff;--card:#fff;--text:#000;--muted:#444;--line:#ccc;--accent:#2f4be0}
html{font-size:11px}main{max-width:none;padding:0}
article{break-inside:avoid;border:1px solid var(--line);padding:8px 12px}
thead{display:table-header-group}tr{break-inside:avoid}
.scroll{overflow:visible}th,td{white-space:normal}
nav{display:none}
}
""".trim()

private val LONG_DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Fmt.locale)
private val DAY = DateTimeFormatter.ofPattern("EEE, d MMM", Fmt.locale)
private val MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Fmt.locale)

/** Una página autónoma: sin scripts ni recursos externos. */
fun writeHtmlHistory(history: History, stream: OutputStream) {
    val out = stream.bufferedWriter(Charsets.UTF_8)
    out.write("<!DOCTYPE html>\n<html lang=\"es\">\n<head>\n<meta charset=\"utf-8\">\n")
    out.write("<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; style-src 'unsafe-inline'\">\n")
    out.write("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
    out.write("<title>Historial de entrenos</title>\n<style>\n$CSS\n</style>\n</head>\n<body>\n<main>\n")
    out.header(history)
    out.exercises(history)
    out.workouts(history)
    history.measures?.let { out.measures(history) }
    history.notes?.let { out.notes(history) }
    out.write("</main>\n</body>\n</html>\n")
    out.flush()
}

private fun esc(text: String): String = validText(text)
    .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")

private fun Writer.header(h: History) {
    val t = h.totals
    write("<h1>Historial de entrenos</h1>\n")
    write("<p class=\"muted\">Del ${LONG_DATE.format(h.range.from)} al ${LONG_DATE.format(h.range.to)}</p>\n")
    write("<div class=\"figures\">")
    listOf(
        "${t.workouts}" to "Entrenos",
        "${t.sets}" to "Series",
        Fmt.volume(t.volumeKg, h.unit) to "Volumen",
        Fmt.duration(t.durationSec) to "Tiempo",
    ).forEach { (value, label) -> write("<div><strong>$value</strong>$label</div>") }
    write("</div>\n<p class=\"muted\">Los calentamientos no cuentan. Las series unidas con + cuentan como una.</p>\n")
}

/** [numeric]: columnas de cifras, alineadas a la derecha. */
private fun Writer.table(headers: List<String>, numeric: IntRange, rows: Sequence<List<String>>) {
    fun attrs(i: Int) = if (i in numeric) " class=\"num\"" else ""
    write("<div class=\"scroll\"><table><thead><tr>")
    headers.forEachIndexed { i, text -> write("<th${attrs(i)}>$text</th>") }
    write("</tr></thead><tbody>\n")
    rows.forEach { row ->
        write("<tr>")
        row.forEachIndexed { i, text -> write("<td${attrs(i)}>${esc(text)}</td>") }
        write("</tr>\n")
    }
    write("</tbody></table></div>\n")
}

private fun Writer.exercises(h: History) {
    if (h.summaries.isEmpty()) return
    write("<h2>Ejercicios</h2>\n")
    table(
        listOf("Ejercicio", "Músculo", "Entrenos", "Series", "Peso máximo", "1RM estimado", "Última vez"),
        2..5,
        h.summaries.asSequence().map { s ->
            listOf(
                s.exercise.name, s.exercise.muscle.label, "${s.sessions}", "${s.series}",
                s.records.maxWeight?.let { Fmt.weight(it, h.unit) } ?: "—",
                s.records.oneRepMax?.let { Fmt.weight(it, h.unit) } ?: "—",
                LONG_DATE.format(s.last),
            )
        },
    )
}

private fun monthId(date: LocalDate) = "m-%d-%02d".format(date.year, date.monthValue)

private fun Writer.workouts(h: History) {
    // groupBy conserva el orden: del mes más reciente al más antiguo.
    val months = h.log.asReversed().groupBy { it.date.withDayOfMonth(1) }
    if (months.isEmpty()) return
    write("<nav aria-label=\"Meses\">")
    months.keys.forEach { write("<a href=\"#${monthId(it)}\">${MONTH.format(it)}</a>") }
    write("</nav>\n")
    // La nota propia de un ejercicio sale una sola vez, en su entreno más reciente.
    val noted = HashSet<Long>()
    months.forEach { (month, workouts) ->
        write("<h2 id=\"${monthId(month)}\">${MONTH.format(month)}</h2>\n")
        workouts.forEach { workout(h, it, noted) }
    }
}

private fun Writer.workout(h: History, w: LoggedWorkout, noted: MutableSet<Long>) {
    write("<article>\n<h3>${DAY.format(w.date)} · ${esc(w.workout.name)}")
    if (!w.done) write(" <span class=\"tag\">En curso</span>")
    write("</h3>\n<p class=\"muted\">")
    val figures = listOfNotNull(
        w.workout.durationSec?.let(Fmt::duration),
        if (w.session.sets == 1) "1 serie" else "${w.session.sets} series",
        Fmt.volume(w.session.volumeKg, h.unit),
    )
    write(figures.joinToString(" · "))
    write("</p>\n")
    if (h.workoutNotes && w.workout.note.isNotBlank()) write("<p class=\"note\">${esc(w.workout.note)}</p>\n")
    if (w.exercises.isEmpty()) write("<p class=\"muted\">Sin series.</p>\n") else {
        write("<ul>\n")
        w.exercises.forEach { e -> exercise(h, e, noted) }
        write("</ul>\n")
    }
    write("</article>\n")
}

private fun Writer.exercise(h: History, e: LoggedExercise, noted: MutableSet<Long>) {
    write("<li><strong>${esc(e.exercise.name)}</strong><span class=\"sets\">")
    e.sets.bySeries().forEach { series ->
        val warmup = series.none { it.isWork }
        write(if (warmup) "<span class=\"set w\">" else "<span class=\"set\">")
        write(
            series.joinToString(" + ") { set ->
                val mark = when {
                    !set.isWork -> " (calent.)"
                    else -> set.rating?.let { " · ${it.label}" }.orEmpty()
                }
                Fmt.set(set, h.unit) + mark
            }
        )
        write("</span> ")
    }
    write("</span>")
    if (h.workoutNotes) {
        val own = e.exercise.note.takeIf { noted.add(e.exercise.id) }
        val notes = listOfNotNull(own, e.entry.note) + e.sets.map { it.note }
        notes.filter { it.isNotBlank() }.forEach { write("<div class=\"note muted\">${esc(it)}</div>") }
    }
    write("</li>\n")
}

private fun Writer.measures(h: History) {
    write("<h2>Medidas corporales</h2>\n")
    if (h.measures.isNullOrEmpty()) return write("<p class=\"muted\">No hay medidas en este periodo.</p>\n")
    table(
        listOf("Fecha", "Medida", "Valor", "Nota"),
        2..2,
        h.measures.asSequence().map {
            listOf(
                LONG_DATE.format(Fmt.localDate(it.measuredAt)), it.type.label,
                "${Fmt.num(h.measureValue(it))} ${h.measureUnit(it)}", it.note,
            )
        },
    )
}

private fun Writer.notes(h: History) {
    write("<h2>Notas personales</h2>\n")
    if (h.notes.isNullOrEmpty()) return write("<p class=\"muted\">No hay notas.</p>\n")
    h.notes.forEach { note ->
        write("<article>\n")
        if (note.title.isNotBlank()) write("<h3>${esc(note.title)}</h3>\n")
        write("<p class=\"muted\">${LONG_DATE.format(Fmt.localDate(note.updatedAt))}</p>\n")
        write("<p class=\"note\">${esc(note.text)}</p>\n</article>\n")
    }
}
