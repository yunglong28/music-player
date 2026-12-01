package eu.alessandroylongo.lettore.data

import android.content.Context
import kotlinx.serialization.Serializable
import java.io.File

/** Ultima coda ascoltata, per riprendere dal punto in cui si era rimasti. */
@Serializable
data class SavedPlayback(
    val queue: List<String>,
    val index: Int,
    val positionMs: Long,
    val shuffle: Boolean,
    val repeatMode: Int,
)

class PlaybackStateStore(context: Context) {
    private val file = JsonFile(File(context.filesDir, "playback.json"), SavedPlayback.serializer())

    suspend fun load(): SavedPlayback? = file.read()

    suspend fun save(state: SavedPlayback) = file.write(state)
}
