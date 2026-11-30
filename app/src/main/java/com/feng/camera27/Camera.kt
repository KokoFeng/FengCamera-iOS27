@file:OptIn(ExperimentalFoundationApi::class)

package com.feng.camera27

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.concurrent.futures.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt

val Yellow = Color(0xFFFFD60A)

/** Liquid-glass: kaca transparan + highlight tepi. */
fun Modifier.glass(shape: Shape = CircleShape, a: Float = 0.16f): Modifier = this
    .clip(shape)
    .background(Color.Black.copy(alpha = 0.30f))
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = a + 0.10f), Color.White.copy(alpha = a - 0.05f))))
    .border(0.8.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .5f), Color.White.copy(alpha = .06f))), shape)

enum class Mode(val label: String, val isVideo: Boolean) {
    TL("TIME-LAPSE", true), SLO("SLO-MO", true), VIDEO("VIDEO", true),
    PHOTO("PHOTO", false), PORTRAIT("PORTRAIT", false), PANO("PANO", false)
}

enum class Ctl(val label: String, val glyph: String) {
    FLASH("FLASH", "⚡"), LIVE("LIVE", "◉"), TIMER("TIMER", "⏱"), EXPOSURE("EXPOSURE", "±"),
    STYLES("STYLES", "▦"), ASPECT("ASPECT", "4:3"), FILTER("FILTER", "◍"), DEPTH("DEPTH", "ƒ"),
    NIGHT("NIGHT MODE", "☾"), FORMAT("FORMAT", "HQ"), GRID("GRID", "#")
}

fun Mode.ctls(): List<Ctl> = when (this) {
    Mode.PHOTO -> listOf(Ctl.FLASH, Ctl.LIVE, Ctl.TIMER, Ctl.EXPOSURE, Ctl.STYLES, Ctl.ASPECT, Ctl.FILTER, Ctl.NIGHT, Ctl.FORMAT, Ctl.GRID)
    Mode.PORTRAIT -> listOf(Ctl.FLASH, Ctl.TIMER, Ctl.EXPOSURE, Ctl.DEPTH, Ctl.STYLES, Ctl.FILTER, Ctl.GRID)
    Mode.PANO -> listOf(Ctl.EXPOSURE, Ctl.GRID)
    else -> listOf(Ctl.FLASH, Ctl.TIMER, Ctl.EXPOSURE, Ctl.GRID)
}

class CamState(private val prefs: SharedPreferences) {
    var mode by mutableStateOf(Mode.PHOTO)
    var front by mutableStateOf(false)
    var zoom by mutableFloatStateOf(1f)
    var flash by mutableIntStateOf(0)
    var live by mutableStateOf(true)
    var timer by mutableIntStateOf(0)
    var ev by mutableFloatStateOf(0f)
    var wide by mutableStateOf(false)
    var style by mutableIntStateOf(0)
    var filter by mutableIntStateOf(0)
    var depth by mutableFloatStateOf(4.5f)
    var light by mutableIntStateOf(0)
    var night by mutableStateOf(false)
    var hq by mutableStateOf(true)
    var grid by mutableStateOf(true)
    var panel by mutableStateOf(false)
    var slider by mutableStateOf<Ctl?>(null)
    var countdown by mutableIntStateOf(0)
    var recording by mutableStateOf(false)
    var recSec by mutableIntStateOf(0)
    var busy by mutableStateOf(false)
    var panoRun by mutableStateOf(false)
    var panoStop = false
    var panoCount by mutableIntStateOf(0)
    var toast by mutableStateOf<String?>(null)
    var pins by mutableStateOf(prefs.getStringSet("pins", setOf("FLASH", "LIVE", "TIMER"))!!.toSet())

    fun savePins(p: Set<String>) { pins = p; prefs.edit().putStringSet("pins", p).apply() }
    fun togglePin(c: Ctl) = savePins(if (c.name in pins) pins - c.name else pins + c.name)

    fun tap(c: Ctl) {
        when (c) {
            Ctl.FLASH -> flash = (flash + 1) % 3
            Ctl.LIVE -> live = !live
            Ctl.TIMER -> timer = when (timer) { 0 -> 3; 3 -> 10; else -> 0 }
            Ctl.EXPOSURE, Ctl.DEPTH -> slider = if (slider == c) null else c
            Ctl.STYLES -> style = (style + 1) % Fx.STYLES.size
            Ctl.ASPECT -> wide = !wide
            Ctl.FILTER -> filter = (filter + 1) % Fx.FILTERS.size
            Ctl.NIGHT -> night = !night
            Ctl.FORMAT -> hq = !hq
            Ctl.GRID -> grid = !grid
        }
    }

    fun value(c: Ctl): String = when (c) {
        Ctl.FLASH -> listOf("Off", "Auto", "On")[flash]
        Ctl.LIVE -> if (live) "On" else "Off"
        Ctl.TIMER -> if (timer == 0) "Off" else "${timer}s"
        Ctl.EXPOSURE -> "%+.1f".format(ev)
        Ctl.STYLES -> Fx.STYLES[style]
        Ctl.ASPECT -> if (wide) "16:9" else "4:3"
        Ctl.FILTER -> Fx.FILTERS[filter]
        Ctl.DEPTH -> "ƒ%.1f".format(depth)
        Ctl.NIGHT -> if (night) "On" else "Off"
        Ctl.FORMAT -> if (hq) "High" else "Std"
        Ctl.GRID -> if (grid) "On" else "Off"
    }

    fun active(c: Ctl): Boolean = when (c) {
        Ctl.FLASH -> flash != 0
        Ctl.LIVE -> live
        Ctl.TIMER -> timer != 0
        Ctl.EXPOSURE -> ev != 0f
        Ctl.STYLES -> style != 0
        Ctl.ASPECT -> wide
        Ctl.FILTER -> filter != 0
        Ctl.NIGHT -> night
        Ctl.GRID -> grid
        else -> false
    }

    fun glyph(c: Ctl): String = if (c == Ctl.ASPECT) value(c) else c.glyph
}

class CamHolder {
    var camera: Camera? = null
    var ic: ImageCapture? = null
    var vc: VideoCapture<Recorder>? = null
    var rec: Recording? = null
}

@Composable
fun CameraScreen(openGallery: () -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val st = remember { CamState(ctx.getSharedPreferences("feng_cam", Context.MODE_PRIVATE)) }
    val h = remember { CamHolder() }
    val pv = remember { PreviewView(ctx).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    var bindTick by remember { mutableIntStateOf(0) }
    var thumbTick by remember { mutableIntStateOf(0) }
    var focus by remember { mutableStateOf<Offset?>(null) }
    var roll by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current.density

    // ---- bind kamera ----
    LaunchedEffect(st.front, st.wide) {
        val provider = ProcessCameraProvider.getInstance(ctx).await()
        val ratio = if (st.wide) AspectRatio.RATIO_16_9 else AspectRatio.RATIO_4_3
        val preview = Preview.Builder().setTargetAspectRatio(ratio).build().also { it.setSurfaceProvider(pv.surfaceProvider) }
        val ic = ImageCapture.Builder().setTargetAspectRatio(ratio).setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
        val vc = VideoCapture.withOutput(
            Recorder.Builder().setQualitySelector(
                QualitySelector.from(Quality.FHD, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD))
            ).build()
        )
        val sel = if (st.front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        provider.unbindAll()
        h.vc = vc
        h.camera = try {
            provider.bindToLifecycle(owner, sel, preview, ic, vc)
        } catch (e: Exception) {
            h.vc = null
            provider.unbindAll()
            provider.bindToLifecycle(owner, sel, preview, ic)
        }
        h.ic = ic
        bindTick++
    }
    LaunchedEffect(st.mode) { if (st.mode.isVideo) st.wide = true; st.slider = null }
    LaunchedEffect(st.zoom, bindTick) {
        h.camera?.let { c ->
            val z = c.cameraInfo.zoomState.value
            c.cameraControl.setZoomRatio(st.zoom.coerceIn(z?.minZoomRatio ?: 1f, z?.maxZoomRatio ?: 1f))
        }
    }
    LaunchedEffect(st.ev, bindTick) {
        h.camera?.let { c ->
            val rg = c.cameraInfo.exposureState.exposureCompensationRange
            c.cameraControl.setExposureCompensationIndex((st.ev / 2f * rg.upper).roundToInt().coerceIn(rg.lower, rg.upper))
        }
    }
    LaunchedEffect(st.flash, st.mode, bindTick) {
        h.ic?.flashMode = when (st.flash) { 0 -> ImageCapture.FLASH_MODE_OFF; 1 -> ImageCapture.FLASH_MODE_AUTO; else -> ImageCapture.FLASH_MODE_ON }
        h.camera?.cameraControl?.enableTorch(st.flash == 2 && st.mode.isVideo)
    }
    LaunchedEffect(st.style, st.filter, st.night) { Fx.previewFilter(pv, st.style, st.filter, st.night) }
    LaunchedEffect(st.recording) { while (st.recording) { delay(1000); st.recSec++ } }
    LaunchedEffect(focus) { if (focus != null) { delay(1200); focus = null } }
    LaunchedEffect(st.toast) { if (st.toast != null) { delay(2500); st.toast = null } }
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                roll = Math.toDegrees(atan2(e.values[0].toDouble(), e.values[1].toDouble())).toFloat()
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(l, it, SensorManager.SENSOR_DELAY_UI) }
        onDispose { sm.unregisterListener(l); h.rec?.stop() }
    }
    val thumb by produceState<ImageBitmap?>(null, thumbTick) {
        value = withContext(Dispatchers.IO) { Fx.latestThumb(ctx)?.asImageBitmap() }
    }

    // ---- aksi ----
    suspend fun countdown() { for (i in st.timer downTo 1) { st.countdown = i; delay(1000) }; st.countdown = 0 }

    suspend fun saveBitmap(b: Bitmap, name: String) {
        withContext(Dispatchers.IO) { Fx.saveJpeg(ctx, b, name, if (st.hq) 95 else 80) }
        thumbTick++
    }

    suspend fun photo() {
        val ic = h.ic ?: return
        val ts = Fx.stamp()
        var clip: Recording? = null
        try {
            val vc = h.vc
            if (st.live && st.mode == Mode.PHOTO && vc != null) {
                clip = Fx.record(ctx, vc, "LIVE_$ts", true) { if (it is VideoRecordEvent.Finalize) thumbTick++ }
            }
            val raw = ic.grab()
            val portrait = st.mode == Mode.PORTRAIT
            if (portrait) st.toast = "Memproses Portrait…"
            val out = withContext(Dispatchers.Default) {
                Fx.process(raw, st.style, st.filter, st.night && st.mode == Mode.PHOTO, portrait, st.depth, st.light)
            }
            saveBitmap(out, "IMG_$ts")
            if (clip != null) delay(1400)
        } finally {
            clip?.stop()
        }
    }

    suspend fun pano() {
        val ic = h.ic ?: return
        st.panoRun = true; st.panoStop = false; st.panoCount = 0
        val strips = mutableListOf<Bitmap>()
        try {
            while (strips.size < 14 && !st.panoStop) {
                val b = ic.grab()
                strips.add(withContext(Dispatchers.Default) { Fx.strip(b) })
                st.panoCount = strips.size
                delay(450)
            }
        } finally { st.panoRun = false }
        if (strips.size >= 2) {
            st.toast = "Menjahit panorama…"
            val out = withContext(Dispatchers.Default) { Fx.stitch(strips) }
            saveBitmap(out, "PANO_${Fx.stamp()}")
        }
    }

    fun toggleRecord() {
        if (st.recording) {
            h.rec?.stop(); h.rec = null; st.recording = false
            return
        }
        val vc = h.vc ?: run { st.toast = "Perangkat tidak mendukung rekam video"; return }
        val prefix = when (st.mode) { Mode.SLO -> "SLO"; Mode.TL -> "TL"; else -> "VID" }
        h.rec = Fx.record(ctx, vc, "${prefix}_${Fx.stamp()}", st.mode == Mode.VIDEO) {
            if (it is VideoRecordEvent.Finalize) thumbTick++
        }
        st.recSec = 0; st.recording = true
    }

    fun shutter() {
        if (st.busy) return
        scope.launch {
            try {
                when {
                    st.mode.isVideo -> { if (!st.recording) countdown(); toggleRecord() }
                    st.mode == Mode.PANO -> { if (st.panoRun) st.panoStop = true else pano() }
                    else -> { st.busy = true; countdown(); photo() }
                }
            } catch (e: Exception) {
                st.toast = "Gagal: ${e.message}"
            } finally { st.busy = false }
        }
    }

    // ---- UI ----
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Box(
            Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 56.dp).fillMaxWidth()
                .aspectRatio(if (st.wide) 9f / 16f else 3f / 4f).clip(RoundedCornerShape(6.dp))
                .pointerInput(Unit) { detectTransformGestures { _, _, z, _ -> st.zoom = (st.zoom * z).coerceIn(0.5f, 10f) } }
                .pointerInput(Unit) {
                    detectTapGestures { o ->
                        focus = o
                        st.panel = false
                        val p = pv.meteringPointFactory.createPoint(o.x, o.y)
                        h.camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(p).build())
                    }
                }
        ) {
            AndroidView({ pv }, Modifier.fillMaxSize())
            if (st.grid) {
                Canvas(Modifier.fillMaxSize()) {
                    val c = Color.White.copy(.35f)
                    for (i in 1..2) {
                        drawLine(c, Offset(size.width * i / 3, 0f), Offset(size.width * i / 3, size.height), 1f)
                        drawLine(c, Offset(0f, size.height * i / 3), Offset(size.width, size.height * i / 3), 1f)
                    }
                }
                if (abs(roll) < 15f) {
                    Box(
                        Modifier.align(Alignment.Center).width(70.dp).size(width = 70.dp, height = 2.dp).rotate(-roll)
                            .background(if (abs(roll) < 1f) Yellow else Color.White.copy(.7f))
                    )
                }
            }
            focus?.let { f ->
                val s = (32 * density).toInt()
                Box(Modifier.offset { IntOffset(f.x.toInt() - s, f.y.toInt() - s) }.size(64.dp).border(1.5.dp, Yellow, RoundedCornerShape(6.dp)))
            }
            if (st.countdown > 0) Text("${st.countdown}", color = Color.White, fontSize = 96.sp, fontWeight = FontWeight.Light, modifier = Modifier.align(Alignment.Center))
            if (st.panoRun) Text("Geser pelan ke kanan • ${st.panoCount} frame • tap shutter untuk selesai", color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.TopCenter).padding(12.dp).glass(RoundedCornerShape(16.dp)).padding(10.dp))
        }

        // top bar
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val pinned = Ctl.values().filter { it.name in st.pins && it in st.mode.ctls() }
            if (pinned.isEmpty()) Box(Modifier.size(44.dp)) else Row(Modifier.glass().padding(horizontal = 4.dp)) {
                pinned.forEach { c ->
                    Box(Modifier.size(42.dp).clickable { st.tap(c) }, Alignment.Center) {
                        Text(st.glyph(c), color = if (st.active(c)) Yellow else Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            if (st.recording) {
                Text("● %02d:%02d".format(st.recSec / 60, st.recSec % 60), color = Color.White, fontSize = 14.sp, modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFF3B30)).padding(horizontal = 12.dp, vertical = 5.dp))
            } else if (st.live && st.mode == Mode.PHOTO) {
                Text("LIVE", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Yellow).padding(horizontal = 8.dp, vertical = 3.dp))
            } else Box(Modifier.size(1.dp))
            Box(Modifier.size(44.dp).glass().clickable { st.panel = !st.panel }, Alignment.Center) {
                Canvas(Modifier.size(18.dp)) {
                    for (i in 0..2) for (j in 0..2) drawCircle(Color.White, 2.2f * density, Offset(size.width * (i + .5f) / 3, size.height * (j + .5f) / 3))
                }
            }
        }

        // bottom controls
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (st.mode == Mode.PORTRAIT) {
                Row(Modifier.glass(RoundedCornerShape(50), .10f).padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Fx.LIGHTS.forEachIndexed { i, n ->
                        Text(n, color = if (st.light == i) Yellow else Color.White, fontSize = 11.sp, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { st.light = i }.padding(horizontal = 8.dp, vertical = 6.dp))
                    }
                }
            }
            val sl = st.slider
            if (sl != null && sl in st.mode.ctls()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).glass(RoundedCornerShape(50), .10f).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${sl.label}  ${st.value(sl)}", color = Yellow, fontSize = 11.sp, modifier = Modifier.width(110.dp))
                    val colors = SliderDefaults.colors(thumbColor = Yellow, activeTrackColor = Yellow, inactiveTrackColor = Color.White.copy(.3f))
                    if (sl == Ctl.EXPOSURE) Slider(st.ev, { st.ev = it }, valueRange = -2f..2f, colors = colors)
                    else Slider(st.depth, { st.depth = it }, valueRange = 1.4f..16f, colors = colors)
                }
            }
            Row(Modifier.glass(CircleShape, .10f).padding(4.dp)) {
                listOf(0.5f, 1f, 2f, 5f).forEach { z ->
                    val sel = abs(st.zoom - z) < 0.25f
                    val t = if (z < 1f) ".5" else z.toInt().toString()
                    Box(Modifier.size(if (sel) 42.dp else 36.dp).clip(CircleShape).background(if (sel) Color.Black.copy(.55f) else Color.Transparent).clickable { st.zoom = z }, Alignment.Center) {
                        Text(if (sel) "$t×" else t, color = if (sel) Yellow else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(Color(0xFF2C2C2E)).border(1.dp, Color.White.copy(.3f), CircleShape).clickable { openGallery() }) {
                    thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                }
                Shutter(st) { shutter() }
                Box(Modifier.size(52.dp).glass().clickable { st.front = !st.front; st.zoom = 1f }, Alignment.Center) {
                    Text("⟲", color = Color.White, fontSize = 24.sp)
                }
            }
            // mode selector (geser kiri/kanan)
            var drag by remember { mutableFloatStateOf(0f) }
            val modes = Mode.values()
            val mi = modes.indexOf(st.mode)
            Row(
                Modifier.glass(RoundedCornerShape(50), .10f).padding(4.dp).pointerInput(mi) {
                    detectHorizontalDragGestures(
                        onDragStart = { drag = 0f },
                        onDragEnd = {
                            if (!st.recording) {
                                if (drag < -50 && mi < modes.size - 1) st.mode = modes[mi + 1]
                                else if (drag > 50 && mi > 0) st.mode = modes[mi - 1]
                            }
                        }
                    ) { _, d -> drag += d }
                },
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                modes.forEachIndexed { i, m ->
                    if (abs(i - mi) <= 2) {
                        val sel = i == mi
                        Text(
                            m.label, color = if (sel) Yellow else Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel) Color.Black.copy(.55f) else Color.Transparent)
                                .clickable { if (!st.recording) st.mode = m }.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // panel Camera Controls
        if (st.panel) Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { st.panel = false })
        AnimatedVisibility(
            st.panel, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 56.dp, end = 16.dp),
            enter = scaleIn(transformOrigin = TransformOrigin(1f, 0f)) + fadeIn(),
            exit = scaleOut(transformOrigin = TransformOrigin(1f, 0f)) + fadeOut()
        ) {
            Column(Modifier.glass(RoundedCornerShape(30.dp), .08f).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("ADD PHOTO CONTROLS", color = Color.White, fontSize = 11.sp, letterSpacing = 1.sp, modifier = Modifier.padding(6.dp))
                st.mode.ctls().chunked(3).forEach { row ->
                    Row { row.forEach { c -> Tile(st, c, c.name in st.pins, { st.tap(c) }, { st.togglePin(c) }) } }
                }
                Text("Tekan lama = tambah/sembunyikan di bar atas", color = Color.White.copy(.5f), fontSize = 10.sp, modifier = Modifier.padding(top = 6.dp))
                Text("Reset to Essentials", color = Color.White.copy(.8f), fontSize = 12.sp, modifier = Modifier.clickable { st.savePins(setOf("FLASH", "LIVE", "TIMER")) }.padding(8.dp))
            }
        }

        st.toast?.let {
            Text(it, color = Color.White, fontSize = 13.sp, modifier = Modifier.align(Alignment.Center).glass(RoundedCornerShape(16.dp), .12f).padding(horizontal = 16.dp, vertical = 10.dp))
        }
    }
}

@Composable
fun Tile(st: CamState, c: Ctl, pinned: Boolean, onTap: () -> Unit, onLong: () -> Unit) {
    Column(Modifier.width(88.dp).combinedClickable(onClick = onTap, onLongClick = onLong).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(58.dp).glass(CircleShape, .10f), Alignment.Center) {
            Text(st.glyph(c), color = if (st.active(c)) Yellow else Color.White, fontSize = 20.sp)
            if (pinned) Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(7.dp).background(Yellow, CircleShape))
        }
        Text(c.label, color = Color.White, fontSize = 10.sp, letterSpacing = 1.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
        Text(st.value(c), color = Color.White.copy(.6f), fontSize = 10.sp)
    }
}

@Composable
fun Shutter(st: CamState, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed) .9f else 1f, label = "press")
    val inner by animateDpAsState(if (st.recording || st.panoRun) 30.dp else 66.dp, label = "inner")
    val red = st.mode.isVideo
    Box(
        Modifier.size(82.dp).scale(sc).border(4.dp, Color.White, CircleShape).clickable(interactionSource = src, indication = null, onClick = onClick),
        Alignment.Center
    ) {
        Box(
            Modifier.size(inner).background(
                if (red) Color(0xFFFF3B30) else Color.White.copy(alpha = if (st.busy) .5f else 1f),
                if (st.recording || st.panoRun) RoundedCornerShape(8.dp) else CircleShape
            )
        )
    }
}
