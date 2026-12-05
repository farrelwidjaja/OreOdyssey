package com.oreodyssey.game.quest

import com.oreodyssey.game.entities.Items
import com.oreodyssey.game.entities.MonsterType
import com.oreodyssey.game.world.Tiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressTest {

    @Test
    fun stage1_fullRun_levelsUpAndAdvancesStage() {
        val p = Progress()
        assertNull("misi pertama = MINE, kill tidak dihitung", p.onKill(MonsterType.SLIME))
        repeat(9) { assertEquals(emptyList<String>(), p.onMine(Tiles.DIRT)) }
        val done = p.onMine(Tiles.GRASS)!!
        assertTrue(done.first().startsWith("Misi selesai"))
        assertEquals(1, p.mission); assertEquals(0, p.count)

        repeat(5) { p.onMine(Tiles.WOOD) }
        p.onCraft(Items.SWORD_WOOD, 1)
        repeat(3) { p.onKill(MonsterType.SLIME) }

        // 20+20+30+40 + bonus 50 = 160 EXP -> Lv1->2 (100) = Lv 2, sisa 60 (Lv2->3 butuh 283)
        assertEquals(1, p.stage)
        assertEquals(2, p.level)
        assertEquals(60, p.exp)
    }

    @Test
    fun expCurve_matchesBalanceSkill() {
        assertEquals(100, Progress.expToNext(1))
        assertEquals(283, Progress.expToNext(2))
        assertEquals(520, Progress.expToNext(3))
        assertEquals(800, Progress.expToNext(4))
    }

    @Test
    fun depthMission_onlyCountsDeeper() {
        val p = Progress()
        p.restore(intArrayOf(1, 0, 1, 0, 0))           // Stage 2, misi DEPTH 15
        assertNull(p.onDepth(-3))
        assertEquals(emptyList<String>(), p.onDepth(8))
        assertNull(p.onDepth(5))
        assertTrue(p.onDepth(20)!!.isNotEmpty())
        assertEquals(1, p.mission)
    }

    @Test
    fun stage4_survive_countsWaves_andResetsOnFail() {
        val p = Progress()
        p.restore(intArrayOf(4, 0, 3, 0, 0))           // Stage 4 (indeks 3), misi SURVIVE
        assertTrue(p.stageDef!!.arena != null)
        assertNull("kill tidak dihitung saat misi SURVIVE", p.onKill(MonsterType.DRONE))
        assertEquals(emptyList<String>(), p.onWaveCleared())
        assertEquals(1, p.count)
        assertTrue(p.onArenaFailed())                   // kalah -> gelombang diulang
        assertEquals(0, p.count)
        repeat(2) { p.onWaveCleared() }
        assertTrue(p.onWaveCleared()!!.first().startsWith("Misi selesai"))
        assertEquals(1, p.mission)                      // lanjut: kalahkan drone
        assertNull(p.onKill(MonsterType.ALIEN_SCOUT))
        assertFalse(p.onArenaFailed())                  // misi KILL tidak di-reset saat kalah
        repeat(4) { p.onKill(MonsterType.DRONE) }
        assertTrue(p.onKill(MonsterType.DRONE)!!.any { it.startsWith("STAGE 4 SELESAI") })
        assertTrue(p.allStagesDone)
    }

    @Test
    fun oldSaveWithAllStagesDone_opensStage4() {
        val p = Progress()
        p.restore(intArrayOf(4, 100, 3, 0, 0))          // save lama: stage = 3 = "semua selesai" (3 stage)
        assertEquals("Pengintai dari Langit", p.stageDef!!.name)
        assertEquals(0, p.mission)
    }

    @Test
    fun restore_clampsBadData() {
        val p = Progress()
        p.restore(intArrayOf(999, -5, 99, 99, 99))
        assertEquals(Progress.MAX_LEVEL, p.level)
        assertTrue(p.allStagesDone)
        assertNull(p.onMine(Tiles.DIRT))
        p.restore(intArrayOf(1))                       // data rusak -> reset
        assertEquals(0, p.stage)
    }

}
