package com.madroid.clockwall.setup

import android.Manifest
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.madroid.clockwall.ui.common.Button
import com.madroid.clockwall.ui.common.C
import com.madroid.clockwall.ui.common.LocalPx
import com.madroid.clockwall.ui.common.style
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Whether the app may use the camera, and a way to ask. Asked only when the scanner is on screen. */
interface CameraAccess {
    val granted: Boolean
    /** True once the user has said no; asking again may not show Android's dialog. */
    val refused: Boolean
    fun request()
}

@Composable
fun rememberCameraAccess(): CameraAccess {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var refused by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        refused = !ok
    }
    return remember(granted, refused) {
        object : CameraAccess {
            override val granted = granted
            override val refused = refused
            override fun request() = launcher.launch(Manifest.permission.CAMERA)
        }
    }
}

/**
 * The camera preview, reading QR codes from each frame. [onText] gets each code's text on the main thread
 * and returns true to stop scanning. Frames are dropped while one is being read, so an old tablet keeps up.
 */
@Composable
fun QrCamera(onText: (String) -> Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val callback by rememberUpdatedState(onText)
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    AndroidView({ previewView }, modifier)
    DisposableEffect(owner) {
        val executor = Executors.newSingleThreadExecutor()
        val main = Handler(Looper.getMainLooper())
        val done = AtomicBoolean(false)
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        future.addListener({
            val p = runCatching { future.get() }.getOrNull() ?: return@addListener
            provider = p
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setResolutionSelector(
                    ResolutionSelector.Builder().setResolutionStrategy(
                        ResolutionStrategy(android.util.Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER),
                    ).build(),
                )
                .build()
            analysis.setAnalyzer(executor) { image ->
                try {
                    if (done.get()) return@setAnalyzer
                    val plane = image.planes[0]
                    val buf = plane.buffer
                    val bytes = ByteArray(buf.remaining()).also { buf.get(it) }
                    val text = QrDecoder.decode(bytes, image.width, image.height, plane.rowStride)
                    if (text != null) main.post { if (!done.get() && callback(text)) done.set(true) }
                } finally {
                    image.close()
                }
            }
            // Wall tablets may only have a front camera.
            val selector = when {
                p.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                p.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                else -> return@addListener
            }
            try {
                p.unbindAll()
                p.bindToLifecycle(owner, selector, preview, analysis)
            } catch (_: IllegalStateException) {
                // The camera is busy or the screen is already closing: the panel just shows no picture.
            } catch (_: IllegalArgumentException) {
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            done.set(true)
            provider?.unbindAll()
            executor.shutdown()
        }
    }
}

/**
 * The scanning box from the setup design: the camera, corner brackets around where the code goes,
 * and a line saying what's happening. [onPayload] gets a valid ClockWall code.
 */
@Composable
fun ScanPanel(
    onPayload: (SetupPayload) -> Unit,
    modifier: Modifier = Modifier,
    access: CameraAccess = rememberCameraAccess(),
    camera: @Composable (Modifier, (String) -> Boolean) -> Unit = { m, f -> QrCamera(f, m) },
) {
    val px = LocalPx.current
    var status by remember { mutableStateOf("Point the camera at the QR code") }
    var found by remember { mutableStateOf(false) }
    var last by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(access.granted) { if (!access.granted && !access.refused) access.request() }

    Box(modifier.clip(RoundedCornerShape(px.dp(20))).background(Color(0xFF05090C))) {
        if (access.granted && !found) {
            camera(Modifier.fillMaxSize()) { text ->
                if (text == last) return@camera false      // the same wrong code, frame after frame
                last = text
                when (val r = SetupPayload.parse(text)) {
                    is SetupPayload.Result.Ok -> { found = true; status = "Found it"; onPayload(r.payload); true }
                    SetupPayload.Result.NotClockWall -> { status = "That QR code isn't from ClockWall's setup page"; false }
                    SetupPayload.Result.OtherLink -> { status = "That QR code is a link, but not a Google Calendar secret address"; false }
                    SetupPayload.Result.NewerVersion -> { status = "This code is from a newer ClockWall. Update the app, or type it in instead"; false }
                    is SetupPayload.Result.Invalid -> { status = r.reason; false }
                }
            }
            // Corner brackets around the middle, as in the design.
            val mint = C.mint
            Box(
                Modifier.align(Alignment.Center).size(px.dp(300)).drawBehind {
                    val l = px.dp(56).toPx()
                    val w = px.dp(5).toPx()
                    val s = size
                    fun corner(x: Float, y: Float, dx: Float, dy: Float) {
                        drawLine(mint, Offset(x, y), Offset(x + dx * l, y), w, StrokeCap.Round)
                        drawLine(mint, Offset(x, y), Offset(x, y + dy * l), w, StrokeCap.Round)
                    }
                    corner(0f, 0f, 1f, 1f); corner(s.width, 0f, -1f, 1f); corner(0f, s.height, 1f, -1f); corner(s.width, s.height, -1f, -1f)
                },
            )
            BasicText(
                status,
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0x99000000)).padding(horizontal = px.dp(20), vertical = px.dp(14)),
                style(18, C.navText).copy(textAlign = TextAlign.Center),
            )
        } else if (found) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(px.dp(72)).clip(RoundedCornerShape(50)).background(C.mint), contentAlignment = Alignment.Center) {
                    BasicText("✓", style = style(40, C.onMint))
                }
                BasicText("Found it", Modifier.padding(top = px.dp(16)), style(24))
            }
        } else {
            Column(Modifier.align(Alignment.Center).padding(px.dp(40)), horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText(
                    if (access.refused) "ClockWall isn't allowed to use the camera." else "ClockWall needs the camera to read the code.",
                    style = style(20).copy(textAlign = TextAlign.Center),
                )
                BasicText(
                    "It's used only while this box is on screen. You can type the details in instead.",
                    Modifier.padding(top = px.dp(8), bottom = px.dp(20)), style(17, C.muted).copy(textAlign = TextAlign.Center),
                )
                Button("Allow the camera", onClick = access::request)
            }
        }
    }
}
