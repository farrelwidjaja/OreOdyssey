// app/src/main/java/com/oreodyssey/game/quest/ArenaRun.kt
package com.oreodyssey.game.quest

import com.oreodyssey.game.entities.MonsterType

/** Kejadian dari satu langkah ArenaRun (enum = tanpa alokasi per frame). */
enum class ArenaEvent { NONE, WAVE_START, SPAWN, WAVE_CLEARED, ARENA_CLEARED, EXIT }

/**
 * Pengatur gelombang musuh di arena stage (Kotlin murni, bisa diuji tanpa Android).
 * GameView memanggil update() tiap frame di dalam lock, lalu menangani event:
 *   WAVE_START    -> tampilkan "Gelombang x/n"
 *   SPAWN         -> munculkan satu musuh bertipe [spawnType]
 *   WAVE_CLEARED  -> gelombang bersih (misi SURVIVE +1), jeda sebelum gelombang berikutnya
 *   ARENA_CLEARED -> gelombang terakhir bersih (misi SURVIVE +1), lalu tunggu EXIT
 *   EXIT          -> kembalikan pemain ke dunia tambang
 */
class ArenaRun {

    companion object {
        const val PREP_TIME = 2.5f        // jeda sebelum gelombang pertama
        const val BREAK_TIME = 4f         // jeda antar gelombang
        const val SPAWN_INTERVAL = 0.7f   // jarak waktu antar musuh muncul
        const val EXIT_DELAY = 3f         // jeda setelah arena bersih sebelum kembali
    }

    private enum class Phase { IDLE, BREAK, SPAWNING, FIGHT, DONE }

    private var spec: ArenaSpec? = null
    private var phase = Phase.IDLE
    private var timer = 0f
    private var scoutsLeft = 0
    private var dronesLeft = 0

    /** Indeks gelombang aktif (0-based). */
    var waveIndex = 0; private set
    val waveCount: Int get() = spec?.waves?.size ?: 0
    val active: Boolean get() = phase != Phase.IDLE

    /** Tipe musuh untuk event SPAWN terakhir. */
    var spawnType = MonsterType.ALIEN_SCOUT; private set

    fun start(arena: ArenaSpec) {
        spec = arena
        waveIndex = 0
        phase = Phase.BREAK
        timer = PREP_TIME
    }

    fun stop() {
        spec = null
        phase = Phase.IDLE
    }

    /** @param aliveEnemies jumlah musuh arena yang masih hidup. */
    fun update(dt: Float, aliveEnemies: Int): ArenaEvent {
        val s = spec ?: return ArenaEvent.NONE
        when (phase) {
            Phase.IDLE -> return ArenaEvent.NONE
            Phase.BREAK -> {
                timer -= dt
                if (timer > 0f) return ArenaEvent.NONE
                val w = s.waves[waveIndex]
                scoutsLeft = w.scouts; dronesLeft = w.drones
                phase = Phase.SPAWNING
                timer = 0f
                return ArenaEvent.WAVE_START
            }
            Phase.SPAWNING -> {
                if (scoutsLeft + dronesLeft == 0) { phase = Phase.FIGHT; return ArenaEvent.NONE }
                timer -= dt
                if (timer > 0f) return ArenaEvent.NONE
                timer = SPAWN_INTERVAL
                // Selang-seling: drone muncul bergantian dengan scout selama keduanya masih ada
                spawnType = if (dronesLeft > 0 && (scoutsLeft == 0 || dronesLeft >= scoutsLeft))
                    MonsterType.DRONE else MonsterType.ALIEN_SCOUT
                if (spawnType == MonsterType.DRONE) dronesLeft-- else scoutsLeft--
                return ArenaEvent.SPAWN
            }
            Phase.FIGHT -> {
                if (aliveEnemies > 0) return ArenaEvent.NONE
                waveIndex++
                return if (waveIndex >= s.waves.size) {
                    phase = Phase.DONE; timer = EXIT_DELAY
                    ArenaEvent.ARENA_CLEARED
                } else {
                    phase = Phase.BREAK; timer = BREAK_TIME
                    ArenaEvent.WAVE_CLEARED
                }
            }
            Phase.DONE -> {
                timer -= dt
                if (timer > 0f) return ArenaEvent.NONE
                stop()
                return ArenaEvent.EXIT
            }
        }
    }
}
