// app/src/main/java/com/oreodyssey/game/combat/AttackTargeting.kt
package com.oreodyssey.game.combat

import com.oreodyssey.game.entities.Monster
import kotlin.math.abs

/**
 * Pencarian target untuk tombol SERANG (dan tombol keyboard J / X).
 * Target = monster hidup terdekat DI DEPAN pemain (searah [facing]) dalam jarak [range].
 * Monster yang menempel/menumpuk dengan badan pemain (selisih X <= [overlap]) tetap dihitung,
 * supaya musuh yang sudah menabrak tidak "lolos" karena berdiri sedikit di belakang titik tengah.
 * Tanpa alokasi: hanya membaca list yang sudah ada.
 */
object AttackTargeting {

    fun nearestInFront(
        monsters: List<Monster>, px: Float, py: Float, facing: Int, range: Float, overlap: Float
    ): Monster? {
        var best: Monster? = null
        var bestD2 = range * range
        for (i in monsters.indices) {
            val m = monsters[i]
            if (m.hp <= 0) continue
            val dx = m.centerX - px
            val dy = m.centerY - py
            if (dx * facing < -overlap) continue            // di belakang pemain
            if (abs(dy) > range) continue
            val d2 = dx * dx + dy * dy
            if (d2 <= bestD2) { bestD2 = d2; best = m }
        }
        return best
    }
}
