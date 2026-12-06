// app/src/main/java/com/oreodyssey/game/quest/Progress.kt
package com.oreodyssey.game.quest

import com.oreodyssey.game.entities.MonsterType

/** Ringkasan progres untuk HUD (immutable, aman dikirim ke UI thread). */
data class ProgressHud(
    val level: Int,
    val exp: Int,
    val expNext: Int,
    val stageTitle: String,
    val missionText: String
)

/**
 * Progres cerita: stage, misi aktif, EXP, dan level.
 * Hanya diakses dari dalam lock GameView (game thread / synchronized).
 *
 * Setiap fungsi event mengembalikan:
 *   null        = tidak ada perubahan
 *   list kosong = progres berubah (perlu refresh HUD) tanpa pesan
 *   list isi    = progres berubah + pesan SISTEM untuk ditampilkan
 */
class Progress {

    companion object {
        const val MAX_LEVEL = 50
        const val HP_PER_LEVEL = 10
        /** Bonus serangan per level (persen dari damage dasar senjata / tangan / panah / sihir). */
        const val ATK_PCT_PER_LEVEL = 4
        private const val SAVE_FIELDS = 5

        /** Kurva EXP (skill progression-balance): round(100 * level^1.5) -> 100, 283, 520, 800, ... */
        fun expToNext(level: Int): Int = Math.round(100.0 * Math.pow(level.toDouble(), 1.5)).toInt()

        /** Kekuatan serangan dalam persen: Lv1 = 100%, tiap level +4% (Lv10 = 136%, Lv50 = 296%). */
        fun attackPercent(level: Int): Int = 100 + (level - 1) * ATK_PCT_PER_LEVEL

        /** Damage akhir = round(dasar x persen serangan level). */
        fun scaleDamage(base: Int, level: Int): Int = (base * attackPercent(level) + 50) / 100
    }

    var level = 1; private set
    var exp = 0; private set
    var stage = 0; private set
    var mission = 0; private set
    var count = 0; private set
    /** Bit boss yang sudah dikalahkan (lihat quest/Bosses). Bit 4 = Komandan (game TAMAT). */
    var bossMask = 0; private set
    val finished: Boolean get() = Bosses.isDefeated(bossMask, Bosses.FINAL)

    val stageDef: Stage? get() = Stages.list.getOrNull(stage)
    val missionDef: Mission? get() = stageDef?.missions?.getOrNull(mission)
    val allStagesDone: Boolean get() = stage >= Stages.list.size

    fun reset() { level = 1; exp = 0; stage = 0; mission = 0; count = 0; bossMask = 0 }

    // ===================== Event dari game =====================
    fun onMine(tile: Int): List<String>? =
        progressIf(MissionKind.MINE, 1) { it.ids.isEmpty() || tile in it.ids }

    fun onCraft(item: Int, n: Int): List<String>? =
        progressIf(MissionKind.CRAFT, n) { it.ids.isEmpty() || item in it.ids }

    fun onKill(type: MonsterType): List<String>? =
        progressIf(MissionKind.KILL, 1) { it.monsters.isEmpty() || type in it.monsters }

    /**
     * Boss dikalahkan: tandai di [bossMask]. Jika itu misi aktif -> misi selesai (EXP misi).
     * Jika bukan (mis. boss area lama yang dilewati save lama) -> tetap dapat EXP boss sebagai bonus.
     * Selalu mengembalikan daftar pesan (tidak null) karena status boss berubah.
     */
    fun onBossDefeated(i: Int): List<String> {
        bossMask = bossMask or (1 shl i)
        progressIf(MissionKind.BOSS, 1) { i in it.ids }?.let { return it }
        val b = Bosses.get(i)
        val msgs = ArrayList<String>()
        msgs.add("Bonus boss: ${b.title} (+${b.exp} EXP)")
        addExp(b.exp, msgs)
        return msgs
    }

    /** Satu gelombang arena dibersihkan. */
    fun onWaveCleared(): List<String>? = progressIf(MissionKind.SURVIVE, 1) { true }

    /**
     * Pemain kalah / kabur dari arena: misi SURVIVE harus diulang dari gelombang pertama
     * (target "bertahan N gelombang" berlaku untuk satu kali masuk). Misi lain tetap.
     * @return true jika progres berubah (HUD perlu di-refresh).
     */
    fun onArenaFailed(): Boolean {
        val m = missionDef ?: return false
        if (m.kind != MissionKind.SURVIVE || count == 0) return false
        count = 0
        return true
    }

    /** Dipanggil tiap frame: tidak mengalokasi apa pun jika tidak ada perubahan. */
    fun onDepth(depth: Int): List<String>? {
        val m = missionDef ?: return null
        if (m.kind != MissionKind.DEPTH || depth <= count) return null
        count = depth.coerceAtMost(m.amount)
        return if (count >= m.amount) completeMission(m) else emptyList()
    }

    private inline fun progressIf(kind: MissionKind, n: Int, match: (Mission) -> Boolean): List<String>? {
        val m = missionDef ?: return null
        if (m.kind != kind || !match(m)) return null
        count = (count + n).coerceAtMost(m.amount)
        return if (count >= m.amount) completeMission(m) else emptyList()
    }

    private fun completeMission(m: Mission): List<String> {
        val msgs = ArrayList<String>()
        msgs.add("Misi selesai: ${m.desc} (+${m.exp} EXP)")
        addExp(m.exp, msgs)
        mission++; count = 0
        val st = stageDef ?: return msgs
        if (mission >= st.missions.size) {
            msgs.add("STAGE ${stage + 1} SELESAI: ${st.name} (+${st.clearExp} EXP)")
            addExp(st.clearExp, msgs)
            stage++; mission = 0
            val next = stageDef
            if (next != null) msgs.add("[SISTEM] Stage ${stage + 1}: ${next.name}. ${next.intro}")
            else msgs.add("[SISTEM] Semua stage yang tersedia telah selesai. Perjalanan berlanjut...")
        }
        missionDef?.let { msgs.add("Misi baru: ${missionLabel(it)}") }
        return msgs
    }

    private fun addExp(amount: Int, msgs: MutableList<String>) {
        if (level >= MAX_LEVEL) return
        exp += amount
        while (level < MAX_LEVEL && exp >= expToNext(level)) {
            exp -= expToNext(level)
            level++
            msgs.add("NAIK LEVEL! Lv $level (HP maks +$HP_PER_LEVEL, serangan +$ATK_PCT_PER_LEVEL%)")
        }
        if (level >= MAX_LEVEL) exp = 0
    }

    // ===================== HUD =====================
    private fun missionLabel(m: Mission): String = when (m.kind) {
        MissionKind.DEPTH -> "${m.desc} ${m.amount}"
        MissionKind.CRAFT -> if (m.amount > 1) "${m.desc} x${m.amount}" else m.desc
        MissionKind.BOSS -> m.desc
        else -> "${m.desc} ${m.amount}"
    }

    /** Teks banner saat game dimulai / dilanjutkan. */
    fun currentMessage(): String {
        val st = stageDef ?: return "[SISTEM] Semua stage yang tersedia telah selesai."
        val m = missionDef ?: return "[SISTEM] Stage ${stage + 1}: ${st.name}"
        return "[SISTEM] Stage ${stage + 1}: ${st.name} — Misi: ${missionLabel(m)}"
    }

    fun hud(): ProgressHud {
        val st = stageDef
        val m = missionDef
        val title = if (st != null) "Stage ${stage + 1}/${Stages.list.size}: ${st.name}" else "Semua stage selesai"
        val text = when {
            m == null -> if (finished) "TAMAT — mode bebas" else "Stage berikutnya segera hadir"
            m.kind == MissionKind.DEPTH -> "${m.desc} ${m.amount} ($count/${m.amount})"
            // Boss terakhir baru muncul setelah keempat boss area kalah
            m.kind == MissionKind.BOSS && Bosses.FINAL in m.ids && !Bosses.finalUnlocked(bossMask) ->
                "${m.desc} — kalahkan dulu penjaga area (${Bosses.areaBossesDefeated(bossMask)}/4)"
            else -> "${m.desc} ($count/${m.amount})"
        }
        val next = if (level >= MAX_LEVEL) 0 else expToNext(level)
        return ProgressHud(level, exp, next, title, "Misi ${mission + 1}/${st?.missions?.size ?: 0}: $text")
            .let { if (m == null) it.copy(missionText = text) else it }
    }

    // ===================== Save / load =====================
    /** [level, exp, stage, mission, count, bossMask]. Save lama (5 nilai) = belum ada boss kalah. */
    fun snapshot(): IntArray = intArrayOf(level, exp, stage, mission, count, bossMask)

    fun restore(a: IntArray) {
        if (a.size < SAVE_FIELDS) { reset(); return }
        level = a[0].coerceIn(1, MAX_LEVEL)
        exp = a[1].coerceAtLeast(0)
        stage = a[2].coerceIn(0, Stages.list.size)
        mission = a[3].coerceIn(0, (stageDef?.missions?.size ?: 1) - 1)
        count = a[4].coerceIn(0, missionDef?.amount ?: 0)
        bossMask = if (a.size > 5) a[5] and 0b11111 else 0
    }
}
