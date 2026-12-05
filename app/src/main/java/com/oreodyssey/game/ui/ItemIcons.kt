// app/src/main/java/com/oreodyssey/game/ui/ItemIcons.kt
package com.oreodyssey.game.ui

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import com.oreodyssey.game.entities.Items

/**
 * Ikon piksel 12x12 untuk perlengkapan (pedang, tongkat, perisai, helm, zirah, busur, panah),
 * digambar dengan warna bahan item supaya senada dengan tile kotak-kotak di dunia game.
 * Blok, bahan, dan makanan tetap memakai gaya kotak warna + nama seperti sebelumnya.
 *
 * Bitmap dibuat sekali per item lalu di-cache (hanya dipanggil dari UI thread).
 *
 * Kode piksel: '#' warna item, 'L' warna item lebih terang, 'D' garis tepi gelap,
 * 'H' gagang kayu, 'W' tali/bulu putih, 'P' kristal ungu, 'G' kilau kristal, '.' transparan.
 */
object ItemIcons {

    const val GRID = 12

    val SWORD = arrayOf(
        "..........DD",
        ".........DLD",
        "........DL#D",
        ".......DL#D.",
        "......DL#D..",
        ".....DL#D...",
        ".D..DL#D....",
        "..DDL#D.....",
        "...D#D......",
        "..HHDD......",
        ".HH..D......",
        "HH.........."
    )
    val STAFF = arrayOf(
        "........DDD.",
        ".......DPGPD",
        ".......DPPPD",
        "......HDDDD.",
        ".....HH.....",
        "....HH......",
        "....H.......",
        "...HH.......",
        "..HH........",
        "..H.........",
        ".HH.........",
        "HH.........."
    )
    val SHIELD = arrayOf(
        ".DDDDDDDDDD.",
        "D#LL#######D",
        "D#L########D",
        "D####LL####D",
        "D###LDDL###D",
        "D####LL####D",
        "D##########D",
        ".D########D.",
        ".D########D.",
        "..D######D..",
        "...D####D...",
        "....DDDD...."
    )
    val HELM = arrayOf(
        "............",
        "...DDDDDD...",
        "..D#LLLL#D..",
        ".D#L######D.",
        ".D########D.",
        ".D########D.",
        ".D##DDDD##D.",
        ".D#D....D#D.",
        ".D#D....D#D.",
        ".DDD....DDD.",
        "............",
        "............"
    )
    val CHEST = arrayOf(
        "............",
        ".DDD....DDD.",
        "D##DDDDDD##D",
        "D#L######L#D",
        "D##########D",
        "DDD######DDD",
        "..D######D..",
        "..D#LL###D..",
        "..D######D..",
        "..D######D..",
        "..DDDDDDDD..",
        "............"
    )
    val BOW = arrayOf(
        "........H...",
        "......HHW...",
        ".....H..W...",
        "....H...W...",
        "...H....W...",
        "...H....W...",
        "...H....W...",
        "...H....W...",
        "....H...W...",
        ".....H..W...",
        "......HHW...",
        "........H..."
    )
    val ARROW = arrayOf(
        "............",
        ".........DD.",
        "........D#D.",
        ".......HDD..",
        "......H.....",
        ".....H......",
        "....H.......",
        "...H........",
        ".WH.........",
        "W.W.........",
        ".W..........",
        "............"
    )

    /** Pola ikon untuk item, atau null bila item memakai gaya kotak warna biasa. */
    fun patternFor(id: Int): Array<String>? {
        val info = Items.info(id)
        return when {
            id == Items.BOW -> BOW
            id == Items.ARROW -> ARROW
            id == Items.STAFF_CRYSTAL -> STAFF
            info.damage > 0 -> SWORD
            info.shield > 0 -> SHIELD
            info.armorSlot == Items.SLOT_HELM -> HELM
            info.armorSlot == Items.SLOT_CHEST -> CHEST
            else -> null
        }
    }

    fun hasIcon(id: Int): Boolean = patternFor(id) != null

    private val cache = HashMap<Int, BitmapDrawable>()

    /** Drawable ikon berukuran [sizePx] (persegi), atau null bila item tidak punya ikon. */
    fun drawable(res: Resources, id: Int, sizePx: Int): Drawable? {
        cache[id]?.let { return it }
        val pattern = patternFor(id) ?: return null
        val color = Items.info(id).color
        val bmp = Bitmap.createBitmap(GRID, GRID, Bitmap.Config.ARGB_8888)
        for (y in 0 until GRID) for (x in 0 until GRID) {
            val c = when (pattern[y][x]) {
                '#' -> color
                'L' -> mix(color, Color.WHITE, 0.45f)
                'D' -> mix(color, Color.BLACK, 0.6f)
                'H' -> 0xFF6B4423.toInt()
                'W' -> 0xFFEEEEEE.toInt()
                'P' -> 0xFF9C27B0.toInt()
                'G' -> 0xFFF3E5F5.toInt()
                else -> Color.TRANSPARENT
            }
            bmp.setPixel(x, y, c)
        }
        val d = BitmapDrawable(res, bmp).apply {
            isFilterBitmap = false            // piksel tetap tajam saat diperbesar
            setBounds(0, 0, sizePx, sizePx)
        }
        cache[id] = d
        return d
    }

    /** Campur dua warna ARGB (t = 0 -> a, t = 1 -> b). */
    fun mix(a: Int, b: Int, t: Float): Int {
        val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt()
        val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt()
        val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt()
        return Color.argb(255, r, g, bl)
    }
}
