// app/src/test/java/com/oreodyssey/game/world/OreDistributionTest.kt
package com.oreodyssey.game.world

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Sebaran ore per kedalaman (kedalaman = baris tile di bawah permukaan kolom itu).
 * Mencetak tabel angka (lihat output tes) dan memastikan urutan kedalaman:
 * tembaga dangkal < kristal (gua dalam) < berlian (terdalam / dekat lava).
 */
class OreDistributionTest {

    private val seeds = longArrayOf(12345L, 987654321L, 20240611L)
    private val ores = intArrayOf(Tiles.COPPER, Tiles.COAL, Tiles.IRON, Tiles.GOLD, Tiles.CRYSTAL, Tiles.DIAMOND)
    private val names = arrayOf("Tembaga", "Batubara", "Besi", "Emas", "Kristal", "Berlian")

    private class Stat { var n = 0; var sumD = 0L; var minD = Int.MAX_VALUE; var nearLava = 0 }

    private fun measure(): Array<Stat> {
        val st = Array(ores.size) { Stat() }
        for (seed in seeds) {
            val w = WorldMap()
            w.generate(seed)
            for (x in 0 until w.width) {
                val s = w.surfaceY(x)
                for (y in 0 until w.height) {
                    val k = ores.indexOf(w.get(x, y).toInt())
                    if (k < 0) continue
                    val d = y - s
                    st[k].n++; st[k].sumD += d; st[k].minD = minOf(st[k].minD, d)
                    var lava = false
                    for (dx in -4..4) for (dy in -4..4) if (w.get(x + dx, y + dy).toInt() == Tiles.LAVA) lava = true
                    if (lava) st[k].nearLava++
                }
            }
        }
        println("Ore          jumlah/dunia  kedalaman-min  rata2  dekat-lava%")
        for (k in ores.indices) {
            val s = st[k]
            val avg = if (s.n > 0) s.sumD / s.n else 0
            println("%-12s %12d %14d %6d %11d".format(names[k], s.n / seeds.size,
                if (s.n > 0) s.minD else -1, avg, if (s.n > 0) s.nearLava * 100 / s.n else 0))
        }
        return st
    }

    @Test fun urutanKedalaman_tembaga_kristal_berlian() {
        val st = measure()
        val avg = { k: Int -> st[k].sumD.toDouble() / st[k].n }
        val copper = ores.indexOf(Tiles.COPPER); val crystal = ores.indexOf(Tiles.CRYSTAL)
        val diamond = ores.indexOf(Tiles.DIAMOND)
        assertTrue("tembaga ada", st[copper].n > 0)
        assertTrue("kristal ada", st[crystal].n > 0)
        assertTrue("berlian ada", st[diamond].n > 0)
        assertTrue("tembaga lebih dangkal dari kristal", avg(copper) < avg(crystal))
        assertTrue("kristal lebih dangkal dari berlian", avg(crystal) < avg(diamond))
        assertTrue("kristal hanya di gua dalam", st[crystal].minD >= WorldMap.CRYSTAL_MIN_DEPTH)
        
    }
}
