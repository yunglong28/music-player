package eu.alessandroylongo.lettore.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.alessandroylongo.lettore.R
import eu.alessandroylongo.lettore.data.Track
import eu.alessandroylongo.lettore.ui.components.TrackRow
import eu.alessandroylongo.lettore.ui.theme.Metrics
import eu.alessandroylongo.lettore.ui.theme.Palette
import eu.alessandroylongo.lettore.ui.theme.Type

/** Regole di Casuale: cosa fanno, e l'elenco dei brani esclusi da rimettere. */
@Composable
fun ShuffleRulesScreen(excluded: List<Track>, onMore: (Track) -> Unit) {
    LazyColumn {
        item(key = "intro") {
            BasicText(
                stringResource(R.string.rules_intro),
                modifier = Modifier.padding(horizontal = Metrics.BodyPadding, vertical = 16.dp),
                style = Type.Meta.copy(color = Palette.Ink),
            )
        }
        item(key = "label") {
            BasicText(
                stringResource(R.string.rules_excluded),
                modifier = Modifier.padding(start = Metrics.BodyPadding, top = 8.dp, bottom = 4.dp),
                style = Type.Header,
            )
        }
        if (excluded.isEmpty()) {
            item(key = "none") {
                BasicText(
                    stringResource(R.string.rules_none),
                    modifier = Modifier.padding(horizontal = Metrics.BodyPadding, vertical = 8.dp),
                    style = Type.Meta.copy(color = Palette.InkFaint),
                )
            }
        }
        items(excluded, key = { it.key }) { track ->
            TrackRow(
                track = track,
                number = null,
                showArtist = true,
                isCurrent = false,
                onClick = { onMore(track) },
                onMore = { onMore(track) },
            )
        }
    }
}
