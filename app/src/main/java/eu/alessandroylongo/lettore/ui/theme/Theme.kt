package eu.alessandroylongo.lettore.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.alessandroylongo.lettore.R

/** Grigio e bianco, nessun colore d'accento. Tutti i valori del design stanno qui. */
object Palette {
    val Body = Color(0xFFE4E3DE)
    val Screen = Color(0xFFF6F5F1)
    val Ink = Color(0xFF2C2C2A)
    val InkSoft = Color(0xFF5F5E5A)
    val InkFaint = Color(0xFF888780)
    val Rule = Color(0xFFB4B2A9)
    val Groove = Color(0xFFD3D1C7)
    val Selection = Color(0xFF444441)
    val OnSelection = Screen
}

/** PP NeueBit per menu e dati, PP Mondwest per i titoli (Pangram Pangram). */
object Fonts {
    val NeueBit = FontFamily(
        Font(R.font.pp_neuebit_regular, FontWeight.Normal),
        Font(R.font.pp_neuebit_bold, FontWeight.Bold),
    )
    val Mondwest = FontFamily(Font(R.font.pp_mondwest_regular, FontWeight.Normal))
}

/**
 * NeueBit ha un'altezza delle maiuscole di mezzo em: le misure sono grandi
 * di proposito, e multiple di 8sp per tenere nitidi i pixel del disegno.
 */
object Type {
    val Row = TextStyle(fontFamily = Fonts.NeueBit, fontSize = 32.sp, color = Palette.Ink)
    val Meta = TextStyle(fontFamily = Fonts.NeueBit, fontSize = 24.sp, color = Palette.InkSoft)
    val Control = TextStyle(fontFamily = Fonts.NeueBit, fontSize = 32.sp, color = Palette.Selection)
    val Header = TextStyle(fontFamily = Fonts.Mondwest, fontSize = 22.sp, color = Palette.InkSoft)
    val Title = TextStyle(fontFamily = Fonts.Mondwest, fontSize = 30.sp, color = Palette.Ink)
}

object Metrics {
    val ScreenCorner = 6.dp
    val BodyPadding = 14.dp
    val RowPaddingH = 14.dp
    val RowPaddingV = 6.dp
    val Hairline = 1.dp
    val Artwork = 132.dp
    val ArtworkPx = 400
    val ProgressHeight = 6.dp

    /** Lato di un pixel delle icone disegnate. */
    val IconPixelSmall = 2.dp
    val IconPixelLarge = 4.dp
}
