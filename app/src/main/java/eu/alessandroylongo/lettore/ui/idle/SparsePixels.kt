package eu.alessandroylongo.lettore.ui.idle

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Griglia a punti, come una stampante a matrice: punti tondi distanziati, con il passo
 * verticale più stretto di quello orizzontale (3 : 2,55). Abbastanza fitta da riconoscere
 * una copertina, abbastanza rada da restare una trama di punti.
 */
const val DOT_COLUMNS = 64
const val DOT_ROW_STEP = 2.55f / 3f
val DOT_ROWS: Int = (DOT_COLUMNS / DOT_ROW_STEP).roundToInt()

/** Diametro del punto rispetto al passo orizzontale. */
const val DOT_DIAMETER = 1.7f / 3f

/** Un punto acceso: posizione, colore, momento di comparsa e ritmo della pulsazione. */
data class PixelCell(
    val x: Int,
    val y: Int,
    /** Colore ARGB preso dalla copertina in quel punto. */
    val color: Int,
    /** Secondi dall'inizio dopo cui il punto compare. */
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
 * Ricostruzione a punti di una copertina su uno sfondo: ogni cella si accende con il
 * proprio colore, con probabilità che cresce con il contrasto rispetto allo sfondo.
 * Le zone che si staccano risultano piene, quelle simili rade, quelle uguali vuote.
 *
 * I punti compaiono da sinistra a destra, come sotto la testina di una stampante:
 * la comparsa dipende dalla colonna, con un piccolo scarto casuale.
 *
 * @param colors colore ARGB per cella, riga per riga, lunghezza columns*rows
 * @param background colore ARGB dello sfondo su cui verranno disegnati i punti
 * @param floor probabilità minima per una cella che si distingue dallo sfondo
 * @param density probabilità per le celle a contrasto massimo
 * @param assembleSeconds durata della comparsa completa
 */
fun sparseCells(
    colors: IntArray,
    columns: Int,
    rows: Int = columns,
    background: Int = 0xFF000000.toInt(),
    floor: Float = 0.3f,
    density: Float = 0.92f,
    seed: Int = 0,
    assembleSeconds: Float = 2.4f,
): List<PixelCell> {
    require(colors.size == columns * rows) { "servono columns*rows colori" }
    val backgroundLuma = luminance(background)
    val contrast = FloatArray(colors.size) { abs(luminance(colors[it]) - backgroundLuma) }
    val maxContrast = contrast.maxOrNull() ?: 0f
    // Copertina indistinguibile dallo sfondo: nessun punto.
    if (maxContrast < 0.05f) return emptyList()
    val random = Random(seed)
    val sweep = assembleSeconds * 0.8f
    val jitter = assembleSeconds * 0.2f
    val cells = ArrayList<PixelCell>()
    for (y in 0 until rows) {
        for (x in 0 until columns) {
            val i = y * columns + x
            val normalized = contrast[i] / maxContrast
            val chance = if (normalized < 0.06f) 0f else floor + (density - floor) * normalized.pow(0.8f)
            if (random.nextFloat() < chance) {
                cells += PixelCell(
                    x = x,
                    y = y,
                    color = colors[i] or (0xFF shl 24),
                    birth = sweep * x / (columns - 1).coerceAtLeast(1) + random.nextFloat() * jitter,
                    phase = random.nextFloat() * 6.2832f,
                    speed = 0.4f + random.nextFloat() * 0.9f,
                )
            }
        }
    }
    return cells
}

/** Senza copertina: un disco grafite, come l'icona del Lettore, su [background]. */
fun discColors(columns: Int, seed: Int, background: Int = 0xFF000000.toInt(), rows: Int = columns): IntArray {
    val random = Random(seed)
    val hole = 0.08f + random.nextFloat() * 0.06f
    return IntArray(columns * rows) { i ->
        val x = (i % columns + 0.5f) / columns - 0.5f
        val y = (i / columns + 0.5f) / rows - 0.5f
        val r = hypot(x, y)
        if (r in hole..0.46f) {
            val v = (0x44 + 0x60 * r).toInt().coerceIn(0, 255)
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        } else {
            background
        }
    }
}
