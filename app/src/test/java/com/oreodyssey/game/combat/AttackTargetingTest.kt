package com.oreodyssey.game.combat

import com.oreodyssey.game.entities.Monster
import com.oreodyssey.game.entities.MonsterType
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class AttackTargetingTest {

    /** Monster dengan titik tengah di (cx, cy). */
    private fun at(cx: Float, cy: Float, type: MonsterType = MonsterType.SLIME) =
        Monster(type, cx - type.w / 2f, cy - type.h / 2f)

    @Test fun pilihTerdekatDiDepan_abaikanYangDiBelakang() {
        val behind = at(450f, 500f)          // 50 px di belakang (hadap kanan)
        val near = at(580f, 500f)
        val far = at(700f, 500f)
        val t = AttackTargeting.nearestInFront(listOf(far, behind, near), 500f, 500f, 1, 300f, 24f)
        assertSame(near, t)
    }

    @Test fun hadapKiri_memilihMusuhDiKiri() {
        val left = at(400f, 500f)
        val right = at(560f, 500f)
        assertSame(left, AttackTargeting.nearestInFront(listOf(right, left), 500f, 500f, -1, 300f, 24f))
    }

    @Test fun musuhMenempelDiBelakangBadan_tetapKena() {
        val hugging = at(485f, 500f)         // 15 px di belakang, masih dalam overlap 24
        assertSame(hugging, AttackTargeting.nearestInFront(listOf(hugging), 500f, 500f, 1, 300f, 24f))
    }

    @Test fun diLuarJangkauan_atauMati_tidakDitarget() {
        val far = at(900f, 500f)
        val dead = at(560f, 500f).also { it.hp = 0 }
        assertNull(AttackTargeting.nearestInFront(listOf(far, dead), 500f, 500f, 1, 300f, 24f))
    }
}
