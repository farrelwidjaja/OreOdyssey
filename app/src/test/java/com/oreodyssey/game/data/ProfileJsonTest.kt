package com.oreodyssey.game.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Format profil v2 + migrasi dari profil v1 (sebelum kustomisasi lengkap). */
class ProfileJsonTest {

    private fun v1(female: Boolean) = JSONObject(
        """{"nick":"axel","female":$female,"hs":2,"hc":2,"sh":9,"pa":1,"sk":1}"""
    )

    @Test fun profilV1Cowok_dapatNilaiBawaanDanCelanaPanjang() {
        val p = ProfileJson.fromJson(v1(false))!!
        assertEquals("axel", p.nick)
        assertEquals(2, p.hairStyle); assertEquals(9, p.shirt); assertEquals(1, p.pants)
        assertEquals(100, p.coins)
        assertEquals(Palettes.PANTS_LONG, p.pantsStyle)
        assertEquals(0, p.eyes); assertEquals(0, p.shirtStyle); assertEquals(0, p.shoeStyle)
        assertEquals(0, p.shoeColor); assertEquals(0, p.hat); assertEquals(0, p.backpack)
    }

    @Test fun profilV1Cewek_tetapPakaiRokSepertiTampilanLama() {
        assertEquals(Palettes.PANTS_SKIRT_SHORT, ProfileJson.fromJson(v1(true))!!.pantsStyle)
    }

    @Test fun roundTripV2_semuaFieldKembaliSama() {
        val p = Profile("Bima", true, 9, 11, 15, 11, 7, 250, 8, 7, 6, 7, 9, 9, 8)
        val o = ProfileJson.toJson(p)
        assertEquals(ProfileJson.VERSION, o.getInt("v"))
        assertEquals(p, ProfileJson.fromJson(JSONObject(o.toString())))
    }

    @Test fun indeksDiLuarRentang_dipaksaMasukBukanCrash() {
        val o = ProfileJson.toJson(Profile()).put("hat", 99).put("ey", -3).put("hs", 50)
        val p = ProfileJson.fromJson(o)!!
        assertEquals(Palettes.hatNames.size - 1, p.hat)
        assertEquals(0, p.eyes)
        assertEquals(Palettes.hairStyleNames.size - 1, p.hairStyle)
    }

    @Test fun jsonTanpaFieldWajib_null() {
        assertNull(ProfileJson.fromJson(JSONObject("""{"nick":"x"}""")))
    }

    @Test fun setiapKategoriMinimalDelapanPilihan() {
        val counts = listOf(
            Palettes.hairStyleNames.size, Palettes.hair.size, Palettes.skin.size, Palettes.eyeNames.size,
            Palettes.shirtStyleNames.size, Palettes.shirt.size, Palettes.pantsStyleNames.size, Palettes.pants.size,
            Palettes.shoeStyleNames.size, Palettes.shoe.size, Palettes.hatNames.size, Palettes.backpackNames.size
        )
        assertTrue(counts.all { it >= 8 })
        // Nama & warna harus sepasang
        assertEquals(Palettes.hair.size, Palettes.hairNames.size)
        assertEquals(Palettes.skin.size, Palettes.skinNames.size)
        assertEquals(Palettes.shirt.size, Palettes.shirtNames.size)
        assertEquals(Palettes.pants.size, Palettes.pantsNames.size)
        assertEquals(Palettes.shoe.size, Palettes.shoeNames.size)
    }
}
