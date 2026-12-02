package eu.alessandroylongo.lettore.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.io.File
import java.util.concurrent.TimeUnit

@Serializable
data class ShuffleData(
    /** Brani esclusi da Casuale, per chiave stabile. */
    val excluded: Set<String> = emptySet(),
    /** Ultimo ascolto di ogni brano, in millisecondi. */
    val lastPlayed: Map<String, Long> = emptyMap(),
)

/** Stato delle regole di Casuale, salvato su file e condiviso fra interfaccia e servizio. */
class ShuffleStore(context: Context, private val scope: CoroutineScope) {

    private val file = JsonFile(File(context.filesDir, "shuffle.json"), ShuffleData.serializer())

    private val _data = MutableStateFlow(ShuffleData())
    val data: StateFlow<ShuffleData> = _data.asStateFlow()

    init {
        scope.launch { file.read()?.let { saved -> _data.update { merge(saved, it) } } }
    }

    fun isExcluded(key: String) = key in _data.value.excluded

    fun setExcluded(key: String, excluded: Boolean) = mutate {
        it.copy(excluded = if (excluded) it.excluded + key else it.excluded - key)
    }

    fun markPlayed(key: String, now: Long = System.currentTimeMillis()) = mutate { data ->
        // Si tiene solo un mese di cronologia: oltre, la regola non serve più.
        val horizon = now - TimeUnit.DAYS.toMillis(HISTORY_DAYS)
        data.copy(lastPlayed = data.lastPlayed.filterValues { it >= horizon } + (key to now))
    }

    private fun mutate(transform: (ShuffleData) -> ShuffleData) {
        _data.update(transform)
        val snapshot = _data.value
        scope.launch { file.write(snapshot) }
    }

    /** Se il file arriva dopo una modifica fatta all'avvio, non perde nessuna delle due. */
    private fun merge(saved: ShuffleData, current: ShuffleData) = ShuffleData(
        excluded = saved.excluded + current.excluded,
        lastPlayed = saved.lastPlayed + current.lastPlayed,
    )

    companion object {
        const val HISTORY_DAYS = 30L

        /** "Ascoltato di recente": negli ultimi sette giorni. */
        val RECENT_MS: Long = TimeUnit.DAYS.toMillis(7)
    }
}
