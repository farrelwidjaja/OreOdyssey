package com.oreodyssey.game.core

import com.oreodyssey.game.data.CloudAutoSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoSaveTrackerTest {

    @Test fun tanpaPerubahan_tidakPernahSimpan() {
        val t = AutoSaveTracker()
        repeat(200) { assertEquals(SaveReason.NONE, t.tick(1f)) }
    }

    @Test fun berkala_tiap30Detik_bilaAdaPerubahan() {
        val t = AutoSaveTracker()
        t.markDirty()
        repeat(29) { assertEquals(SaveReason.NONE, t.tick(1f)) }
        assertEquals(SaveReason.PERIODIC, t.tick(1f))
        assertFalse(t.dirty)
        // Belum ada perubahan baru -> tidak simpan lagi
        repeat(60) { assertEquals(SaveReason.NONE, t.tick(1f)) }
    }

    @Test fun eventPenting_simpanSegera_digabung() {
        val t = AutoSaveTracker()
        t.markImportant()
        assertEquals(SaveReason.NONE, t.tick(0.2f))
        t.markImportant()                               // event beruntun -> satu simpanan
        assertEquals(SaveReason.IMPORTANT, t.tick(0.4f))
        assertEquals(SaveReason.NONE, t.tick(0.5f))
    }

    @Test fun simpanManual_meresetJadwal() {
        val t = AutoSaveTracker()
        t.markDirty(); t.tick(25f)
        t.markSaved()                                   // mis. onPause
        t.markDirty()
        assertEquals(SaveReason.NONE, t.tick(10f))      // jadwal mulai dari 0 lagi
        assertEquals(SaveReason.PERIODIC, t.tick(20f))
    }

    @Test fun cloud_hanyaAkunGoogle() {
        assertTrue(CloudAutoSync.isEligible("g:pemain@gmail.com"))
        assertFalse(CloudAutoSync.isEligible("u:arenatest"))
        assertFalse(CloudAutoSync.isEligible(null))       // tamu
    }

    @Test fun cloud_unggahBerkalaDibatasi_kecualiPaksa() {
        assertFalse(CloudAutoSync.shouldPush(nowMs = 30_000, lastMs = 0, force = false))
        assertTrue(CloudAutoSync.shouldPush(nowMs = 60_000, lastMs = 0, force = false))
        assertTrue(CloudAutoSync.shouldPush(nowMs = 1_000, lastMs = 0, force = true))
    }

    @Test fun cloud_konflik_timestampTerbaruMenang() {
        assertTrue(CloudAutoSync.isCloudNewer(localMs = 1_000_000, cloudMs = 1_100_000))
        assertFalse(CloudAutoSync.isCloudNewer(localMs = 1_100_000, cloudMs = 1_000_000))
        assertFalse(CloudAutoSync.isCloudNewer(localMs = 1_000_000, cloudMs = 1_000_020)) // simpanan yg sama
        assertTrue(CloudAutoSync.isCloudNewer(localMs = 0, cloudMs = 1_000))              // belum ada save lokal
    }
}
