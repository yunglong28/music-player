// Ordine casuale e comandi personalizzati di Media3: API dichiarate "unstable", usate di proposito.
@file:OptIn(UnstableApi::class)

package eu.alessandroylongo.lettore.playback

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.session.SessionCommand

/**
 * Comandi di coda eseguiti nel servizio: solo lì si può controllare l'ordine
 * casuale, così "Riproduci dopo" resta subito dopo il brano corrente anche
 * con Casuale attivo.
 */
object QueueCommands {
    const val ACTION_PLAY_NEXT = "eu.alessandroylongo.lettore.PLAY_NEXT"
    const val ACTION_ADD_TO_QUEUE = "eu.alessandroylongo.lettore.ADD_TO_QUEUE"
    const val ACTION_PLAY_SHUFFLED = "eu.alessandroylongo.lettore.PLAY_SHUFFLED"
    const val EXTRA_KEYS = "keys"

    val PlayNext = SessionCommand(ACTION_PLAY_NEXT, Bundle.EMPTY)
    val AddToQueue = SessionCommand(ACTION_ADD_TO_QUEUE, Bundle.EMPTY)
    val PlayShuffled = SessionCommand(ACTION_PLAY_SHUFFLED, Bundle.EMPTY)

    fun args(keys: List<String>) = Bundle().apply { putStringArrayList(EXTRA_KEYS, ArrayList(keys)) }
}

/** Indici dei brani nell'ordine in cui verranno suonati. */
internal fun Timeline.playOrder(shuffle: Boolean): List<Int> {
    if (isEmpty) return emptyList()
    val order = ArrayList<Int>(windowCount)
    var index = getFirstWindowIndex(shuffle)
    while (index != C.INDEX_UNSET) {
        order += index
        index = getNextWindowIndex(index, Player.REPEAT_MODE_OFF, shuffle)
    }
    return order
}

/**
 * Nuovo ordine di riproduzione dopo l'inserimento di [count] brani all'indice [insertAt]:
 * gli indici successivi scalano, e i nuovi brani vanno subito dopo [anchor]
 * (o in fondo, se [anchor] è null).
 */
internal fun reorderAfterInsert(order: List<Int>, insertAt: Int, count: Int, anchor: Int?): IntArray {
    val shifted = order.map { if (it >= insertAt) it + count else it }.toMutableList()
    val inserted = (insertAt until insertAt + count).toList()
    val position = anchor?.let { shifted.indexOf(it) } ?: -1
    if (position >= 0) shifted.addAll(position + 1, inserted) else shifted.addAll(inserted)
    return shifted.toIntArray()
}

/** Inserisce i brani dopo quello corrente o in fondo alla coda, rispettando l'ordine casuale. */
internal fun ExoPlayer.enqueue(items: List<MediaItem>, next: Boolean) {
    if (items.isEmpty()) return
    if (mediaItemCount == 0) {
        setMediaItems(items)
        prepare()
        return
    }
    val current = currentMediaItemIndex
    if (!shuffleModeEnabled) {
        addMediaItems(if (next) current + 1 else mediaItemCount, items)
        return
    }
    val order = currentTimeline.playOrder(shuffle = true)
    val insertAt = mediaItemCount
    addMediaItems(insertAt, items)
    val anchor = if (next) current else order.lastOrNull()
    setShuffleOrder(DefaultShuffleOrder(reorderAfterInsert(order, insertAt, items.size, anchor), System.nanoTime()))
}
