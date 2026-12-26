package dev.appgym.data.repo

import android.content.Context
import dev.appgym.domain.Illustrations
import dev.appgym.domain.PlateIndex
import dev.appgym.domain.choosing
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Índice de ilustraciones y las que ha elegido el usuario para sus ejercicios, días y entrenos. */
class IllustrationRepo(private val context: Context, scope: CoroutineScope) {
    private val mutex = Mutex()

    /** En la carpeta de las fotos a propósito: `BackupRepo` la copia y la restaura entera junto con la base. */
    private val file = File(context.filesDir, "photos/ilustraciones.json")

    private val current = MutableStateFlow(Illustrations())

    /** Vacío hasta que termina la carga. */
    val state: StateFlow<Illustrations> = current.asStateFlow()

    private val loading = scope.launch(Dispatchers.IO, CoroutineStart.LAZY) {
        val index = Illustrations.parse(asset("illustrations.json"))
        val plates = PlateIndex.parse(asset("plates.json"))
        val picks = runCatching { Json.decodeFromString<Map<String, String>>(file.readText()) }.getOrDefault(emptyMap())
        current.value = index.copy(picks = picks, plates = plates)
    }

    /** Para quien no puede esperar a que [state] se rellene. */
    suspend fun loaded(): Illustrations {
        loading.join()
        return current.value
    }

    private fun asset(name: String) = context.assets.open(name).bufferedReader().use { it.readText() }

    fun load() {
        loading.start()
    }

    /** [id] null quita la elección; [clear] son otras claves cuya elección se quita a la vez. */
    suspend fun pick(key: String, id: String?, clear: Collection<String> = emptyList()) = update { it.choosing(key, id, clear) }

    /** Hereda elecciones: cada par es origen → destino. */
    suspend fun copy(pairs: List<Pair<String, String>>) = update { picks ->
        picks + pairs.mapNotNull { (from, to) -> picks[from]?.let { to to it } }
    }

    private suspend fun update(change: (Map<String, String>) -> Map<String, String>) {
        // Antes de la carga aún no se sabe qué hay en el fichero, y se pisaría.
        loading.join()
        mutex.withLock {
            val picks = change(current.value.picks)
            if (picks == current.value.picks) return
            withContext(Dispatchers.IO) { write(picks) }
            current.value = current.value.copy(picks = picks)
        }
    }

    /** El temporal va fuera de la carpeta para que no acabe en una copia de seguridad. */
    private fun write(picks: Map<String, String>) {
        val partial = File(context.filesDir, "ilustraciones.tmp")
        partial.writeText(Json.encodeToString(picks))
        file.parentFile?.mkdirs()
        Files.move(partial.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE)
    }
}
