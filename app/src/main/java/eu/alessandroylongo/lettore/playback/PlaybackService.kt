// Ordine casuale e comandi personalizzati di Media3: API dichiarate "unstable", usate di proposito.
@file:OptIn(UnstableApi::class)

package eu.alessandroylongo.lettore.playback

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import eu.alessandroylongo.lettore.MainActivity
import eu.alessandroylongo.lettore.R
import eu.alessandroylongo.lettore.data.SavedPlayback
import eu.alessandroylongo.lettore.data.ShuffleStore
import eu.alessandroylongo.lettore.graph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Riproduzione in background: continua a schermo spento, risponde al tasto
 * delle cuffie e si mette in pausa quando si scollega il jack.
 */
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private lateinit var lockScreenArt: LockScreenArt
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        // Notifica e lettore sulla schermata di blocco con l'icona del Lettore.
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(R.drawable.ic_notification)
            },
        )

        session = MediaSession.Builder(this, player)
            .setSessionActivity(openApp)
            .setCallback(ResolvingCallback())
            .build()

        lockScreenArt = LockScreenArt(this)
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                    updateLockScreen(player)
                    onTrackStarted(player)
                }
                if (events.contains(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED) && player.shuffleModeEnabled && !applyingRules) {
                    applyShuffleRules(player as ExoPlayer, keepCurrentFirst = true)
                }
                if (events.containsAny(
                        Player.EVENT_IS_PLAYING_CHANGED,
                        Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                        Player.EVENT_REPEAT_MODE_CHANGED,
                        Player.EVENT_TIMELINE_CHANGED,
                    )
                ) {
                    save()
                }
            }
        })

        scope.launch { restore(player) }
        scope.launch {
            while (isActive) {
                delay(SAVE_INTERVAL_MS)
                if (player.isPlaying) save()
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        save()
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        save()
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    /** True mentre il servizio stesso imposta Casuale: evita di riapplicare le regole. */
    private var applyingRules = false

    /** Ordine di Casuale secondo le regole: non ascoltati di recente prima, esclusi in fondo. */
    private fun applyShuffleRules(player: ExoPlayer, keepCurrentFirst: Boolean) {
        if (player.mediaItemCount == 0) return
        val rules = applicationContext.graph.shuffle.data.value
        val keys = List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId }
        val order = ruleShuffleOrder(
            keys = keys,
            current = if (keepCurrentFirst) player.currentMediaItemIndex else null,
            excluded = rules.excluded,
            lastPlayed = rules.lastPlayed,
            now = System.currentTimeMillis(),
            recentMs = ShuffleStore.RECENT_MS,
            random = kotlin.random.Random.Default,
        )
        player.setShuffleOrder(DefaultShuffleOrder(order, System.nanoTime()))
    }

    /** Nuovo brano: registra l'ascolto; con Casuale attivo salta i brani esclusi. */
    private fun onTrackStarted(player: Player) {
        val key = player.currentMediaItem?.mediaId ?: return
        val shuffle = applicationContext.graph.shuffle
        if (player.shuffleModeEnabled && shuffle.isExcluded(key)) {
            if (player.hasNextMediaItem()) player.seekToNextMediaItem() else player.pause()
            return
        }
        shuffle.markPlayed(key)
    }

    /** Casuale da un elenco: coda con l'ordine delle regole, primo brano non escluso. */
    private fun playShuffled(player: ExoPlayer, items: List<MediaItem>) {
        if (items.isEmpty()) return
        applyingRules = true
        try {
            player.setMediaItems(items)
            player.shuffleModeEnabled = true
            applyShuffleRules(player, keepCurrentFirst = false)
            player.seekTo(player.currentTimeline.getFirstWindowIndex(true), 0L)
            player.prepare()
            player.play()
        } finally {
            applyingRules = false
        }
    }

    private fun updateLockScreen(player: Player) {
        val key = player.currentMediaItem?.mediaId ?: return
        val track = applicationContext.graph.library.library.value?.byKey?.get(key) ?: return
        scope.launch { lockScreenArt.show(track) }
    }

    private fun save() {
        val player = session?.player ?: return
        if (player.mediaItemCount == 0) return
        val snapshot = SavedPlayback(
            queue = List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId },
            index = player.currentMediaItemIndex,
            positionMs = player.currentPosition.coerceAtLeast(0),
            shuffle = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
        )
        val graph = applicationContext.graph
        graph.appScope.launch { graph.playbackState.save(snapshot) }
    }

    private suspend fun restore(player: Player) {
        val graph = applicationContext.graph
        val saved = graph.playbackState.load() ?: return
        val library = graph.library.ensureLoaded() ?: return
        if (player.mediaItemCount > 0) return

        val tracks = saved.queue.mapNotNull { library.byKey[it] }
        if (tracks.isEmpty()) return
        val currentKey = saved.queue.getOrNull(saved.index)
        val index = tracks.indexOfFirst { it.key == currentKey }
        val position = if (index >= 0) saved.positionMs else 0L

        player.shuffleModeEnabled = saved.shuffle
        player.repeatMode = saved.repeatMode
        player.setMediaItems(tracks.map { it.toMediaItem() }, index.coerceAtLeast(0), position)
        player.prepare()
    }

    /** Ricostruisce l'URI del file quando un controller invia solo il mediaId. */
    private inner class ResolvingCallback : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            val library = applicationContext.graph.library.library.value
            val resolved = mediaItems.mapNotNull { item ->
                if (item.localConfiguration != null) item else library?.byKey?.get(item.mediaId)?.toMediaItem()
            }
            return Futures.immediateFuture(resolved.toMutableList())
        }

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult =
            MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                        .add(QueueCommands.PlayNext)
                        .add(QueueCommands.AddToQueue)
                        .add(QueueCommands.PlayShuffled)
                        .build(),
                )
                .build()

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            val library = applicationContext.graph.library.library.value
            val player = session.player as? ExoPlayer
            val keys = args.getStringArrayList(QueueCommands.EXTRA_KEYS).orEmpty()
            if (library == null || player == null) {
                return Futures.immediateFuture(SessionResult(SessionError.ERROR_INVALID_STATE))
            }
            val items = keys.mapNotNull { library.byKey[it]?.toMediaItem() }
            when (customCommand.customAction) {
                QueueCommands.ACTION_PLAY_NEXT -> player.enqueue(items, next = true)
                QueueCommands.ACTION_ADD_TO_QUEUE -> player.enqueue(items, next = false)
                QueueCommands.ACTION_PLAY_SHUFFLED -> playShuffled(player, items)
                else -> return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    private companion object {
        const val SAVE_INTERVAL_MS = 15_000L
    }
}
