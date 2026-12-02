package eu.alessandroylongo.lettore.ui

/** 3:07, oppure 1:02:45 oltre l'ora. */
internal fun formatTime(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0) / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

/** Durata di un album: "42 min", oppure "1 h 12 min". */
internal fun formatDuration(ms: Long): String {
    val minutes = (ms.coerceAtLeast(0) + 30_000) / 60_000
    return if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
}
