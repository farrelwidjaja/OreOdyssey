// app/src/main/java/com/oreodyssey/game/data/Profile.kt
package com.oreodyssey.game.data

import org.json.JSONObject

/**
 * Profil & tampilan karakter. Semua indeks merujuk ke [Palettes].
 * Field v2 (model mata, model baju, model celana, sepatu, topi, ransel) punya nilai bawaan
 * supaya profil lama tetap terbaca (lihat [ProfileJson]).
 */
data class Profile(
    var nick: String = "Petualang",
    var female: Boolean = false,
    var hairStyle: Int = 1,
    var hairColor: Int = 1,
    var shirt: Int = 8,          // warna baju
    var pants: Int = 0,          // warna celana / rok
    var skin: Int = 1,
    var coins: Int = 100,
    // ---- v2 ----
    var eyes: Int = 0,           // model mata
    var shirtStyle: Int = 0,     // model baju
    var pantsStyle: Int = 0,     // model celana / rok
    var shoeStyle: Int = 0,      // model sepatu
    var shoeColor: Int = 0,      // warna sepatu
    var hat: Int = 0,            // topi / aksesoris kepala (0 = tidak ada)
    var backpack: Int = 0,       // ransel / tas (0 = tidak ada)
    /** TAMAT: Komandan Alien sudah dikalahkan & ending sudah ditonton (game lanjut mode bebas). */
    var finished: Boolean = false
)

/** Pilihan kustomisasi. Urutan & indeks lama TIDAK boleh diubah (tersimpan di profil pemain). */
object Palettes {
    val hairStyleNames = arrayOf(
        "Botak", "Pendek", "Poni", "Jabrik", "Panjang",
        "Kuncir", "Mohawk", "Afro", "Bob", "Kepang Dua"
    )
    val hair = intArrayOf(
        0xFF1A1A1A.toInt(), 0xFF3B2314.toInt(), 0xFF6B4423.toInt(), 0xFFA0703C.toInt(),
        0xFFE8C766.toInt(), 0xFFB5341F.toInt(), 0xFFE87A1E.toInt(), 0xFFF2F2F2.toInt(),
        0xFF8E8E8E.toInt(), 0xFF2E6FE0.toInt(), 0xFFE866B5.toInt(), 0xFF8E44AD.toInt()
    )
    val hairNames = arrayOf(
        "Hitam", "Cokelat Tua", "Cokelat", "Cokelat Muda", "Pirang", "Merah",
        "Oranye", "Putih", "Abu-abu", "Biru", "Merah Muda", "Ungu"
    )
    val shirt = intArrayOf(
        0xFFD32F2F.toInt(), 0xFFF57C00.toInt(), 0xFFFBC02D.toInt(), 0xFF9CCC65.toInt(),
        0xFF388E3C.toInt(), 0xFF00897B.toInt(), 0xFF00ACC1.toInt(), 0xFF29B6F6.toInt(),
        0xFF1E56D8.toInt(), 0xFF3949AB.toInt(), 0xFF8E24AA.toInt(), 0xFFEC407A.toInt(),
        0xFF6D4C41.toInt(), 0xFF757575.toInt(), 0xFF212121.toInt(), 0xFFF5F5F5.toInt()
    )
    val shirtNames = arrayOf(
        "Merah", "Oranye", "Kuning", "Hijau Muda", "Hijau", "Toska", "Sian", "Biru Langit",
        "Biru", "Nila", "Ungu", "Merah Muda", "Cokelat", "Abu-abu", "Hitam", "Putih"
    )
    val pants = intArrayOf(
        0xFF1A237E.toInt(), 0xFF1976D2.toInt(), 0xFF212121.toInt(), 0xFF616161.toInt(),
        0xFF5D4037.toInt(), 0xFFBCAAA4.toInt(), 0xFF2E7D32.toInt(), 0xFF827717.toInt(),
        0xFF880E4F.toInt(), 0xFF4A148C.toInt(), 0xFFC62828.toInt(), 0xFFE0E0E0.toInt()
    )
    val pantsNames = arrayOf(
        "Navy", "Denim", "Hitam", "Abu-abu", "Cokelat", "Krem",
        "Hijau", "Zaitun", "Marun", "Ungu Tua", "Merah", "Putih"
    )
    // Warna kulit: 6 lama + 2 baru (ditambah di akhir agar indeks lama tetap)
    val skin = intArrayOf(
        0xFFF8D9C0.toInt(), 0xFFF2C79B.toInt(), 0xFFE0A878.toInt(),
        0xFFC68642.toInt(), 0xFF8D5524.toInt(), 0xFF5C3A1E.toInt(),
        0xFFFFE8D6.toInt(), 0xFF3B2414.toInt()
    )
    val skinNames = arrayOf(
        "Terang", "Kuning Langsat", "Sawo Muda", "Sawo Matang", "Cokelat", "Gelap",
        "Sangat Terang", "Sangat Gelap"
    )
    val eyeNames = arrayOf(
        "Bulat", "Kecil", "Sipit", "Besar Berkilau", "Mengantuk",
        "Tajam", "Ceria", "Berkacamata", "Mata Biru"
    )
    val shirtStyleNames = arrayOf(
        "Kaos", "Kemeja Lengan Panjang", "Jaket", "Hoodie",
        "Kaos Tanpa Lengan", "Sweater Garis", "Rompi", "Mantel Panjang"
    )
    val pantsStyleNames = arrayOf(
        "Celana Panjang", "Celana Pendek", "Jeans Robek", "Celana Kargo",
        "Celana Cutbray", "Rok Pendek", "Rok Panjang", "Celana Training"
    )
    val shoeStyleNames = arrayOf(
        "Sepatu Kets", "Boots", "Sandal", "Pantofel",
        "Sepatu Lari", "Sepatu Gunung", "Bot Hujan", "Slip-on"
    )
    val shoe = intArrayOf(
        0xFF3E2723.toInt(), 0xFF212121.toInt(), 0xFFF5F5F5.toInt(), 0xFF8D6E63.toInt(),
        0xFFC62828.toInt(), 0xFF1565C0.toInt(), 0xFF2E7D32.toInt(), 0xFFFBC02D.toInt(),
        0xFF6A1B9A.toInt(), 0xFFEC407A.toInt()
    )
    val shoeNames = arrayOf(
        "Cokelat Tua", "Hitam", "Putih", "Cokelat Muda", "Merah",
        "Biru", "Hijau", "Kuning", "Ungu", "Merah Muda"
    )
    val hatNames = arrayOf(
        "Tidak Ada", "Topi Baseball", "Kupluk", "Topi Koboi", "Helm Tambang",
        "Bando", "Mahkota", "Topi Penyihir", "Kacamata Goggle", "Bandana"
    )
    val backpackNames = arrayOf(
        "Tidak Ada", "Ransel Kecil", "Ransel Petualang", "Tas Selempang", "Tangki Oksigen",
        "Tas Pinggang", "Ransel Tambang", "Ransel Roket", "Keranjang Rotan"
    )

    /** Model celana bawaan untuk profil lama (v1): cewek = rok pendek, cowok = celana panjang. */
    const val PANTS_LONG = 0
    const val PANTS_SKIRT_SHORT = 5
}

/**
 * Format JSON profil (satu tempat, dipakai Store & cloud save).
 * v1: nick, female, hs, hc, sh, pa, sk, coins.
 * v2: + v, ey, ss, ps, fs, fc, hat, bp, tamat. Profil v1 dimigrasi: model celana mengikuti
 *     jenis kelamin (tampilan lama: cewek pakai rok), field lain bernilai bawaan.
 * Indeks di luar jangkauan (mis. data rusak) dipaksa masuk rentang, bukan crash.
 */
object ProfileJson {

    const val VERSION = 2

    fun toJson(pr: Profile): JSONObject = JSONObject()
        .put("v", VERSION)
        .put("nick", pr.nick).put("female", pr.female)
        .put("hs", pr.hairStyle).put("hc", pr.hairColor)
        .put("sh", pr.shirt).put("pa", pr.pants).put("sk", pr.skin)
        .put("coins", pr.coins)
        .put("ey", pr.eyes).put("ss", pr.shirtStyle).put("ps", pr.pantsStyle)
        .put("fs", pr.shoeStyle).put("fc", pr.shoeColor)
        .put("hat", pr.hat).put("bp", pr.backpack)
        .put("tamat", pr.finished)

    /** null bila field wajib v1 tidak ada / JSON rusak. */
    fun fromJson(o: JSONObject): Profile? = try {
        val version = o.optInt("v", 1)
        val female = o.getBoolean("female")
        val defaultPants = if (female) Palettes.PANTS_SKIRT_SHORT else Palettes.PANTS_LONG
        fun idx(key: String, def: Int, size: Int) =
            (if (version >= 2) o.optInt(key, def) else def).coerceIn(0, size - 1)
        Profile(
            nick = o.getString("nick"),
            female = female,
            hairStyle = o.getInt("hs").coerceIn(0, Palettes.hairStyleNames.size - 1),
            hairColor = o.getInt("hc").coerceIn(0, Palettes.hair.size - 1),
            shirt = o.getInt("sh").coerceIn(0, Palettes.shirt.size - 1),
            pants = o.getInt("pa").coerceIn(0, Palettes.pants.size - 1),
            skin = o.getInt("sk").coerceIn(0, Palettes.skin.size - 1),
            coins = o.optInt("coins", 100),
            eyes = idx("ey", 0, Palettes.eyeNames.size),
            shirtStyle = idx("ss", 0, Palettes.shirtStyleNames.size),
            pantsStyle = idx("ps", defaultPants, Palettes.pantsStyleNames.size),
            shoeStyle = idx("fs", 0, Palettes.shoeStyleNames.size),
            shoeColor = idx("fc", 0, Palettes.shoe.size),
            hat = idx("hat", 0, Palettes.hatNames.size),
            backpack = idx("bp", 0, Palettes.backpackNames.size),
            finished = o.optBoolean("tamat", false)
        )
    } catch (e: Exception) { null }
}
