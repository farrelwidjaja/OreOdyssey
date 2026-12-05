// app/src/test/java/com/oreodyssey/game/entities/ItemsLadderTest.kt
package com.oreodyssey.game.entities

import com.oreodyssey.game.ui.ItemIcons
import com.oreodyssey.game.world.Tiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemsLadderTest {

    /** ID lama beredar di save pemain: tidak boleh berubah. */
    @Test fun idLama_tidakBerubah() {
        assertEquals(20, Items.COPPER_BAR); assertEquals(23, Items.ARROW)
        assertEquals(30, Items.SWORD_WOOD); assertEquals(32, Items.SWORD_COPPER)
        assertEquals(33, Items.SWORD_IRON); assertEquals(35, Items.SWORD_DIAMOND)
        assertEquals(40, Items.BOW); assertEquals(50, Items.SHIELD_WOOD); assertEquals(55, Items.SHIELD_DIAMOND)
    }

    @Test fun idBaru_unik_danTidakBentrokDenganTile() {
        val tileIds = (0..19).toSet() + setOf(Tiles.LAVA, Tiles.CRYSTAL, Tiles.MOSS_STONE)
        val newIds = listOf(Items.SWORD_CRYSTAL, Items.STAFF_CRYSTAL, Items.SHIELD_CRYSTAL,
            Items.HELM_WOOD, Items.HELM_COPPER, Items.HELM_IRON, Items.HELM_CRYSTAL, Items.HELM_DIAMOND,
            Items.ARMOR_WOOD, Items.ARMOR_COPPER, Items.ARMOR_IRON, Items.ARMOR_CRYSTAL, Items.ARMOR_DIAMOND)
        assertEquals(newIds.size, newIds.toSet().size)
        for (id in newIds) {
            assertTrue("ID $id bentrok dengan tile", id !in tileIds)
            assertNotEquals("ID $id belum terdaftar", "?", Items.info(id).name)
            assertTrue("ID $id muat di save (byte tile tidak dipakai)", id in 1..127)
        }
    }

    private fun assertLadder(label: String, values: List<Int>, minStep: Double, maxStep: Double) {
        for (i in 1 until values.size) {
            val step = values[i].toDouble() / values[i - 1] - 1.0
            assertTrue("$label naik ${"%.0f".format(step * 100)}% (${values[i - 1]} -> ${values[i]})",
                step in minStep..maxStep)
        }
    }

    /** Tangga utama kayu < tembaga < besi < kristal < berlian. */
    @Test fun tanggaKekuatan_kayu_tembaga_besi_kristal_berlian() {
        val sword = listOf(Items.SWORD_WOOD, Items.SWORD_COPPER, Items.SWORD_IRON, Items.SWORD_CRYSTAL, Items.SWORD_DIAMOND)
            .map { Items.info(it).damage }
        for (i in 1 until sword.size) assertTrue("pedang $sword", sword[i] > sword[i - 1])
        // Tingkat baru (kristal) di antara emas & berlian: +15..20%
        assertLadder("pedang emas-kristal-berlian",
            listOf(Items.SWORD_GOLD, Items.SWORD_CRYSTAL, Items.SWORD_DIAMOND).map { Items.info(it).damage }, 0.15, 0.20)

        val helm = listOf(Items.HELM_WOOD, Items.HELM_COPPER, Items.HELM_IRON, Items.HELM_CRYSTAL, Items.HELM_DIAMOND)
            .map { Items.info(it).armorHp }
        val chest = listOf(Items.ARMOR_WOOD, Items.ARMOR_COPPER, Items.ARMOR_IRON, Items.ARMOR_CRYSTAL, Items.ARMOR_DIAMOND)
            .map { Items.info(it).armorHp }
        assertLadder("helm", helm, 0.15, 0.22)
        assertLadder("zirah", chest, 0.15, 0.22)

        val shield = listOf(Items.SHIELD_WOOD, Items.SHIELD_COPPER, Items.SHIELD_IRON, Items.SHIELD_CRYSTAL, Items.SHIELD_DIAMOND)
            .map { Items.info(it).shield }
        for (i in 1 until shield.size) assertTrue("perisai $shield", shield[i] > shield[i - 1])
    }

    @Test fun semuaPerlengkapanBaru_bisaDicraft() {
        val craftable = Items.recipes.map { it.result }.toSet()
        for (id in listOf(Items.SWORD_CRYSTAL, Items.STAFF_CRYSTAL, Items.SHIELD_CRYSTAL, Items.BOW, Items.ARROW,
                Items.HELM_WOOD, Items.HELM_DIAMOND, Items.ARMOR_WOOD, Items.ARMOR_DIAMOND)) {
            assertTrue("${Items.info(id).name} tidak punya resep", id in craftable)
        }
        val arrow = Items.recipes.first { it.result == Items.ARROW }
        assertEquals(setOf(Items.WOOD, Items.STONE), arrow.needs.map { it.first }.toSet())
    }

    @Test fun craftArmor_lewatInventory_jalur_satuPintu() {
        val inv = Inventory()
        inv.add(Items.WOOD, 16)
        val helm = Items.recipes.first { it.result == Items.HELM_WOOD }
        val chest = Items.recipes.first { it.result == Items.ARMOR_WOOD }
        assertTrue(inv.craft(helm)); assertTrue(inv.craft(chest))
        assertEquals(1, inv.count(Items.HELM_WOOD)); assertEquals(1, inv.count(Items.ARMOR_WOOD))
        assertEquals(0, inv.count(Items.WOOD))
    }

    @Test fun ikonPerlengkapan_12x12() {
        for (id in listOf(Items.SWORD_CRYSTAL, Items.STAFF_CRYSTAL, Items.SHIELD_CRYSTAL, Items.HELM_IRON,
                Items.ARMOR_IRON, Items.BOW, Items.ARROW, Items.SWORD_WOOD)) {
            val p = ItemIcons.patternFor(id)
            assertNotNull("ikon ${Items.info(id).name}", p)
            assertEquals(ItemIcons.GRID, p!!.size)
            for (row in p) assertEquals("baris '$row'", ItemIcons.GRID, row.length)
        }
        assertEquals(null, ItemIcons.patternFor(Items.STONE))     // blok tetap gaya kotak warna
    }
}
