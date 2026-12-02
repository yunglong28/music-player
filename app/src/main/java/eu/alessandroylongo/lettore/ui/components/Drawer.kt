package eu.alessandroylongo.lettore.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.alessandroylongo.lettore.ui.theme.Palette
import eu.alessandroylongo.lettore.ui.theme.Type
import kotlinx.coroutines.launch
import kotlin.math.min

/** Una voce del menu laterale. */
class DrawerItem(val label: String, val selected: Boolean, val onClick: () -> Unit)

/**
 * Menu laterale come su Spotify: un pannello che entra da sinistra sopra il contenuto,
 * con il resto dello schermo velato. Si apre con ☰ o trascinando dal bordo sinistro,
 * si chiude toccando fuori, trascinando verso sinistra o con Indietro.
 */
@Composable
fun DrawerHost(
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    title: String,
    items: List<DrawerItem>,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val panelWidth = min(maxWidth.value * 0.8f, 320f).dp
        val panelPx = with(LocalDensity.current) { panelWidth.toPx() }
        val edgePx = with(LocalDensity.current) { 24.dp.toPx() }
        val scope = rememberCoroutineScope()
        // 0 = chiuso, 1 = aperto; segue il dito durante il trascinamento.
        val progress = remember { Animatable(if (open) 1f else 0f) }
        LaunchedEffect(open) { progress.animateTo(if (open) 1f else 0f, tween(220)) }

        fun settle() {
            val shouldOpen = progress.value > 0.5f
            scope.launch { progress.animateTo(if (shouldOpen) 1f else 0f, tween(180)) }
            onOpenChange(shouldOpen)
        }

        content()

        // Striscia sul bordo sinistro: trascinando verso destra apre il menu.
        if (!open) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .width(with(LocalDensity.current) { edgePx.toDp() })
                    .fillMaxHeight()
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = ::settle,
                            onDragCancel = ::settle,
                        ) { change, amount ->
                            change.consume()
                            scope.launch { progress.snapTo((progress.value + amount / panelPx).coerceIn(0f, 1f)) }
                        }
                    },
            )
        }

        if (progress.value > 0f) {
            // Velo sul contenuto: tocco per chiudere.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f * progress.value))
                    .pointerInput(Unit) { detectTapGestures { onOpenChange(false) } },
            )
            Column(
                Modifier
                    .width(panelWidth)
                    .fillMaxHeight()
                    .graphicsLayer { translationX = (progress.value - 1f) * panelPx }
                    .background(Palette.Screen)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = ::settle,
                            onDragCancel = ::settle,
                        ) { change, amount ->
                            change.consume()
                            scope.launch { progress.snapTo((progress.value + amount / panelPx).coerceIn(0f, 1f)) }
                        }
                    }
                    .safeDrawingPadding(),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                        .background(Silver),
                    contentAlignment = Alignment.BottomStart,
                ) {
                    BasicText(title, modifier = Modifier.padding(18.dp), style = Type.Title)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Edge))
                Spacer(Modifier.height(8.dp))
                items.forEach { item ->
                    DrawerRow(item)
                }
            }
        }
    }
    BackHandler(enabled = open) { onOpenChange(false) }
}

@Composable
private fun DrawerRow(item: DrawerItem) {
    Box(
        Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = item.onClick,
            )
            .background(if (item.selected) Palette.Body else Color.Transparent)
            .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
        BasicText(
            item.label,
            style = Type.Row.copy(fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Normal),
        )
    }
}
