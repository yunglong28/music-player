package eu.alessandroylongo.lettore.playback

import android.app.WallpaperManager
import android.content.Context
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import eu.alessandroylongo.lettore.data.ArtworkLoader
import eu.alessandroylongo.lettore.data.Track
import eu.alessandroylongo.lettore.graph
import eu.alessandroylongo.lettore.ui.idle.PIXEL_GRID
import eu.alessandroylongo.lettore.ui.idle.coverColors
import eu.alessandroylongo.lettore.ui.idle.discColors
import eu.alessandroylongo.lettore.ui.idle.renderPixelArt
import eu.alessandroylongo.lettore.ui.idle.sparseCells
import eu.alessandroylongo.lettore.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Sfondo della schermata di blocco: la copertina dell'album in ascolto, a pixel colorati
 * sulla carta dell'app. Android non permette di ridisegnare la schermata di blocco Samsung, ma ne
 * permette lo sfondo. Si aggiorna solo quando cambia l'album, non a ogni brano.
 */
class LockScreenArt(private val context: Context) {

    private var lastAlbumId: Long? = null

    suspend fun show(track: Track) {
        if (track.albumId == lastAlbumId) return
        lastAlbumId = track.albumId
        val cover = context.graph.artwork.load(track, ArtworkLoader.Size.Small)
        withContext(Dispatchers.Default) {
            val seed = track.albumId.hashCode()
            val paper = Palette.Screen.toArgb()
            val colors = cover?.let { coverColors(it.asAndroidBitmap(), PIXEL_GRID) } ?: discColors(PIXEL_GRID, seed, paper)
            val cells = sparseCells(colors, PIXEL_GRID, background = paper, seed = seed)
            val (width, height) = screenSize()
            val art = renderPixelArt(cells, PIXEL_GRID, width, height, paper)
            runCatching {
                WallpaperManager.getInstance(context).setBitmap(art, null, true, WallpaperManager.FLAG_LOCK)
            }
            art.recycle()
        }
    }

    @Suppress("DEPRECATION")
    private fun screenSize(): Pair<Int, Int> {
        val metrics = DisplayMetrics()
        (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
        return metrics.widthPixels to metrics.heightPixels
    }
}
