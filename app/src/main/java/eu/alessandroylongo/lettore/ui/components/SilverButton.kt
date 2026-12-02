package eu.alessandroylongo.lettore.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.alessandroylongo.lettore.ui.theme.Palette
import eu.alessandroylongo.lettore.ui.theme.Type

/** Angoli arrotondati al 25% del lato più corto. */
val SilverShape = RoundedCornerShape(percent = 25)

/** Metallo spazzolato chiaro: luce in alto, ombra in basso, riflesso sul fondo. */
internal val Silver = Brush.verticalGradient(
    0f to Color(0xFFF7F7F5),
    0.45f to Color(0xFFDCDCD9),
    0.85f to Color(0xFFBDBDB9),
    1f to Color(0xFFCFCFCC),
)

/** Premuto: la luce si sposta in basso, come un tasto che rientra. */
private val SilverPressed = Brush.verticalGradient(
    0f to Color(0xFFB4B4B0),
    0.5f to Color(0xFFCACAC7),
    1f to Color(0xFFE6E6E3),
)

/** Attivo (Casuale, Ripeti): grafite, con il testo chiaro. */
private val Graphite = Brush.verticalGradient(
    0f to Color(0xFF6E6D69),
    0.5f to Color(0xFF4A4946),
    1f to Color(0xFF2C2C2A),
)

internal val Edge = Color(0xFFA3A39F)

/**
 * Pulsante argentato. Il contenuto riceve il colore da usare per icona o testo,
 * che cambia quando il pulsante è attivo.
 */
@Composable
fun SilverButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    role: Role = Role.Button,
    content: @Composable BoxScope.(ink: Color) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val brush = when {
        active -> Graphite
        pressed -> SilverPressed
        else -> Silver
    }
    Box(
        modifier
            .clip(SilverShape)
            .background(brush)
            .border(1.dp, Edge, SilverShape)
            .clickable(interactionSource = interaction, indication = null, role = role, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content(if (active) Palette.OnSelection else Palette.Selection)
    }
}

/** Pulsante quadrato con icona a pixel. */
@Composable
fun SilverIconButton(shape: PixelShape, side: Dp, pixel: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    SilverButton(onClick, modifier.size(side)) { ink -> PixelIcon(shape, ink, pixel) }
}

/** Pulsante con etichetta. */
@Composable
fun SilverTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, active: Boolean = false, role: Role = Role.Button) {
    SilverButton(onClick, modifier.defaultMinSize(minHeight = 40.dp), active = active, role = role) { ink ->
        BasicText(text, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp), style = Type.Meta.copy(color = ink))
    }
}
