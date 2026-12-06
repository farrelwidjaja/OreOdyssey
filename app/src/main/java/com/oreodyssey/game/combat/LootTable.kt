// app/src/main/java/com/oreodyssey/game/combat/LootTable.kt
package com.oreodyssey.game.combat

import com.oreodyssey.game.entities.Inventory
import com.oreodyssey.game.entities.Items
import com.oreodyssey.game.entities.Monster
import com.oreodyssey.game.entities.MonsterType
import kotlin.random.Random

/**
 * Pengatur reward drop item & koin saat monster berhasil dikalahkan.
 * Logika sederhana, rapi, dan mudah disesuaikan untuk balancing game.
 */
object LootTable {

    /** [onFull] dipanggil untuk hadiah boss yang tidak muat di tas (agar pemain diberi tahu). */
    fun dropRewards(monster: Monster, inventory: Inventory, onFull: (Int) -> Unit = {}, addCoins: (Int) -> Unit) {
        val rnd = Random.Default
        fun chance(p: Float) = rnd.nextFloat() < p
        fun give(id: Int, n: Int = 1) { if (!inventory.add(id, n)) onFull(id) }

        // Reward koin berdasarkan jenis monster
        val coinsEarned = when (monster.type) {
            MonsterType.SLIME -> 3
            MonsterType.BAT -> 4
            MonsterType.ZOMBIE -> 6
            MonsterType.SPIDER -> 8
            MonsterType.SKELETON -> 10
            MonsterType.GOLEM -> 25
            MonsterType.ALIEN_SCOUT -> 12
            MonsterType.DRONE -> 10
            MonsterType.BOSS_ZORGATH -> 60
            MonsterType.BOSS_KRELL -> 150
            MonsterType.BOSS_VYREX -> 300
            MonsterType.BOSS_MAGMOR -> 500
            MonsterType.BOSS_COMMANDER -> 1000
        }
        addCoins(coinsEarned)

        // Drop item
        when (monster.type) {
            MonsterType.SLIME -> {
                if (chance(0.6f)) inventory.add(Items.GEL, 1 + rnd.nextInt(2))
                if (chance(0.04f)) inventory.add(Items.GOLD_ORE)
            }
            MonsterType.BAT -> {
                if (chance(0.4f)) inventory.add(Items.COAL)
                if (chance(0.02f)) inventory.add(Items.DIAMOND)
            }
            MonsterType.ZOMBIE -> {
                if (chance(0.5f)) inventory.add(Items.COAL)
                if (chance(0.1f)) inventory.add(Items.IRON_ORE)
                if (chance(0.03f)) inventory.add(Items.GOLD_ORE)
            }
            MonsterType.SKELETON -> {
                if (chance(0.6f)) inventory.add(Items.ARROW, 2 + rnd.nextInt(3))
                if (chance(0.12f)) inventory.add(Items.IRON_ORE)
                if (chance(0.04f)) inventory.add(Items.GOLD_ORE)
            }
            MonsterType.SPIDER -> {
                if (chance(0.7f)) inventory.add(Items.GEL, 1 + rnd.nextInt(3))
                if (chance(0.15f)) inventory.add(Items.POTION)
            }
            MonsterType.GOLEM -> {
                inventory.add(Items.STONE, 3 + rnd.nextInt(3))
                if (chance(0.5f)) inventory.add(Items.IRON_ORE, 1 + rnd.nextInt(2))
                if (chance(0.25f)) inventory.add(Items.GOLD_ORE)
                if (chance(0.08f)) inventory.add(Items.DIAMOND)
            }
            // Alien: drop ±20-30% berupa material (sesuai skill progression-balance)
            MonsterType.ALIEN_SCOUT -> {
                if (chance(0.25f)) inventory.add(Items.IRON_ORE, 1 + rnd.nextInt(2))
                if (chance(0.08f)) inventory.add(Items.POTION)
            }
            MonsterType.DRONE -> {
                if (chance(0.25f)) inventory.add(Items.COPPER_ORE, 1 + rnd.nextInt(2))
                if (chance(0.05f)) inventory.add(Items.GOLD_ORE)
            }
            // Boss: hadiah pasti (100%). Gear bagus satu tingkat di atas area itu, tetapi
            // gear TERBAIK (berlian) tetap harus di-craft: boss hanya memberi sebagian bahannya.
            MonsterType.BOSS_ZORGATH -> {
                give(Items.SWORD_STONE)
                give(Items.POTION, 2)
            }
            MonsterType.BOSS_KRELL -> {
                give(Items.SWORD_IRON)
                give(Items.SHIELD_COPPER)
                give(Items.IRON_ORE, 6)
            }
            MonsterType.BOSS_VYREX -> {
                give(Items.SWORD_GOLD)
                give(Items.HELM_CRYSTAL)
                give(Items.CRYSTAL, 8)
                give(Items.POTION, 3)
            }
            MonsterType.BOSS_MAGMOR -> {
                give(Items.SHIELD_CRYSTAL)
                give(Items.ARMOR_CRYSTAL)
                give(Items.DIAMOND, 2)
                give(Items.POTION, 3)
            }
            MonsterType.BOSS_COMMANDER -> {
                give(Items.DIAMOND, 5)
                give(Items.POTION, 5)
            }
        }
    }
}
