package dev.appgym.data.export

import java.io.OutputStream

/** [write] deja el flujo abierto: lo cierra quien lo abrió. Todo en UTF-8. */
enum class ExportFormat(
    val label: String,
    val detail: String,
    val extension: String,
    val mime: String,
    private val writer: (History, OutputStream) -> Unit,
) {
    XLSX(
        "Excel", "Hojas de entrenos, series y ejercicios, para filtrar", "xlsx",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", ::writeXlsxHistory,
    ),
    CSV("CSV", "Una fila por serie, para cualquier hoja de cálculo", "csv", "text/csv", ::writeCsvHistory),
    JSON("JSON", "Para agentes y scripts", "json", "application/json", ::writeJsonHistory),
    HTML("Página web", "Para leer o imprimir, en un solo fichero", "html", "text/html", ::writeHtmlHistory),
    MARKDOWN("Markdown", "Un resumen para pegar en un chat de IA", "md", "text/markdown", ::writeMarkdownHistory);

    fun write(history: History, out: OutputStream) = writer(history, out)
}
