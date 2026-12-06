// app/src/main/java/com/oreodyssey/game/core/BossDirector.kt
package com.oreodyssey.game.core

import com.oreodyssey.game.entities.GameObject
import com.oreodyssey.game.entities.Monster
import com.oreodyssey.game.quest.Bosses
import com.oreodyssey.game.world.BossSite
import com.oreodyssey.game.world.TILE_SIZE
import com.oreodyssey.game.world.WorldMap

/** Kejadian dari BossDirector (enum = tanpa alokasi per frame). */
enum class BossEvent { NONE, SPAWNED, SEALED }

/**
 * Memunculkan boss saat pemain masuk arena area yang boss-nya belum kalah.
 * Boss terakhir (Komandan) hanya muncul bila keempat boss area sudah kalah; sebelum itu
 * event SEALED (portal tersegel) dikirim sesekali. Dipanggil GameView tiap frame di dalam lock.
 */
class BossDirector {

    companion object {
        private const val SEALED_MSG_COOLDOWN = 10f
    }

    /** Boss yang sedang bertarung (null = tidak ada). */
    var active: Monster? = null; private set
    /** Arena dari event SPAWNED / SEALED terakhir. */
    var lastSite: BossSite? = null; private set
    private var sealedCd = 0f

    fun reset() { active = null; lastSite = null; sealedCd = 0f }

    fun update(dt: Float, world: WorldMap, player: GameObject, monsters: ArrayList<Monster>, bossMask: Int): BossEvent {
        sealedCd -= dt
        val cur = active
        // Boss hilang dari daftar (mati, atau dibuang karena pemain pergi jauh) -> arena bisa memicu lagi
        if (cur != null) {
            if (cur.hp > 0 && monsters.contains(cur)) return BossEvent.NONE
            // Boss baru mati/hilang: jangan memicu spawn di frame yang sama, karena bit boss di
            // Progress baru di-set saat GameView memproses kematian (setelah update ini)
            active = null
            return BossEvent.NONE
        }
        if (!world.hasBossSites) return BossEvent.NONE

        val ptx = (player.centerX / TILE_SIZE).toInt()
        val pty = (player.centerY / TILE_SIZE).toInt()
        val sites = world.bossSites
        for (i in sites.indices) {
            val s = sites[i]
            if (!s.contains(ptx, pty) || Bosses.isDefeated(bossMask, s.boss)) continue
            if (s.boss == Bosses.FINAL && !Bosses.finalUnlocked(bossMask)) {
                if (sealedCd > 0f) return BossEvent.NONE
                sealedCd = SEALED_MSG_COOLDOWN
                lastSite = s
                return BossEvent.SEALED
            }
            val def = Bosses.get(s.boss)
            val type = def.type
            // Muncul di sisi arena yang berlawanan dengan pemain
            val spawnTx = if (ptx < s.cx) s.right - 2 else s.left + 2
            val y = if (type.flies) (s.floorY - 5) * TILE_SIZE else s.floorY * TILE_SIZE - type.h - 1f
            val m = Monster(type, spawnTx * TILE_SIZE + (TILE_SIZE - type.w) / 2f, y)
            m.homeX = (s.cx + 0.5f) * TILE_SIZE
            m.leash = s.halfW * TILE_SIZE
            monsters.add(m)
            active = m
            lastSite = s
            return BossEvent.SPAWNED
        }
        return BossEvent.NONE
    }
}
