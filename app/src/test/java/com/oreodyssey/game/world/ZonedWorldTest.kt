package com.oreodyssey.game.world

import com.oreodyssey.game.quest.Bosses
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Dunia berzona (layout v2): ukuran baru, area per kedalaman, arena boss & portal. */
class ZonedWorldTest {

    @Test fun ukuranDunia_2koma4KaliDuniaLama() {
        val w = WorldMap()
        val ratio = (w.width.toDouble() * w.height) / (720.0 * 200.0)
        assertTrue("rasio $ratio harus 2..3x", ratio in 2.0..3.0)
    }

    @Test fun limaArenaBoss_kosongBerlantai_diAreaYangBenar() {
        for (seed in longArrayOf(1L, 42L, 20240611L)) {
            val t0 = System.nanoTime()
            val w = WorldMap()
            w.generate(seed)
            println("seed $seed: generate ${(System.nanoTime() - t0) / 1_000_000} ms")
            assertEquals("seed $seed", 5, w.bossSites.size)
            for (s in w.bossSites) {
                for (x in s.left..s.right) {
                    assertTrue("lantai padat (boss ${s.boss}, x $x)", w.isSolid(x, s.floorY))
                    for (y in s.top until s.floorY) {
                        val t = w.get(x, y)
                        assertTrue("interior kosong (boss ${s.boss}, $x,$y = $t)", t == Tiles.AIR || t == Tiles.PORTAL)
                    }
                }
                if (s.boss in 1..3) {
                    val def = Bosses.get(s.boss)
                    val depth = s.floorY - w.surfaceY(s.cx)
                    assertEquals("arena boss ${s.boss} di area ${def.zone}", def.zone, Zones.at(depth - 1))
                    // Pintu di kedua sisi
                    assertFalse(w.isSolid(s.left - 1, s.floorY - 1)); assertFalse(w.isSolid(s.right + 1, s.floorY - 1))
                }
            }
            val fin = w.bossSites.first { it.boss == Bosses.FINAL }
            assertEquals(Tiles.PORTAL, w.get(fin.cx, fin.floorY - 1))
            assertEquals(Zone.CORE, Zones.at(fin.floorY - w.surfaceY(fin.cx)))
            // Arena permukaan rata dan tanpa pohon di atasnya
            val surf = w.bossSites.first { it.boss == 0 }
            for (x in surf.left..surf.right) {
                assertEquals(surf.floorY, w.surfaceY(x))
                for (y in 0 until surf.floorY) assertEquals(Tiles.AIR, w.get(x, y))
            }
        }
    }

    @Test fun posisiArena_samaSetelahLoad_duniaLamaTanpaArena() {
        val w = WorldMap()
        w.generate(777L)
        val bytes = java.io.ByteArrayOutputStream()
        java.io.DataOutputStream(bytes).use { w.write(it) }
        val loaded = WorldMap()
        assertTrue(loaded.read(java.io.DataInputStream(java.io.ByteArrayInputStream(bytes.toByteArray()))))
        assertFalse("tanpa info layout = dunia lama", loaded.hasBossSites)
        loaded.restoreLayout(WorldMap.LAYOUT_ZONED)
        assertEquals(w.bossSites.size, loaded.bossSites.size)
        for (i in w.bossSites.indices) {
            assertEquals(w.bossSites[i].cx, loaded.bossSites[i].cx)
            assertEquals(w.bossSites[i].floorY, loaded.bossSites[i].floorY)
        }
        val old = WorldMap(720, 200)
        old.restoreLayout(WorldMap.LAYOUT_OLD)
        assertFalse(old.hasBossSites)
    }

    @Test fun zonaBerurutanMenurutKedalaman() {
        assertEquals(Zone.SURFACE, Zones.at(0))
        assertEquals(Zone.STONE_CAVE, Zones.at(Zones.STONE_DEPTH))
        assertEquals(Zone.CRYSTAL_CAVE, Zones.at(Zones.CRYSTAL_DEPTH))
        assertEquals(Zone.CORE, Zones.at(Zones.CORE_DEPTH))
        val mult = Zones.list().map { it.monsterMult }
        assertEquals(mult.sorted(), mult)
    }
}
