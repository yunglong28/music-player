package eu.alessandroylongo.lettore.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import eu.alessandroylongo.lettore.R
import eu.alessandroylongo.lettore.ui.components.MenuRow
import eu.alessandroylongo.lettore.ui.components.TextButton
import eu.alessandroylongo.lettore.ui.theme.Metrics
import eu.alessandroylongo.lettore.ui.theme.Palette
import eu.alessandroylongo.lettore.ui.theme.Type

@Composable
private fun DialogFrame(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Palette.Screen)
                .border(Metrics.Hairline, Palette.Rule)
                .padding(18.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun DialogButtons(
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Spacer(Modifier.height(18.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(stringResource(R.string.dialog_cancel), onClick = onDismiss)
        Spacer(Modifier.width(10.dp))
        TextButton(confirmLabel, onClick = onConfirm)
    }
}

@Composable
fun NamePlaylistDialog(
    suggestedName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(suggestedName) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    DialogFrame(onDismiss) {
        BasicText(stringResource(R.string.dialog_new_playlist), style = Type.Meta)
        Spacer(Modifier.height(10.dp))
        BasicTextField(
            value = name,
            onValueChange = { name = it },
            singleLine = true,
            textStyle = Type.Row,
            cursorBrush = SolidColor(Palette.Ink),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onConfirm(name) }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .border(Metrics.Hairline, Palette.Rule)
                .padding(10.dp),
        )
        DialogButtons(stringResource(R.string.dialog_create), { onConfirm(name) }, onDismiss)
    }
}

@Composable
fun ConfirmDialog(
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    DialogFrame(onDismiss) {
        BasicText(text, style = Type.Row)
        DialogButtons(confirmLabel, onConfirm, onDismiss)
    }
}

/** Voce di un menu azioni. */
data class ActionItem(val label: String, val onClick: () -> Unit)

/** Menu di un brano, di un album o di un elemento della coda: titolo in cima, una voce per riga. */
@Composable
fun ActionsDialog(title: String, items: List<ActionItem>, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Palette.Screen)
                .border(Metrics.Hairline, Palette.Rule),
        ) {
            BasicText(
                title,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                style = Type.Meta,
                maxLines = 2,
            )
            items.forEach { item ->
                MenuRow(text = item.label, trailing = null, onClick = item.onClick)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
