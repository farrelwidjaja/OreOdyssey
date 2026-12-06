// app/src/test/java/com/oreodyssey/game/data/AccountSecurityTest.kt
package com.oreodyssey.game.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class AccountSecurityTest {

    @Test fun aturanPassword_pesanSpesifik() {
        assertEquals(listOf("minimal 8 karakter", "huruf besar (A-Z)", "angka (0-9)"), PasswordPolicy.missing("abc"))
        assertEquals(listOf("huruf kecil (a-z)"), PasswordPolicy.missing("ABCDEFG1"))
        assertTrue(PasswordPolicy.isValid("Rahasia123"))
        assertFalse(PasswordPolicy.isValid("rahasia123"))   // tanpa huruf besar
    }

    @Test fun kekuatanPassword() {
        assertEquals(0, PasswordPolicy.strength(""))
        assertEquals(1, PasswordPolicy.strength("abc"))
        assertEquals(2, PasswordPolicy.strength("abcdefg1"))      // 3 dari 4 aturan
        assertEquals(3, PasswordPolicy.strength("Abcdefg1"))
        assertEquals(4, PasswordPolicy.strength("Abcdefg1!"))
        assertEquals(4, PasswordPolicy.strength("Abcdefghijk1"))
    }

    @Test fun hash_tidakPlaintext_danSaltBerbeda() {
        val s1 = PasswordHasher.newSalt(); val s2 = PasswordHasher.newSalt()
        assertNotEquals(s1, s2)
        assertEquals(32, s1.length)
        val h1 = PasswordHasher.hash("andi", s1, "Rahasia123", PasswordHasher.CURRENT_VERSION)
        val h2 = PasswordHasher.hash("andi", s2, "Rahasia123", PasswordHasher.CURRENT_VERSION)
        assertNotEquals(h1, h2)                         // password sama, salt beda -> hash beda
        assertFalse(h1.contains("Rahasia123"))
        assertEquals(64, h1.length)
    }

    @Test fun verify_benarDanSalah() {
        val salt = PasswordHasher.newSalt()
        val v = PasswordHasher.CURRENT_VERSION
        val h = PasswordHasher.hash("andi", salt, "Rahasia123", v)
        assertTrue(PasswordHasher.verify("andi", salt, "Rahasia123", v, h))
        assertFalse(PasswordHasher.verify("andi", salt, "rahasia123", v, h))
        assertFalse(PasswordHasher.verify("budi", salt, "Rahasia123", v, h))
    }

    /** Akun buatan versi game lama tetap bisa masuk (lalu di-hash ulang oleh Store.login). */
    @Test fun hashLama_tetapCocok() {
        fun sha(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
        assertTrue(PasswordHasher.verify("andi", "", "lama1", 0, sha("andi:lama1")))
        assertTrue(PasswordHasher.verify("andi", "qwertyuiopasdfgh", "lama1", 1, sha("andi:qwertyuiopasdfgh:lama1")))
    }

    @Test fun validasiUsernameDanNama() {
        assertEquals("Username minimal 3 karakter", Store.validateUsername("ab"))
        assertEquals("Username hanya huruf, angka, dan _", Store.validateUsername("andi!"))
        assertNull(Store.validateUsername("Andi_99"))
        assertEquals("Isi nama karakter dulu", Store.validateNick("   "))
        assertNull(Store.validateNick("Raka"))
        assertEquals("Nama karakter maksimal 12 karakter", Store.validateNick("NamaYangSangatPanjang"))
    }
}
