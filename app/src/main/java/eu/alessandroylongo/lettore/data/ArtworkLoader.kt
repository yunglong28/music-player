package eu.alessandroylongo.lettore.data

import android.content.ContentUris
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Copertine lette dai tag dei file, con una piccola cache per album. */
class ArtworkLoader(private val context: Context) {

    private val cache = LruCache<Long, ImageBitmap>(48)

    suspend fun load(track: Track, sizePx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        cache.get(track.albumId)?.let { return@withContext it }
        val bitmap = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(track.uri, Size(sizePx, sizePx), null)
            } else {
                context.contentResolver.openInputStream(albumArtUri(track.albumId))
                    ?.use { BitmapFactory.decodeStream(it) }
            }
        }.getOrNull() ?: return@withContext null
        bitmap.asImageBitmap().also { cache.put(track.albumId, it) }
    }

    companion object {
        private val ALBUM_ART = Uri.parse("content://media/external/audio/albumart")

        fun albumArtUri(albumId: Long): Uri = ContentUris.withAppendedId(ALBUM_ART, albumId)
    }
}
