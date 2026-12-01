package eu.alessandroylongo.lettore.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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

object Type {
    private val mono = FontFamily.Monospace

    val Row = TextStyle(fontFamily = mono, fontSize = 17.sp, color = Palette.Ink)
    val Title = TextStyle(fontFamily = mono, fontSize = 18.sp, color = Palette.Ink)
    val Meta = TextStyle(fontFamily = mono, fontSize = 13.sp, color = Palette.InkSoft)
    val Header = TextStyle(fontFamily = mono, fontSize = 13.sp, color = Palette.InkSoft)
    val Control = TextStyle(fontFamily = mono, fontSize = 20.sp, color = Palette.Selection)
}

object Metrics {
    val ScreenCorner = 6.dp
    val BodyPadding = 14.dp
    val RowPaddingH = 14.dp
    val RowPaddingV = 11.dp
    val Hairline = 1.dp
    val Artwork = 132.dp
    val ArtworkPx = 400
    val ProgressHeight = 6.dp
}
