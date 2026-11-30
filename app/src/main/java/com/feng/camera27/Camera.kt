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
import androidx.camera.core.UseCase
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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.concurrent.futures.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

val Yellow = Color(0xFFFFD60A)

// ---------- Liquid glass (brush dibagi pakai supaya ringan) ----------
private val fills = HashMap<Float, Brush>()
private val lineBrush = Brush.verticalGradient(listOf(Color.White.copy(alpha = .5f), Color.White.copy(alpha = .06f)))

fun Modifier.glass(shape: Shape = CircleShape, a: Float = 0.16f, base: Float = 0.30f): Modifier {
    val fill = fills.getOrPut(a) {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = (a + .10f).coerceIn(0f, 1f)), Color.White.copy(alpha = (a - .05f).coerceIn(0f, 1f)))
        )
    }
    return this.clip(shape).background(Color.Black.copy(alpha = base)).background(fill).border(0.8.dp, lineBrush, shape)
}

enum class Mode(val label: String, val isVideo: Boolean) {
    TL("TIME-LAPSE", true), SLO("SLO-MO", true), VIDEO("VIDEO", true),
    PHOTO("PHOTO", false), PORTRAIT("PORTRAIT", false), PANO("PANO", false)
}

enum class Ctl(val label: String) {
    FLASH("FLASH"), LIVE("LIVE"), TIMER("TIMER"), EXPOSURE("EXPOSURE"), STYLES("STYLES"), ASPECT("ASPECT"),
    FILTER("FILTER"), DEPTH("DEPTH"), NIGHT("NIGHT MODE"), FORMAT("FORMAT"), GRID("GRID")
}

fun Mode.ctls(): List<Ctl> = when (this) {
    Mode.PHOTO -> listOf(Ctl.FLASH, Ctl.LIVE, Ctl.TIMER, Ctl.EXPOSURE, Ctl.STYLES, Ctl.ASPECT, Ctl.FILTER, Ctl.NIGHT, Ctl.FORMAT, Ctl.GRID)
    Mode.PORTRAIT -> listOf(Ctl.FLASH, Ctl.TIMER, Ctl.EXPOSURE, Ctl.DEPTH, Ctl.STYLES, Ctl.FILTER, Ctl.GRID)
    Mode.PANO -> listOf(Ctl.EXPOSURE, Ctl.GRID)
    else -> listOf(Ctl.FLASH, Ctl.TIMER, Ctl.EXPOSURE, Ctl.GRID)
}

@Stable
class CamState(private val prefs: SharedPreferences) {
    private val _mode = mutableStateOf(Mode.PHOTO)
    val modeFlow = MutableStateFlow(Mode.PHOTO)
    var mode: Mode
        get() = _mode.value
        set(v) { _mode.value = v; modeFlow.value = v; slider = null }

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
            Ctl.TIMER -> { timer = when (timer) { 0 -> 3; 3 -> 10; else -> 0 }; toast = "Timer: ${value(c)}" }
            Ctl.EXPOSURE, Ctl.DEPTH -> { slider = c; panel = false }
            Ctl.STYLES -> { style = (style + 1) % Fx.STYLES.size; toast = "Style: ${value(c)}" }
            Ctl.ASPECT -> wide = !wide
            Ctl.FILTER -> { filter = (filter + 1) % Fx.FILTERS.size; toast = "Filter: ${value(c)}" }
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
        Ctl.FORMAT -> if (hq) "HQ" else "STD"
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

    fun off(c: Ctl): Boolean = (c == Ctl.FLASH && flash == 0) || (c == Ctl.LIVE && !live)
}

@Stable
class CamHolder {
    var camera: Camera? = null
    var ic: ImageCapture? = null
    var vc: VideoCapture<Recorder>? = null
    var rec: Recording? = null
    var tick by mutableIntStateOf(0)
}

// ---------- Ikon seragam (digambar, ukuran sama semua) ----------
private fun DrawScope.drawIcon(c: Ctl, col: Color, off: Boolean) {
    val s = size.minDimension
    val sw = s * 0.085f
    val st = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun p(x: Float, y: Float) = Offset(x * s, y * s)
    fun line(a: Offset, b: Offset) = drawLine(col, a, b, sw, StrokeCap.Round)
    when (c) {
        Ctl.FLASH -> {
            val path = Path().apply {
                moveTo(.58f * s, .04f * s); lineTo(.22f * s, .56f * s); lineTo(.47f * s, .56f * s)
                lineTo(.40f * s, .96f * s); lineTo(.78f * s, .40f * s); lineTo(.53f * s, .40f * s); close()
            }
            drawPath(path, col)
        }
        Ctl.LIVE -> {
            drawCircle(col, s * .46f, p(.5f, .5f), style = Stroke(sw * .7f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(sw * .6f, sw * 1.6f))))
            drawCircle(col, s * .30f, p(.5f, .5f), style = st)
            drawCircle(col, s * .10f, p(.5f, .5f))
        }
        Ctl.TIMER -> {
            drawCircle(col, s * .42f, p(.5f, .56f), style = st)
            line(p(.5f, .56f), p(.66f, .37f))
            line(p(.42f, .07f), p(.58f, .07f))
        }
        Ctl.EXPOSURE -> {
            line(p(.5f, .12f), p(.5f, .48f)); line(p(.32f, .30f), p(.68f, .30f)); line(p(.32f, .78f), p(.68f, .78f))
        }
        Ctl.STYLES -> {
            for (i in 0..2) for (j in 0..2) {
                if (i == 1 && j == 1) drawCircle(col, s * .08f, p(.5f, .5f), style = Stroke(sw * .6f))
                else drawCircle(col, s * .055f, p(.2f + .3f * i, .2f + .3f * j))
            }
        }
        Ctl.ASPECT -> {
            val a = .08f; val b = .92f; val l = .2f
            line(p(a, a + l), p(a, a)); line(p(a, a), p(a + l, a))
            line(p(b - l, a), p(b, a)); line(p(b, a), p(b, a + l))
            line(p(a, b - l), p(a, b)); line(p(a, b), p(a + l, b))
            line(p(b - l, b), p(b, b)); line(p(b, b), p(b, b - l))
        }
        Ctl.FILTER -> {
            drawCircle(col, s * .23f, p(.5f, .34f), style = st)
            drawCircle(col, s * .23f, p(.33f, .64f), style = st)
            drawCircle(col, s * .23f, p(.67f, .64f), style = st)
        }
        Ctl.NIGHT -> {
            val a = Path().apply { addOval(Rect(p(.5f, .5f), s * .42f)) }
            val b = Path().apply { addOval(Rect(p(.68f, .36f), s * .36f)) }
            drawPath(Path.combine(PathOperation.Difference, a, b), col)
        }
        Ctl.GRID -> {
            line(p(.36f, .1f), p(.36f, .9f)); line(p(.64f, .1f), p(.64f, .9f))
            line(p(.1f, .36f), p(.9f, .36f)); line(p(.1f, .64f), p(.9f, .64f))
        }
        else -> {}
    }
    if (off && (c == Ctl.FLASH || c == Ctl.LIVE)) line(p(.12f, .1f), p(.88f, .92f))
}

@Composable
fun CtlIcon(c: Ctl, color: Color, off: Boolean = false, text: String = "", sz: Dp = 24.dp) {
    Box(Modifier.size(sz), Alignment.Center) {
        when (c) {
            Ctl.DEPTH -> Text("ƒ", color = color, fontSize = (sz.value * .95f).sp, fontStyle = FontStyle.Italic)
            Ctl.FORMAT -> Text(text, color = color, fontSize = (sz.value * .5f).sp, fontWeight = FontWeight.Bold)
            else -> Canvas(Modifier.fillMaxSize()) { drawIcon(c, color, off) }
        }
        if (c == Ctl.ASPECT) Text(text, color = color, fontSize = (sz.value * .30f).sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun FlipIcon(color: Color, sz: Dp = 26.dp) {
    Canvas(Modifier.size(sz)) {
        val s = this.size.minDimension
        val sw = s * .09f
        val r = s * .36f
        val cx = s / 2
        for (start in listOf(205f, 25f)) {
            drawArc(color, start, 135f, false, topLeft = Offset(cx - r, cx - r), size = Size(2 * r, 2 * r), style = Stroke(sw, cap = StrokeCap.Round))
            val th = Math.toRadians((start + 135f).toDouble())
            val ex = cx + r * cos(th).toFloat(); val ey = cx + r * sin(th).toFloat()
            val tx = -sin(th).toFloat(); val ty = cos(th).toFloat()
            val nx = cos(th).toFloat(); val ny = sin(th).toFloat()
            val path = Path().apply {
                moveTo(ex + tx * s * .17f, ey + ty * s * .17f)
                lineTo(ex + nx * s * .12f, ey + ny * s * .12f)
                lineTo(ex - nx * s * .12f, ey - ny * s * .12f)
                close()
            }
            drawPath(path, color)
        }
    }
}

// ---------- Layar kamera ----------
@Composable
fun CameraScreen(openGallery: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val st = remember { CamState(ctx.getSharedPreferences("feng_cam", Context.MODE_PRIVATE)) }
    val h = remember { CamHolder() }
    val pv = remember { PreviewView(ctx) }
    var thumbTick by remember { mutableIntStateOf(0) }

    CameraBinder(st, h, pv)
    LaunchedEffect(st.recording) { while (st.recording) { delay(1000); st.recSec++ } }
    DisposableEffect(Unit) { onDispose { h.rec?.stop() } }
    val thumb by produceState<ImageBitmap?>(null, thumbTick) {
        value = withContext(Dispatchers.IO) { Fx.latestThumb(ctx)?.asImageBitmap() }
    }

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

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        PreviewArea(st, h, pv)
        TopBar(st)
        BottomArea(Modifier.align(Alignment.BottomCenter), st, thumb, { shutter() }, openGallery)
        ControlsPopup(st, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 215.dp))
        ToastView(st, Modifier.align(Alignment.Center))
    }
}

/** Semua efek CameraX di sini supaya perubahan tidak merecompose seluruh layar. */
@Composable
fun CameraBinder(st: CamState, h: CamHolder, pv: PreviewView) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val mode by st.modeFlow.collectAsState()
    val needVideo = mode.isVideo || (mode == Mode.PHOTO && st.live)
    val needImage = !mode.isVideo
    val wide = st.wide || mode.isVideo

    LaunchedEffect(st.front, wide, needVideo, needImage) {
        val provider = ProcessCameraProvider.getInstance(ctx).await()
        val ratio = if (wide) AspectRatio.RATIO_16_9 else AspectRatio.RATIO_4_3
        val preview = Preview.Builder().setTargetAspectRatio(ratio).build().also { it.setSurfaceProvider(pv.surfaceProvider) }
        val uses = mutableListOf<UseCase>(preview)
        var ic: ImageCapture? = null
        var vc: VideoCapture<Recorder>? = null
        if (needImage) {
            ic = ImageCapture.Builder().setTargetAspectRatio(ratio).setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
            uses.add(ic)
        }
        if (needVideo) {
            vc = VideoCapture.withOutput(
                Recorder.Builder().setQualitySelector(
                    QualitySelector.from(Quality.FHD, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD))
                ).build()
            )
            uses.add(vc)
        }
        val sel = if (st.front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        provider.unbindAll()
        h.ic = ic
        h.vc = vc
        h.camera = try {
            provider.bindToLifecycle(owner, sel, *uses.toTypedArray())
        } catch (e: Exception) {
            h.vc = null
            provider.unbindAll()
            provider.bindToLifecycle(owner, sel, *uses.filter { it !is VideoCapture<*> }.toTypedArray())
        }
        h.tick++
    }
    LaunchedEffect(st.zoom, h.tick) {
        h.camera?.let { c ->
            val z = c.cameraInfo.zoomState.value
            c.cameraControl.setZoomRatio(st.zoom.coerceIn(z?.minZoomRatio ?: 1f, z?.maxZoomRatio ?: 1f))
        }
    }
    LaunchedEffect(st.ev, h.tick) {
        h.camera?.let { c ->
            val rg = c.cameraInfo.exposureState.exposureCompensationRange
            c.cameraControl.setExposureCompensationIndex((st.ev / 2f * rg.upper).roundToInt().coerceIn(rg.lower, rg.upper))
        }
    }
    LaunchedEffect(st.flash, mode, h.tick) {
        h.ic?.flashMode = when (st.flash) { 0 -> ImageCapture.FLASH_MODE_OFF; 1 -> ImageCapture.FLASH_MODE_AUTO; else -> ImageCapture.FLASH_MODE_ON }
        h.camera?.cameraControl?.enableTorch(st.flash == 2 && mode.isVideo)
    }
}

@Composable
fun PreviewArea(st: CamState, h: CamHolder, pv: PreviewView) {
    val mode by st.modeFlow.collectAsState()
    var focus by remember { mutableStateOf<Offset?>(null) }
    val density = LocalDensity.current.density
    LaunchedEffect(focus) { if (focus != null) { delay(1200); focus = null } }
    val wide = st.wide || mode.isVideo
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 56.dp).fillMaxWidth()
                .aspectRatio(if (wide) 9f / 16f else 3f / 4f).clip(RoundedCornerShape(6.dp))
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
                LevelLine()
            }
            focus?.let { f ->
                val s = (32 * density).toInt()
                Box(Modifier.offset { IntOffset(f.x.toInt() - s, f.y.toInt() - s) }.size(64.dp).border(1.5.dp, Yellow, RoundedCornerShape(6.dp)))
            }
            if (st.countdown > 0) Text("${st.countdown}", color = Color.White, fontSize = 96.sp, fontWeight = FontWeight.Light, modifier = Modifier.align(Alignment.Center))
            if (st.panoRun) Text(
                "Geser pelan ke kanan • ${st.panoCount} frame • tap shutter untuk selesai",
                color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.TopCenter).padding(12.dp).glass(RoundedCornerShape(16.dp)).padding(10.dp)
            )
        }
    }
}

@Composable
fun BoxScope.LevelLine() {
    val ctx = LocalContext.current
    var roll by remember { mutableFloatStateOf(0f) }
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val r = Math.toDegrees(atan2(e.values[0].toDouble(), e.values[1].toDouble())).toFloat()
                if (abs(r - roll) > 0.7f) roll = r
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(l, it, SensorManager.SENSOR_DELAY_NORMAL) }
        onDispose { sm.unregisterListener(l) }
    }
    if (abs(roll) < 15f) {
        Box(
            Modifier.align(Alignment.Center).size(width = 70.dp, height = 2.dp).rotate(-roll)
                .background(if (abs(roll) < 1f) Yellow else Color.White.copy(.7f))
        )
    }
}

@Composable
fun TopBar(st: CamState) {
    val mode by st.modeFlow.collectAsState()
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
    ) {
        val pinned = Ctl.values().filter { it.name in st.pins && it in mode.ctls() }
        if (pinned.isEmpty()) Box(Modifier.size(44.dp)) else Row(Modifier.height(44.dp).glass().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            pinned.forEach { c ->
                Box(Modifier.size(42.dp).clickable { st.tap(c) }, Alignment.Center) {
                    CtlIcon(c, if (st.active(c)) Yellow else Color.White, st.off(c), st.value(c), 22.dp)
                }
            }
        }
        if (st.recording) {
            Text("● %02d:%02d".format(st.recSec / 60, st.recSec % 60), color = Color.White, fontSize = 14.sp, modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFF3B30)).padding(horizontal = 12.dp, vertical = 5.dp))
        } else if (st.live && mode == Mode.PHOTO) {
            Text("LIVE", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Yellow).padding(horizontal = 8.dp, vertical = 3.dp))
        } else Box(Modifier.size(1.dp))
        Box(Modifier.size(44.dp).glass().clickable { st.panel = !st.panel }, Alignment.Center) {
            Canvas(Modifier.size(20.dp)) {
                for (i in 0..2) for (j in 0..2) drawCircle(Color.White, size.minDimension * .085f, Offset(size.width * (i + .5f) / 3, size.height * (j + .5f) / 3))
            }
        }
    }
}

@Composable
fun BottomArea(modifier: Modifier, st: CamState, thumb: ImageBitmap?, onShutter: () -> Unit, onGallery: () -> Unit) {
    Column(
        modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PortraitLights(st)
        SliderBar(st)
        ZoomPill(st)
        Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF2C2C2E)).border(1.dp, Color.White.copy(.3f), RoundedCornerShape(12.dp)).clickable { onGallery() }) {
                thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
            Shutter(st, onShutter)
            Box(Modifier.size(52.dp).glass().clickable { st.front = !st.front; st.zoom = 1f }, Alignment.Center) {
                FlipIcon(Color.White, 26.dp)
            }
        }
        ModeBar(st)
    }
}

@Composable
fun PortraitLights(st: CamState) {
    val mode by st.modeFlow.collectAsState()
    if (mode != Mode.PORTRAIT) return
    Row(Modifier.glass(RoundedCornerShape(50), .10f).padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Fx.LIGHTS.forEachIndexed { i, n ->
            Text(n, color = if (st.light == i) Yellow else Color.White, fontSize = 11.sp, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { st.light = i }.padding(horizontal = 8.dp, vertical = 6.dp))
        }
    }
}

@Composable
fun SliderBar(st: CamState) {
    val sl = st.slider ?: return
    val colors = SliderDefaults.colors(thumbColor = Yellow, activeTrackColor = Yellow, inactiveTrackColor = Color.White.copy(.3f))
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(72.dp).glass(RoundedCornerShape(50), .08f).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).clickable { st.slider = null }, Alignment.Center) { Text("✕", color = Color.White, fontSize = 16.sp) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (sl == Ctl.EXPOSURE) "%+.1f".format(st.ev) else "ƒ%.1f".format(st.depth), color = Yellow, fontSize = 13.sp)
            if (sl == Ctl.EXPOSURE) Slider(st.ev, { st.ev = it }, valueRange = -2f..2f, colors = colors)
            else Slider(st.depth, { st.depth = it }, valueRange = 1.4f..16f, colors = colors)
        }
        Box(Modifier.size(42.dp).clip(CircleShape).clickable { if (sl == Ctl.EXPOSURE) st.ev = 0f else st.depth = 4.5f }, Alignment.Center) { Text("↺", color = Color.White, fontSize = 20.sp) }
    }
}

@Composable
fun ZoomPill(st: CamState) {
    Row(Modifier.glass(CircleShape, .10f).padding(4.dp)) {
        listOf(0.5f, 1f, 2f, 5f).forEach { z ->
            val sel = abs(st.zoom - z) < 0.25f
            val t = if (z < 1f) ".5" else z.toInt().toString()
            Box(
                Modifier.size(if (sel) 42.dp else 36.dp).clip(CircleShape).background(if (sel) Color.Black.copy(.55f) else Color.Transparent).clickable { st.zoom = z },
                Alignment.Center
            ) { Text(if (sel) "$t×" else t, color = if (sel) Yellow else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

/** Pilihan mode: LazyRow (RecyclerView-nya Compose) + StateFlow + indikator kaca mengambang. */
@Composable
fun ModeBar(st: CamState) {
    val active by st.modeFlow.collectAsState()
    val modes = Mode.values()
    val list = rememberLazyListState()
    var drag by remember { mutableFloatStateOf(0f) }
    var pop by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pop) 1.12f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "pop")
    LaunchedEffect(active) {
        pop = true
        list.animateScrollToItem(active.ordinal)
        delay(120)
        pop = false
    }
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(52.dp).glass(RoundedCornerShape(50), .08f)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = {
                        if (!st.recording && !st.panoRun) {
                            val i = st.mode.ordinal
                            if (drag < -50 && i < modes.size - 1) st.mode = modes[i + 1]
                            else if (drag > 50 && i > 0) st.mode = modes[i - 1]
                        }
                    }
                ) { _, d -> drag += d }
            }
    ) {
        val itemW = 96.dp
        val pad = (maxWidth - itemW) / 2
        // indikator kaca mengambang
        Box(
            Modifier.align(Alignment.Center).width(itemW + 8.dp).fillMaxHeight().padding(4.dp)
                .scale(scale).shadow(8.dp, CircleShape, clip = false).clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color.White.copy(.30f), Color.White.copy(.10f))))
                .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(.75f), Color.White.copy(.10f))), CircleShape)
        )
        LazyRow(state = list, userScrollEnabled = false, contentPadding = PaddingValues(horizontal = pad), verticalAlignment = Alignment.CenterVertically) {
            items(modes.size) { i ->
                val d = abs(i - active.ordinal)
                Box(
                    Modifier.width(itemW).fillMaxHeight().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        if (!st.recording && !st.panoRun) st.mode = modes[i]
                    },
                    Alignment.Center
                ) {
                    Text(
                        modes[i].label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = if (d == 0) Yellow else Color.White.copy(alpha = if (d == 1) .85f else .5f)
                    )
                }
            }
        }
    }
}

@Composable
fun Shutter(st: CamState, onClick: () -> Unit) {
    val mode by st.modeFlow.collectAsState()
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed) .9f else 1f, label = "press")
    val stop = st.recording || st.panoRun
    val inner by animateDpAsState(if (stop) 30.dp else 66.dp, label = "inner")
    Box(
        Modifier.size(82.dp).scale(sc).border(4.dp, Color.White, CircleShape).clickable(interactionSource = src, indication = null, onClick = onClick),
        Alignment.Center
    ) {
        Box(
            Modifier.size(inner).background(
                if (mode.isVideo) Color(0xFFFF3B30) else Color.White.copy(alpha = if (st.busy) .5f else 1f),
                if (stop) RoundedCornerShape(8.dp) else CircleShape
            )
        )
    }
}

/** Popup Camera Controls (liquid glass) di bagian bawah. */
@Composable
fun ControlsPopup(st: CamState, modifier: Modifier) {
    val mode by st.modeFlow.collectAsState()
    if (st.panel) Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { st.panel = false })
    AnimatedVisibility(
        st.panel, modifier,
        enter = slideInVertically { it / 4 } + scaleIn(initialScale = .88f, transformOrigin = TransformOrigin(.5f, 1f)) + fadeIn(),
        exit = slideOutVertically { it / 4 } + scaleOut(targetScale = .88f, transformOrigin = TransformOrigin(.5f, 1f)) + fadeOut()
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).glass(RoundedCornerShape(32.dp), .06f, 0.62f).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            mode.ctls().chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { c -> Tile(st, c, Modifier.weight(1f)) }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Text("Tekan lama ikon = tampilkan di bar atas", color = Color.White.copy(.45f), fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
            Text("Reset to Essentials", color = Color.White.copy(.8f), fontSize = 12.sp, modifier = Modifier.clickable { st.savePins(setOf("FLASH", "LIVE", "TIMER")) }.padding(8.dp))
        }
    }
}

@Composable
fun Tile(st: CamState, c: Ctl, modifier: Modifier) {
    val on = st.active(c)
    Column(
        modifier.combinedClickable(onClick = { st.tap(c) }, onLongClick = { st.togglePin(c) }).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(62.dp).clip(CircleShape).background(Color(0xFF2B2B2E)), Alignment.Center) {
            CtlIcon(c, if (on) Yellow else Color.White, st.off(c), st.value(c), 28.dp)
            if (c.name in st.pins) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(7.dp).background(Yellow, CircleShape))
        }
        Text(c.label, color = Color.White, fontSize = 10.sp, letterSpacing = 1.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
fun ToastView(st: CamState, modifier: Modifier) {
    val t = st.toast
    LaunchedEffect(t) { if (t != null) { delay(1800); st.toast = null } }
    if (t != null) Text(t, color = Color.White, fontSize = 13.sp, modifier = modifier.glass(RoundedCornerShape(16.dp), .12f).padding(horizontal = 16.dp, vertical = 10.dp))
}
