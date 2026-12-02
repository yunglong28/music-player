package eu.alessandroylongo.lettore.ui.idle

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.random.Random

/** Lato della griglia in celle: dettaglio sufficiente a riconoscere una copertina. */
const val PIXEL_GRID = 40

/** Un pixel acceso: posizione nella griglia, colore, momento di comparsa e ritmo della pulsazione. */
data class PixelCell(
    val x: Int,
    val y: Int,
    /** Colore ARGB preso dalla copertina in quel punto. */
    val color: Int,
    /** Secondi dall'inizio dopo cui il pixel compare. */
    val birth: Float,
    val phase: Float,
    val speed: Float,
)

/** Luminosità percepita di un colore ARGB, 0..1. */
fun luminance(color: Int): Float {
    val r = (color shr 16 and 0xFF) / 255f
    val g = (color shr 8 and 0xFF) / 255f
    val b = (color and 0xFF) / 255f
    return 0.2126f * r + 0.7152f * g + 0.0722f * b
}

/**
 * Ricostruzione sparsa di una copertina su uno sfondo: ogni cella si accende con il
 * proprio colore, con probabilità che cresce con il contrasto rispetto allo sfondo.
 * Le zone che si staccano dallo sfondo risultano quasi piene, quelle simili rade,
 * quelle uguali spente: l'immagine si riconosce ma rimane fatta di punti.
 * Il contrasto viene normalizzato, così anche una copertina tenue lascia una forma.
 *
 * @param colors colore ARGB per cella, riga per riga, lunghezza grid*grid
 * @param background colore ARGB dello sfondo su cui verranno disegnati i pixel
 * @param floor probabilità minima per una cella che si distingue dallo sfondo
 * @param density probabilità per le celle a contrasto massimo
 */
fun sparseCells(
    colors: IntArray,
    grid: Int,
    background: Int = 0xFF000000.toInt(),
    floor: Float = 0.3f,
    density: Float = 0.88f,
    seed: Int = 0,
    assembleSeconds: Float = 4f,
): List<PixelCell> {
    require(colors.size == grid * grid) { "servono grid*grid colori" }
    val backgroundLuma = luminance(background)
    val contrast = FloatArray(colors.size) { abs(luminance(colors[it]) - backgroundLuma) }
    val maxContrast = contrast.maxOrNull() ?: 0f
    // Copertina indistinguibile dallo sfondo: nessun pixel.
    if (maxContrast < 0.05f) return emptyList()
    val random = Random(seed)
    val cells = ArrayList<PixelCell>()
    for (y in 0 until grid) {
        for (x in 0 until grid) {
            val i = y * grid + x
            val normalized = contrast[i] / maxContrast
            val chance = if (normalized < 0.06f) 0f else floor + (density - floor) * normalized.pow(0.8f)
            if (random.nextFloat() < chance) {
                cells += PixelCell(
                    x = x,
                    y = y,
                    color = colors[i] or (0xFF shl 24),
                    birth = random.nextFloat() * assembleSeconds,
                    phase = random.nextFloat() * 6.2832f,
                    speed = 0.4f + random.nextFloat() * 0.9f,
                )
            }
        }
    }
    return cells
}

/** Senza copertina: un disco grafite, come l'icona del Lettore, su [background]. */
fun discColors(grid: Int, seed: Int, background: Int = 0xFF000000.toInt()): IntArray {
    val random = Random(seed)
    val hole = 0.08f + random.nextFloat() * 0.06f
    return IntArray(grid * grid) { i ->
        val x = (i % grid + 0.5f) / grid - 0.5f
        val y = (i / grid + 0.5f) / grid - 0.5f
        val r = hypot(x, y)
        if (r in hole..0.46f) {
            val v = (0x44 + 0x60 * r).toInt().coerceIn(0, 255)
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        } else {
            background
        }
    }
}
