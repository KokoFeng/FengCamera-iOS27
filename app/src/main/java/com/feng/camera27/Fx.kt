package com.feng.camera27

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.net.Uri
import android.provider.MediaStore
import android.util.Size
import android.view.View
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private val bgExec = Executors.newSingleThreadExecutor()

/** Ambil satu foto ke memori, sudah dirotasi benar. */
suspend fun ImageCapture.grab(): Bitmap = suspendCancellableCoroutine { c ->
    takePicture(bgExec, object : ImageCapture.OnImageCapturedCallback() {
        override fun onCaptureSuccess(image: ImageProxy) {
            try {
                val deg = image.imageInfo.rotationDegrees
                val b = image.toBitmap()
                val r = if (deg == 0) b else Bitmap.createBitmap(
                    b, 0, 0, b.width, b.height, Matrix().apply { postRotate(deg.toFloat()) }, true
                )
                c.resume(r)
            } catch (e: Exception) {
                c.resumeWithException(e)
            } finally {
                image.close()
            }
        }

        override fun onError(exception: ImageCaptureException) {
            c.resumeWithException(exception)
        }
    })
}

data class Item(val uri: Uri, val name: String, val video: Boolean, val live: Uri?, val speed: Float)

object Fx {
    val STYLES = listOf("Standard", "Vibrant", "Warm", "Cool", "Contrast", "B&W")
    val FILTERS = listOf("Off", "Vivid", "Dramatic", "Mono", "Silver", "Noir", "Sepia")
    val LIGHTS = listOf("Natural", "Studio", "Contour", "Stage", "Stage Mono")

    fun stamp(): String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    // ---------- warna: Styles & Filters ----------
    private fun sat(s: Float) = ColorMatrix().apply { setSaturation(s) }
    private fun con(c: Float, b: Float = 0f): ColorMatrix {
        val t = (1 - c) * 127.5f + b
        return ColorMatrix(floatArrayOf(c, 0f, 0f, 0f, t, 0f, c, 0f, 0f, t, 0f, 0f, c, 0f, t, 0f, 0f, 0f, 1f, 0f))
    }
    private fun mul(vararg m: ColorMatrix) = ColorMatrix().apply { m.forEach { postConcat(it) } }

    fun matrix(style: Int, filter: Int, night: Boolean): ColorMatrix? {
        val l = mutableListOf<ColorMatrix>()
        when (style) {
            1 -> l.add(sat(1.35f))
            2 -> l.add(ColorMatrix(floatArrayOf(1.08f, 0f, 0f, 0f, 8f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 0.9f, 0f, -8f, 0f, 0f, 0f, 1f, 0f)))
            3 -> l.add(ColorMatrix(floatArrayOf(0.92f, 0f, 0f, 0f, -8f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1.08f, 0f, 8f, 0f, 0f, 0f, 1f, 0f)))
            4 -> l.add(con(1.25f))
            5 -> l.add(sat(0f))
        }
        when (filter) {
            1 -> l.add(sat(1.5f))
            2 -> { l.add(con(1.4f)); l.add(sat(0.7f)) }
            3 -> l.add(sat(0f))
            4 -> { l.add(sat(0f)); l.add(con(1.1f, 12f)) }
            5 -> { l.add(sat(0f)); l.add(con(1.6f, -10f)) }
            6 -> l.add(ColorMatrix(floatArrayOf(0.393f, 0.769f, 0.189f, 0f, 0f, 0.349f, 0.686f, 0.168f, 0f, 0f, 0.272f, 0.534f, 0.131f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)))
        }
        if (night) l.add(ColorMatrix().apply { setScale(1.25f, 1.25f, 1.25f, 1f) })
        return if (l.isEmpty()) null else mul(*l.toTypedArray())
    }

    fun previewFilter(v: View, style: Int, filter: Int, night: Boolean) {
        val m = matrix(style, filter, night)
        v.setLayerType(
            View.LAYER_TYPE_HARDWARE,
            if (m == null) null else Paint().apply { colorFilter = ColorMatrixColorFilter(m) }
        )
    }

    private fun tint(b: Bitmap, m: ColorMatrix?): Bitmap {
        if (m == null) return b
        val o = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        Canvas(o).drawBitmap(b, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(m) })
        return o
    }

    suspend fun process(
        raw: Bitmap, style: Int, filter: Int, night: Boolean,
        portrait: Boolean, depth: Float, light: Int
    ): Bitmap {
        val b = if (portrait) portrait(raw, depth, light) else raw
        return tint(b, matrix(style, filter, night))
    }

    // ---------- Portrait: segmentasi + blur software ----------
    private fun scaleMax(b: Bitmap, m: Int): Bitmap {
        val s = m.toFloat() / maxOf(b.width, b.height)
        if (s >= 1f) return b
        return Bitmap.createScaledBitmap(b, (b.width * s).toInt(), (b.height * s).toInt(), true)
    }

    private suspend fun segment(b: Bitmap): Bitmap? = suspendCancellableCoroutine { c ->
        val seg = Segmentation.getClient(
            SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build()
        )
        seg.process(InputImage.fromBitmap(b, 0)).addOnSuccessListener { r ->
            val w = r.width
            val h = r.height
            val buf = r.buffer
            buf.rewind()
            val px = IntArray(w * h)
            for (i in px.indices) {
                val a = (buf.float.coerceIn(0f, 1f) * 255).toInt()
                px[i] = a shl 24
            }
            val m = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
            // lembutkan tepi mask
            val soft = Bitmap.createScaledBitmap(
                Bitmap.createScaledBitmap(m, (w / 4).coerceAtLeast(1), (h / 4).coerceAtLeast(1), true), w, h, true
            )
            c.resume(soft)
        }.addOnFailureListener { c.resume(null) }
    }

    private fun blur(b: Bitmap, k: Float): Bitmap {
        val w = (b.width / k).toInt().coerceAtLeast(8)
        val h = (b.height / k).toInt().coerceAtLeast(8)
        val s1 = Bitmap.createScaledBitmap(b, w, h, true)
        val s2 = Bitmap.createScaledBitmap(s1, (w / 2).coerceAtLeast(4), (h / 2).coerceAtLeast(4), true)
        val up = Bitmap.createScaledBitmap(s2, w, h, true)
        return Bitmap.createScaledBitmap(up, b.width, b.height, true)
    }

    private suspend fun portrait(src: Bitmap, depth: Float, light: Int): Bitmap {
        val small = scaleMax(src, 1600)
        val mask = segment(small) ?: return small
        val k = (28f / depth).coerceIn(1f, 26f)
        val bg = if (k <= 1.2f) small else blur(small, k)
        val fg = small.copy(Bitmap.Config.ARGB_8888, true)
        Canvas(fg).drawBitmap(mask, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
        val out = Bitmap.createBitmap(small.width, small.height, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        when (light) {
            3, 4 -> cv.drawColor(Color.BLACK)
            2 -> cv.drawBitmap(bg, 0f, 0f, Paint().apply {
                colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(.75f, .75f, .75f, 1f) })
            })
            else -> cv.drawBitmap(bg, 0f, 0f, null)
        }
        val fp = Paint(Paint.FILTER_BITMAP_FLAG)
        fp.colorFilter = when (light) {
            1 -> ColorMatrixColorFilter(mul(con(1.12f, 8f), sat(1.05f)))
            2 -> ColorMatrixColorFilter(con(1.25f, -6f))
            3 -> ColorMatrixColorFilter(con(1.1f))
            4 -> ColorMatrixColorFilter(mul(sat(0f), con(1.2f)))
            else -> null
        }
        cv.drawBitmap(fg, 0f, 0f, fp)
        return out
    }

    // ---------- Pano ----------
    fun strip(b: Bitmap): Bitmap {
        val sw = (b.width * 0.22f).toInt()
        val x = (b.width - sw) / 2
        val c = Bitmap.createBitmap(b, x, 0, sw, b.height)
        val s = 1100f / b.height
        return Bitmap.createScaledBitmap(c, (sw * s).toInt().coerceAtLeast(1), 1100, true)
    }

    fun stitch(l: List<Bitmap>): Bitmap {
        val o = Bitmap.createBitmap(l.sumOf { it.width }, l[0].height, Bitmap.Config.ARGB_8888)
        val cv = Canvas(o)
        var x = 0f
        l.forEach { cv.drawBitmap(it, x, 0f, null); x += it.width }
        return o
    }

    // ---------- Simpan ----------
    fun saveJpeg(ctx: Context, b: Bitmap, name: String, q: Int): Uri? {
        val cv = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$name.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/FengCamera")
        }
        val u = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return null
        ctx.contentResolver.openOutputStream(u)?.use { b.compress(Bitmap.CompressFormat.JPEG, q, it) }
        return u
    }

    @SuppressLint("MissingPermission")
    fun record(
        ctx: Context, vc: VideoCapture<Recorder>, name: String, audio: Boolean,
        on: (VideoRecordEvent) -> Unit
    ): Recording {
        val cv = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "$name.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/FengCamera")
        }
        val o = MediaStoreOutputOptions.Builder(ctx.contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            .setContentValues(cv).build()
        var p = vc.output.prepareRecording(ctx, o)
        if (audio && ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            p = p.withAudioEnabled()
        }
        return p.start(ContextCompat.getMainExecutor(ctx), on)
    }

    // ---------- Galeri ----------
    fun items(ctx: Context): List<Item> {
        val col = MediaStore.Files.getContentUri("external")
        val proj = arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DISPLAY_NAME, MediaStore.Files.FileColumns.MEDIA_TYPE)
        val sel = "${MediaStore.Files.FileColumns.RELATIVE_PATH} LIKE ? AND (${MediaStore.Files.FileColumns.MEDIA_TYPE}=1 OR ${MediaStore.Files.FileColumns.MEDIA_TYPE}=3)"
        val raw = mutableListOf<Triple<Long, String, Boolean>>()
        ctx.contentResolver.query(col, proj, sel, arrayOf("%FengCamera%"), "${MediaStore.Files.FileColumns.DATE_ADDED} DESC")?.use { c ->
            while (c.moveToNext()) raw.add(Triple(c.getLong(0), c.getString(1) ?: "", c.getInt(2) == 3))
        }
        fun uri(id: Long, v: Boolean) = ContentUris.withAppendedId(
            if (v) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id
        )
        val lives = raw.filter { it.third && it.second.startsWith("LIVE_") }
            .associate { it.second.removePrefix("LIVE_").substringBeforeLast('.') to uri(it.first, true) }
        return raw.filter { !(it.third && it.second.startsWith("LIVE_")) }.map { (id, n, v) ->
            val base = n.substringBeforeLast('.').removePrefix("IMG_")
            Item(
                uri(id, v), n, v, if (!v) lives[base] else null,
                when { n.startsWith("SLO_") -> 0.25f; n.startsWith("TL_") -> 8f; else -> 1f }
            )
        }
    }

    fun thumb(ctx: Context, u: Uri, px: Int): Bitmap? =
        try { ctx.contentResolver.loadThumbnail(u, Size(px, px), null) } catch (e: Exception) { null }

    fun latestThumb(ctx: Context): Bitmap? = items(ctx).firstOrNull()?.let { thumb(ctx, it.uri, 160) }
}
