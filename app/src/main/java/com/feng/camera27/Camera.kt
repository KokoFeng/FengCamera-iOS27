@file:OptIn(ExperimentalFoundationApi::class)

package com.feng.camera27

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Range
import android.util.Size
import android.widget.ImageView
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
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
import androidx.compose.animation.core.animate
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
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size as GSize
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin

val Yellow = Color(0xFFFFD60A)

// ---------- Liquid glass: kaca tipis, highlight tepi halus ----------
private val fills = HashMap<Float, Brush>()
private val edge = Brush.verticalGradient(listOf(Color.White.copy(alpha = .38f), Color.White.copy(alpha = .05f)))

fun Modifier.glass(shape: Shape = CircleShape, a: Float = 0.10f, base: Float = 0.34f, tint: Color = Color.Black): Modifier {
    val fill = fills.getOrPut(a) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = (a + .07f).coerceIn(0f, 1f)), Color.White.copy(alpha = (a - .03f).coerceIn(0f, 1f))))
    }
    return this.clip(shape).background(tint.copy(alpha = base)).background(fill).border(0.6.dp, edge, shape)
}

enum class Mode(val label: String, val isVideo: Boolean) {
    SLO("SLO-MO", true), VIDEO("VIDEO", true), PHOTO("PHOTO", false), PORTRAIT("PORTRAIT", false), PANO("PANO", false)
}

enum class Ctl(val label: String) {
    FLASH("FLASH"), LIVE("LIVE"), TIMER("TIMER"), EXPOSURE("EXPOSURE"), STYLES("STYLES"), ASPECT("ASPECT"),
    FILTER("FILTER"), DEPTH("DEPTH"), NIGHT("NIGHT MODE"), FORMAT("FORMAT"), GRID("GRID")
}

fun Mode.ctls(): List<Ctl> = when (this) {
    Mode.PHOTO -> listOf(Ctl.FLASH, Ctl.LIVE, Ctl.TIMER, Ctl.EXPOSURE, Ctl.STYLES, Ctl.ASPECT, Ctl.FILTER, Ctl.NIGHT, Ctl.FORMAT, Ctl.GRID)
    Mode.PORTRAIT -> listOf(Ctl.FLASH, Ctl.TIMER, Ctl.EXPOSURE, Ctl.DEPTH, Ctl.STYLES, Ctl.FILTER, Ctl.FORMAT, Ctl.GRID)
    Mode.PANO -> listOf(Ctl.EXPOSURE, Ctl.FORMAT, Ctl.GRID)
    else -> listOf(Ctl.FLASH, Ctl.TIMER, Ctl.EXPOSURE, Ctl.FORMAT, Ctl.GRID)
}

@Stable
class CamState(private val prefs: SharedPreferences) {
    private val _mode = mutableStateOf(Mode.PHOTO)
    val modeFlow = MutableStateFlow(Mode.PHOTO)
    var mode: Mode
        get() = _mode.value
        set(v) { _mode.value = v; modeFlow.value = v; slider = null; qSheet = false }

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
    var grid by mutableStateOf(true)
    var panel by mutableStateOf(false)
    var qSheet by mutableStateOf(false)
    var slider by mutableStateOf<Ctl?>(null)
    var countdown by mutableIntStateOf(0)
    var recording by mutableStateOf(false)
    var recSec by mutableIntStateOf(0)
    var busy by mutableStateOf(false)
    var panoRun by mutableStateOf(false)
    var panoStop = false
    var panoCount by mutableIntStateOf(0)
    var toast by mutableStateOf<String?>(null)
    var pins by mutableStateOf(prefs.getStringSet("pins", setOf("FLASH", "LIVE"))!!.toSet())

    // kualitas yang bisa diatur pengguna (tersimpan)
    var imgQ by mutableIntStateOf(prefs.getInt("imgQ", 2))
    var imgRes by mutableIntStateOf(prefs.getInt("imgRes", 0))
    var vidRes by mutableIntStateOf(prefs.getInt("vidRes", 1))
    var vidFps by mutableIntStateOf(prefs.getInt("vidFps", 30))
    val imgQuality: Int get() = listOf(75, 88, 95, 100)[imgQ]
    val capSide: Int get() = listOf(0, 3200, 2048)[imgRes]
    fun updateImgQ(i: Int) { imgQ = i; prefs.edit().putInt("imgQ", i).apply() }
    fun updateImgRes(i: Int) { imgRes = i; prefs.edit().putInt("imgRes", i).apply() }
    fun updateVidRes(i: Int) { vidRes = i; prefs.edit().putInt("vidRes", i).apply() }
    fun updateVidFps(i: Int) { vidFps = i; prefs.edit().putInt("vidFps", i).apply() }
    fun chip(): String = if (mode.isVideo) "${listOf("HD", "FHD", "4K")[vidRes]} $vidFps" else "JPEG $imgQuality"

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
            Ctl.FORMAT -> { qSheet = true; panel = false }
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
        Ctl.FORMAT -> "$imgQuality"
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
class CamHolder(ctx: Context) {
    var camera: Camera? = null
    var ic: ImageCapture? = null
    var vc: VideoCapture<Recorder>? = null
    var rec: Recording? = null
    var tick by mutableIntStateOf(0)
    var hwBokeh by mutableStateOf(false)
    var noSubject by mutableStateOf(false)
    val engine = PortraitEngine(ctx)
    val analysisExec = Executors.newSingleThreadExecutor()
}

// ---------- Ikon seragam ----------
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
            Ctl.FORMAT -> Text(text, color = color, fontSize = (sz.value * .46f).sp, fontWeight = FontWeight.Bold)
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
            drawArc(color, start, 135f, false, topLeft = Offset(cx - r, cx - r), size = GSize(2 * r, 2 * r), style = Stroke(sw, cap = StrokeCap.Round))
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
    val h = remember { CamHolder(ctx) }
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
        withContext(Dispatchers.IO) { Fx.saveJpeg(ctx, b, name, st.imgQuality, st.capSide) }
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
            var out: Bitmap = raw
            if (st.mode == Mode.PORTRAIT && !h.hwBokeh) {
                st.toast = "Memproses Portrait…"
                val p = withContext(Dispatchers.Default) {
                    try { Seg.photo(ctx, raw, st.depth, st.light) } catch (e: Throwable) { null }
                }
                if (p != null) out = p else st.toast = "Subjek tidak terdeteksi, foto normal disimpan"
            }
            val night = st.night && st.mode == Mode.PHOTO
            val fin = withContext(Dispatchers.Default) { Fx.finish(out, st.style, st.filter, night) }
            saveBitmap(fin, "IMG_$ts")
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
        val prefix = if (st.mode == Mode.SLO) "SLO" else "VID"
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
        ControlsPopup(st, Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(bottom = 196.dp, end = 14.dp))
        QualitySheet(st, h, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 196.dp))
        ToastView(st, Modifier.align(Alignment.Center))
    }
}

/** Semua efek CameraX di sini supaya perubahan tidak merecompose seluruh layar. */
@Composable
fun CameraBinder(st: CamState, h: CamHolder, pv: PreviewView) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val mode by st.modeFlow.collectAsState()
    val portrait = mode == Mode.PORTRAIT
    val needVideo = mode.isVideo || (mode == Mode.PHOTO && st.live)
    val needImage = !mode.isVideo
    val wide = mode.isVideo || (st.wide && mode == Mode.PHOTO)

    LaunchedEffect(st.front, wide, needVideo, needImage, portrait, st.vidRes, st.vidFps) {
        val provider = ProcessCameraProvider.getInstance(ctx).await()
        val ratio = if (wide) AspectRatio.RATIO_16_9 else AspectRatio.RATIO_4_3
        val preview = Preview.Builder().setTargetAspectRatio(ratio).build().also { it.setSurfaceProvider(pv.surfaceProvider) }
        val sel = if (st.front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        val ic = if (needImage) ImageCapture.Builder().setTargetAspectRatio(ratio).setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() else null
        var vc: VideoCapture<Recorder>? = null
        if (needVideo) {
            val q = when (st.vidRes) { 0 -> Quality.HD; 1 -> Quality.FHD; else -> Quality.UHD }
            val rec = Recorder.Builder().setQualitySelector(QualitySelector.from(q, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD))).build()
            vc = VideoCapture.Builder(rec).setTargetFrameRate(Range(st.vidFps, st.vidFps)).build()
        }
        val base = mutableListOf<UseCase>(preview)
        if (ic != null) base.add(ic)
        if (vc != null) base.add(vc)

        // 1) Bokeh bawaan perangkat (Camera2 extension) bila ada
        var bokeh = false
        var cam: Camera? = null
        provider.unbindAll()
        if (portrait) {
            try {
                val em = ExtensionsManager.getInstanceAsync(ctx, provider).await()
                if (em.isExtensionAvailable(sel, ExtensionMode.BOKEH)) {
                    cam = provider.bindToLifecycle(owner, em.getExtensionEnabledCameraSelector(sel, ExtensionMode.BOKEH), *base.toTypedArray())
                    bokeh = true
                }
            } catch (e: Exception) { provider.unbindAll(); cam = null; bokeh = false }
        }
        // 2) Segmentasi software (preview real-time lewat ImageAnalysis)
        if (cam == null) {
            val list = base.toMutableList()
            if (portrait) {
                val sz = if (h.engine.lowEnd) Size(240, 320) else Size(360, 480)
                val ia = ImageAnalysis.Builder().setTargetResolution(sz)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).build()
                ia.setAnalyzer(h.analysisExec) { img -> h.engine.analyze(img) }
                list.add(ia)
            }
            cam = try {
                provider.bindToLifecycle(owner, sel, *list.toTypedArray())
            } catch (e: Exception) {
                provider.unbindAll()
                vc = null
                st.toast = "Pengaturan video tidak didukung perangkat"
                try {
                    provider.bindToLifecycle(owner, sel, *list.filter { it !is VideoCapture<*> }.toTypedArray())
                } catch (e2: Exception) { provider.unbindAll(); st.toast = "Kamera gagal: ${e2.message}"; null }
            }
        }
        h.ic = ic; h.vc = vc; h.camera = cam; h.hwBokeh = bokeh
        h.tick++
    }
    LaunchedEffect(st.depth, st.light, st.front) { h.engine.depth = st.depth; h.engine.light = st.light; h.engine.front = st.front }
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
    LaunchedEffect(Unit) { h.engine.onSubject = { h.noSubject = !it } }
    DisposableEffect(Unit) { onDispose { h.engine.view = null } }
    val wide = mode.isVideo || (st.wide && mode == Mode.PHOTO)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 56.dp).fillMaxWidth()
                .aspectRatio(if (wide) 9f / 16f else 3f / 4f)
                .pointerInput(Unit) { detectTransformGestures { _, _, z, _ -> st.zoom = (st.zoom * z).coerceIn(0.5f, 10f) } }
                .pointerInput(Unit) {
                    detectTapGestures { o ->
                        focus = o
                        st.panel = false; st.qSheet = false
                        val p = pv.meteringPointFactory.createPoint(o.x, o.y)
                        h.camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(p).build())
                    }
                }
        ) {
            AndroidView({ pv }, Modifier.fillMaxSize())
            if (mode == Mode.PORTRAIT && !h.hwBokeh) {
                // lapisan blur latar real-time (alpha 0 pada subjek)
                AndroidView({ c -> ImageView(c).apply { scaleType = ImageView.ScaleType.FIT_XY; h.engine.view = this } }, Modifier.fillMaxSize())
            }
            if (st.grid) {
                Canvas(Modifier.fillMaxSize()) {
                    val c = Color.White.copy(.28f)
                    for (i in 1..2) {
                        drawLine(c, Offset(size.width * i / 3, 0f), Offset(size.width * i / 3, size.height), 1f)
                        drawLine(c, Offset(0f, size.height * i / 3), Offset(size.width, size.height * i / 3), 1f)
                    }
                }
                LevelLine()
            }
            focus?.let { f ->
                val s = (30 * density).toInt()
                Box(Modifier.offset { IntOffset(f.x.toInt() - s, f.y.toInt() - s) }.size(60.dp).border(1.2.dp, Yellow, RoundedCornerShape(4.dp)))
            }
            if (mode == Mode.PORTRAIT && !h.hwBokeh && h.noSubject) {
                Text("Arahkan ke subjek", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp).glass(RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 7.dp))
            }
            if (st.countdown > 0) Text("${st.countdown}", color = Color.White, fontSize = 96.sp, fontWeight = FontWeight.Light, modifier = Modifier.align(Alignment.Center))
            if (st.panoRun) Text(
                "Geser pelan ke kanan • ${st.panoCount} frame • tap shutter untuk selesai",
                color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.TopCenter).padding(12.dp).glass(RoundedCornerShape(16.dp)).padding(10.dp)
            )
            ZoomRow(st, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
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
            Modifier.align(Alignment.Center).size(width = 64.dp, height = 1.5.dp).rotate(-roll)
                .background(if (abs(roll) < 1f) Yellow else Color.White.copy(.7f))
        )
    }
}

/** Tombol zoom mengambang di atas viewfinder (tanpa wadah), pilihan aktif di lingkaran gelap. */
@Composable
fun ZoomRow(st: CamState, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(0.5f, 1f, 2f, 5f).forEach { z ->
            val sel = abs(st.zoom - z) < 0.25f
            val t = if (z < 1f) ".5" else z.toInt().toString()
            val size by animateDpAsState(if (sel) 40.dp else 32.dp, label = "zoom")
            Box(
                Modifier.size(size).clip(CircleShape).background(if (sel) Color.Black.copy(.50f) else Color.Transparent)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { st.zoom = z },
                Alignment.Center
            ) {
                Text(if (sel) "$t×" else t, color = if (sel) Yellow else Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun TopBar(st: CamState) {
    val mode by st.modeFlow.collectAsState()
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).height(40.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // kiri: chip format/kualitas (ketuk untuk atur)
        Text(
            st.chip(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp,
            modifier = Modifier.glass(RoundedCornerShape(50)).clickable { st.qSheet = !st.qSheet; st.panel = false }.padding(horizontal = 12.dp, vertical = 8.dp)
        )
        if (st.recording) {
            Text("● %02d:%02d".format(st.recSec / 60, st.recSec % 60), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFF3B30)).padding(horizontal = 12.dp, vertical = 5.dp))
        } else Box(Modifier.size(1.dp))
        // kanan: kontrol yang dipasang + tombol 9 titik dalam satu pil
        val pinned = Ctl.values().filter { it.name in st.pins && it in mode.ctls() }
        Row(Modifier.height(40.dp).glass(), verticalAlignment = Alignment.CenterVertically) {
            Spacer8(pinned.isNotEmpty())
            pinned.forEach { c ->
                Box(Modifier.size(38.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { st.tap(c) }, Alignment.Center) {
                    CtlIcon(c, if (st.active(c)) Yellow else Color.White, st.off(c), st.value(c), 20.dp)
                }
            }
            Box(Modifier.size(40.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { st.panel = !st.panel; st.qSheet = false }, Alignment.Center) {
                Canvas(Modifier.size(18.dp)) {
                    for (i in 0..2) for (j in 0..2) drawCircle(Color.White, size.minDimension * .085f, Offset(size.width * (i + .5f) / 3, size.height * (j + .5f) / 3))
                }
            }
        }
    }
}

@Composable
private fun Spacer8(show: Boolean) { if (show) Box(Modifier.width(4.dp)) }

@Composable
fun BottomArea(modifier: Modifier, st: CamState, thumb: ImageBitmap?, onShutter: () -> Unit, onGallery: () -> Unit) {
    Column(
        modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        PortraitLights(st)
        SliderBar(st)
        Row(Modifier.fillMaxWidth().padding(horizontal = 30.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.size(50.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1C1C1E)).border(0.6.dp, Color.White.copy(.25f), RoundedCornerShape(10.dp)).clickable { onGallery() }) {
                thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
            Shutter(st, onShutter)
            Box(Modifier.size(50.dp).glass(base = .45f).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { st.front = !st.front; st.zoom = 1f }, Alignment.Center) {
                FlipIcon(Color.White, 24.dp)
            }
        }
        ModeBar(st)
    }
}

@Composable
fun PortraitLights(st: CamState) {
    val mode by st.modeFlow.collectAsState()
    if (mode != Mode.PORTRAIT) return
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Fx.LIGHTS.forEachIndexed { i, n ->
            Text(n.uppercase(), color = if (st.light == i) Yellow else Color.White.copy(.75f), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp,
                modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { st.light = i })
        }
    }
}

@Composable
fun SliderBar(st: CamState) {
    when (st.slider) {
        Ctl.EXPOSURE -> Ruler(st.ev, -2f, 2f, 0.25f, "%+.1f".format(st.ev), { st.ev = it }, { st.slider = null }, { st.ev = 0f })
        Ctl.DEPTH -> Ruler(st.depth, 1.4f, 16f, 0.5f, "ƒ%.1f".format(st.depth), { st.depth = it }, { st.slider = null }, { st.depth = 4.5f })
        else -> {}
    }
}

/** Penggaris geser bergaya iOS: ketukan tick, penunjuk kuning di tengah. */
@Composable
fun Ruler(value: Float, min: Float, max: Float, step: Float, label: String, onChange: (Float) -> Unit, onClose: () -> Unit, onReset: () -> Unit) {
    val cur by rememberUpdatedState(value)
    val density = LocalDensity.current.density
    val unit = 14f * density / step
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(56.dp).glass(RoundedCornerShape(50), .05f, .5f).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).clickable { onClose() }, Alignment.Center) { Text("✕", color = Color.White, fontSize = 15.sp) }
        Box(
            Modifier.weight(1f).fillMaxHeight().pointerInput(min, max) {
                detectHorizontalDragGestures { c, d -> c.consume(); onChange((cur - d / unit).coerceIn(min, max)) }
            }
        ) {
            Text(label, color = Yellow, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp))
            Canvas(Modifier.fillMaxSize()) {
                val cx = size.width / 2
                val base = round(value / step).toInt()
                for (k in -18..18) {
                    val v = (base + k) * step
                    if (v < min - 1e-3f || v > max + 1e-3f) continue
                    val x = cx + (v - value) * unit
                    val major = (base + k) % 4 == 0
                    val len = (if (major) 13f else 8f) * density
                    val al = (1f - abs(x - cx) / (size.width / 2)).coerceIn(0f, 1f) * 0.85f
                    drawLine(Color.White.copy(alpha = al), Offset(x, size.height * 0.60f), Offset(x, size.height * 0.60f + len), 1.2f * density, StrokeCap.Round)
                }
                drawLine(Yellow, Offset(cx, size.height * 0.50f), Offset(cx, size.height * 0.92f), 2f * density, StrokeCap.Round)
            }
        }
        Box(Modifier.size(44.dp).clip(CircleShape).clickable { onReset() }, Alignment.Center) { Text("↺", color = Color.White, fontSize = 19.sp) }
    }
}

/**
 * Carousel mode: posisi kontinu (pos) mengikuti jari. Label bergeser, mengecil, memudar;
 * lensa kaca di tengah melar saat bergerak lalu mengendap dengan pegas. Mode berganti saat jari dilepas.
 */
@Composable
fun ModeBar(st: CamState) {
    val modes = Mode.values()
    val n = modes.size
    val active by st.modeFlow.collectAsState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val itemPx = with(density) { 84.dp.toPx() }
    var pos by remember { mutableFloatStateOf(active.ordinal.toFloat()) }
    var job by remember { mutableStateOf<Job?>(null) }
    var dragging by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (dragging) 1.07f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "lens")

    fun settle(to: Float, vel: Float = 0f) {
        job?.cancel()
        job = scope.launch { animate(pos, to, vel, spring(0.8f, 300f)) { v, _ -> pos = v } }
    }
    fun commit(i: Int) {
        val t = i.coerceIn(0, n - 1)
        val locked = st.recording || st.panoRun
        if (!locked && st.mode.ordinal != t) {
            st.mode = modes[t]
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        settle(st.mode.ordinal.toFloat())
    }
    LaunchedEffect(active) { if (!dragging && abs(pos - active.ordinal) > 0.001f) settle(active.ordinal.toFloat()) }
    val dragState = rememberDraggableState { dx -> pos = (pos - dx / itemPx).coerceIn(-0.2f, n - 0.8f) }

    Box(
        Modifier.padding(horizontal = 18.dp).fillMaxWidth().widthIn(max = 340.dp).height(44.dp)
            .glass(RoundedCornerShape(50), .04f, .50f)
            .draggable(
                dragState, Orientation.Horizontal,
                onDragStarted = { job?.cancel(); dragging = true },
                onDragStopped = { v -> dragging = false; commit(round(pos - v / itemPx * 0.12f).toInt()) }
            )
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.horizontalGradient(0f to Color.Transparent, 0.16f to Color.Black, 0.84f to Color.Black, 1f to Color.Transparent),
                        blendMode = BlendMode.DstIn
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) { drawLens(pos, press) }
            modes.forEachIndexed { i, m -> ModeLabel(m.label, i, { pos }, itemPx) { commit(i) } }
        }
    }
}

private val lensW = floatArrayOf(80f, 70f, 72f, 92f, 68f)

private fun DrawScope.drawLens(pos: Float, press: Float) {
    val d = density
    val i0 = floor(pos).toInt().coerceIn(0, lensW.size - 1)
    val i1 = (i0 + 1).coerceAtMost(lensW.size - 1)
    val f = (pos - i0).coerceIn(0f, 1f)
    val bump = sin(PI.toFloat() * f)
    val w = (lensW[i0] + (lensW[i1] - lensW[i0]) * f) * d * (1f + 0.12f * bump) * press
    val h = 32f * d * (1f - 0.05f * bump) * press
    val left = size.width / 2 - w / 2
    val top = size.height / 2 - h / 2
    val r = CornerRadius(h / 2)
    drawRoundRect(Color.Black.copy(.32f), Offset(left, top + 2f * d), GSize(w, h), r)
    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(.26f), Color.White.copy(.09f)), startY = top, endY = top + h), Offset(left, top), GSize(w, h), r)
    drawRoundRect(
        Brush.verticalGradient(0f to Color.White.copy(.70f), 0.55f to Color.White.copy(.08f), 1f to Color.White.copy(.22f), startY = top, endY = top + h),
        Offset(left, top), GSize(w, h), r, style = Stroke(1f * d)
    )
}

@Composable
fun ModeLabel(text: String, i: Int, pos: () -> Float, itemPx: Float, onClick: () -> Unit) {
    Box(
        Modifier.width(84.dp).fillMaxHeight()
            .graphicsLayer {
                val d = i - pos()
                translationX = d * itemPx
                val k = 1f - abs(d).coerceAtMost(1f)
                val s = 0.88f + 0.12f * k
                scaleX = s; scaleY = s
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp,
            modifier = Modifier.graphicsLayer {
                val ad = abs(i - pos())
                val k = 1f - ad.coerceAtMost(1f)
                alpha = (1f - k) * (0.70f - 0.25f * (ad - 1f).coerceIn(0f, 1f))
            }
        )
        Text(
            text, color = Yellow, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp,
            modifier = Modifier.graphicsLayer { alpha = 1f - abs(i - pos()).coerceAtMost(1f) }
        )
    }
}

@Composable
fun Shutter(st: CamState, onClick: () -> Unit) {
    val mode by st.modeFlow.collectAsState()
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed) .92f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "press")
    val stop = st.recording || st.panoRun
    val inner by animateDpAsState(if (stop) 28.dp else 66.dp, label = "inner")
    Box(
        Modifier.size(80.dp).scale(sc).border(3.dp, Color.White, CircleShape).clickable(interactionSource = src, indication = null, onClick = onClick),
        Alignment.Center
    ) {
        Box(
            Modifier.size(inner).background(
                if (mode.isVideo) Color(0xFFFF3B30) else Color.White.copy(alpha = if (st.busy) .55f else 1f),
                if (stop) RoundedCornerShape(7.dp) else CircleShape
            )
        )
    }
}

// ---------- Panel Camera Controls (kompak, mengambang) ----------
@Composable
fun ControlsPopup(st: CamState, modifier: Modifier) {
    val mode by st.modeFlow.collectAsState()
    if (st.panel) Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { st.panel = false })
    AnimatedVisibility(
        st.panel, modifier,
        enter = slideInVertically { it / 6 } + scaleIn(initialScale = .86f, transformOrigin = TransformOrigin(1f, 1f)) + fadeIn(),
        exit = slideOutVertically { it / 6 } + scaleOut(targetScale = .86f, transformOrigin = TransformOrigin(1f, 1f)) + fadeOut()
    ) {
        Column(
            Modifier.glass(RoundedCornerShape(30.dp), .05f, .66f, Color(0xFF3A3A3C)).padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            mode.ctls().chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.Center) { row.forEach { c -> Tile(st, c) } }
            }
            Text(
                "Reset to Essentials", color = Color.White.copy(.65f), fontSize = 11.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable { st.savePins(setOf("FLASH", "LIVE")) }.padding(top = 4.dp, bottom = 4.dp)
            )
        }
    }
}

@Composable
fun Tile(st: CamState, c: Ctl) {
    val on = st.active(c)
    Column(
        Modifier.width(78.dp).combinedClickable(onClick = { st.tap(c) }, onLongClick = { st.togglePin(c) }).padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(Color(0xFF1C1C1E).copy(alpha = .85f)), Alignment.Center) {
            CtlIcon(c, if (on) Yellow else Color.White, st.off(c), st.value(c), 24.dp)
            if (c.name in st.pins) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(6.dp).background(Yellow, CircleShape))
        }
        Text(c.label, color = Color.White.copy(.92f), fontSize = 9.5.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.8.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 5.dp))
    }
}

// ---------- Pengaturan kualitas foto & video ----------
@Composable
fun QualitySheet(st: CamState, h: CamHolder, modifier: Modifier) {
    val mode by st.modeFlow.collectAsState()
    if (st.qSheet) Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { st.qSheet = false })
    AnimatedVisibility(
        st.qSheet, modifier,
        enter = slideInVertically { it / 5 } + scaleIn(initialScale = .9f, transformOrigin = TransformOrigin(.5f, 1f)) + fadeIn(),
        exit = slideOutVertically { it / 5 } + scaleOut(targetScale = .9f, transformOrigin = TransformOrigin(.5f, 1f)) + fadeOut()
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).glass(RoundedCornerShape(28.dp), .05f, .66f, Color(0xFF3A3A3C)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (mode.isVideo) {
                val sup = remember(h.tick) { try { h.camera?.let { QualitySelector.getSupportedQualities(it.cameraInfo) } } catch (e: Exception) { null } }
                Caption("RESOLUSI VIDEO")
                Segmented(listOf("HD 720p", "FHD 1080p", "4K"), st.vidRes, listOf(Quality.HD, Quality.FHD, Quality.UHD).map { sup == null || it in sup }) { st.updateVidRes(it) }
                Caption("FRAME RATE")
                Segmented(listOf("30 fps", "60 fps"), if (st.vidFps == 60) 1 else 0, null) { st.updateVidFps(if (it == 1) 60 else 30) }
                Text("Kamera dimuat ulang saat pengaturan diubah.", color = Color.White.copy(.5f), fontSize = 10.5.sp)
            } else {
                Caption("KUALITAS FOTO (JPEG)")
                Segmented(listOf("Hemat", "Standar", "Tinggi", "Maks"), st.imgQ, null) { st.updateImgQ(it) }
                Caption("RESOLUSI FOTO")
                Segmented(listOf("Penuh", "Sedang", "Hemat"), st.imgRes, null) { st.updateImgRes(it) }
                Text("Sedang = sisi terpanjang 3200 px, Hemat = 2048 px.", color = Color.White.copy(.5f), fontSize = 10.5.sp)
            }
        }
    }
}

@Composable
fun Caption(t: String) {
    Text(t, color = Color.White.copy(.65f), fontSize = 10.5.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.8.sp)
}

@Composable
fun Segmented(opts: List<String>, sel: Int, enabled: List<Boolean>?, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Color.Black.copy(.35f)).padding(3.dp)) {
        opts.forEachIndexed { i, t ->
            val on = i == sel
            val ok = enabled?.get(i) ?: true
            val bg by animateFloatAsState(if (on) 1f else 0f, label = "seg")
            Box(
                Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = .22f * bg))
                    .clickable(enabled = ok, interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) },
                Alignment.Center
            ) {
                Text(t, color = if (on) Yellow else Color.White.copy(alpha = if (ok) .85f else .28f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
fun ToastView(st: CamState, modifier: Modifier) {
    val t = st.toast
    LaunchedEffect(t) { if (t != null) { delay(2000); st.toast = null } }
    if (t != null) Text(t, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = modifier.glass(RoundedCornerShape(18.dp), .10f, .5f).padding(horizontal = 16.dp, vertical = 10.dp))
}
