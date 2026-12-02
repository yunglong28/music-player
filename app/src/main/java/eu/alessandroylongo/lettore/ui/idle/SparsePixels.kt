package eu.alessandroylongo.lettore.ui.idle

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
 * Ricostruzione sparsa di una copertina: ogni cella della griglia si accende con il
 * proprio colore, con probabilità che cresce con la luminosità. Le zone chiare risultano
 * quasi piene, quelle scure rade, il nero resta spento: l'immagine si riconosce
 * ma rimane fatta di punti. Il contrasto viene normalizzato, così anche una copertina
 * scura lascia una forma.
 *
 * @param colors colore ARGB per cella, riga per riga, lunghezza grid*grid
 * @param floor probabilità minima per una cella non nera
 * @param density probabilità per le celle più chiare
 */
fun sparseCells(
    colors: IntArray,
    grid: Int,
    floor: Float = 0.3f,
    density: Float = 0.88f,
    seed: Int = 0,
    assembleSeconds: Float = 4f,
): List<PixelCell> {
    require(colors.size == grid * grid) { "servono grid*grid colori" }
    val luma = FloatArray(colors.size) { luminance(colors[it]) }
    val min = luma.minOrNull() ?: 0f
    val max = luma.maxOrNull() ?: 1f
    // Copertina quasi uniforme: niente contrasto da allargare, vale la luminosità assoluta.
    val flat = max - min < 0.05f
    val offset = if (flat) 0f else min
    val range = if (flat) 1f else max - min
    val random = Random(seed)
    val cells = ArrayList<PixelCell>()
    for (y in 0 until grid) {
        for (x in 0 until grid) {
            val i = y * grid + x
            val normalized = ((luma[i] - offset) / range).coerceIn(0f, 1f)
            val chance = if (normalized < 0.04f) 0f else floor + (density - floor) * normalized.pow(0.8f)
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

/** Senza copertina: un disco grigio, come l'icona del Lettore, con una variazione per brano. */
fun discColors(grid: Int, seed: Int): IntArray {
    val random = Random(seed)
    val hole = 0.08f + random.nextFloat() * 0.06f
    return IntArray(grid * grid) { i ->
        val x = (i % grid + 0.5f) / grid - 0.5f
        val y = (i / grid + 0.5f) / grid - 0.5f
        val r = hypot(x, y)
        if (r in hole..0.46f) {
            val v = (255 * (1f - r)).toInt().coerceIn(0, 255)
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        } else {
            0xFF000000.toInt()
        }
    }
}
