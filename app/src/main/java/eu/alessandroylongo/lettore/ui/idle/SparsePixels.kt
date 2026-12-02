package eu.alessandroylongo.lettore.ui.idle

import kotlin.math.hypot
import kotlin.math.pow
import kotlin.random.Random

/** Un pixel acceso: posizione nella griglia, momento di comparsa e ritmo della pulsazione. */
data class PixelCell(
    val x: Int,
    val y: Int,
    /** Secondi dall'inizio dopo cui il pixel compare. */
    val birth: Float,
    val phase: Float,
    val speed: Float,
)

/**
 * Rappresentazione sparsa di un'immagine: ogni cella della griglia si accende con
 * probabilità crescente con la sua luminosità. Il contrasto viene normalizzato,
 * così anche una copertina scura lascia una forma riconoscibile.
 *
 * @param luma luminosità per cella, riga per riga, valori 0..1, lunghezza grid*grid
 * @param density quota massima di celle accese, per le zone più chiare
 */
fun sparseCells(luma: FloatArray, grid: Int, density: Float = 0.55f, seed: Int = 0, assembleSeconds: Float = 3f): List<PixelCell> {
    require(luma.size == grid * grid) { "luma deve avere grid*grid valori" }
    val min = luma.minOrNull() ?: 0f
    val max = luma.maxOrNull() ?: 1f
    val range = (max - min).takeIf { it > 0.05f } ?: 1f
    val random = Random(seed)
    val cells = ArrayList<PixelCell>()
    for (y in 0 until grid) {
        for (x in 0 until grid) {
            val normalized = ((luma[y * grid + x] - min) / range).coerceIn(0f, 1f)
            if (random.nextFloat() < density * normalized.pow(1.6f)) {
                cells += PixelCell(
                    x = x,
                    y = y,
                    birth = random.nextFloat() * assembleSeconds,
                    phase = random.nextFloat() * 6.2832f,
                    speed = 0.5f + random.nextFloat() * 1.2f,
                )
            }
        }
    }
    return cells
}

/** Senza copertina: un disco, come l'icona del Lettore, con una variazione per brano. */
fun discLuma(grid: Int, seed: Int): FloatArray {
    val random = Random(seed)
    val hole = 0.08f + random.nextFloat() * 0.06f
    return FloatArray(grid * grid) { i ->
        val x = (i % grid + 0.5f) / grid - 0.5f
        val y = (i / grid + 0.5f) / grid - 0.5f
        val r = hypot(x, y)
        if (r in hole..0.46f) 1f - r else 0f
    }
}
