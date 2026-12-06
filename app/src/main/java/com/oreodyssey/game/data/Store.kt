// app/src/main/java/com/oreodyssey/game/data/Store.kt
package com.oreodyssey.game.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONObject
import java.io.File

/** Sesi yang sedang aktif. accountId == null berarti mode Tamu (tidak bisa menyimpan). */
object Session {
    var accountId: String? = null
    var profile: Profile? = null
    var suggestedNick: String? = null
    /** Tamu tidak punya penyimpanan: intro cukup ditampilkan sekali per proses aplikasi. */
    var guestIntroSeen = false
    val isGuest get() = accountId == null

    fun logout() { accountId = null; profile = null; suggestedNick = null }
}

/** Penyimpanan akun & profil di HP menggunakan EncryptedSharedPreferences (AES-256-GCM). */
object Store {

    /**
     * Buat atau buka EncryptedSharedPreferences.
     * Kalau device tidak support hardware keystore (emulator lama), fallback ke SharedPreferences biasa.
     */
    private fun p(c: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(c)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                c,
                "oreodyssey_secure",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            // Fallback untuk emulator / device yang tidak support hardware keystore
            legacy(c)
        }
    }

    /** Penyimpanan biasa yang dipakai bila keystore gagal (dan oleh versi game lama). */
    private fun legacy(c: Context): SharedPreferences =
        c.getSharedPreferences("oreodyssey", Context.MODE_PRIVATE)

    fun normalize(u: String) = u.trim().lowercase()

    const val NICK_MAX = 12        // sama dengan maxLength kolom nama di layar karakter

    /** Validasi nama karakter. null = boleh dipakai. */
    fun validateNick(nick: String): String? {
        val n = nick.trim()
        if (n.isEmpty()) return "Isi nama karakter dulu"
        if (n.length > NICK_MAX) return "Nama karakter maksimal $NICK_MAX karakter"
        if (n.any { it.isISOControl() }) return "Nama karakter tidak boleh berisi baris baru"
        return null
    }

    /** Akun lama yang tersimpan di penyimpanan biasa dipindah ke penyimpanan terenkripsi. */
    private fun migrateLegacyAccount(c: Context, prefs: SharedPreferences, u: String) {
        val old = legacy(c)
        if (old === prefs || prefs.contains("pw_$u")) return
        val hash = old.getString("pw_$u", null) ?: return
        val e = prefs.edit().putString("pw_$u", hash)
        old.getString("salt_$u", null)?.let { e.putString("salt_$u", it) }
        if (old.contains("hv_$u")) e.putInt("hv_$u", old.getInt("hv_$u", 1))
        val id = "u:$u"
        old.getString("pf_$id", null)?.let { if (!prefs.contains("pf_$id")) e.putString("pf_$id", it) }
        if (old.getBoolean("intro_$id", false)) e.putBoolean("intro_$id", true)
        e.apply()
    }

    /** Versi hash akun (akun lama belum punya "hv_": tanpa salt = 0, dengan salt = 1). */
    private fun hashVersion(prefs: SharedPreferences, u: String): Int =
        if (prefs.contains("hv_$u")) prefs.getInt("hv_$u", 1)
        else if (prefs.getString("salt_$u", "").isNullOrEmpty()) 0 else 1

    /** Cek username untuk pendaftaran. null = boleh. */
    fun validateUsername(user: String): String? {
        val u = normalize(user)
        if (u.length < 3) return "Username minimal 3 karakter"
        if (u.length > 20) return "Username maksimal 20 karakter"
        if (!u.all { it in 'a'..'z' || it in '0'..'9' || it == '_' }) return "Username hanya huruf, angka, dan _"
        return null
    }

    fun isUsernameTaken(c: Context, user: String): Boolean {
        val u = normalize(user)
        val prefs = p(c)
        migrateLegacyAccount(c, prefs, u)
        return prefs.contains("pw_$u")
    }

    /** Daftar akun baru. Mengembalikan pesan error, atau null jika berhasil. Akun lama TIDAK pernah ditimpa. */
    fun register(c: Context, user: String, pw: String): String? {
        validateUsername(user)?.let { return it }
        val miss = PasswordPolicy.missing(pw)
        if (miss.isNotEmpty()) return "Password belum memenuhi: " + miss.joinToString(", ")
        val u = normalize(user)
        if (isUsernameTaken(c, u)) return "Username sudah dipakai, silakan ganti."
        val salt = PasswordHasher.newSalt()
        val v = PasswordHasher.CURRENT_VERSION
        p(c).edit()
            .putString("pw_$u", PasswordHasher.hash(u, salt, pw, v))
            .putString("salt_$u", salt)
            .putInt("hv_$u", v)
            .commit()
        return null
    }

    /** Masuk dengan akun yang sudah terdaftar. Mengembalikan pesan error, atau null jika cocok. */
    fun login(c: Context, user: String, pw: String): String? {
        val u = normalize(user)
        if (u.isEmpty()) return "Isi username dulu"
        if (pw.isEmpty()) return "Isi password dulu"
        val prefs = p(c)
        migrateLegacyAccount(c, prefs, u)
        val saved = prefs.getString("pw_$u", null)
            ?: return "Akun \"$u\" tidak ditemukan. Pilih BUAT AKUN untuk mendaftar."
        val salt = prefs.getString("salt_$u", "") ?: ""
        val v = hashVersion(prefs, u)
        if (!PasswordHasher.verify(u, salt, pw, v, saved)) return "Password salah untuk akun \"$u\"."
        // Migrasi: hash lama di-hash ulang ke format terbaru (salt SecureRandom + iterasi)
        if (v < PasswordHasher.CURRENT_VERSION) {
            val ns = PasswordHasher.newSalt()
            prefs.edit()
                .putString("pw_$u", PasswordHasher.hash(u, ns, pw, PasswordHasher.CURRENT_VERSION))
                .putString("salt_$u", ns)
                .putInt("hv_$u", PasswordHasher.CURRENT_VERSION)
                .apply()
        }
        return null
    }

    fun saveProfile(c: Context, id: String, pr: Profile) {
        p(c).edit().putString("pf_$id", ProfileJson.toJson(pr).toString()).apply()
    }

    fun loadProfile(c: Context, id: String): Profile? {
        val s = p(c).getString("pf_$id", null) ?: return null
        // Profil v1 (sebelum kustomisasi lengkap) dimigrasi otomatis oleh ProfileJson
        return try { ProfileJson.fromJson(JSONObject(s)) } catch (e: Exception) { null }
    }

    /** Intro cerita sudah pernah ditonton akun ini? (tamu: disimpan di memori saja) */
    fun isIntroSeen(c: Context, id: String?): Boolean =
        if (id == null) Session.guestIntroSeen else p(c).getBoolean("intro_$id", false)

    fun markIntroSeen(c: Context, id: String?) {
        if (id == null) Session.guestIntroSeen = true
        else p(c).edit().putBoolean("intro_$id", true).apply()
    }

    fun saveFile(c: Context, id: String): File =
        File(c.filesDir, "save_" + id.replace(Regex("[^A-Za-z0-9]"), "_") + ".dat")
}
