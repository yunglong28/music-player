package eu.alessandroylongo.lettore.playback

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import eu.alessandroylongo.lettore.data.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Immutable
data class PlayerUiState(
    val hasMedia: Boolean = false,
    val key: String? = null,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val index: Int = 0,
    val count: Int = 0,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val isPlaying: Boolean = false,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    /** Brani successivi nell'ordine in cui verranno suonati (anche con Casuale). */
    val upNext: List<QueueEntry> = emptyList(),
)

@Immutable
data class QueueEntry(
    /** Posizione nella coda del player, per saltare, spostare o rimuovere. */
    val index: Int,
    val key: String,
    val title: String,
    val artist: String,
)

/**
 * Collegamento dell'interfaccia al servizio di riproduzione.
 *
 * Lo stato viene letto solo finché l'interfaccia è visibile: a schermo spento
 * il flusso si ferma dopo 5 secondi e la musica continua nel servizio senza
 * che l'interfaccia consumi batteria.
 */
class PlayerConnection(context: Context, private val scope: CoroutineScope) {

    private val future = MediaController.Builder(
        context,
        SessionToken(context, ComponentName(context, PlaybackService::class.java)),
    ).buildAsync()

    val state: StateFlow<PlayerUiState> = flow {
        val controller = runCatching { future.await() }.getOrNull() ?: return@flow
        emitAll(controller.uiStates())
    }.stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PlayerUiState())

    fun play(tracks: List<Track>, startIndex: Int, shuffle: Boolean = false) = withController {
        it.shuffleModeEnabled = shuffle
        it.setMediaItems(tracks.map { track -> track.toMediaItem() }, startIndex, 0L)
        it.prepare()
        it.play()
    }

    fun playPause() = withController {
        if (it.isPlaying) {
            it.pause()
        } else {
            if (it.playbackState == Player.STATE_IDLE) it.prepare()
            it.play()
        }
    }

    fun next() = withController { it.seekToNext() }

    /** Come un lettore classico: oltre i primi secondi torna all'inizio del brano. */
    fun previous() = withController { it.seekToPrevious() }

    fun seekTo(positionMs: Long) = withController { it.seekTo(positionMs) }

    fun toggleShuffle() = withController { it.shuffleModeEnabled = !it.shuffleModeEnabled }

    fun cycleRepeat() = withController {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    /** Subito dopo il brano corrente, anche con Casuale attivo. */
    fun playNext(tracks: List<Track>) = sendQueueCommand(QueueCommands.PlayNext, tracks)

    /** Casuale da un elenco, con le regole applicate dal servizio. */
    fun playShuffled(tracks: List<Track>) = sendQueueCommand(QueueCommands.PlayShuffled, tracks)

    /** In fondo alla coda. */
    fun addToQueue(tracks: List<Track>) = sendQueueCommand(QueueCommands.AddToQueue, tracks)

    fun skipTo(queueIndex: Int) = withController {
        it.seekTo(queueIndex, 0L)
        it.play()
    }

    fun removeFromQueue(queueIndex: Int) = withController { it.removeMediaItem(queueIndex) }

    fun moveInQueue(from: Int, to: Int) = withController { it.moveMediaItem(from, to) }

    private fun sendQueueCommand(command: androidx.media3.session.SessionCommand, tracks: List<Track>) = withController {
        if (tracks.isNotEmpty()) it.sendCustomCommand(command, QueueCommands.args(tracks.map { track -> track.key }))
    }

    fun release() = MediaController.releaseFuture(future)

    private fun withController(block: (MediaController) -> Unit) {
        scope.launch {
            runCatching { future.await() }.getOrNull()?.let(block)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val TICK_MS = 500L
    }

    /** Eventi del player più un battito per la barra di avanzamento, solo durante la riproduzione. */
    private fun Player.uiStates(): Flow<PlayerUiState> = callbackFlow {
        val player = this@uiStates
        var upNext = player.upNext()
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(
                        Player.EVENT_TIMELINE_CHANGED,
                        Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                        Player.EVENT_REPEAT_MODE_CHANGED,
                    )
                ) {
                    upNext = player.upNext()
                }
                trySend(player.toUiState(upNext))
            }
        }
        player.addListener(listener)
        trySend(player.toUiState(upNext))
        val ticker = launch {
            while (isActive) {
                delay(TICK_MS)
                if (player.isPlaying) trySend(player.toUiState(upNext))
            }
        }
        awaitClose {
            ticker.cancel()
            player.removeListener(listener)
        }
    }
}

private const val UP_NEXT_LIMIT = 500

internal fun Player.upNext(): List<QueueEntry> {
    val order = currentTimeline.playOrder(shuffleModeEnabled)
    val position = order.indexOf(currentMediaItemIndex)
    if (position < 0) return emptyList()
    return order.drop(position + 1).take(UP_NEXT_LIMIT).map { index ->
        val item = getMediaItemAt(index)
        QueueEntry(
            index = index,
            key = item.mediaId,
            title = item.mediaMetadata.title?.toString().orEmpty(),
            artist = item.mediaMetadata.artist?.toString().orEmpty(),
        )
    }
}

internal fun Player.toUiState(upNext: List<QueueEntry> = emptyList()): PlayerUiState {
    val item = currentMediaItem
    val metadata = mediaMetadata
    return PlayerUiState(
        hasMedia = item != null,
        key = item?.mediaId,
        title = metadata.title?.toString().orEmpty(),
        artist = metadata.artist?.toString().orEmpty(),
        album = metadata.albumTitle?.toString().orEmpty(),
        index = currentMediaItemIndex,
        count = mediaItemCount,
        positionMs = currentPosition.coerceAtLeast(0),
        durationMs = duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0) ?: 0,
        isPlaying = isPlaying,
        shuffle = shuffleModeEnabled,
        repeatMode = repeatMode,
        upNext = upNext,
    )
}
