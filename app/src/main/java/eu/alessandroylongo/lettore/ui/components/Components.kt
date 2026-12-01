package eu.alessandroylongo.lettore.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import eu.alessandroylongo.lettore.ui.theme.Metrics
import eu.alessandroylongo.lettore.ui.theme.Palette
import eu.alessandroylongo.lettore.ui.theme.Type

/** Riga di menu: si inverte (chiaro su scuro) mentre è premuta, come una selezione LCD. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MenuRow(
    text: String,
    modifier: Modifier = Modifier,
    secondary: String? = null,
    trailing: String? = "›",
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val ink = if (pressed) Palette.OnSelection else Palette.Ink
    val softInk = if (pressed) Palette.OnSelection else Palette.InkSoft
    val weight = if (pressed) FontWeight.Bold else FontWeight.Normal

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(if (pressed) Palette.Selection else Color.Transparent)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .padding(horizontal = Metrics.RowPaddingH, vertical = Metrics.RowPaddingV),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(text, style = Type.Row.copy(color = ink, fontWeight = weight), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (secondary != null) {
                BasicText(secondary, style = Type.Meta.copy(color = softInk), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            BasicText(trailing, style = Type.Row.copy(color = ink))
        }
    }
}

/** Barra in cima al display: brano in corso, titolo della schermata, batteria. */
@Composable
fun Header(title: String, isPlaying: Boolean, battery: Int) {
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Metrics.RowPaddingH, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Larghezza fissa a sinistra uguale alla batteria: il titolo resta centrato.
            Box(Modifier.width(Metrics.IconPixelSmall * 12)) {
                if (isPlaying) PixelIcon(PixelShapes.Play, Palette.InkSoft, Metrics.IconPixelSmall)
            }
            BasicText(
                title,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                style = Type.Header.copy(textAlign = TextAlign.Center),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            PixelIcon(PixelShapes.battery(battery), Palette.InkSoft, Metrics.IconPixelSmall)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(Metrics.Hairline)
                .background(Palette.Rule),
        )
    }
}

/** Testo centrato nel display, per stati vuoti e messaggi. */
@Composable
fun Message(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(Metrics.BodyPadding), contentAlignment = Alignment.Center) {
        BasicText(text, style = Type.Meta.copy(textAlign = TextAlign.Center))
    }
}

/** Pulsante testuale piatto, usato in dialoghi e barra comandi. */
@Composable
fun TextButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier
            .background(if (pressed) Palette.Selection else Color.Transparent)
            .border(Metrics.Hairline, Palette.Rule)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, style = Type.Row.copy(color = if (pressed) Palette.OnSelection else Palette.Ink))
    }
}

/**
 * Comandi provvisori sotto il display. Questa zona è riservata al sistema di
 * navigazione definitivo (ghiera o tasti fisici), ancora da decidere.
 */
@Composable
fun ControlBar(
    modifier: Modifier = Modifier,
    isPlaying: Boolean,
    menuLabel: String,
    onMenu: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ControlKey(onMenu) { color -> BasicText(menuLabel, style = Type.Control.copy(color = color)) }
        ControlKey(onPrevious) { color -> PixelIcon(PixelShapes.Previous, color, Metrics.IconPixelLarge) }
        ControlKey(onPlayPause) { color ->
            PixelIcon(if (isPlaying) PixelShapes.Pause else PixelShapes.Play, color, Metrics.IconPixelLarge)
        }
        ControlKey(onNext) { color -> PixelIcon(PixelShapes.Next, color, Metrics.IconPixelLarge) }
    }
}

@Composable
private fun ControlKey(onClick: () -> Unit, content: @Composable (Color) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        Modifier
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        content(if (pressed) Palette.InkFaint else Palette.Selection)
    }
}

/** Livello della batteria in percentuale, aggiornato dal sistema. */
@Composable
fun rememberBatteryLevel(): State<Int> {
    val context = LocalContext.current
    val level = remember { mutableIntStateOf(100) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val raw = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                if (raw >= 0 && scale > 0) level.intValue = raw * 100 / scale
            }
        }
        val sticky = ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        sticky?.let { receiver.onReceive(context, it) }
        onDispose { context.unregisterReceiver(receiver) }
    }
    return level
}
