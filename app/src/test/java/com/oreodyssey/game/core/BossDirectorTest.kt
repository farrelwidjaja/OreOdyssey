package com.oreodyssey.game.core

import com.oreodyssey.game.entities.GameObject
import com.oreodyssey.game.entities.Monster
import com.oreodyssey.game.quest.Bosses
import com.oreodyssey.game.world.TILE_SIZE
import com.oreodyssey.game.world.WorldMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BossDirectorTest {

    private val world = WorldMap().apply { generate(42L) }
    private fun playerAt(site: Int): GameObject {
        val s = world.bossSites.first { it.boss == site }
        return GameObject((s.left + 1) * TILE_SIZE, (s.floorY - 2) * TILE_SIZE, 40f, 88f)
    }

    @Test fun masukArena_bossMuncul_sekali() {
        val d = BossDirector(); val ms = ArrayList<Monster>()
        val p = playerAt(0)
        assertEquals(BossEvent.SPAWNED, d.update(0.016f, world, p, ms, 0))
        assertEquals(BossEvent.NONE, d.update(0.016f, world, p, ms, 0))
        assertEquals(1, ms.size)
        assertEquals(Bosses.get(0).type, ms[0].type)
    }

    @Test fun bossMati_tidakMunculLagiDiFrameBerikutnya() {
        val d = BossDirector(); val ms = ArrayList<Monster>()
        val p = playerAt(0)
        d.update(0.016f, world, p, ms, 0)
        d.active!!.hp = 0                                   // mati, bit boss belum di-set
        assertEquals(BossEvent.NONE, d.update(0.016f, world, p, ms, 0))
        assertNull(d.active)
        assertEquals(1, ms.size)
        ms.clear()                                          // GameView membuang boss & set bit
        assertEquals(BossEvent.NONE, d.update(0.016f, world, p, ms, 0b1))
        assertTrue(ms.isEmpty())
    }

    @Test fun portalTersegel_sampaiEmpatBossAreaKalah() {
        val d = BossDirector(); val ms = ArrayList<Monster>()
        val p = playerAt(Bosses.FINAL)
        assertEquals(BossEvent.SEALED, d.update(0.016f, world, p, ms, 0b0111))
        assertTrue(ms.isEmpty())
        assertEquals(BossEvent.SPAWNED, d.update(0.016f, world, p, ms, 0b1111))
        assertEquals(Bosses.get(Bosses.FINAL).type, ms[0].type)
    }
}
