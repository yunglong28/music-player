package eu.alessandroylongo.lettore.ui.idle

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build

/** Colore medio per cella, da una copertina ridotta alla griglia. */
fun coverColors(source: Bitmap, grid: Int): IntArray {
    // Le copertine possono arrivare come bitmap hardware, non leggibili pixel per pixel.
    val isHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE
    val software = if (isHardware) source.copy(Bitmap.Config.ARGB_8888, false) else source
    val small = Bitmap.createScaledBitmap(software, grid, grid, true)
    val pixels = IntArray(grid * grid)
    small.getPixels(pixels, 0, grid, 0, 0, grid, grid)
    return pixels
}

/**
 * Immagine fissa a pixel, per lo sfondo della schermata di blocco: stessa resa della
 * schermata di riposo, sul colore [background], nella metà bassa per lasciare spazio
 * all'orologio di sistema.
 */
fun renderPixelArt(cells: List<PixelCell>, grid: Int, width: Int, height: Int, background: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(background)
    val side = width * 0.78f
    val cell = side / grid
    val left = (width - side) / 2
    val top = height * 0.56f - side / 2
    val paint = Paint()
    for (pixel in cells) {
        paint.color = pixel.color
        paint.alpha = 225
        val x = left + pixel.x * cell
        val y = top + pixel.y * cell
        canvas.drawRect(x, y, x + cell * 0.82f, y + cell * 0.82f, paint)
    }
    return bitmap
}
