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
        // Misi puncak Stage 1 = boss Permukaan; stage belum selesai sebelum boss kalah
        assertEquals(0, p.stage)
        assertEquals(MissionKind.BOSS, p.missionDef!!.kind)
        assertNull("boss lain tidak menyelesaikan misi", p.onKill(MonsterType.BOSS_KRELL))
        val msgs = p.onBossDefeated(0)
        assertTrue(msgs.any { it.startsWith("STAGE 1 SELESAI") })

        // 20+20+30+40 + boss 100 + bonus 50 = 260 EXP -> Lv 2 (100), sisa 160 (Lv2->3 butuh 283)
        assertEquals(1, p.stage)
        assertEquals(2, p.level)
        assertEquals(160, p.exp)
        assertEquals(0b1, p.bossMask)
    }

    @Test
    fun attackScalesWithLevel() {
        assertEquals(100, Progress.attackPercent(1))
        assertEquals(136, Progress.attackPercent(10))
        assertEquals(10, Progress.scaleDamage(10, 1))
        assertEquals(14, Progress.scaleDamage(10, 10))     // 10 x 1.36 = 13.6 -> 14
        assertEquals(57, Progress.scaleDamage(42, 10))     // pedang berlian Lv10
    }

    @Test
    fun bossOutsideActiveMission_givesBonusExp_andFinalNeedsAllAreaBosses() {
        val p = Progress()
        p.restore(intArrayOf(5, 0, 4, 0, 0))            // save lama di Stage 5 tanpa data boss
        assertEquals(0, p.bossMask)
        val msgs = p.onBossDefeated(0)                    // boss Permukaan dikalahkan belakangan
        assertTrue(msgs.first().startsWith("Bonus boss"))
        assertEquals(4, p.stage)                          // misi stage aktif tidak berubah
        assertFalse(Bosses.finalUnlocked(p.bossMask))
        listOf(1, 2, 3).forEach { p.onBossDefeated(it) }
        assertTrue(Bosses.finalUnlocked(p.bossMask))
        assertFalse(p.finished)
        p.onBossDefeated(Bosses.FINAL)
        assertTrue(p.finished)
    }

    @Test
    fun finalStageHud_showsLockUntilAreaBossesDone() {
        val p = Progress()
        p.restore(intArrayOf(9, 0, Stages.list.size - 1, 0, 0, 0b0011))
        assertTrue(p.hud().missionText.contains("(2/4)"))
        p.restore(intArrayOf(9, 0, Stages.list.size - 1, 0, 0, 0b1111))
        assertFalse(p.hud().missionText.contains("/4)"))
        val done = p.onBossDefeated(Bosses.FINAL)
        assertTrue(done.any { it.startsWith("STAGE ${Stages.list.size} SELESAI") })
        assertTrue(p.allStagesDone)
        assertTrue(p.hud().missionText.contains("TAMAT"))
    }

    @Test
    fun snapshot_keepsBossMask_andOldSaveHasNone() {
        val p = Progress()
        p.restore(intArrayOf(3, 10, 2, 1, 0, 0b101))
        assertEquals(0b101, p.snapshot()[5])
        p.restore(intArrayOf(3, 10, 2, 1, 0))             // save v3 (5 nilai)
        assertEquals(0, p.bossMask)
    }

    @Test
    fun bossLevelsRiseWithAreaDepth() {
        val lv = Bosses.list.map { it.level }
        assertEquals(lv.sorted(), lv)
        assertEquals(lv.max(), Bosses.get(Bosses.FINAL).level)
        // Boss terakhir = puncak: HP & damage tertinggi dari semua musuh
        val commander = Bosses.get(Bosses.FINAL).type
        for (t in MonsterType.values()) if (t != commander) {
            assertTrue("${t.name} HP", t.hp < commander.hp)
            assertTrue("${t.name} dmg", t.dmg < commander.dmg)
        }
        // Monster biasa terkuat di Zona Inti (Golem x1,75) tetap di bawah Komandan
        assertTrue(MonsterType.GOLEM.dmg * 1.75f < commander.dmg)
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
        assertEquals("Sarang Kristal", p.stageDef!!.name)   // stage 5 (area Gua Kristal) terbuka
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
