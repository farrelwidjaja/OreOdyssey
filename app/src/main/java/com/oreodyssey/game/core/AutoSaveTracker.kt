// app/src/main/java/com/oreodyssey/game/core/AutoSaveTracker.kt
package com.oreodyssey.game.core

/** Alasan autosave dijalankan. */
enum class SaveReason { NONE, PERIODIC, IMPORTANT }

/**
 * Penjadwal autosave (logika murni tanpa Android, jadi bisa diuji unit).
 *
 * - PERIODIC: simpan tiap [intervalSec] detik, HANYA jika ada perubahan sejak simpan terakhir.
 * - IMPORTANT: setelah event penting (misi/stage selesai, naik level, crafting) simpan segera,
 *   ditunda [importantDelaySec] detik supaya beberapa event beruntun cukup jadi satu simpanan.
 *
 * [markDirty]/[markImportant] boleh dipanggil dari thread mana pun (flag volatile);
 * [tick] hanya dipanggil dari game thread. Tanpa alokasi per frame.
 */
class AutoSaveTracker(
    private val intervalSec: Float = INTERVAL_SEC,
    private val importantDelaySec: Float = IMPORTANT_DELAY_SEC
) {
    companion object {
        const val INTERVAL_SEC = 30f          // autosave berkala
        const val IMPORTANT_DELAY_SEC = 0.5f  // jeda gabung event penting beruntun
    }

    @Volatile var dirty = false
        private set
    @Volatile private var important = false
    private var sinceSave = 0f
    private var importantWait = 0f

    /** Ada perubahan (blok ditambang, item bertambah, pemain berpindah, dll.). */
    fun markDirty() { dirty = true }

    /** Event penting: simpan sesegera mungkin. */
    fun markImportant() { dirty = true; important = true }

    /** Dipanggil tiap frame. Mengembalikan alasan simpan, atau NONE. */
    fun tick(dt: Float): SaveReason {
        sinceSave += dt
        if (important) {
            importantWait += dt
            if (importantWait >= importantDelaySec) { markSaved(); return SaveReason.IMPORTANT }
            return SaveReason.NONE
        }
        if (dirty && sinceSave >= intervalSec) { markSaved(); return SaveReason.PERIODIC }
        return SaveReason.NONE
    }

    /** Simpanan baru saja ditulis (dari tick, onPause, atau tombol keluar). */
    fun markSaved() {
        dirty = false; important = false
        sinceSave = 0f; importantWait = 0f
    }
}
