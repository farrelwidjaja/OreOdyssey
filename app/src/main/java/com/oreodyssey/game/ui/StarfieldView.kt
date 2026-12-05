// app/src/main/java/com/oreodyssey/game/ui/StarfieldView.kt
package com.oreodyssey.game.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.sin
import kotlin.random.Random

/**
 * Latar langit malam berbintang untuk layar login (tanpa gambar eksternal).
 *
 * - Bintang berkedip halus: kecerahan naik-turun dengan fase & kecepatan berbeda per bintang.
 * - Bintang melayang pelan ke bawah-kanan seperti debu antariksa. Tiga lapisan kedalaman
 *   (jauh/tengah/dekat): makin dekat makin besar, terang, dan cepat (kesan parallax).
 *   Bintang dekat punya pendar tipis di sekelilingnya.
 *
 * Supaya ringan di HP kelas bawah:
 * - Maks ±24 fps (redraw dijadwalkan tiap [FRAME_MS] ms, bukan tiap vsync).
 * - Bintang dikelompokkan per (lapisan x tingkat kecerahan) lalu digambar dengan satu
 *   drawPoints per kelompok: maks 3 x [ALPHA_LEVELS] + 1 draw call per frame, bukan satu per bintang.
 * - sin() diganti tabel; semua data di array primitif yang dibuat sekali di onSizeChanged,
 *   jadi onDraw tanpa alokasi.
 * - Jumlah bintang dibatasi (40..140) sesuai luas layar.
 * - Animasi hanya jalan saat activity resumed ([resumeAnimation]/[pauseAnimation]) DAN view
 *   terlihat di window. Saat dijeda, tidak ada redraw terjadwal sama sekali.
 * - Jika animasi sistem dimatikan (aksesibilitas / developer option), bintang tampil statis.
 */
class StarfieldView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    companion object {
        private const val BG = 0xFF14161F.toInt()
        private const val SEED = 20240611L
        private const val FRAME_MS = 42L            // ±24 fps: cukup halus untuk bintang yang pelan
        private const val DP2_PER_STAR = 3000f      // kepadatan: 1 bintang per 3000 dp²
        private const val MIN_STARS = 40
        private const val MAX_STARS = 140
        private const val DRIFT_X_RATIO = 0.35f     // arah melayang: ke bawah, sedikit ke kanan
        private const val ALPHA_LEVELS = 8          // tingkat kecerahan kedip per lapisan
        private const val LAYERS = 3
        private const val SIN_SIZE = 256            // tabel sinus (0..2π)
        private const val TWO_PI = 6.2831855f

        // Per lapisan (jauh, tengah, dekat)
        private val LAYER_SIZE_DP = floatArrayOf(1.3f, 2f, 3f)
        private val LAYER_SPEED_DP = floatArrayOf(2.5f, 5f, 9f)      // dp/detik
        private val LAYER_ALPHA = floatArrayOf(150f, 205f, 250f)
        private val LAYER_TWINKLE = floatArrayOf(0.6f, 0.45f, 0.3f)  // kedalaman kedip
        private const val NEAR_GLOW_ALPHA = 38f                     // pendar bintang dekat
        private const val NEAR_GLOW_SCALE = 3f

        private val SIN_TABLE = FloatArray(SIN_SIZE) { sin(it * TWO_PI / SIN_SIZE) }
    }

    private val paint = Paint().apply {
        isAntiAlias = false
        color = Color.WHITE
        strokeCap = Paint.Cap.SQUARE      // titik digambar sebagai kotak (gaya pixel)
    }

    // Data per bintang (array primitif, dibuat sekali per ukuran)
    private var xs = FloatArray(0)
    private var ys = FloatArray(0)
    private var layerOf = IntArray(0)
    private var phases = FloatArray(0)      // 0..1 (satu putaran)
    private var freqs = FloatArray(0)       // putaran/detik

    // Buffer titik per kelompok (lapisan x kecerahan) + buffer pendar bintang dekat
    private var bucketPts = Array(LAYERS * ALPHA_LEVELS) { FloatArray(0) }
    private val bucketCount = IntArray(LAYERS * ALPHA_LEVELS)
    private var glowPts = FloatArray(0)
    private val layerSizePx = FloatArray(LAYERS)
    private val layerSpeedPx = FloatArray(LAYERS)

    private var resumed = false
    private var visibleInWindow = false
    private var lastFrameMs = 0L
    private var timeSec = 0f

    // Fade-in awal (hanya bila fadeIn() dipanggil)
    private var fadeStartMs = 0L
    private var fadeDurationMs = 0L
    private var hidden = false

    /** Dipanggil dari Activity.onResume. */
    fun resumeAnimation() {
        resumed = true
        lastFrameMs = SystemClock.uptimeMillis()
        invalidate()
    }

    /** Dipanggil dari Activity.onPause: berhenti menjadwalkan redraw. */
    fun pauseAnimation() {
        resumed = false
    }

    /** Sembunyikan bintang sampai [fadeIn] dipanggil (dipakai sebelum animasi masuk). */
    fun hide() {
        hidden = true
        invalidate()
    }

    /** Bintang memudar masuk sekali saat halaman dibuka. */
    fun fadeIn(durationMs: Long) {
        hidden = false
        fadeStartMs = SystemClock.uptimeMillis()
        fadeDurationMs = durationMs
        invalidate()
    }

    private val animating: Boolean
        get() = resumed && visibleInWindow && xs.isNotEmpty() && systemAnimationsOn()

    private fun systemAnimationsOn(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled()

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        visibleInWindow = visibility == VISIBLE
        if (visibleInWindow) { lastFrameMs = SystemClock.uptimeMillis(); invalidate() }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w == 0 || h == 0) return
        val d = resources.displayMetrics.density
        for (l in 0 until LAYERS) { layerSizePx[l] = LAYER_SIZE_DP[l] * d; layerSpeedPx[l] = LAYER_SPEED_DP[l] * d }
        val areaDp2 = (w / d) * (h / d)
        val n = (areaDp2 / DP2_PER_STAR).toInt().coerceIn(MIN_STARS, MAX_STARS)
        val rnd = Random(SEED)
        xs = FloatArray(n); ys = FloatArray(n); layerOf = IntArray(n)
        phases = FloatArray(n); freqs = FloatArray(n)
        var near = 0
        for (i in 0 until n) {
            xs[i] = rnd.nextFloat() * w
            ys[i] = rnd.nextFloat() * h
            val r = rnd.nextFloat()
            layerOf[i] = if (r < 0.62f) 0 else if (r < 0.90f) 1 else 2
            if (layerOf[i] == 2) near++
            phases[i] = rnd.nextFloat()
            freqs[i] = 0.1f + rnd.nextFloat() * 0.3f        // satu kedipan tiap ±2,5-10 detik
        }
        // Buffer cukup untuk kasus terburuk (semua bintang satu kelompok)
        bucketPts = Array(LAYERS * ALPHA_LEVELS) { FloatArray(n * 2) }
        glowPts = FloatArray(near * 2)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(BG)
        val n = xs.size
        if (n == 0) return
        val w = width.toFloat(); val h = height.toFloat()
        val now = SystemClock.uptimeMillis()
        val run = animating
        val dt = if (run) ((now - lastFrameMs) / 1000f).coerceIn(0f, 0.1f) else 0f   // jeda panjang tidak bikin lompat
        lastFrameMs = now
        timeSec += dt

        // Faktor fade-in global (0..1)
        var fade = if (hidden) 0f else 1f
        if (!hidden && fadeDurationMs > 0L) {
            fade = ((now - fadeStartMs).toFloat() / fadeDurationMs).coerceIn(0f, 1f)
            if (fade >= 1f) fadeDurationMs = 0L
        }

        // 1) Gerakkan bintang & masukkan ke kelompok (lapisan, tingkat kecerahan)
        bucketCount.fill(0)
        var glowN = 0
        for (i in 0 until n) {
            val l = layerOf[i]
            if (dt > 0f) {
                val s = layerSpeedPx[l] * dt
                var y = ys[i] + s; var x = xs[i] + s * DRIFT_X_RATIO
                if (y > h) y -= h + layerSizePx[l]
                if (x > w) x -= w + layerSizePx[l]
                ys[i] = y; xs[i] = x
            }
            // Kecerahan 0..1 dari tabel sinus -> tingkat 0..ALPHA_LEVELS-1
            val cycle = phases[i] + timeSec * freqs[i]
            val idx = ((cycle - cycle.toInt()) * SIN_SIZE).toInt() and (SIN_SIZE - 1)
            val bright = 0.5f + 0.5f * SIN_TABLE[idx]
            val level = (bright * (ALPHA_LEVELS - 1) + 0.5f).toInt()
            val b = l * ALPHA_LEVELS + level
            val c = bucketCount[b]
            val pts = bucketPts[b]
            pts[c] = xs[i]; pts[c + 1] = ys[i]
            bucketCount[b] = c + 2
            if (l == 2) { glowPts[glowN] = xs[i]; glowPts[glowN + 1] = ys[i]; glowN += 2 }
        }

        // 2) Pendar tipis bintang dekat (satu draw call)
        if (glowN > 0) {
            paint.strokeWidth = layerSizePx[2] * NEAR_GLOW_SCALE
            paint.alpha = (NEAR_GLOW_ALPHA * fade).toInt()
            canvas.drawPoints(glowPts, 0, glowN, paint)
        }

        // 3) Bintang: satu drawPoints per kelompok
        for (l in 0 until LAYERS) {
            paint.strokeWidth = layerSizePx[l]
            for (k in 0 until ALPHA_LEVELS) {
                val b = l * ALPHA_LEVELS + k
                val cnt = bucketCount[b]
                if (cnt == 0) continue
                val tw = 1f - LAYER_TWINKLE[l] * (1f - k.toFloat() / (ALPHA_LEVELS - 1))
                paint.alpha = (LAYER_ALPHA[l] * tw * fade).toInt().coerceIn(0, 255)
                canvas.drawPoints(bucketPts[b], 0, cnt, paint)
            }
        }

        // Jadwalkan frame berikutnya hanya bila perlu (animasi aktif atau fade-in belum selesai)
        if (run || fadeDurationMs > 0L) postInvalidateDelayed(FRAME_MS)
    }
}
