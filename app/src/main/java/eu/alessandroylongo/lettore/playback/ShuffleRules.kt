package eu.alessandroylongo.lettore.playback

import kotlin.random.Random

/**
 * Ordine di Casuale secondo le regole del Lettore:
 * 1. il brano corrente, se c'è, resta in testa;
 * 2. poi i brani non ascoltati di recente, in ordine casuale;
 * 3. poi quelli ascoltati di recente, dal meno recente al più recente;
 * 4. in fondo gli esclusi, che il servizio salta comunque durante la riproduzione.
 *
 * Restituisce una permutazione degli indici di [keys].
 */
fun ruleShuffleOrder(
    keys: List<String>,
    current: Int?,
    excluded: Set<String>,
    lastPlayed: Map<String, Long>,
    now: Long,
    recentMs: Long,
    random: Random,
): IntArray {
    val others = keys.indices.filter { it != current }
    val (excludedIdx, allowed) = others.partition { keys[it] in excluded }
    val (recent, fresh) = allowed.partition { index ->
        lastPlayed[keys[index]]?.let { now - it < recentMs } == true
    }
    val order = buildList {
        if (current != null && current in keys.indices) add(current)
        addAll(fresh.shuffled(random))
        addAll(recent.sortedBy { lastPlayed[keys[it]] ?: 0L })
        addAll(excludedIdx.shuffled(random))
    }
    return order.toIntArray()
}
