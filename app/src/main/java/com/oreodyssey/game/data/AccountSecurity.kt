// app/src/main/java/com/oreodyssey/game/data/AccountSecurity.kt
package com.oreodyssey.game.data

import java.security.MessageDigest
import java.security.SecureRandom

/** Aturan password saat membuat akun baru (logika murni, diuji unit). */
object PasswordPolicy {

    const val MIN_LENGTH = 8

    /** Satu aturan password + apakah sudah terpenuhi. */
    class Rule(val label: String, val short: String, val ok: Boolean)

    fun rules(pw: String): List<Rule> = listOf(
        Rule("minimal $MIN_LENGTH karakter", "$MIN_LENGTH+ karakter", pw.length >= MIN_LENGTH),
        Rule("huruf besar (A-Z)", "A-Z", pw.any { it in 'A'..'Z' }),
        Rule("huruf kecil (a-z)", "a-z", pw.any { it in 'a'..'z' }),
        Rule("angka (0-9)", "0-9", pw.any { it in '0'..'9' })
    )

    /** Aturan yang belum terpenuhi (kosong = password boleh dipakai). */
    fun missing(pw: String): List<String> = rules(pw).filter { !it.ok }.map { it.label }

    fun isValid(pw: String): Boolean = missing(pw).isEmpty()

    /**
     * Skor kekuatan 0..4 untuk indikator sederhana:
     * 0 kosong, 1 lemah, 2 sedang, 3 kuat, 4 sangat kuat.
     * Belum memenuhi semua aturan = paling tinggi "sedang".
     */
    fun strength(pw: String): Int {
        if (pw.isEmpty()) return 0
        val met = rules(pw).count { it.ok }
        if (met < 4) return if (met >= 3) 2 else 1
        var s = 3
        if (pw.length >= 12 || pw.any { !it.isLetterOrDigit() }) s = 4
        return s
    }

    fun strengthLabel(score: Int): String = when (score) {
        0 -> ""
        1 -> "Lemah"
        2 -> "Sedang"
        3 -> "Kuat"
        else -> "Sangat kuat"
    }
}

/**
 * Hash password akun lokal. Password TIDAK pernah disimpan apa adanya.
 *
 * Versi hash (disimpan per akun sebagai "hv_<user>"):
 * - 0: format paling lama, SHA-256("user:password") tanpa salt.
 * - 1: SHA-256("user:salt:password"), salt 16 huruf acak.
 * - 2: SHA-256 dengan salt acak 16 byte dari SecureRandom, diulang [ITERATIONS] kali
 *      (memperlambat tebak-tebakan password bila data bocor).
 * Akun versi 0/1 otomatis di-hash ulang ke versi 2 saat berhasil login.
 */
object PasswordHasher {

    const val CURRENT_VERSION = 2
    const val ITERATIONS = 10_000
    private val random = SecureRandom()

    fun newSalt(): String {
        val b = ByteArray(16)
        random.nextBytes(b)
        return hex(b)
    }

    fun hash(user: String, salt: String, pw: String, version: Int): String = when (version) {
        0 -> sha("$user:$pw")
        1 -> sha("$user:$salt:$pw")
        else -> {
            val md = MessageDigest.getInstance("SHA-256")
            var d = md.digest("$user:$salt:$pw".toByteArray(Charsets.UTF_8))
            repeat(ITERATIONS - 1) { md.update(d); d = md.digest(salt.toByteArray(Charsets.UTF_8)) }
            hex(d)
        }
    }

    /** Bandingkan hash dengan waktu konstan. */
    fun verify(user: String, salt: String, pw: String, version: Int, saved: String): Boolean =
        MessageDigest.isEqual(hash(user, salt, pw, version).toByteArray(), saved.toByteArray())

    private fun sha(s: String): String =
        hex(MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8)))

    private fun hex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }
}
