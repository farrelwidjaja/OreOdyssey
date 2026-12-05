// app/src/main/java/com/oreodyssey/game/ui/GoldGradientTextView.kt
package com.oreodyssey.game.ui

import android.content.Context
import android.graphics.LinearGradient
import android.graphics.Shader
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView

/**
 * TextView dengan isi huruf bergradasi emas vertikal (kuning muda -> emas -> emas tua).
 * Dipakai untuk judul "ORE ODYSSEY" di layar login. Shader dibuat ulang hanya saat ukuran berubah.
 */
class GoldGradientTextView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = android.R.attr.textViewStyle
) : AppCompatTextView(context, attrs, defStyleAttr) {

    private val colors = intArrayOf(0xFFFFF6C8.toInt(), 0xFFFFE066.toInt(), 0xFFF2B33D.toInt())
    private val stops = floatArrayOf(0f, 0.45f, 1f)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // Gradasi mengikuti tinggi huruf (bukan seluruh view) supaya terlihat jelas
        val fm = paint.fontMetrics
        val top = baseline + fm.ascent * 0.8f
        val bottom = baseline + fm.descent * 0.3f
        paint.shader = LinearGradient(0f, top, 0f, bottom, colors, stops, Shader.TileMode.CLAMP)
    }
}
