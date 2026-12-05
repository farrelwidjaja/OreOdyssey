package com.oreodyssey.game.quest

import com.oreodyssey.game.entities.MonsterType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArenaRunTest {

    private val spec = ArenaSpec(seed = 1L, waves = listOf(Wave(2, 0), Wave(1, 2)))

    /** Jalankan run sampai event tertentu; simulasikan musuh hidup lewat [alive]. */
    private fun stepUntil(run: ArenaRun, target: ArenaEvent, alive: () -> Int, onSpawn: (MonsterType) -> Unit = {}): Int {
        var steps = 0
        while (steps < 10_000) {
            val e = run.update(0.1f, alive())
            if (e == ArenaEvent.SPAWN) onSpawn(run.spawnType)
            steps++
            if (e == target) return steps
        }
        throw AssertionError("Event $target tidak pernah terjadi")
    }

    @Test
    fun fullRun_spawnsEveryWaveAndExits() {
        val run = ArenaRun()
        run.start(spec)
        assertTrue(run.active)
        var alive = 0
        val spawned = ArrayList<MonsterType>()

        // Gelombang 1: 2 scout
        stepUntil(run, ArenaEvent.WAVE_START, { alive })
        assertEquals(0, run.waveIndex)
        repeat(2) { stepUntil(run, ArenaEvent.SPAWN, { alive }) { spawned.add(it); alive++ } }
        assertEquals(listOf(MonsterType.ALIEN_SCOUT, MonsterType.ALIEN_SCOUT), spawned)
        // Selama musuh masih hidup, gelombang tidak selesai
        repeat(50) { assertEquals(ArenaEvent.NONE, run.update(0.1f, alive)) }
        alive = 0
        stepUntil(run, ArenaEvent.WAVE_CLEARED, { alive })

        // Gelombang 2: 1 scout + 2 drone
        spawned.clear()
        stepUntil(run, ArenaEvent.WAVE_START, { alive })
        assertEquals(1, run.waveIndex)
        repeat(3) { stepUntil(run, ArenaEvent.SPAWN, { alive }) { spawned.add(it); alive++ } }
        assertEquals(1, spawned.count { it == MonsterType.ALIEN_SCOUT })
        assertEquals(2, spawned.count { it == MonsterType.DRONE })
        alive = 0
        stepUntil(run, ArenaEvent.ARENA_CLEARED, { alive })
        stepUntil(run, ArenaEvent.EXIT, { alive })
        assertFalse(run.active)
        assertEquals(ArenaEvent.NONE, run.update(1f, 0))
    }

    @Test
    fun stop_resetsRun() {
        val run = ArenaRun()
        run.start(spec)
        run.stop()
        assertFalse(run.active)
        assertEquals(ArenaEvent.NONE, run.update(10f, 0))
    }
}
