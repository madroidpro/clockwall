package com.madroid.clockwall

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.madroid.clockwall.data.DisplayMode
import com.madroid.clockwall.data.WallSettings
import com.madroid.clockwall.model.Location
import com.madroid.clockwall.ui.setup.ScanScreen
import com.madroid.clockwall.ui.setup.SetupCallbacks
import com.madroid.clockwall.ui.setup.SetupScreen
import com.madroid.clockwall.ui.setup.SetupState
import com.madroid.clockwall.photos.FolderPhotoSource
import com.madroid.clockwall.ui.WallViewModel
import com.madroid.clockwall.ui.settings.SettingsCallbacks
import com.madroid.clockwall.ui.settings.SettingsScreen
import com.madroid.clockwall.ui.wall.WallCallbacks
import com.madroid.clockwall.ui.wall.WallScreen
import com.madroid.clockwall.ui.wall.tap

private enum class Screen { WALL, SETTINGS, SCAN, LICENCES }

class MainActivity : ComponentActivity() {
    private val vm: WallViewModel by viewModels()

    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            // Keep read access to this one folder across restarts. No storage permission is involved.
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: SecurityException) {}
            vm.updateSettings { it.copy(photoFolder = uri.toString()) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent { App() }
    }

    @Composable
    private fun App() {
        val state by vm.state.collectAsState()
        val syncing by vm.syncing.collectAsState()
        var screen by rememberSaveable { mutableStateOf(Screen.WALL) }
        val s = state ?: return Box(Modifier.fillMaxSize().background(Color(0xFF16222C)))

        LaunchedEffect(s.settings.keepScreenOn) {
            if (s.settings.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        val context = LocalContext.current
        val folder = s.settings.photoFolder
        val photos = remember(folder) { folder?.let { FolderPhotoSource(context.applicationContext, Uri.parse(it)) } }

        if (!s.settings.setupDone) {
            SetupScreen(
                SetupState(s.settings.displayMode, s.status.hasCalendarUrl, s.settings.location),
                object : SetupCallbacks {
                    override fun setMode(mode: DisplayMode) { vm.updateSettings { it.copy(displayMode = mode) } }
                    override fun setCalendarUrl(url: String) { vm.setCalendarUrl(url) }
                    override fun setLocation(location: Location) { vm.updateSettings { it.copy(location = location) } }
                    override fun finish() { vm.finishSetup() }
                },
            )
            return
        }
        BackHandler(screen != Screen.WALL) {
            screen = if (screen == Screen.LICENCES || screen == Screen.SCAN) Screen.SETTINGS else Screen.WALL
        }
        when (screen) {
            Screen.WALL -> WallScreen(s, photos, syncing, object : WallCallbacks {
                override fun openSettings() { screen = Screen.SETTINGS }
                override fun syncNow() = vm.syncNow()
                override fun toggleTodo(key: String) { vm.toggleTodo(key) }
            })
            Screen.SETTINGS -> SettingsScreen(s, syncing, object : SettingsCallbacks {
                override fun back() { screen = Screen.WALL }
                override fun update(change: (WallSettings) -> WallSettings) { vm.updateSettings(change) }
                override fun setCalendarUrl(url: String?) { vm.setCalendarUrl(url) }
                override fun syncNow() = vm.syncNow()
                override fun previewNight() { vm.previewNight(); screen = Screen.WALL }
                override fun pickPhotoFolder() = pickFolder.launch(null)
                override fun openLicenses() { screen = Screen.LICENCES }
                override fun scanQr() { screen = Screen.SCAN }
            })
            Screen.SCAN -> ScanScreen(onPayload = { vm.applySetup(it) }, onBack = { screen = Screen.SETTINGS })
            Screen.LICENCES -> Licences { screen = Screen.SETTINGS }
        }
    }

    @Composable
    private fun Licences(onBack: () -> Unit) {
        val text = remember { runCatching { assets.open("licenses/inter-OFL.txt").bufferedReader().readText() }.getOrDefault("") }
        Column(Modifier.fillMaxSize().background(Color(0xFF0F1A22)).verticalScroll(rememberScrollState()).padding(40.dp)) {
            BasicText("Back", Modifier.tap(onBack).padding(bottom = 24.dp), TextStyle(color = Color(0xFFA8D8CC), fontSize = 20.sp))
            BasicText("The Inter typeface, bundled with ClockWall", Modifier.padding(bottom = 16.dp), TextStyle(color = Color.White, fontSize = 22.sp))
            BasicText(text, style = TextStyle(color = Color(0xFFC9D6DB), fontSize = 14.sp, fontFamily = FontFamily.Monospace))
        }
    }
}
