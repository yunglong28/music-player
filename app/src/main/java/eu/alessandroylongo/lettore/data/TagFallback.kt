package eu.alessandroylongo.lettore.data

/** Artista e album ricavati dalle cartelle, per i file senza tag. */
internal data class FolderNames(val artist: String?, val album: String?)

/**
 * La libreria dell'app Musica, e lo strumento di sincronizzazione, organizzano
 * i file come …/Artista/Album/NN Titolo.ext: le due cartelle sopra il file
 * sono artista e album.
 */
internal fun foldersFromPath(path: String?): FolderNames {
    val parts = path?.split('/')?.filter { it.isNotBlank() }.orEmpty()
    if (parts.size < 3) return FolderNames(null, null)
    return FolderNames(artist = parts[parts.size - 3], album = parts[parts.size - 2])
}

private val leadingNumber = Regex("""^(\d{1,3})[\s.\-_]+(.+)$""")

/**
 * Senza tag, MediaStore usa il nome del file come titolo ("02 Near Dark").
 * Se manca il numero di traccia, lo ricava dal prefisso e lo toglie dal titolo.
 */
internal fun splitTrackNumber(title: String, trackNumber: Int): Pair<Int, String> {
    if (trackNumber != 0) return trackNumber to title
    val match = leadingNumber.matchEntire(title) ?: return 0 to title
    return match.groupValues[1].toInt() to match.groupValues[2].trim()
}
