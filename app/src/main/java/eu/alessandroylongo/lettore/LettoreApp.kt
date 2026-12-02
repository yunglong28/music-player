package eu.alessandroylongo.lettore

import android.app.Application
import android.content.Context
import eu.alessandroylongo.lettore.data.ArtworkLoader
import eu.alessandroylongo.lettore.data.LibraryRepository
import eu.alessandroylongo.lettore.data.PlaybackStateStore
import eu.alessandroylongo.lettore.data.PlaylistStore
import eu.alessandroylongo.lettore.data.ShuffleStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Dipendenze condivise tra interfaccia e servizio di riproduzione. */
class AppGraph(context: Context) {
    /** Vive quanto il processo: le scritture su disco non vengono interrotte. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val library = LibraryRepository(context)
    val artwork = ArtworkLoader(context)
    val playlists = PlaylistStore(context, appScope)
    val playbackState = PlaybackStateStore(context)
    val shuffle = ShuffleStore(context, appScope)
}

class LettoreApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
    }
}

val Context.graph: AppGraph
    get() = (applicationContext as LettoreApp).graph
