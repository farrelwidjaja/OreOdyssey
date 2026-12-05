// app/src/main/java/com/oreodyssey/game/quest/Stages.kt
package com.oreodyssey.game.quest

import com.oreodyssey.game.entities.Items
import com.oreodyssey.game.entities.MonsterType
import com.oreodyssey.game.world.Tiles

/** Jenis misi. Lihat GAME_DESIGN.md bagian 2.1. SURVIVE = bertahan N gelombang di arena (satu kali masuk). */
enum class MissionKind { MINE, KILL, CRAFT, DEPTH, SURVIVE }

/**
 * Satu misi dalam stage.
 * ids      = tile (MINE) atau item (CRAFT) yang dihitung; kosong = apa saja.
 * monsters = jenis monster (KILL) yang dihitung; kosong = apa saja.
 * amount   = target jumlah (DEPTH: kedalaman dalam tile di bawah permukaan).
 */
class Mission(
    val kind: MissionKind,
    val desc: String,
    val amount: Int,
    val exp: Int,
    val ids: Set<Int> = emptySet(),
    val monsters: Set<MonsterType> = emptySet()
)

/** Satu gelombang musuh di arena. */
class Wave(val scouts: Int, val drones: Int) {
    val total get() = scouts + drones
}

/**
 * Arena stage: peta kecil dengan seed tetap, terpisah dari dunia tambang (tidak disimpan).
 * Stage dengan arena dimainkan lewat tombol ARENA; stage tanpa arena dimainkan di dunia tambang.
 */
class ArenaSpec(val seed: Long, val waves: List<Wave>)

class Stage(
    val name: String,
    val intro: String,
    val clearExp: Int,
    val missions: List<Mission>,
    val arena: ArenaSpec? = null
)

/** Data stage bersifat data-driven: tambah stage cukup tambah entri di sini. */
object Stages {
    val list: List<Stage> = listOf(
        Stage(
            "Tanah Asing",
            "Pelajari cara bertahan hidup di dunia ini.",
            clearExp = 50,
            missions = listOf(
                Mission(MissionKind.MINE, "Gali tanah", 10, 20, ids = setOf(Tiles.DIRT, Tiles.GRASS, Tiles.SAND, Tiles.SNOW)),
                Mission(MissionKind.MINE, "Tebang kayu", 5, 20, ids = setOf(Tiles.WOOD)),
                Mission(MissionKind.CRAFT, "Buat Pedang Kayu", 1, 30, ids = setOf(Items.SWORD_WOOD)),
                Mission(MissionKind.KILL, "Kalahkan Slime", 3, 40, monsters = setOf(MonsterType.SLIME))
            )
        ),
        Stage(
            "Jejak di Bawah Tanah",
            "Sumber daya terbaik tersembunyi di kedalaman.",
            clearExp = 100,
            missions = listOf(
                Mission(MissionKind.DEPTH, "Turun ke kedalaman", 15, 40),
                Mission(MissionKind.MINE, "Tambang batu", 10, 30, ids = setOf(Tiles.STONE)),
                Mission(MissionKind.MINE, "Tambang bijih tembaga", 5, 50, ids = setOf(Tiles.COPPER)),
                Mission(MissionKind.CRAFT, "Buat Batang Tembaga", 2, 50, ids = setOf(Items.COPPER_BAR)),
                Mission(MissionKind.KILL, "Kalahkan monster apa saja", 5, 60),
                // Ditambah di akhir agar indeks misi pada save lama tidak bergeser
                Mission(MissionKind.KILL, "Kalahkan Laba-laba", 3, 40, monsters = setOf(MonsterType.SPIDER))
            )
        ),
        Stage(
            "Malam Para Penjaga",
            "Makhluk malam makin berani. Perkuat dirimu.",
            clearExp = 150,
            missions = listOf(
                Mission(MissionKind.KILL, "Kalahkan Zombie", 5, 80, monsters = setOf(MonsterType.ZOMBIE)),
                Mission(MissionKind.KILL, "Kalahkan Skeleton", 3, 80, monsters = setOf(MonsterType.SKELETON)),
                Mission(MissionKind.MINE, "Tambang bijih besi", 5, 80, ids = setOf(Tiles.IRON)),
                Mission(MissionKind.CRAFT, "Buat perisai apa saja", 1, 60, ids = setOf(
                    Items.SHIELD_WOOD, Items.SHIELD_STONE, Items.SHIELD_COPPER,
                    Items.SHIELD_IRON, Items.SHIELD_GOLD, Items.SHIELD_DIAMOND)),
                Mission(MissionKind.DEPTH, "Turun ke kedalaman", 40, 80),
                // Golem Batu hanya muncul di kedalaman > 35, jadi setelah misi kedalaman 40
                Mission(MissionKind.KILL, "Kalahkan Golem Batu", 1, 80, monsters = setOf(MonsterType.GOLEM))
            )
        ),
        Stage(
            "Pengintai dari Langit",
            "Pengintai alien mendarat di dekat sini. Tekan tombol ARENA untuk menghadang mereka.",
            clearExp = 200,
            missions = listOf(
                Mission(MissionKind.SURVIVE, "Bertahan dari gelombang alien", 3, 150),
                Mission(MissionKind.KILL, "Kalahkan Drone Alien", 5, 100, monsters = setOf(MonsterType.DRONE))
            ),
            arena = ArenaSpec(
                seed = 4004L,
                waves = listOf(Wave(scouts = 3, drones = 0), Wave(scouts = 3, drones = 2), Wave(scouts = 4, drones = 3))
            )
        )
        // Stage 5-7 (alien elite & Komandan Alien) menyusul di Fase 5.
    )
}
