package eu.alessandroylongo.lettore.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.alessandroylongo.lettore.R
import eu.alessandroylongo.lettore.data.Library
import eu.alessandroylongo.lettore.data.Playlist
import eu.alessandroylongo.lettore.playback.PlayerUiState
import eu.alessandroylongo.lettore.ui.components.ControlBar
import eu.alessandroylongo.lettore.ui.components.Header
import eu.alessandroylongo.lettore.ui.components.Message
import eu.alessandroylongo.lettore.ui.components.rememberBatteryLevel
import eu.alessandroylongo.lettore.ui.screens.ConfirmDialog
import eu.alessandroylongo.lettore.ui.screens.MenuEntry
import eu.alessandroylongo.lettore.ui.screens.MenuList
import eu.alessandroylongo.lettore.ui.screens.NamePlaylistDialog
import eu.alessandroylongo.lettore.ui.screens.NowPlayingScreen
import eu.alessandroylongo.lettore.ui.screens.TrackList
import eu.alessandroylongo.lettore.ui.theme.Metrics
import eu.alessandroylongo.lettore.ui.theme.Palette

/**
 * Struttura fissa: il display in alto, la zona comandi in basso.
 * Il display mostra sempre una sola schermata, quella in cima alla pila.
 */
@Composable
fun LettoreRoot(
    vm: MainViewModel,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val library by vm.library.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val player by vm.player.state.collectAsStateWithLifecycle()
    val battery by rememberBatteryLevel()
    val route = vm.stack.last()

    // Indietro risale di un livello. Dal menu principale non porta fuori:
    // il lettore è la schermata Home.
    BackHandler { vm.pop() }

    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.Body)
            .safeDrawingPadding()
            .padding(Metrics.BodyPadding),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1.5f)
                .clip(RoundedCornerShape(Metrics.ScreenCorner))
                .background(Palette.Screen),
        ) {
            Header(title = routeTitle(route, library, playlists), isPlaying = player.isPlaying, battery = battery)
            Box(Modifier.fillMaxSize()) {
                val currentLibrary = library
                when {
                    !vm.hasPermission -> MenuList(
                        listOf(
                            MenuEntry(stringResource(R.string.permission_grant), stringResource(R.string.permission_text), onClick = onRequestPermission),
                            MenuEntry(stringResource(R.string.permission_settings), onClick = onOpenSettings),
                        ),
                    )
                    currentLibrary == null -> Message(stringResource(R.string.loading))
                    currentLibrary.isEmpty && route != Route.NowPlaying -> Message(stringResource(R.string.library_empty))
                    else -> RouteContent(route, currentLibrary, playlists, player, vm)
                }
            }
        }

        ControlBar(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(top = 8.dp),
            isPlaying = player.isPlaying,
            menuLabel = stringResource(R.string.control_menu),
            onMenu = vm::pop,
            onPrevious = vm.player::previous,
            onPlayPause = vm.player::playPause,
            onNext = vm.player::next,
        )
    }

    DialogHost(vm, playlists.size)
}

@Composable
private fun RouteContent(
    route: Route,
    library: Library,
    playlists: List<Playlist>,
    player: PlayerUiState,
    vm: MainViewModel,
) {
    val addToPlaylist = { keys: List<String> -> vm.push(Route.AddToPlaylist(keys)) }

    when (route) {
        Route.Menu -> MenuList(
            buildList {
                add(MenuEntry(stringResource(R.string.menu_artists)) { vm.push(Route.Artists) })
                add(MenuEntry(stringResource(R.string.menu_albums)) { vm.push(Route.Albums) })
                add(MenuEntry(stringResource(R.string.menu_songs)) { vm.push(Route.Songs) })
                add(MenuEntry(stringResource(R.string.menu_playlists)) { vm.push(Route.Playlists) })
                add(MenuEntry(stringResource(R.string.menu_shuffle)) { vm.shuffle(library.songs) })
                if (player.hasMedia) {
                    add(MenuEntry(stringResource(R.string.menu_now_playing), secondary = player.title) { vm.push(Route.NowPlaying) })
                }
            },
        )

        Route.Artists -> MenuList(
            library.artists.map { artist ->
                MenuEntry(artist.name) { vm.push(Route.ArtistAlbums(artist.name)) }
            },
        )

        is Route.ArtistAlbums -> {
            val artist = library.artist(route.artist)
            if (artist == null) {
                Message(stringResource(R.string.library_empty))
            } else {
                MenuList(
                    buildList {
                        add(MenuEntry(stringResource(R.string.all_songs)) { vm.push(Route.ArtistTracks(artist.name)) })
                        artist.albums.forEach { album ->
                            add(MenuEntry(album.title) { vm.push(Route.AlbumTracks(album.id)) })
                        }
                    },
                )
            }
        }

        is Route.ArtistTracks -> {
            val tracks = library.artist(route.artist)?.tracks.orEmpty()
            TrackList(
                tracks = tracks,
                showArtist = false,
                onPlay = { vm.play(tracks, it) },
                onShuffle = { vm.shuffle(tracks) },
                onLongPress = { _, track -> addToPlaylist(listOf(track.key)) },
            )
        }

        Route.Albums -> MenuList(
            library.albums.map { album ->
                MenuEntry(album.title, secondary = album.artist) { vm.push(Route.AlbumTracks(album.id)) }
            },
        )

        is Route.AlbumTracks -> {
            val tracks = library.album(route.albumId)?.tracks.orEmpty()
            TrackList(
                tracks = tracks,
                showArtist = false,
                onPlay = { vm.play(tracks, it) },
                onShuffle = { vm.shuffle(tracks) },
                onLongPress = { _, track -> addToPlaylist(listOf(track.key)) },
            )
        }

        Route.Songs -> TrackList(
            tracks = library.songs,
            showArtist = true,
            onPlay = { vm.play(library.songs, it) },
            onShuffle = { vm.shuffle(library.songs) },
            onLongPress = { _, track -> addToPlaylist(listOf(track.key)) },
        )

        Route.Playlists -> MenuList(
            buildList {
                playlists.forEach { playlist ->
                    add(
                        MenuEntry(
                            label = playlist.name,
                            onLongClick = { vm.requestDeletePlaylist(playlist) },
                        ) { vm.push(Route.PlaylistTracks(playlist.id)) },
                    )
                }
                add(MenuEntry(stringResource(R.string.new_playlist)) { vm.requestNewPlaylist(emptyList()) })
            },
        )

        is Route.PlaylistTracks -> {
            val playlist = playlists.firstOrNull { it.id == route.playlistId }
            val entries = playlist?.let(vm::resolve).orEmpty()
            val tracks = entries.map { it.value }
            if (playlist == null || tracks.isEmpty()) {
                Message(stringResource(R.string.playlist_empty))
            } else {
                TrackList(
                    tracks = tracks,
                    showArtist = true,
                    onPlay = { vm.play(tracks, it) },
                    onShuffle = { vm.shuffle(tracks) },
                    onLongPress = { index, track ->
                        // La posizione è quella nella playlist salvata, che può contenere
                        // brani non più presenti in libreria o lo stesso brano più volte.
                        vm.requestRemoveFromPlaylist(playlist.id, entries[index].index, track.title)
                    },
                )
            }
        }

        is Route.AddToPlaylist -> MenuList(
            buildList {
                playlists.forEach { playlist ->
                    add(MenuEntry(playlist.name) { vm.addToPlaylist(playlist.id, route.trackKeys) })
                }
                add(MenuEntry(stringResource(R.string.new_playlist)) { vm.requestNewPlaylist(route.trackKeys) })
            },
        )

        Route.NowPlaying -> NowPlayingScreen(
            state = player,
            loadArtwork = vm::artwork,
            onSeek = vm.player::seekTo,
            onToggleShuffle = vm.player::toggleShuffle,
            onCycleRepeat = vm.player::cycleRepeat,
            onAddToPlaylist = { key -> addToPlaylist(listOf(key)) },
        )
    }
}

@Composable
private fun routeTitle(route: Route, library: Library?, playlists: List<Playlist>): String = when (route) {
    Route.Menu -> stringResource(R.string.menu_title)
    Route.Artists -> stringResource(R.string.menu_artists)
    is Route.ArtistAlbums -> route.artist
    is Route.ArtistTracks -> route.artist
    Route.Albums -> stringResource(R.string.menu_albums)
    is Route.AlbumTracks -> library?.album(route.albumId)?.title ?: stringResource(R.string.menu_albums)
    Route.Songs -> stringResource(R.string.menu_songs)
    Route.Playlists -> stringResource(R.string.menu_playlists)
    is Route.PlaylistTracks -> playlists.firstOrNull { it.id == route.playlistId }?.name ?: stringResource(R.string.menu_playlists)
    is Route.AddToPlaylist -> stringResource(R.string.add_to_playlist)
    Route.NowPlaying -> stringResource(R.string.menu_now_playing)
}

@Composable
private fun DialogHost(vm: MainViewModel, playlistCount: Int) {
    when (val dialog = vm.dialog) {
        null -> Unit
        is DialogState.NewPlaylist -> NamePlaylistDialog(
            suggestedName = stringResource(R.string.playlist_default_name, playlistCount + 1),
            onConfirm = { name -> vm.createPlaylist(name, dialog.pendingKeys) },
            onDismiss = vm::dismissDialog,
        )
        is DialogState.DeletePlaylist -> ConfirmDialog(
            text = stringResource(R.string.dialog_delete_playlist, dialog.name),
            confirmLabel = stringResource(R.string.dialog_delete),
            onConfirm = { vm.deletePlaylist(dialog.playlistId) },
            onDismiss = vm::dismissDialog,
        )
        is DialogState.RemoveFromPlaylist -> ConfirmDialog(
            text = stringResource(R.string.dialog_remove_track, dialog.title),
            confirmLabel = stringResource(R.string.dialog_remove),
            onConfirm = { vm.removeFromPlaylist(dialog.playlistId, dialog.index) },
            onDismiss = vm::dismissDialog,
        )
    }
}
