package com.madroid.clockwall.saver

import android.net.Uri
import android.service.dreams.DreamService
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.madroid.clockwall.photos.FolderPhotoSource
import com.madroid.clockwall.ui.WallViewModel
import com.madroid.clockwall.ui.wall.WallCallbacks
import com.madroid.clockwall.ui.wall.WallScreen

/**
 * ClockWall as Android's screen saver (Settings → Display → Screen saver), shown while the tablet is
 * charging or docked. It's the same wall, not interactive: a touch ends the screen saver as usual.
 */
class ClockWallDream : DreamService(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle get() = registry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    /**
     * Android doesn't promise an order for "dreaming stopped" and "detached from window" (a touch can
     * detach first), so the lifecycle only ever moves to a state, never through events, and never leaves DESTROYED.
     */
    private fun moveTo(state: Lifecycle.State) {
        if (registry.currentState != Lifecycle.State.DESTROYED) registry.currentState = state
    }

    override fun onCreate() {
        super.onCreate()
        saved.performRestore(null)
        moveTo(Lifecycle.State.CREATED)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = true
        val vm = ViewModelProvider(this, ViewModelProvider.AndroidViewModelFactory.getInstance(application))[WallViewModel::class.java]
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@ClockWallDream)
            setViewTreeViewModelStoreOwner(this@ClockWallDream)
            setViewTreeSavedStateRegistryOwner(this@ClockWallDream)
            setContent {
                val state by vm.state.collectAsState()
                val syncing by vm.syncing.collectAsState()
                val s = state
                if (s == null) {
                    Box(Modifier.fillMaxSize().background(Color(0xFF16222C)))
                } else {
                    val folder = s.settings.photoFolder
                    val photos = remember(folder) { folder?.let { FolderPhotoSource(applicationContext, Uri.parse(it)) } }
                    // The timer keeps its chip and "Time's up" here too; a touch ends the screen saver, back to the wall.
                    val timer = (application as com.madroid.clockwall.ClockWallApp).graph.timer
                    val timerState by timer.state.collectAsState()
                    val lastCustom by timer.lastCustom.collectAsState()
                    WallScreen(s, photos, syncing, NoActions, timer = com.madroid.clockwall.ui.tools.TimerUi(timerState, lastCustom, timer, timer.elapsed))
                }
            }
        }
        window?.decorView?.let {
            it.setViewTreeLifecycleOwner(this)
            it.setViewTreeViewModelStoreOwner(this)
            it.setViewTreeSavedStateRegistryOwner(this)
        }
        setContentView(view)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        moveTo(Lifecycle.State.RESUMED)
    }

    override fun onDreamingStopped() {
        moveTo(Lifecycle.State.CREATED)
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        moveTo(Lifecycle.State.DESTROYED)
        store.clear()
        super.onDetachedFromWindow()
    }

    override fun onDestroy() {
        moveTo(Lifecycle.State.DESTROYED)
        store.clear()
        super.onDestroy()
    }

    private object NoActions : WallCallbacks {
        override fun openSettings() {}
        override fun syncNow() {}
        override fun toggleTodo(key: String) {}
    }
}
