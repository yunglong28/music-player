package eu.alessandroylongo.lettore.ui

import android.app.KeyguardManager
import android.content.Context
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.alessandroylongo.lettore.R
import eu.alessandroylongo.lettore.data.ArtworkLoader
import eu.alessandroylongo.lettore.data.Library
import eu.alessandroylongo.lettore.data.Playlist
import eu.alessandroylongo.lettore.data.Track
import eu.alessandroylongo.lettore.playback.PlayerUiState
import eu.alessandroylongo.lettore.ui.components.StatusStrip
import eu.alessandroylongo.lettore.ui.components.DrawerHost
import eu.alessandroylongo.lettore.ui.components.DrawerItem
import eu.alessandroylongo.lettore.ui.components.LocalArtwork
import eu.alessandroylongo.lettore.ui.components.MenuRow
import eu.alessandroylongo.lettore.ui.components.Message
import eu.alessandroylongo.lettore.ui.components.MiniPlayer
import eu.alessandroylongo.lettore.ui.idle.IdleControls
import eu.alessandroylongo.lettore.ui.idle.IdleScreen
import eu.alessandroylongo.lettore.ui.idle.PixelVeil
import eu.alessandroylongo.lettore.ui.screens.ActionItem
import eu.alessandroylongo.lettore.ui.screens.ActionsDialog
import eu.alessandroylongo.lettore.ui.screens.AlbumGrid
import eu.alessandroylongo.lettore.ui.screens.AlbumScreen
import eu.alessandroylongo.lettore.ui.screens.ConfirmDialog
import eu.alessandroylongo.lettore.ui.screens.CoverFlow
import eu.alessandroylongo.lettore.ui.screens.MenuEntry
import eu.alessandroylongo.lettore.ui.screens.MenuList
import eu.alessandroylongo.lettore.ui.screens.NamePlaylistDialog
import eu.alessandroylongo.lettore.ui.screens.NowPlayingActions
import eu.alessandroylongo.lettore.ui.screens.NowPlayingScreen
import eu.alessandroylongo.lettore.ui.screens.QueueActions
import eu.alessandroylongo.lettore.ui.screens.QueueScreen
import eu.alessandroylongo.lettore.ui.screens.ShuffleRulesScreen
import eu.alessandroylongo.lettore.ui.screens.TrackList
import eu.alessandroylongo.lettore.ui.screens.TrackListActions
import eu.alessandroylongo.lettore.ui.theme.Palette
import kotlinx.coroutines.delay

/** Dopo quanto, senza tocchi e con la musica in corso, compare la schermata di riposo. */
private const val IDLE_AFTER_MS = 20_000L
private const val VEIL_IN_MS = 240
private const val VEIL_OUT_MS = 320

/**
 * Struttura a tutto schermo: intestazione con freccia indietro, contenuto,
 * mini-player in basso. La riproduzione occupa lo schermo intero; la schermata
 * di riposo si sovrappone a tutto.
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
    val route = vm.stack.last()
    val currentTrack = vm.track(player.key)

    // --- Riposo: dopo un periodo senza tocchi, o accendendo lo schermo bloccato. ---
    var lastTouch by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    var idle by remember { mutableStateOf(false) }
    var drawerOpen by remember { mutableStateOf(false) }

    // Passaggio a quadretti: il velo copre, si cambia schermata sotto, il velo si ritira.
    var shownIdle by remember { mutableStateOf(false) }
    val veil = remember { Animatable(0f) }
    LaunchedEffect(idle) {
        if (idle == shownIdle) {
            // Passaggio interrotto a metà da un altro tocco: il velo si ritira e basta.
            veil.animateTo(0f, tween(VEIL_OUT_MS, easing = LinearEasing))
            return@LaunchedEffect
        }
        veil.animateTo(1f, tween(VEIL_IN_MS, easing = LinearEasing))
        shownIdle = idle
        veil.animateTo(0f, tween(VEIL_OUT_MS, easing = LinearEasing))
    }
    LaunchedEffect(player.isPlaying, lastTouch, idle) {
        if (player.isPlaying && !idle) {
            delay(IDLE_AFTER_MS)
            idle = true
        }
    }
    val context = LocalContext.current
    LifecycleStartEffect(Unit) {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (keyguard.isKeyguardLocked && vm.player.state.value.isPlaying) idle = true
        onStopOrDispose { }
    }

    BackHandler(enabled = !idle) { vm.pop() }
    BackHandler(enabled = idle) { idle = false }

    CompositionLocalProvider(LocalArtwork provides vm::artwork) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Palette.Screen)
                .pointerInput(Unit) {
                    // Ogni tocco, ovunque, rimanda la schermata di riposo. Non consuma l'evento.
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial)
                            lastTouch = SystemClock.uptimeMillis()
                        }
                    }
                },
        ) {
            DrawerHost(
                open = drawerOpen,
                onOpenChange = { drawerOpen = it },
                title = stringResource(R.string.app_name),
                items = drawerItems(vm, route, library) { drawerOpen = false },
            ) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                if (route == Route.NowPlaying) {
                    val rules by vm.shuffleRules.collectAsStateWithLifecycle()
                    NowPlayingScreen(
                        state = player,
                        track = currentTrack,
                        excluded = player.key != null && player.key in rules.excluded,
                        actions = nowPlayingActions(vm, player),
                    )
                } else {
                    StatusStrip(
                        title = routeTitle(route, library, playlists),
                        // Nelle sezioni principali ☰ apre il menu laterale; più in profondità ‹ risale.
                        leading = if (route.isSection) "☰" else "‹",
                        onLeading = { if (route.isSection) drawerOpen = true else vm.pop() },
                    )
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        val currentLibrary = library
                        when {
                            !vm.hasPermission -> MenuList(
                                listOf(
                                    MenuEntry(stringResource(R.string.permission_grant), stringResource(R.string.permission_text), onClick = onRequestPermission),
                                    MenuEntry(stringResource(R.string.permission_settings), onClick = onOpenSettings),
                                ),
                            )
                            currentLibrary == null -> Message(stringResource(R.string.loading))
                            currentLibrary.isEmpty && route != Route.Queue -> Message(stringResource(R.string.library_empty))
                            else -> RouteContent(route, currentLibrary, playlists, player, vm)
                        }
                    }
                    if (player.hasMedia && route != Route.Queue) {
                        MiniPlayer(
                            state = player,
                            track = currentTrack,
                            onOpen = { vm.push(Route.NowPlaying) },
                            onPlayPause = vm.player::playPause,
                            onNext = vm.player::next,
                        )
                    }
                }
            }
            }

            if (shownIdle) {
                val cover by produceState<ImageBitmap?>(null, currentTrack?.albumId) {
                    value = currentTrack?.let { vm.artwork(it, ArtworkLoader.Size.Small) }
                }
                IdleScreen(
                    state = player,
                    cover = cover,
                    controls = IdleControls(
                        onPrevious = vm.player::previous,
                        onPlayPause = vm.player::playPause,
                        onNext = vm.player::next,
                        onWake = {
                            idle = false
                            lastTouch = SystemClock.uptimeMillis()
                        },
                    ),
                )
            }
            if (veil.value > 0f) PixelVeil(veil.value)
        }
    }

    DialogHost(vm, playlists.size)
}

/** Voci del menu laterale: le sezioni principali e Casuale su tutta la libreria. */
@Composable
private fun drawerItems(vm: MainViewModel, route: Route, library: Library?, close: () -> Unit): List<DrawerItem> {
    fun section(label: String, target: Route) = DrawerItem(label, selected = route == target) {
        vm.openSection(target)
        close()
    }
    return listOf(
        section(stringResource(R.string.menu_covers), Route.CoverFlow),
        section(stringResource(R.string.menu_artists), Route.Artists),
        section(stringResource(R.string.menu_albums), Route.Albums),
        section(stringResource(R.string.menu_songs), Route.Songs),
        section(stringResource(R.string.menu_playlists), Route.Playlists),
        section(stringResource(R.string.queue_title), Route.Queue),
        section(stringResource(R.string.menu_shuffle_rules), Route.ShuffleRules),
        DrawerItem(stringResource(R.string.menu_shuffle), selected = false) {
            library?.let { vm.shuffle(it.songs) }
            close()
        },
    )
}

private fun nowPlayingActions(vm: MainViewModel, player: PlayerUiState) = NowPlayingActions(
    onClose = vm::pop,
    onArtist = { vm.openArtistOf(player.key) },
    onAlbum = { vm.openAlbumOf(player.key) },
    onMore = { vm.track(player.key)?.let { vm.requestActions(it.title, listOf(it)) } },
    onSeek = vm.player::seekTo,
    onPrevious = vm.player::previous,
    onPlayPause = vm.player::playPause,
    onNext = vm.player::next,
    onToggleShuffle = vm.player::toggleShuffle,
    onCycleRepeat = vm.player::cycleRepeat,
    onToggleExcluded = { excluded -> player.key?.let { vm.setShuffleExcluded(it, excluded) } },
)

@Composable
private fun RouteContent(
    route: Route,
    library: Library,
    playlists: List<Playlist>,
    player: PlayerUiState,
    vm: MainViewModel,
) {
    fun trackActions(tracks: List<Track>) = TrackListActions(
        onPlay = { vm.play(tracks, it) },
        onShuffle = { vm.shuffle(tracks) },
        onMore = { _, track -> vm.requestActions(track.title, listOf(track)) },
    )

    when (route) {
        Route.CoverFlow -> CoverFlow(
            albums = library.albumsByArtist,
            initialIndex = vm.coverFlowIndex,
            onIndexChange = vm::onCoverFlowIndex,
            onOpen = { vm.push(Route.AlbumTracks(it.id)) },
            onMore = { vm.requestActions(it.title, it.tracks) },
        )

        Route.Artists -> MenuList(
            library.artists.map { artist ->
                MenuEntry(artist.name, secondary = stringResource(R.string.album_count, artist.albums.size)) {
                    vm.push(Route.ArtistAlbums(artist.name))
                }
            },
        )

        is Route.ArtistAlbums -> {
            val artist = library.artist(route.artist)
            if (artist == null) {
                Message(stringResource(R.string.library_empty))
            } else {
                val allSongs = stringResource(R.string.all_songs)
                AlbumGrid(
                    albums = artist.albums,
                    showArtist = false,
                    onOpen = { vm.push(Route.AlbumTracks(it.id)) },
                    onMore = { vm.requestActions(it.title, it.tracks) },
                    header = {
                        MenuRow(text = allSongs) {
                            vm.push(Route.ArtistTracks(artist.name))
                        }
                    },
                )
            }
        }

        is Route.ArtistTracks -> {
            val tracks = library.artist(route.artist)?.tracks.orEmpty()
            TrackList(tracks, showArtist = false, currentKey = player.key, actions = trackActions(tracks))
        }

        Route.Albums -> AlbumGrid(
            albums = library.albums,
            showArtist = true,
            onOpen = { vm.push(Route.AlbumTracks(it.id)) },
            onMore = { vm.requestActions(it.title, it.tracks) },
        )

        is Route.AlbumTracks -> {
            val album = library.album(route.albumId)
            if (album == null) {
                Message(stringResource(R.string.library_empty))
            } else {
                AlbumScreen(
                    album = album,
                    currentKey = player.key,
                    onArtist = { vm.push(Route.ArtistAlbums(album.artist)) },
                    actions = trackActions(album.tracks),
                )
            }
        }

        Route.Songs -> TrackList(library.songs, showArtist = true, currentKey = player.key, actions = trackActions(library.songs))

        Route.Playlists -> MenuList(
            buildList {
                playlists.forEach { playlist ->
                    add(
                        MenuEntry(
                            label = playlist.name,
                            secondary = stringResource(R.string.track_count, playlist.trackKeys.size),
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
                    tracks,
                    showArtist = true,
                    currentKey = player.key,
                    actions = TrackListActions(
                        onPlay = { vm.play(tracks, it) },
                        onShuffle = { vm.shuffle(tracks) },
                        // La posizione è quella nella playlist salvata, che può contenere
                        // brani non più presenti in libreria o lo stesso brano più volte.
                        onMore = { index, track ->
                            vm.requestActions(track.title, listOf(track), PlaylistPosition(playlist.id, entries[index].index))
                        },
                    ),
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

        Route.Queue -> QueueScreen(
            state = player,
            current = vm.track(player.key),
            lookup = { vm.track(it) },
            actions = QueueActions(
                onSkipTo = vm.player::skipTo,
                onMore = { vm.requestQueueActions(it.index, it.title) },
                onMove = { from, to -> vm.player.moveInQueue(from.index, to.index) },
            ),
        )

        Route.ShuffleRules -> {
            val rules by vm.shuffleRules.collectAsStateWithLifecycle()
            ShuffleRulesScreen(
                excluded = rules.excluded.mapNotNull { library.byKey[it] }.sortedBy { it.title.lowercase() },
                onMore = { vm.requestActions(it.title, listOf(it)) },
            )
        }

        // Gestita a tutto schermo in LettoreRoot.
        Route.NowPlaying -> Unit
    }
}

@Composable
private fun routeTitle(route: Route, library: Library?, playlists: List<Playlist>): String = when (route) {
    Route.CoverFlow -> stringResource(R.string.menu_covers)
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
    Route.Queue -> stringResource(R.string.queue_title)
    Route.ShuffleRules -> stringResource(R.string.menu_shuffle_rules)
}

@Composable
private fun DialogHost(vm: MainViewModel, playlistCount: Int) {
    val rules by vm.shuffleRules.collectAsStateWithLifecycle()
    when (val dialog = vm.dialog) {
        null -> Unit
        is DialogState.Actions -> {
            val first = vm.track(dialog.trackKeys.firstOrNull())
            val single = dialog.trackKeys.size == 1
            ActionsDialog(
                title = dialog.title,
                items = buildList {
                    add(ActionItem(stringResource(R.string.action_play_next)) { vm.playNext(dialog.trackKeys) })
                    add(ActionItem(stringResource(R.string.action_add_to_queue)) { vm.addToQueue(dialog.trackKeys) })
                    add(ActionItem(stringResource(R.string.action_add_to_playlist)) { vm.choosePlaylist(dialog.trackKeys) })
                    dialog.inPlaylist?.let { position ->
                        add(ActionItem(stringResource(R.string.action_remove_from_playlist)) {
                            vm.removeFromPlaylist(position.playlistId, position.index)
                        })
                    }
                    if (single && first != null) {
                        val excluded = first.key in rules.excluded
                        add(ActionItem(stringResource(if (excluded) R.string.action_include else R.string.action_exclude)) {
                            vm.setShuffleExcluded(first.key, !excluded)
                        })
                        add(ActionItem(stringResource(R.string.action_go_to_album)) {
                            vm.dismissDialog()
                            vm.push(Route.AlbumTracks(first.albumId))
                        })
                        add(ActionItem(stringResource(R.string.action_go_to_artist)) {
                            vm.dismissDialog()
                            vm.push(Route.ArtistAlbums(first.albumArtist))
                        })
                    }
                },
                onDismiss = vm::dismissDialog,
            )
        }
        is DialogState.QueueActions -> ActionsDialog(
            title = dialog.title,
            items = listOf(ActionItem(stringResource(R.string.action_remove_from_queue)) { vm.removeFromQueue(dialog.queueIndex) }),
            onDismiss = vm::dismissDialog,
        )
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
    }
}
