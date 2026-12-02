package eu.alessandroylongo.lettore

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import eu.alessandroylongo.lettore.ui.LettoreRoot
import eu.alessandroylongo.lettore.ui.MainViewModel

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    private val audioPermission =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    private val requestPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            vm.onPermissionChecked(granted)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Barre di sistema nei grigi dell'app, con icone scure: niente barra bianca in fondo.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(BAR_COLOR, BAR_COLOR),
            navigationBarStyle = SystemBarStyle.light(BAR_COLOR, BAR_COLOR),
        )
        super.onCreate(savedInstanceState)
        hideStatusBar()
        showOverLockScreen()

        setContent {
            LettoreRoot(
                vm = vm,
                onRequestPermission = { requestPermission.launch(audioPermission) },
                onOpenSettings = ::openAppSettings,
            )
        }
    }

    override fun onStart() {
        super.onStart()
        // A ogni ritorno sul lettore rilegge la libreria: i brani copiati
        // dal computer compaiono senza riavviare.
        vm.onPermissionChecked(
            ContextCompat.checkSelfPermission(this, audioPermission) == PackageManager.PERMISSION_GRANTED,
        )
    }

    /** Niente barra di stato: ora e batteria le mostra il display del lettore. */
    private fun hideStatusBar() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.statusBars())
        }
    }

    /**
     * Il Lettore è la schermata Home di un telefono dedicato alla musica: premendo il tasto
     * di accensione compare subito, con la schermata di riposo, senza passare dal blocco.
     */
    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
    }

    private fun openAppSettings() {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
        )
    }

    private companion object {
        /** Palette.Body: lo stesso grigio del mini-player, che sta subito sopra la barra. */
        const val BAR_COLOR = 0xFFE4E3DE.toInt()
    }
}
