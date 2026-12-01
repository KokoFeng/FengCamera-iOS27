package com.feng.camera27

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.widget.ImageView
import androidx.camera.core.ImageProxy
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.Segmenter
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import kotlin.math.floor
import kotlin.math.max

/**
 * Portrait sungguhan: segmentasi (ML Kit) -> mask -> blur latar yang dinormalisasi
 * (warna subjek tidak ikut "bocor" ke latar = tanpa halo) -> overlay ber-alpha.
 * Preview dan foto memakai fungsi overlay yang sama.
 */
object Seg {
    fun isLowEnd(ctx: Context): Boolean {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return am.isLowRamDevice || am.memoryClass < 192 || Runtime.getRuntime().availableProcessors() <= 4
    }

    private val selfieSingle: Segmenter by lazy {
        Segmentation.getClient(SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build())
    }
    private val subjectSingle by lazy {
        SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build())
    }

    fun scaleMax(b: Bitmap, m: Int): Bitmap {
        val s = m.toFloat() / max(b.width, b.height)
        if (s >= 1f) return b
        return Bitmap.createScaledBitmap(b, (b.width * s).toInt().coerceAtLeast(1), (b.height * s).toInt().coerceAtLeast(1), true)
    }

    // ---------- membaca mask ----------
    private fun readSelfie(bb: ByteBuffer, n: Int): FloatArray? {
        if (bb.capacity() < n * 4) return null
        for (attempt in 0..1) {
            bb.rewind()
            val out = FloatArray(n)
            var bad = 0
            for (i in 0 until n) {
                val f = bb.float
                if (f.isNaN() || f < -0.05f || f > 1.05f) { bad++; out[i] = 0f } else out[i] = f.coerceIn(0f, 1f)
            }
            if (bad < n * 0.02f) return out
            // kemungkinan urutan byte salah -> coba sekali lagi dengan urutan sebaliknya
            bb.order(if (bb.order() == ByteOrder.BIG_ENDIAN) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN)
        }
        return null
    }

    fun selfieMask(seg: Segmenter, bmp: Bitmap, timeoutSec: Long = 8): FloatArray? {
        val r = Tasks.await(seg.process(InputImage.fromBitmap(bmp, 0)), timeoutSec, TimeUnit.SECONDS)
        if (r.width != bmp.width || r.height != bmp.height) return null
        return readSelfie(r.buffer, r.width * r.height)
    }

    fun selfieSingleMask(bmp: Bitmap): FloatArray? = selfieMask(selfieSingle, bmp)

    fun subjectMask(bmp: Bitmap): FloatArray? {
        val r = Tasks.await(subjectSingle.process(InputImage.fromBitmap(bmp, 0)), 8, TimeUnit.SECONDS)
        val fb = r.foregroundConfidenceMask ?: return null
        val n = bmp.width * bmp.height
        if (fb.capacity() < n) return null
        val arr = FloatArray(n)
        for (i in 0 until n) { val f = fb.get(i); arr[i] = if (f.isNaN()) 0f else f.coerceIn(0f, 1f) }
        return arr
    }

    fun coverage(m: FloatArray): Float {
        var c = 0
        for (v in m) if (v > 0.5f) c++
        return c.toFloat() / m.size
    }

    private fun valid(m: FloatArray?): Boolean = m != null && coverage(m) in 0.02f..0.95f

    // ---------- overlay latar (blur ternormalisasi) ----------
    private fun box(a: FloatArray, gw: Int, gh: Int): FloatArray {
        val o = FloatArray(a.size)
        for (y in 0 until gh) for (x in 0 until gw) {
            var s = 0f; var c = 0
            for (dy in -1..1) for (dx in -1..1) {
                val xx = x + dx; val yy = y + dy
                if (xx in 0 until gw && yy in 0 until gh) { s += a[yy * gw + xx]; c++ }
            }
            o[y * gw + x] = s / c
        }
        return o
    }

    /** Hasil: bitmap ARGB; alpha = seberapa "latar" piksel itu. Subjek (alpha 0) tembus ke preview/foto tajam. */
    fun overlay(frame: Bitmap, m: FloatArray, depth: Float, light: Int, reuse: Bitmap?): Bitmap {
        val w = frame.width; val h = frame.height; val n = w * h
        val px = IntArray(n)
        frame.getPixels(px, 0, w, 0, 0, w, h)
        val a = FloatArray(n)
        for (i in 0 until n) {
            val t = ((m[i] - 0.30f) / 0.40f).coerceIn(0f, 1f)
            a[i] = 1f - t * t * (3f - 2f * t)
        }
        val strength = ((16f - depth) / 14.6f).coerceIn(0f, 1f)
        val gridN = 72f - 52f * strength
        val c = max(2, (max(w, h) / gridN).toInt())
        val gw = (w + c - 1) / c; val gh = (h + c - 1) / c
        val gn = gw * gh
        val sr = FloatArray(gn); val sg = FloatArray(gn); val sb = FloatArray(gn); val sw = FloatArray(gn)
        for (y in 0 until h) {
            val row = (y / c) * gw; val base = y * w
            for (x in 0 until w) {
                val wt = a[base + x]
                if (wt > 0.02f) {
                    val g = row + x / c; val p = px[base + x]
                    sr[g] += ((p shr 16) and 255) * wt; sg[g] += ((p shr 8) and 255) * wt; sb[g] += (p and 255) * wt; sw[g] += wt
                }
            }
        }
        var cr = FloatArray(gn); var cg = FloatArray(gn); var cb = FloatArray(gn)
        val ok = BooleanArray(gn)
        var tr = 0f; var tg = 0f; var tb = 0f; var tw = 0f
        for (g in 0 until gn) { tr += sr[g]; tg += sg[g]; tb += sb[g]; tw += sw[g] }
        val ar = if (tw > 0f) tr / tw else 90f; val ag = if (tw > 0f) tg / tw else 90f; val ab = if (tw > 0f) tb / tw else 90f
        var left = 0
        for (g in 0 until gn) {
            if (sw[g] > c * c * 0.04f) { cr[g] = sr[g] / sw[g]; cg[g] = sg[g] / sw[g]; cb[g] = sb[g] / sw[g]; ok[g] = true } else left++
        }
        var iter = 0
        while (left > 0 && iter < 80) {
            val was = ok.copyOf()
            for (gy in 0 until gh) for (gx in 0 until gw) {
                val g = gy * gw + gx
                if (was[g]) continue
                var s = 0; var r = 0f; var gg = 0f; var b = 0f
                if (gx > 0 && was[g - 1]) { s++; r += cr[g - 1]; gg += cg[g - 1]; b += cb[g - 1] }
                if (gx < gw - 1 && was[g + 1]) { s++; r += cr[g + 1]; gg += cg[g + 1]; b += cb[g + 1] }
                if (gy > 0 && was[g - gw]) { s++; r += cr[g - gw]; gg += cg[g - gw]; b += cb[g - gw] }
                if (gy < gh - 1 && was[g + gw]) { s++; r += cr[g + gw]; gg += cg[g + gw]; b += cb[g + gw] }
                if (s > 0) { cr[g] = r / s; cg[g] = gg / s; cb[g] = b / s; ok[g] = true; left-- }
            }
            iter++
        }
        for (g in 0 until gn) if (!ok[g]) { cr[g] = ar; cg[g] = ag; cb[g] = ab }
        repeat(2) { cr = box(cr, gw, gh); cg = box(cg, gw, gh); cb = box(cb, gw, gh) }
        val dim = if (light == 2) 0.78f else 1f
        val black = light == 3 || light == 4
        val x0 = IntArray(w); val x1 = IntArray(w); val fx = FloatArray(w)
        for (x in 0 until w) {
            val gx = (x + 0.5f) / c - 0.5f
            val i0 = floor(gx).toInt()
            fx[x] = gx - i0; x0[x] = i0.coerceIn(0, gw - 1); x1[x] = (i0 + 1).coerceIn(0, gw - 1)
        }
        val out = IntArray(n)
        for (y in 0 until h) {
            val gy = (y + 0.5f) / c - 0.5f
            val j0 = floor(gy).toInt(); val fy = gy - j0
            val r0 = j0.coerceIn(0, gh - 1) * gw; val r1 = (j0 + 1).coerceIn(0, gh - 1) * gw
            for (x in 0 until w) {
                val ia = x0[x]; val ib = x1[x]; val f = fx[x]
                var rr = 0; var gg = 0; var bb = 0
                if (!black) {
                    val tR = cr[r0 + ia] * (1 - f) + cr[r0 + ib] * f; val bR = cr[r1 + ia] * (1 - f) + cr[r1 + ib] * f
                    val tG = cg[r0 + ia] * (1 - f) + cg[r0 + ib] * f; val bG = cg[r1 + ia] * (1 - f) + cg[r1 + ib] * f
                    val tB = cb[r0 + ia] * (1 - f) + cb[r0 + ib] * f; val bB = cb[r1 + ia] * (1 - f) + cb[r1 + ib] * f
                    rr = ((tR * (1 - fy) + bR * fy) * dim).toInt().coerceIn(0, 255)
                    gg = ((tG * (1 - fy) + bG * fy) * dim).toInt().coerceIn(0, 255)
                    bb = ((tB * (1 - fy) + bB * fy) * dim).toInt().coerceIn(0, 255)
                }
                val al = (a[y * w + x] * 255f + 0.5f).toInt().coerceIn(0, 255)
                out[y * w + x] = (al shl 24) or (rr shl 16) or (gg shl 8) or bb
            }
        }
        val bmp = if (reuse != null && reuse.isMutable && reuse.width == w && reuse.height == h) reuse
        else Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(out, 0, w, 0, 0, w, h)
        return bmp
    }

    // ---------- foto Portrait ----------
    private fun meanLuma(b: Bitmap): Float {
        var s = 0f; var c = 0
        for (j in 0 until 24) for (i in 0 until 24) {
            val p = b.getPixel((b.width - 1) * i / 23, (b.height - 1) * j / 23)
            s += 0.299f * ((p shr 16) and 255) + 0.587f * ((p shr 8) and 255) + 0.114f * (p and 255); c++
        }
        return s / c
    }

    private fun subjectMatrix(light: Int): ColorMatrix? = when (light) {
        1 -> Fx.mul(Fx.con(1.10f, 10f), Fx.sat(1.05f))
        2 -> Fx.con(1.22f, -4f)
        3 -> Fx.con(1.10f)
        4 -> Fx.mul(Fx.sat(0f), Fx.con(1.2f))
        else -> null
    }

    /** null = gagal -> pemanggil menyimpan foto biasa (bukan gambar hitam). */
    fun photo(ctx: Context, raw: Bitmap, depth: Float, light: Int): Bitmap? {
        val low = isLowEnd(ctx)
        val work = scaleMax(raw, if (low) 1024 else 1536)
        var m: FloatArray? = try { subjectMask(work) } catch (e: Exception) { null }
        if (!valid(m)) m = try { selfieSingleMask(work) } catch (e: Exception) { null }
        val mm = m ?: return null
        if (!valid(mm)) return null
        val ov = overlay(work, mm, depth, light, null)
        val base = scaleMax(raw, if (low) 3000 else 4600)
        val before = meanLuma(base)
        val matrix = subjectMatrix(light)
        val out: Bitmap
        if (matrix != null) {
            out = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
            Canvas(out).drawBitmap(base, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(matrix) })
        } else {
            out = if (base.isMutable) base else base.copy(Bitmap.Config.ARGB_8888, true)
        }
        Canvas(out).drawBitmap(ov, null, Rect(0, 0, out.width, out.height), Paint(Paint.FILTER_BITMAP_FLAG))
        val stage = light == 3 || light == 4
        if (!stage && before > 25f && meanLuma(out) < before * 0.55f) return null
        return out
    }
}

/** Mesin preview Portrait real-time. */
class PortraitEngine(ctx: Context) {
    val lowEnd = Seg.isLowEnd(ctx)
    @Volatile var depth = 4.5f
    @Volatile var light = 0
    @Volatile var front = false
    @Volatile var view: ImageView? = null
    @Volatile var onSubject: ((Boolean) -> Unit)? = null

    private val selfie: Segmenter by lazy {
        Segmentation.getClient(SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.STREAM_MODE).build())
    }
    private val subject by lazy {
        SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build())
    }
    private var prev: FloatArray? = null
    @Volatile private var subjMask: FloatArray? = null
    @Volatile private var subjW = 0
    @Volatile private var subjBusy = false
    private val bufs = arrayOfNulls<Bitmap>(2)
    private var bi = 0
    private var lastHas: Boolean? = null

    fun analyze(img: ImageProxy) {
        try {
            val rot = img.imageInfo.rotationDegrees
            var bmp = img.toBitmap()
            if (rot != 0) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rot.toFloat()) }, true)
            val n = bmp.width * bmp.height
            var m: FloatArray? = Seg.selfieMask(selfie, bmp, 2)
            var has = m != null && Seg.coverage(m) >= 0.02f
            if (!has) {
                if (!subjBusy) kickSubject(bmp)
                val sm = subjMask
                if (sm != null && sm.size == n && subjW == bmp.width && Seg.coverage(sm) >= 0.02f) { m = sm.copyOf(); has = true }
            }
            val v = view
            if (!has || m == null) {
                prev = null
                v?.let { iv -> iv.post { iv.setImageDrawable(null) } }
                report(false)
                return
            }
            val p = prev
            if (p != null && p.size == m.size) for (i in m.indices) m[i] = 0.6f * m[i] + 0.4f * p[i]
            prev = m
            val ov = Seg.overlay(bmp, m, depth, light, bufs[bi])
            bufs[bi] = ov
            bi = bi xor 1
            val flip = front
            v?.let { iv -> iv.post { iv.scaleX = if (flip) -1f else 1f; iv.setImageBitmap(ov) } }
            report(true)
        } catch (e: Exception) {
        } finally {
            img.close()
        }
    }

    private fun report(has: Boolean) {
        if (lastHas == has) return
        lastHas = has
        view?.let { iv -> iv.post { onSubject?.invoke(has) } }
    }

    private fun kickSubject(bmp: Bitmap) {
        subjBusy = true
        val w = bmp.width; val h = bmp.height
        try {
            subject.process(InputImage.fromBitmap(bmp, 0)).addOnSuccessListener { r ->
                try {
                    val fb = r.foregroundConfidenceMask
                    if (fb != null && fb.capacity() >= w * h) {
                        val arr = FloatArray(w * h)
                        for (i in arr.indices) { val f = fb.get(i); arr[i] = if (f.isNaN()) 0f else f.coerceIn(0f, 1f) }
                        subjMask = arr; subjW = w
                    }
                } catch (e: Exception) { }
                subjBusy = false
            }.addOnFailureListener { subjBusy = false }
        } catch (e: Exception) { subjBusy = false }
    }
}
