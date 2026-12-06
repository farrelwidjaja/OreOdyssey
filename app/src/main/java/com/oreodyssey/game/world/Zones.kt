// app/src/main/java/com/oreodyssey/game/world/Zones.kt
package com.oreodyssey.game.world

/**
 * Jenis peta / area dunia tambang, ditentukan oleh kedalaman (baris di bawah permukaan kolom).
 * Tiap area punya satu boss alien (lihat quest/Bosses.kt) dan pengali kekuatan monster biasa.
 *
 *   Permukaan     kedalaman  0..11   hutan / gurun / tundra
 *   Gua Batu      kedalaman 12..89   gua batu + gua jamur, tembaga/batubara/besi
 *   Gua Kristal   kedalaman 90..169  kristal, emas, berlian langka
 *   Zona Inti     kedalaman 170+     gua lava, berlian dekat dasar, portal pulang
 */
enum class Zone(
    val title: String,
    val startDepth: Int,
    /** Pengali HP & damage monster biasa yang muncul di area ini (skill progression-balance: ±25-35% per tahap). */
    val monsterMult: Float,
    /** Warna label area di layar PETA. */
    val mapColor: Int
) {
    SURFACE("Permukaan", 0, 1.0f, 0xFF9CCC65.toInt()),
    STONE_CAVE("Gua Batu", Zones.STONE_DEPTH, 1.0f, 0xFFB0BEC5.toInt()),
    CRYSTAL_CAVE("Gua Kristal", Zones.CRYSTAL_DEPTH, 1.35f, 0xFFCE93D8.toInt()),
    CORE("Zona Inti Lava", Zones.CORE_DEPTH, 1.75f, 0xFFFF8A65.toInt())
}

object Zones {
    const val STONE_DEPTH = 12
    const val CRYSTAL_DEPTH = 90
    const val CORE_DEPTH = 170

    private val all = Zone.values()

    fun at(depth: Int): Zone = when {
        depth >= CORE_DEPTH -> Zone.CORE
        depth >= CRYSTAL_DEPTH -> Zone.CRYSTAL_CAVE
        depth >= STONE_DEPTH -> Zone.STONE_CAVE
        else -> Zone.SURFACE
    }

    fun list(): Array<Zone> = all
}
