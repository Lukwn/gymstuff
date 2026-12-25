package dev.appgym.data.repo

import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull

enum class ImportPhase { PREPARING, DOWNLOADING, IMPORTING }

/** Lo que una descarga en marcha comunica a quien la vigila. */
internal class Transfer {
    @Volatile
    var abandoned = false
        private set

    @Volatile
    var lastAdvance = System.nanoTime()
        private set

    private var cancel: (() -> Unit)? = null

    /** Anota que sigue viva. Lanza si ya nadie la espera, para que termine cuanto antes. */
    fun advance() {
        if (abandoned) throw IOException("Descarga abandonada")
        lastAdvance = System.nanoTime()
    }

    @Synchronized
    fun onAbandon(action: () -> Unit) {
        if (abandoned) action() else cancel = action
    }

    @Synchronized
    fun abandon() {
        if (abandoned) return
        abandoned = true
        try {
            cancel?.invoke()
        } catch (e: Exception) {
            // Cancelar es solo un aviso al proveedor: si falla, se abandona igual.
        }
    }
}

/** El fichero se ha podido leer pero no sirve: no cuenta como fallo de descarga. */
internal class InvalidCopy(val reason: Exception) : Exception(reason)

/**
 * Descarga e importa una serie de copias: en orden, de una en una y adelantando unas pocas descargas.
 * La E/S de un proveedor puede bloquearse sin remedio, así que cada descarga va en [scope] (nunca hija de quien
 * importa) y se vigila cada [pollMillis]: se abandona si se cancela o si pasan [stallMillis] sin avanzar.
 */
internal class ImportPipeline(
    private val scope: CoroutineScope,
    private val cancelled: () -> Boolean,
    /** Hay proveedores que bajan el fichero entero antes de dar el primer byte. */
    private val stallMillis: Long = 120_000,
    private val pollMillis: Long = 250,
) {
    class Outcome(val cancelled: Boolean, /** Copias sin importar tras varios fallos seguidos; 0 si no se ha parado. */ val stopped: Int)

    private class Running(val transfer: Transfer, val job: Deferred<Exception?>, val file: File?)

    private class Result(val error: Exception?)

    /** Ejecuta [task] con la misma vigilancia que una descarga. Devuelve false si se ha cancelado mientras. */
    suspend fun guard(task: (Transfer) -> Unit): Boolean {
        val running = start(null, task)
        return try {
            await(running) != null
        } finally {
            running.transfer.abandon()
        }
    }

    /**
     * [download] escribe la copia en el temporal que recibe; [import] la lee y la guarda. Los errores de ambos llegan
     * a [onFailure] y no interrumpen el resto.
     */
    suspend fun <T> run(
        items: List<T>,
        newTemp: () -> File,
        download: (T, File, Transfer) -> Unit,
        import: suspend (T, File) -> Unit,
        onFailure: (T, Exception) -> Unit,
        onPhase: (index: Int, ImportPhase) -> Unit,
    ): Outcome {
        val queue = ArrayDeque<Running>()
        var next = 0
        var failures = 0
        try {
            items.forEachIndexed { index, item ->
                if (cancelled()) return Outcome(true, 0)
                while (next < items.size && queue.size <= AHEAD) {
                    val pending = items[next++]
                    queue.addLast(
                        try {
                            val file = newTemp()
                            start(file) { download(pending, file, it) }
                        } catch (e: IOException) {
                            start(null) { throw e }
                        }
                    )
                }
                val running = queue.first()
                if (!running.job.isCompleted) onPhase(index + 1, ImportPhase.DOWNLOADING)
                val error = (await(running) ?: return Outcome(true, 0)).error
                if (cancelled()) return Outcome(true, 0)

                if (error == null) {
                    failures = 0
                    onPhase(index + 1, ImportPhase.IMPORTING)
                    try {
                        import(item, running.file!!)
                    } catch (e: Exception) {
                        onFailure(item, e)
                    }
                } else if (error is InvalidCopy) {
                    failures = 0
                    onFailure(item, error.reason)
                } else {
                    failures++
                    onFailure(item, error)
                }
                queue.removeFirst()
                delete(running.file)

                val remaining = items.size - index - 1
                if (failures == MAX_FAILURES && remaining > 0) return Outcome(false, remaining)
            }
            return Outcome(false, 0)
        } finally {
            queue.forEach {
                it.transfer.abandon()
                delete(it.file)
            }
        }
    }

    private fun start(file: File?, task: (Transfer) -> Unit): Running {
        val transfer = Transfer()
        val job = scope.async(Dispatchers.IO) {
            try {
                task(transfer)
                null
            } catch (e: Exception) {
                e
            } finally {
                // Abandonada: nadie más va a recoger lo que haya escrito.
                if (transfer.abandoned) delete(file)
            }
        }
        return Running(transfer, job, file)
    }

    /** null si se ha cancelado. */
    private suspend fun await(running: Running): Result? {
        while (true) {
            if (cancelled()) return null
            if (running.job.isCompleted) return Result(running.job.await())
            if (System.nanoTime() - running.transfer.lastAdvance > stallMillis * 1_000_000) {
                running.transfer.abandon()
                return Result(UserError("La descarga no responde."))
            }
            withTimeoutOrNull(pollMillis) { running.job.join() }
        }
    }

    private fun delete(file: File?) {
        if (file == null) return
        file.delete()
        File(file.path + "-journal").delete()
    }

    private companion object {
        /** Descargas adelantadas a la que se importa. */
        const val AHEAD = 3
        const val MAX_FAILURES = 4
    }
}
