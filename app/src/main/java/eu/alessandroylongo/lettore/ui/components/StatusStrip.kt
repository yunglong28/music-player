package eu.alessandroylongo.lettore.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import eu.alessandroylongo.lettore.ui.theme.Metrics
import eu.alessandroylongo.lettore.ui.theme.Palette
import eu.alessandroylongo.lettore.ui.theme.Type
import kotlinx.coroutines.delay
import java.util.Date

/**
 * Barra di stato del Lettore, al posto di quella di sistema (nascosta): striscia argentata
 * come sui lettori classici, con azione a sinistra, titolo al centro, ora e batteria a destra.
 * Il titolo resta centrato rispetto allo schermo, qualunque sia la larghezza dei lati.
 */
@Composable
fun StatusStrip(
    title: String,
    leading: String?,
    onLeading: () -> Unit,
) {
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .height(Metrics.HeaderHeight)
                .background(Silver),
        ) {
            if (leading != null) {
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .width(Metrics.HeaderSide)
                        .fillMaxHeight()
                        .clickable(role = Role.Button, onClick = onLeading),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(leading, style = Type.Title.copy(color = Palette.Ink))
                }
            }
            BasicText(
                title,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 96.dp),
                style = Type.Header.copy(color = Palette.Ink, textAlign = TextAlign.Center),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val time by rememberClock()
                BasicText(time, style = Type.Meta.copy(color = Palette.Ink))
                BatteryIcon()
            }
        }
        Box(Modifier.fillMaxWidth().height(Metrics.Hairline).background(Edge))
    }
}

@Immutable
data class BatteryState(val percent: Int, val charging: Boolean)

/** Batteria a pixel; in carica le tacche si riempiono in ciclo, come sui vecchi telefoni. */
@Composable
fun BatteryIcon() {
    val battery by rememberBatteryState()
    var notches by remember { mutableIntStateOf(0) }
    LaunchedEffect(battery.charging) {
        while (battery.charging) {
            notches = (notches + 1) % 5
            delay(450)
        }
    }
    val shown = if (battery.charging) notches * 25 else battery.percent
    PixelIcon(PixelShapes.battery(shown, charging = battery.charging), Palette.Ink, Metrics.IconPixelSmall)
}

/** Livello e stato di carica, aggiornati dal sistema. */
@Composable
fun rememberBatteryState(): State<BatteryState> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(BatteryState(100, charging = false)) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val raw = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                val charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                if (raw >= 0 && scale > 0) state.value = BatteryState(raw * 100 / scale, charging)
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
    return state
}

/** Ora corrente, aggiornata allo scoccare di ogni minuto. */
@Composable
fun rememberClock(): State<String> {
    val context = LocalContext.current
    val format = remember(context) { DateFormat.getTimeFormat(context) }
    val time = remember { mutableStateOf(format.format(Date())) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                time.value = format.format(Date())
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        time.value = format.format(Date())
        onDispose { context.unregisterReceiver(receiver) }
    }
    return time
}
