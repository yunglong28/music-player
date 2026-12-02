package eu.alessandroylongo.lettore.ui.idle

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build

/** Colore medio per cella, da una copertina ridotta alla griglia di punti. */
fun coverColors(source: Bitmap, columns: Int, rows: Int = columns): IntArray {
    // Le copertine possono arrivare come bitmap hardware, non leggibili pixel per pixel.
    val isHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE
    val software = if (isHardware) source.copy(Bitmap.Config.ARGB_8888, false) else source
    val small = Bitmap.createScaledBitmap(software, columns, rows, true)
    val pixels = IntArray(columns * rows)
    small.getPixels(pixels, 0, columns, 0, 0, columns, rows)
    return pixels
}

/**
 * Immagine fissa a punti, per lo sfondo della schermata di blocco: stessa resa della
 * schermata di riposo, sul colore [background], nella metà bassa per lasciare spazio
 * all'orologio di sistema.
 */
fun renderPixelArt(cells: List<PixelCell>, columns: Int, rows: Int, width: Int, height: Int, background: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(background)
    val side = width * 0.78f
    val step = side / columns
    val rowStep = side / rows
    val radius = step * DOT_DIAMETER / 2
    val left = (width - side) / 2
    val top = height * 0.56f - side / 2
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    for (dot in cells) {
        paint.color = dot.color
        paint.alpha = 235
        canvas.drawCircle(left + (dot.x + 0.5f) * step, top + (dot.y + 0.5f) * rowStep, radius, paint)
    }
    return bitmap
}
