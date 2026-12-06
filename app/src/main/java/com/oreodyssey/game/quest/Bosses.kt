// app/src/main/java/com/oreodyssey/game/quest/Bosses.kt
package com.oreodyssey.game.quest

import com.oreodyssey.game.entities.MonsterType
import com.oreodyssey.game.world.Zone

/**
 * Satu boss alien. [index] = bit di Progress.bossMask & indeks arena di WorldMap.bossSites.
 * Level = label kekuatan di HUD/peta; angka HP & damage ada di [MonsterType].
 */
class BossDef(
    val index: Int,
    val type: MonsterType,
    val title: String,
    val level: Int,
    val zone: Zone,
    val exp: Int,
    /** Warna penanda di peta & bar HP boss. */
    val color: Int
) {
    /** Teks siap pakai (dibuat sekali, tidak dialokasi ulang tiap frame). */
    val mapLabel = "${type.displayName}  Lv $level"
    val barLabel = "$title  —  Lv $level"
}

/**
 * Boss tiap area + boss terakhir. Level naik mengikuti urutan & kedalaman area.
 * Lihat GAME_DESIGN.md bagian 2.6 dan skill progression-balance.
 */
object Bosses {
    const val FINAL = 4
    /** Semua boss area (0..3) sudah kalah = Komandan Alien muncul di portal. */
    const val ALL_AREA_MASK = 0b1111

    val list: List<BossDef> = listOf(
        BossDef(0, MonsterType.BOSS_ZORGATH, "Zorgath, Pemburu Kawah", 3, Zone.SURFACE, 100, 0xFF8BC34A.toInt()),
        BossDef(1, MonsterType.BOSS_KRELL, "Krell, Penggali Baja", 5, Zone.STONE_CAVE, 250, 0xFF90A4AE.toInt()),
        BossDef(2, MonsterType.BOSS_VYREX, "Vyrex, Ratu Kristal", 7, Zone.CRYSTAL_CAVE, 500, 0xFFCE93D8.toInt()),
        BossDef(3, MonsterType.BOSS_MAGMOR, "Magmor, Titan Lava", 9, Zone.CORE, 800, 0xFFFF7043.toInt()),
        BossDef(FINAL, MonsterType.BOSS_COMMANDER, "Komandan Xal'Vorr, Penjaga Portal", 12, Zone.CORE, 1500, 0xFFFF1744.toInt())
    )

    fun get(i: Int): BossDef = list[i.coerceIn(0, list.size - 1)]

    fun areaBossesDefeated(mask: Int): Int = Integer.bitCount(mask and ALL_AREA_MASK)
    fun finalUnlocked(mask: Int): Boolean = (mask and ALL_AREA_MASK) == ALL_AREA_MASK
    fun isDefeated(mask: Int, i: Int): Boolean = mask and (1 shl i) != 0
}
