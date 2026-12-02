package eu.alessandroylongo.lettore.data

import android.content.ContentUris
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Copertine lette dai tag dei file. Due misure: piccola per griglie e
 * mini-player, grande per la riproduzione. Cache limitata in byte, non in numero.
 */
class ArtworkLoader(private val context: Context) {

    enum class Size(val px: Int) { Small(360), Large(720) }

    private val cache = object : LruCache<String, ImageBitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    /** Copertine assenti: evita di rileggere file senza immagine a ogni scorrimento. */
    private val missing = java.util.Collections.synchronizedSet(HashSet<Long>())

    suspend fun load(track: Track, size: Size): ImageBitmap? = withContext(Dispatchers.IO) {
        val key = "${track.albumId}:${size.name}"
        cache.get(key)?.let { return@withContext it }
        if (track.albumId in missing) return@withContext null
        val bitmap = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(track.uri, android.util.Size(size.px, size.px), null)
            } else {
                context.contentResolver.openInputStream(albumArtUri(track.albumId))
                    ?.use { BitmapFactory.decodeStream(it) }
            }
        }.getOrNull()
        if (bitmap == null) {
            missing += track.albumId
            return@withContext null
        }
        bitmap.asImageBitmap().also { cache.put(key, it) }
    }

    /** Da chiamare quando la libreria cambia: una copertina aggiunta deve comparire. */
    fun forgetMissing() = missing.clear()

    companion object {
        private const val CACHE_BYTES = 32 * 1024 * 1024
        private val ALBUM_ART = Uri.parse("content://media/external/audio/albumart")

        fun albumArtUri(albumId: Long): Uri = ContentUris.withAppendedId(ALBUM_ART, albumId)
    }
}
