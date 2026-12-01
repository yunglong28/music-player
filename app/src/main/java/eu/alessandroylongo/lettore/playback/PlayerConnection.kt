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
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                trySend(player.toUiState())
            }
        }
        player.addListener(listener)
        trySend(player.toUiState())
        val ticker = launch {
            while (isActive) {
                delay(TICK_MS)
                if (player.isPlaying) trySend(player.toUiState())
            }
        }
        awaitClose {
            ticker.cancel()
            player.removeListener(listener)
        }
    }
}

internal fun Player.toUiState(): PlayerUiState {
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
    )
}
