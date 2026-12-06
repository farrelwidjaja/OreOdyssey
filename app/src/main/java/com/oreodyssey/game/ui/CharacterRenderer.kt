// app/src/main/java/com/oreodyssey/game/ui/CharacterRenderer.kt
package com.oreodyssey.game.ui

import android.graphics.Canvas
import android.graphics.Paint
import com.oreodyssey.game.data.Palettes
import com.oreodyssey.game.data.Profile

/**
 * Menggambar karakter (dipakai di game, HUD, dan layar kustomisasi). Ukuran dasar 40 x 88.
 *
 * Urutan lapisan (yang belakang dulu):
 *   1. kulit (kepala, mata, lengan, kaki)  2. celana / rok  3. baju  4. sepatu
 *   5. rambut  6. topi / aksesoris kepala  7. ransel / tas
 *
 * Dipanggil tiap frame dari GameView: hanya drawRect dengan Paint yang sama, tanpa alokasi.
 * "front" = sisi arah hadap, "back" = sisi sebaliknya.
 */
object CharacterRenderer {

    private const val W = 40f
    private const val BLACK = 0xFF000000.toInt()
    private const val WHITE = 0xFFF5F5F5.toInt()

    private fun r(c: Canvas, p: Paint, col: Int, x: Float, y: Float, w: Float, h: Float) {
        p.color = col
        c.drawRect(x, y, x + w, y + h, p)
    }

    /** Gelap/terangkan warna (f < 1 lebih gelap, f > 1 lebih terang). */
    private fun shade(col: Int, f: Float): Int {
        val rr = ((col shr 16 and 0xFF) * f).toInt().coerceIn(0, 255)
        val gg = ((col shr 8 and 0xFF) * f).toInt().coerceIn(0, 255)
        val bb = ((col and 0xFF) * f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
    }

    private fun pick(arr: IntArray, i: Int) = arr[i.coerceIn(0, arr.size - 1)]

    /** Seberapa tinggi topi menjulang di atas kepala (untuk posisi label nama di game). */
    fun headroom(pr: Profile): Float = when (pr.hat) {
        7 -> 14f        // topi penyihir
        3, 6 -> 2f      // koboi, mahkota
        else -> 0f
    }

    fun draw(c: Canvas, p: Paint, pr: Profile, px: Float, py: Float, facing: Int) {
        val skin = pick(Palettes.skin, pr.skin)
        drawSkin(c, p, pr, skin, px, py, facing)
        drawPants(c, p, pr, skin, px, py)
        drawShirt(c, p, pr, px, py)
        drawShoes(c, p, pr, skin, px, py, facing)
        drawHair(c, p, pr, px, py, facing)
        drawHat(c, p, pr, px, py, facing)
        drawBackpack(c, p, pr, px, py, facing)
    }

    // ===================== 1. Kulit & mata =====================
    private fun drawSkin(c: Canvas, p: Paint, pr: Profile, skin: Int, px: Float, py: Float, facing: Int) {
        r(c, p, skin, px + 4f, py, 32f, 28f)                // kepala
        r(c, p, skin, px - 5f, py + 30f, 7f, 26f)           // lengan (tangan terlihat di ujung)
        r(c, p, skin, px + W - 2f, py + 30f, 7f, 26f)
        r(c, p, skin, px + 6f, py + 58f, 12f, 26f)          // kaki
        r(c, p, skin, px + 22f, py + 58f, 12f, 26f)

        val ex = if (facing > 0) px + W - 14f else px + 6f
        when (pr.eyes) {
            1 -> r(c, p, BLACK, ex + 2f, py + 14f, 4f, 4f)                         // kecil
            2 -> r(c, p, BLACK, ex, py + 15f, 8f, 3f)                              // sipit
            3 -> { r(c, p, BLACK, ex - 1f, py + 10f, 9f, 10f)                      // besar berkilau
                   r(c, p, WHITE, ex + 1f, py + 11f, 3f, 3f) }
            4 -> { r(c, p, BLACK, ex, py + 15f, 8f, 5f)                            // mengantuk
                   r(c, p, shade(skin, 0.8f), ex - 1f, py + 12f, 10f, 3f) }
            5 -> { r(c, p, BLACK, ex, py + 13f, 8f, 6f)                            // tajam + alis
                   r(c, p, BLACK, ex - 1f, py + 9f, 10f, 2f) }
            6 -> { r(c, p, BLACK, ex, py + 15f, 2f, 3f)                            // ceria (^)
                   r(c, p, BLACK, ex + 2f, py + 13f, 4f, 2f)
                   r(c, p, BLACK, ex + 6f, py + 15f, 2f, 3f) }
            7 -> {                                                                // berkacamata
                val fr = 0xFF263238.toInt()
                r(c, p, BLACK, ex + 2f, py + 13f, 4f, 5f)
                r(c, p, fr, ex - 2f, py + 10f, 12f, 2f); r(c, p, fr, ex - 2f, py + 20f, 12f, 2f)
                r(c, p, fr, ex - 2f, py + 10f, 2f, 12f); r(c, p, fr, ex + 8f, py + 10f, 2f, 12f)
                if (facing > 0) r(c, p, fr, px + 4f, py + 12f, ex - 2f - (px + 4f), 2f)
                else r(c, p, fr, ex + 10f, py + 12f, px + 36f - (ex + 10f), 2f)
            }
            8 -> { r(c, p, WHITE, ex, py + 12f, 8f, 8f)                            // mata biru
                   r(c, p, 0xFF1E88E5.toInt(), ex + 2f, py + 13f, 5f, 6f)
                   r(c, p, BLACK, ex + 3f, py + 15f, 3f, 3f) }
            else -> r(c, p, BLACK, ex, py + 12f, 8f, 8f)                          // bulat
        }
        if (pr.female && pr.eyes != 4 && pr.eyes != 5 && pr.eyes != 6 && pr.eyes != 7)
            r(c, p, BLACK, ex - 1f, py + 10f, 10f, 2f)                            // bulu mata
    }

    // ===================== 2. Celana / rok =====================
    private fun drawPants(c: Canvas, p: Paint, pr: Profile, skin: Int, px: Float, py: Float) {
        val col = pick(Palettes.pants, pr.pants)
        val dk = shade(col, 0.72f)
        r(c, p, col, px + 4f, py + 56f, 32f, 6f)            // pinggang
        when (pr.pantsStyle) {
            1 -> { r(c, p, col, px + 4f, py + 60f, 14f, 10f); r(c, p, col, px + 22f, py + 60f, 14f, 10f) }
            4 -> {                                                                // cutbray
                r(c, p, col, px + 5f, py + 60f, 12f, 14f); r(c, p, col, px + 23f, py + 60f, 12f, 14f)
                r(c, p, col, px + 3f, py + 74f, 16f, 10f); r(c, p, col, px + 21f, py + 74f, 16f, 10f)
            }
            5 -> { r(c, p, col, px - 2f, py + 54f, W + 4f, 14f); r(c, p, dk, px - 2f, py + 66f, W + 4f, 2f) }
            6 -> {                                                                // rok panjang
                r(c, p, col, px - 1f, py + 54f, W + 2f, 16f)
                r(c, p, col, px - 4f, py + 70f, W + 8f, 12f)
                r(c, p, dk, px - 4f, py + 80f, W + 8f, 2f)
            }
            else -> {                                                             // model kaki panjang
                r(c, p, col, px + 4f, py + 60f, 14f, 24f); r(c, p, col, px + 22f, py + 60f, 14f, 24f)
                when (pr.pantsStyle) {
                    2 -> { r(c, p, skin, px + 7f, py + 70f, 7f, 3f); r(c, p, skin, px + 25f, py + 73f, 7f, 3f) }
                    3 -> { r(c, p, dk, px + 3f, py + 66f, 5f, 8f); r(c, p, dk, px + 32f, py + 66f, 5f, 8f) }
                    7 -> { r(c, p, WHITE, px + 4f, py + 60f, 2f, 24f); r(c, p, WHITE, px + 34f, py + 60f, 2f, 24f) }
                }
            }
        }
    }

    // ===================== 3. Baju =====================
    private fun drawShirt(c: Canvas, p: Paint, pr: Profile, px: Float, py: Float) {
        val col = pick(Palettes.shirt, pr.shirt)
        val dk = shade(col, 0.72f)
        val lt = shade(col, 1.3f)
        fun sleeves(color: Int, len: Float) {
            r(c, p, color, px - 5f, py + 30f, 7f, len); r(c, p, color, px + W - 2f, py + 30f, 7f, len)
        }
        when (pr.shirtStyle) {
            1 -> {                                                                // kemeja lengan panjang
                r(c, p, col, px, py + 28f, W, 32f); sleeves(col, 20f)
                r(c, p, lt, px + 12f, py + 28f, 16f, 4f)
                for (i in 0..2) r(c, p, dk, px + 19f, py + 35f + i * 8f, 2f, 2f)
                r(c, p, dk, px - 5f, py + 48f, 7f, 2f); r(c, p, dk, px + W - 2f, py + 48f, 7f, 2f)
            }
            2 -> {                                                                // jaket
                r(c, p, col, px, py + 28f, W, 32f); sleeves(col, 20f)
                r(c, p, dk, px + 19f, py + 30f, 2f, 30f)
                r(c, p, dk, px + 10f, py + 28f, 20f, 3f)
                r(c, p, dk, px, py + 57f, W, 3f)
            }
            3 -> {                                                                // hoodie
                r(c, p, col, px, py + 28f, W, 32f); sleeves(col, 20f)
                r(c, p, dk, px + 6f, py + 27f, 28f, 4f)
                r(c, p, dk, px + 8f, py + 46f, 24f, 8f)
                r(c, p, WHITE, px + 15f, py + 31f, 2f, 8f); r(c, p, WHITE, px + 23f, py + 31f, 2f, 8f)
            }
            4 -> r(c, p, col, px + 2f, py + 28f, W - 4f, 32f)                    // tanpa lengan
            5 -> {                                                                // sweater garis
                r(c, p, col, px, py + 28f, W, 32f); sleeves(col, 20f)
                for (i in 0..2) r(c, p, lt, px, py + 34f + i * 8f, W, 3f)
            }
            6 -> {                                                                // rompi di atas kaos putih
                r(c, p, WHITE, px, py + 28f, W, 32f); sleeves(WHITE, 12f)
                r(c, p, col, px, py + 28f, 13f, 32f); r(c, p, col, px + 27f, py + 28f, 13f, 32f)
                r(c, p, dk, px + 13f, py + 28f, 1f, 32f); r(c, p, dk, px + 26f, py + 28f, 1f, 32f)
            }
            7 -> {                                                                // mantel panjang
                r(c, p, col, px - 1f, py + 28f, W + 2f, 50f); sleeves(col, 22f)
                r(c, p, dk, px - 1f, py + 54f, W + 2f, 3f)
                r(c, p, dk, px + 19f, py + 57f, 2f, 21f)
                r(c, p, lt, px + 10f, py + 28f, 20f, 3f)
            }
            else -> { r(c, p, col, px, py + 28f, W, 32f); sleeves(col, 12f) }   // kaos
        }
    }

    // ===================== 4. Sepatu =====================
    private fun drawShoes(c: Canvas, p: Paint, pr: Profile, skin: Int, px: Float, py: Float, facing: Int) {
        val col = pick(Palettes.shoe, pr.shoeColor)
        val dk = shade(col, 0.7f)
        // Ujung sepatu sedikit menjorok ke arah hadap
        val toe = if (facing > 0) 0f else -2f
        for (i in 0..1) {
            val x = px + (if (i == 0) 4f else 22f) + toe
            val fw = 16f
            when (pr.shoeStyle) {
                1 -> { r(c, p, col, x, py + 76f, fw, 12f); r(c, p, dk, x, py + 76f, fw, 2f) }            // boots
                2 -> { r(c, p, skin, x, py + 84f, fw, 2f); r(c, p, col, x, py + 86f, fw, 2f)             // sandal
                       r(c, p, dk, x + 3f, py + 83f, fw - 6f, 2f) }
                3 -> { r(c, p, col, x, py + 83f, fw, 5f)                                                 // pantofel
                       r(c, p, shade(col, 1.6f), if (facing > 0) x + fw - 5f else x + 2f, py + 84f, 3f, 1.5f) }
                4 -> { r(c, p, col, x, py + 83f, fw, 5f); r(c, p, WHITE, x + 3f, py + 84f, fw - 6f, 1.5f) // lari
                       r(c, p, WHITE, x, py + 87f, fw, 1f) }
                5 -> { r(c, p, col, x, py + 80f, fw, 8f); r(c, p, 0xFF263238.toInt(), x - 1f, py + 86f, fw + 2f, 3f) // gunung
                       r(c, p, dk, x + 4f, py + 81f, fw - 8f, 1f) }
                6 -> { r(c, p, col, x, py + 72f, fw, 16f); r(c, p, shade(col, 1.4f), x + 2f, py + 74f, 2f, 10f) } // bot hujan
                7 -> { r(c, p, col, x, py + 84f, fw, 4f); r(c, p, dk, x, py + 84f, fw, 1f) }             // slip-on
                else -> { r(c, p, col, x, py + 83f, fw, 5f); r(c, p, 0xFFEEEEEE.toInt(), x, py + 86f, fw, 2f) } // kets
            }
        }
    }

    // ===================== 5. Rambut =====================
    /** Topi yang menutup kepala: rambut tinggi (jabrik/mohawk/afro) diratakan agar tidak menembus topi. */
    private fun coversHead(hat: Int) = hat == 1 || hat == 2 || hat == 3 || hat == 4 || hat == 7

    private fun drawHair(c: Canvas, p: Paint, pr: Profile, px: Float, py: Float, facing: Int) {
        val hair = pick(Palettes.hair, pr.hairColor)
        val hx = px + 4f
        val hw = 32f
        val backX = if (facing > 0) hx else hx + hw - 8f
        val backOut = if (facing > 0) hx - 8f else hx + hw
        val backLong = if (facing > 0) hx - 8f else hx + hw - 4f
        val style = if (coversHead(pr.hat) && (pr.hairStyle == 3 || pr.hairStyle == 6 || pr.hairStyle == 7)) 1
                    else pr.hairStyle
        when (style) {
            1 -> r(c, p, hair, hx - 1f, py - 3f, hw + 2f, 11f)
            2 -> { r(c, p, hair, hx - 1f, py - 3f, hw + 2f, 12f); r(c, p, hair, backX, py, 8f, 20f) }
            3 -> {
                r(c, p, hair, hx, py - 3f, hw, 8f)
                for (i in 0..3) r(c, p, hair, hx + 2f + i * 8f, py - 13f, 6f, 11f)
            }
            4 -> { r(c, p, hair, hx - 1f, py - 3f, hw + 2f, 11f); r(c, p, hair, backLong, py, 12f, 56f) }
            5 -> { r(c, p, hair, hx - 1f, py - 3f, hw + 2f, 11f); r(c, p, hair, backOut, py + 4f, 8f, 32f) }
            6 -> r(c, p, hair, hx + 10f, py - 13f, 12f, 24f)
            7 -> r(c, p, hair, hx - 7f, py - 13f, hw + 14f, 24f)
            8 -> { r(c, p, hair, hx - 1f, py - 3f, hw + 2f, 11f); r(c, p, hair, backLong, py, 10f, 34f) }
            9 -> {
                r(c, p, hair, hx - 1f, py - 3f, hw + 2f, 11f)
                r(c, p, hair, hx - 8f, py + 8f, 8f, 34f)
                r(c, p, hair, hx + hw, py + 8f, 8f, 34f)
            }
        }
    }

    // ===================== 6. Topi / aksesoris kepala =====================
    private fun drawHat(c: Canvas, p: Paint, pr: Profile, px: Float, py: Float, facing: Int) {
        val hx = px + 4f
        val hw = 32f
        val front = facing > 0
        when (pr.hat) {
            1 -> {                                                                // topi baseball
                val col = 0xFFD32F2F.toInt()
                r(c, p, col, hx - 1f, py - 6f, hw + 2f, 10f)
                r(c, p, shade(col, 0.7f), if (front) hx + hw - 4f else hx - 12f, py + 2f, 16f, 3f)
            }
            2 -> {                                                                // kupluk
                val col = 0xFF5C6BC0.toInt()
                r(c, p, col, hx - 1f, py - 8f, hw + 2f, 12f)
                r(c, p, shade(col, 0.7f), hx - 1f, py + 1f, hw + 2f, 3f)
                r(c, p, WHITE, hx + 13f, py - 12f, 6f, 4f)
            }
            3 -> {                                                                // koboi
                val col = 0xFF8D6E63.toInt()
                r(c, p, col, hx - 8f, py - 1f, hw + 16f, 3f)
                r(c, p, col, hx + 3f, py - 13f, hw - 6f, 12f)
                r(c, p, 0xFF4E342E.toInt(), hx + 3f, py - 4f, hw - 6f, 3f)
            }
            4 -> {                                                                // helm tambang
                val col = 0xFFFBC02D.toInt()
                r(c, p, col, hx - 2f, py - 8f, hw + 4f, 12f)
                r(c, p, shade(col, 0.75f), hx + 14f, py - 10f, 4f, 4f)
                val lx = if (front) hx + hw - 2f else hx - 6f
                r(c, p, 0xFF616161.toInt(), lx, py - 5f, 8f, 8f)
                r(c, p, 0xFFFFF59D.toInt(), lx + 1f, py - 4f, 6f, 6f)
            }
            5 -> {                                                                // bando
                val col = 0xFFE91E63.toInt()
                r(c, p, col, hx - 1f, py - 2f, hw + 2f, 3f)
                r(c, p, col, if (front) hx + 4f else hx + hw - 12f, py - 5f, 8f, 4f)
            }
            6 -> {                                                                // mahkota
                val gold = 0xFFFFC107.toInt()
                r(c, p, gold, hx + 2f, py - 6f, hw - 4f, 5f)
                r(c, p, gold, hx + 2f, py - 11f, 4f, 5f)
                r(c, p, gold, hx + 14f, py - 12f, 4f, 6f)
                r(c, p, gold, hx + hw - 6f, py - 11f, 4f, 5f)
                r(c, p, 0xFFE53935.toInt(), hx + 15f, py - 5f, 2f, 2f)
            }
            7 -> {                                                                // topi penyihir
                val col = 0xFF4527A0.toInt()
                r(c, p, col, hx - 6f, py - 1f, hw + 12f, 3f)
                r(c, p, col, hx + 2f, py - 10f, hw - 4f, 9f)
                r(c, p, col, hx + 7f, py - 18f, hw - 14f, 8f)
                r(c, p, col, hx + 12f, py - 25f, 8f, 7f)
                r(c, p, 0xFFFFEB3B.toInt(), hx + 14f, py - 8f, 3f, 3f)
            }
            8 -> {                                                                // kacamata goggle
                r(c, p, 0xFF4E342E.toInt(), hx - 1f, py + 3f, hw + 2f, 4f)
                val gx = if (front) hx + hw - 12f else hx + 2f
                r(c, p, 0xFF37474F.toInt(), gx - 1f, py, 12f, 10f)
                r(c, p, 0xFF4DD0E1.toInt(), gx + 1f, py + 2f, 8f, 6f)
            }
            9 -> {                                                                // bandana
                val col = 0xFFC62828.toInt()
                r(c, p, col, hx - 1f, py - 3f, hw + 2f, 7f)
                r(c, p, col, if (front) hx - 4f else hx + hw, py + 3f, 4f, 8f)
                for (i in 0..2) r(c, p, WHITE, hx + 6f + i * 10f, py - 1f, 2f, 2f)
            }
        }
    }

    // ===================== 7. Ransel / tas =====================
    private fun drawBackpack(c: Canvas, p: Paint, pr: Profile, px: Float, py: Float, facing: Int) {
        if (pr.backpack == 0) return
        val front = facing > 0
        /** x kiri tas selebar [w] yang menempel di punggung. */
        fun backX(w: Float) = if (front) px - w + 4f else px + W - 4f
        // Tali bahu (semua kecuali tas selempang & tas pinggang)
        if (pr.backpack != 3 && pr.backpack != 5) {
            r(c, p, 0xFF3E2723.toInt(), if (front) px + 2f else px + W - 6f, py + 28f, 4f, 20f)
        }
        when (pr.backpack) {
            1 -> {                                                                // ransel kecil
                val col = 0xFF1E88E5.toInt(); val x = backX(10f)
                r(c, p, col, x, py + 32f, 10f, 18f); r(c, p, shade(col, 0.7f), x, py + 32f, 10f, 4f)
            }
            2 -> {                                                                // ransel petualang + matras
                val col = 0xFF6D4C41.toInt(); val x = backX(14f)
                r(c, p, col, x, py + 28f, 14f, 28f)
                r(c, p, 0xFF2E7D32.toInt(), x - 1f, py + 24f, 16f, 6f)
                r(c, p, shade(col, 0.7f), x + 2f, py + 44f, 10f, 8f)
            }
            3 -> {                                                                // tas selempang
                val strap = 0xFF795548.toInt()
                for (i in 0..5) r(c, p, strap, if (front) px + 30f - i * 5f else px + 4f + i * 5f, py + 30f + i * 5f, 6f, 4f)
                val x = backX(12f)
                r(c, p, 0xFF8D6E63.toInt(), x, py + 52f, 12f, 12f)
                r(c, p, 0xFF5D4037.toInt(), x, py + 52f, 12f, 4f)
            }
            4 -> {                                                                // tangki oksigen
                val x = backX(10f)
                r(c, p, 0xFF90A4AE.toInt(), x, py + 26f, 10f, 30f)
                r(c, p, 0xFF455A64.toInt(), x + 3f, py + 22f, 4f, 4f)
                r(c, p, 0xFFE53935.toInt(), x, py + 40f, 10f, 3f)
            }
            5 -> {                                                                // tas pinggang
                r(c, p, 0xFF4E342E.toInt(), px, py + 54f, W, 3f)
                r(c, p, 0xFFFF7043.toInt(), if (front) px + 24f else px + 4f, py + 52f, 12f, 8f)
            }
            6 -> {                                                                // ransel tambang + beliung
                val x = backX(14f)
                r(c, p, 0xFF5D4037.toInt(), x, py + 30f, 14f, 26f)
                r(c, p, 0xFF8D6E63.toInt(), x + 6f, py + 16f, 3f, 30f)
                r(c, p, 0xFF9E9E9E.toInt(), x - 2f, py + 16f, 18f, 4f)
            }
            7 -> {                                                                // ransel roket
                val x = backX(14f)
                r(c, p, 0xFF9E9E9E.toInt(), x, py + 30f, 14f, 24f)
                r(c, p, 0xFFE53935.toInt(), x, py + 28f, 14f, 3f)
                r(c, p, 0xFF424242.toInt(), x + 1f, py + 54f, 5f, 4f); r(c, p, 0xFF424242.toInt(), x + 8f, py + 54f, 5f, 4f)
                r(c, p, 0xFFFF9800.toInt(), x + 2f, py + 58f, 3f, 4f); r(c, p, 0xFFFF9800.toInt(), x + 9f, py + 58f, 3f, 4f)
            }
            8 -> {                                                                // keranjang rotan
                val x = backX(14f)
                r(c, p, 0xFFC8A165.toInt(), x, py + 30f, 14f, 22f)
                for (i in 0..2) r(c, p, 0xFF8D6E43.toInt(), x, py + 36f + i * 6f, 14f, 2f)
            }
        }
    }
}
