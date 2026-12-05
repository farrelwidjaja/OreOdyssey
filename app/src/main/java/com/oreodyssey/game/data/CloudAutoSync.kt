// app/src/main/java/com/oreodyssey/game/data/CloudAutoSync.kt
package com.oreodyssey.game.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Sinkron cloud otomatis untuk akun Google (accountId "g:..."), memakai [CloudSaveManager]
 * yang sudah ada. Tidak perlu tombol manual.
 *
 * - [push]: dipanggil setelah autosave lokal. Unggahan berkala dibatasi tiap [MIN_GAP_MS];
 *   event penting & keluar/jeda game langsung diunggah.
 * - [pullIfNewer]: dipanggil saat game dimulai. Data cloud hanya dipakai bila timestamp-nya
 *   LEBIH BARU dari simpanan lokal (aturan konflik timestamp terbaru, sama seperti sync manual).
 *
 * Mode tamu & akun lokal tidak disinkronkan ke cloud.
 */
object CloudAutoSync {

    private const val MIN_GAP_MS = 60_000L     // unggahan berkala maks 1x per menit
    // Simpan lokal & unggahan dari sesi yang sama berselisih beberapa milidetik (file ditulis
    // di thread IO). Selisih sekecil ini dianggap simpanan yang sama, bukan "cloud lebih baru".
    private const val SAME_SAVE_SLACK_MS = 5_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()                 // satu sinkron dalam satu waktu
    @Volatile private var lastPushMs = 0L

    fun isEligible(accountId: String?): Boolean = accountId != null && accountId.startsWith("g:")

    /** Jeda minimum unggahan berkala sudah lewat? (fungsi murni, diuji unit) */
    fun shouldPush(nowMs: Long, lastMs: Long, force: Boolean): Boolean =
        force || nowMs - lastMs >= MIN_GAP_MS

    /** Cloud dipakai hanya bila jelas lebih baru dari save lokal (fungsi murni, diuji unit). */
    fun isCloudNewer(localMs: Long, cloudMs: Long): Boolean {
        if (localMs <= 0L) return cloudMs > 0L          // belum ada save lokal di perangkat ini
        return CloudSaveManager.resolveConflict(localMs + SAME_SAVE_SLACK_MS, cloudMs) ==
            SyncResolution.DOWNLOADED_CLOUD_TO_LOCAL
    }

    /**
     * Unggah state terbaru. [payload] dibuat di pemanggil (main thread) supaya isinya konsisten.
     * @param force true untuk event penting / onPause / keluar akun.
     */
    fun push(context: Context, payload: CloudSavePayload, force: Boolean) {
        if (!isEligible(payload.accountId)) return
        val now = System.currentTimeMillis()
        if (!shouldPush(now, lastPushMs, force)) return
        lastPushMs = now
        val app = context.applicationContext
        scope.launch {
            mutex.withLock {
                val cloud = CloudSaveManager.fetchCloudSave(app, payload.accountId)
                // Konflik: hanya timpa cloud bila lokal lebih baru
                if (cloud == null || CloudSaveManager.resolveConflict(payload.timestamp, cloud.timestamp) ==
                    SyncResolution.UPLOADED_LOCAL_TO_CLOUD) {
                    CloudSaveManager.uploadCloudSave(app, payload)
                }
            }
        }
    }

    /**
     * Ambil data cloud bila lebih baru dari simpanan lokal ([localTimestamp] = waktu file save lokal,
     * 0 jika belum ada). Mengembalikan payload cloud untuk diterapkan, atau null.
     */
    suspend fun pullIfNewer(context: Context, accountId: String, localTimestamp: Long): CloudSavePayload? {
        if (!isEligible(accountId)) return null
        val app = context.applicationContext
        return withContext(Dispatchers.IO) {
            mutex.withLock {
                val cloud = CloudSaveManager.fetchCloudSave(app, accountId) ?: return@withLock null
                if (isCloudNewer(localTimestamp, cloud.timestamp)) cloud else null
            }
        }
    }
}
