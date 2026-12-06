// app/src/main/java/com/oreodyssey/game/core/GameView.kt
package com.oreodyssey.game.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.oreodyssey.game.combat.AttackTargeting
import com.oreodyssey.game.combat.LootTable
import com.oreodyssey.game.data.CloudSavePayload
import com.oreodyssey.game.data.Profile
import com.oreodyssey.game.entities.Arrow
import com.oreodyssey.game.entities.Inventory
import com.oreodyssey.game.entities.Items
import com.oreodyssey.game.entities.Monster
import com.oreodyssey.game.entities.MonsterType
import com.oreodyssey.game.entities.Player
import com.oreodyssey.game.audio.SoundManager
import com.oreodyssey.game.quest.ArenaEvent
import com.oreodyssey.game.quest.ArenaRun
import com.oreodyssey.game.quest.Bosses
import com.oreodyssey.game.quest.Progress
import com.oreodyssey.game.quest.ProgressHud
import com.oreodyssey.game.ui.CharacterRenderer
import com.oreodyssey.game.ui.SpritePool
import com.oreodyssey.game.ui.TileRenderer
import com.oreodyssey.game.world.Biome
import com.oreodyssey.game.world.Camera
import com.oreodyssey.game.world.Chunk
import com.oreodyssey.game.world.TILE_SIZE
import com.oreodyssey.game.world.Tiles
import com.oreodyssey.game.world.WorldMap
import com.oreodyssey.game.world.Zone
import com.oreodyssey.game.world.Zones
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class GameView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    SurfaceView(context, attrs), SurfaceHolder.Callback {

    interface Listener {
        fun onStateChanged(state: GameState)
        fun onHudChanged(health: Int, maxHealth: Int, timeText: String)
        fun onInventoryChanged()
        /** Level / EXP / misi berubah. */
        fun onProgressChanged(info: ProgressHud) {}
        /** Pesan SISTEM (misi selesai, naik level, stage baru) untuk banner. */
        fun onProgressMessages(messages: List<String>) {}
        /** Tombol arena: [canEnter] = stage aktif punya arena dan pemain di dunia tambang. */
        fun onArenaChanged(canEnter: Boolean, inArena: Boolean) {}
        /** Autosave lokal selesai ditulis ([important] = setelah misi/stage/level/crafting). */
        fun onAutoSaved(important: Boolean) {}
        /** Komandan Alien kalah & portal terbuka: tampilkan ending (layar kemenangan). */
        fun onEnding() {}
        /** Dunia tambang dimuat/dibuat ulang; [needsUpgrade] = dunia lama tanpa arena boss. */
        fun onWorldChanged(needsUpgrade: Boolean) {}
    }

    companion object {
        private const val REACH = TILE_SIZE * 5f
        private const val ATTACK_MELEE_RANGE = TILE_SIZE * 3.5f   // tombol SERANG: jangkauan pedang / tangan
        private const val ATTACK_BOW_RANGE = TILE_SIZE * 14f      // tombol SERANG: busur membidik musuh sejauh ini
        private const val STAFF_SPEED = 1100f                     // bola sihir: lurus, tanpa gravitasi
        private const val STAFF_LIFE = 0.6f                       // jangkauan ±660 px (±10 tile)
        private const val ATTACK_STAFF_RANGE = STAFF_SPEED * STAFF_LIFE
        private const val ATTACK_OVERLAP = 24f                    // musuh menempel di belakang badan tetap kena
        private const val MELEE_COOLDOWN = 0.25f
        private const val FIST_DAMAGE = 5
        private const val DAY_LEN = 300f            // 1 hari game = 5 menit
        private const val TWO_PI = 6.2831855f
        private const val ARROW_SPEED = 1500f
        private const val MINI_W = 60               // minimap menampilkan 60 x 36 tile
        private const val MINI_H = 36
        private const val FOG = 0xFF05060A.toInt()
        private const val SAVE_VERSION = 4          // v2 = + progres cerita, v3 = + seed dunia, v4 = + layout dunia (zona & arena boss)
        private const val ARENA_W = 80              // ukuran arena stage (tile)
        private const val ARENA_H = 40
        private const val ARENA_SPAWN_TX = ARENA_W / 2   // pemain masuk di tengah arena (tidak tertutup HUD)
        private const val ARENA_BGM_DEPTH = 60      // pakai musik "deep" yang tegang di arena
    }

    var listener: Listener? = null
    @Volatile var state = GameState.MENU
        private set
    @Volatile var started = false
        private set
    var profile = Profile()
    var saveFile: File? = null            // null = tamu (tidak menyimpan)

    val inventory = Inventory()

    // ── Property untuk AI Companion payload ──────────────────────────────
    val playerHealth: Int get() = synchronized(lock) { player.health }
    val playerMaxHealth: Int get() = synchronized(lock) { player.maxHealth }
    /** Progres cerita untuk cloud save (format quest/Progress.snapshot()). */
    val progressSnapshot: IntArray get() = synchronized(lock) { progress.snapshot() }

    val playerDepth: Int get() = synchronized(lock) {
        val ptx = (player.centerX / TILE_SIZE).toInt()
        val surfY = world.surfaceY(ptx)
        ((player.centerY / TILE_SIZE).toInt() - surfY).coerceAtLeast(0)
    }

    val isDaytime: Boolean get() = daylight() >= 0.4f

    val currentTimeLabel: String get() {
        val t = timeText()
        return t.split(" ").lastOrNull() ?: "Siang"
    }

    val nearbyMonsterNames: List<String> get() = synchronized(lock) {
        monsters
            .filter { kotlin.math.abs(it.centerX - player.centerX) < TILE_SIZE * 12 }
            .map { it.type.displayName }
            .distinct()
            .take(4)
    }

    val currentBiome: String get() = synchronized(lock) {
        val ptx = (player.centerX / TILE_SIZE).toInt().coerceIn(0, world.width - 1)
        val depth = (player.centerY / TILE_SIZE).toInt() - world.surfaceY(ptx)
        if (inArena) "Arena Alien (Stage)"
        else if (depth >= Zones.STONE_DEPTH) Zones.at(depth).title       // area bawah tanah
        else when (world.biome[ptx]) {
            Biome.DESERT -> "Gurun Pasir (Desert)"
            Biome.TUNDRA -> "Tundra Salju (Tundra)"
            Biome.FOREST -> "Hutan Hijau (Forest)"
        }
    }

    val currentEquippedItemName: String get() = synchronized(lock) {
        val sel = inventory.selectedId()
        if (sel == 0) "Tangan Kosong" else Items.info(sel).name
    }

    val currentSurroundingEvent: String get() = synchronized(lock) {
        val monstersNear = monsters.filter { kotlin.math.abs(it.centerX - player.centerX) < TILE_SIZE * 8 }
        val hpPct = player.health * 100 / player.maxHealth
        val depth = playerDepth
        when {
            hpPct <= 25 -> "Kritis! HP sangat rendah"
            monstersNear.size >= 2 -> "Dikepung oleh ${monstersNear.size} monster"
            monstersNear.size == 1 -> "Berhadapan dengan ${monstersNear.first().type.name}"
            depth > 35 -> "Menjelajah di kedalaman gua ekstrem"
            !isDaytime && depth <= 5 -> "Bertahan dari dinginnya malam di permukaan"
            else -> "Eksplorasi dan menambang dengan aman"
        }
    }
    // ─────────────────────────────────────────────────────────────────────

    // Dunia tambang (disimpan) dan arena stage (tidak disimpan). `world` = dunia yang sedang aktif.
    // Dunia tambang bisa berganti ukuran: save lama (720 x 200) tetap dimuat dengan ukuran aslinya.
    private var miningWorld = WorldMap()
    private val arenaWorld = WorldMap(ARENA_W, ARENA_H)
    private var world = miningWorld
    private val arenaRun = ArenaRun()
    private val bossDirector = BossDirector()
    private var endingTimer = 0f               // > 0 = hitung mundur ke layar ending setelah Komandan kalah
    private var pendingSummons = 0             // drone bantuan Komandan (dimunculkan setelah loop monster)
    private var returnX = 0f                   // posisi pemain di dunia tambang saat masuk arena
    private var returnY = 0f
    val inArena: Boolean get() = world === arenaWorld
    private val camera = Camera()
    private val player = Player()
    private val progress = Progress()          // stage, misi, EXP, level (quest/)
    private val pendingMsgs = ArrayList<String>()
    private var progressDirty = false
    private val monsters = ArrayList<Monster>()
    private val arrows = ArrayList<Arrow>()
    private val lock = Any()
    private val main = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val rnd = Random.Default
    private var thread: GameThread? = null

    private var dayTime = DAY_LEN * 0.05f
    private var invuln = 0f
    private var attackCd = 0f
    private var bowCd = 0f
    private var staffCd = 0f
    private var lastArmorHp = 0                // bonus HP armor yang sedang berlaku
    private var spawnTimer = 0f
    private var regenTimer = 0f
    private var hudTimer = 0f
    private val autoSave = AutoSaveTracker()  // autosave berkala + setelah event penting
    private var savedX = 0f                    // posisi saat simpan terakhir (deteksi perubahan)
    private var savedY = 0f
    private var lastSaveTickNs = 0L            // waktu nyata frame sebelumnya (untuk jadwal autosave)
    private var lastHealth = -1
    private var lastMaxHealth = -1

    // Input (tombol XML / keyboard di UI thread, dibaca game thread)
    @Volatile private var leftHeld = false
    @Volatile private var rightHeld = false
    @Volatile private var wantJump = false
    @Volatile private var attackHeld = false   // tombol SERANG / keyboard J, X ditahan
    private val taps = ConcurrentLinkedQueue<SpritePool.TapPoint>()

    // Peta: 1 piksel bitmap = 1 tile. Diperbarui per tile, bukan digambar ulang tiap frame.
    // Seluruh dunia terlihat (tanpa kabut); ukuran mengikuti dunia tambang aktif.
    private var mapBmp: Bitmap = Bitmap.createBitmap(miningWorld.width, miningWorld.height, Bitmap.Config.ARGB_8888)
    private var mapPixels = IntArray(miningWorld.width * miningWorld.height)
    private val mapBgPaint = Paint()
    private var mapBgH = -1                    // tinggi layar saat gradien latar peta dibuat
    private val bossBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; setShadowLayer(4f, 0f, 0f, Color.BLACK)
    }
    private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val mapPaint = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    private val srcRect = Rect()
    private val dstRect = RectF()
    private val mmRect = RectF()
    private val tmpRect = RectF()
    @Volatile private var mapZoom = 1
    @Volatile private var panX = 0f
    @Volatile private var panY = 0f
    private var mapScale = 1f
    private var lastRx = -1
    private var lastRy = -1
    private var lastTouchX = 0f
    private var lastTouchY = 0f

    private val paint = Paint().apply { strokeWidth = 5f }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; setShadowLayer(4f, 0f, 0f, Color.BLACK)
    }
    private val borderPaint = Paint().apply { style = Paint.Style.STROKE; color = Color.WHITE; strokeWidth = 3f }
    private val stars = FloatArray(80) { rnd.nextFloat() }
    private val density get() = resources.displayMetrics.density

    init {
        holder.addCallback(this)
        newWorld()
    }

    // ===================== Kontrol dari Activity =====================
    fun setLeft(b: Boolean) { leftHeld = b }
    fun setRight(b: Boolean) { rightHeld = b }
    fun setJump(b: Boolean) { wantJump = b }
    fun setAttack(b: Boolean) { attackHeld = b }

    private fun setState(s: GameState) { state = s; notifyState() }

    private fun clearArrows() {
        for (i in arrows.indices) {
            Arrow.recycle(arrows[i])
        }
        arrows.clear()
    }

    private fun clearTaps() {
        while (true) {
            val t = taps.poll() ?: break
            SpritePool.TapPoint.recycle(t)
        }
    }

    fun startGame(loadSave: Boolean) {
        synchronized(lock) {
            if (inArena) exitArena()
            var loaded = false
            val f = saveFile
            if (loadSave && f != null && f.exists()) loaded = loadFrom(f)
            if (!loaded) newWorld()
            else { monsters.clear(); clearArrows(); clearTaps(); bossDirector.reset(); rebuildMap() }
            reveal()
            if (needsWorldUpgradeLocked()) systemMsg(
                "[SISTEM] Dunia ini dibuat sebelum pembaruan: belum ada area & arena boss. " +
                    "Buka MENU (pause) > DUNIA BARU (PROGRES TETAP).")
            started = true
            state = GameState.PLAYING
            val ptx = (player.centerX / TILE_SIZE).toInt()
            val pty = (player.centerY / TILE_SIZE).toInt()
            SoundManager.updateBgmForDepth((pty - world.surfaceY(ptx)).coerceAtLeast(0))
        }
        notifyState(); notifyHud(); notifyInv()
        val msgs = synchronized(lock) { ArrayList<String>().apply { add(progress.currentMessage()); addAll(pendingMsgs); pendingMsgs.clear() } }
        notifyProgress(msgs)
        notifyWorld()
    }

    // ===================== Dunia lama -> dunia baru =====================
    /** Dunia tambang lama (save sebelum v4) tidak punya area & arena boss. */
    val needsWorldUpgrade: Boolean get() = synchronized(lock) { needsWorldUpgradeLocked() }
    private fun needsWorldUpgradeLocked() = started && !miningWorld.hasBossSites

    private fun notifyWorld() {
        val up = needsWorldUpgrade
        main.post { listener?.onWorldChanged(up) }
    }

    /**
     * Buat dunia tambang baru (ukuran & area baru, dengan arena boss) TANPA menghapus progres:
     * level, EXP, stage/misi, boss yang sudah kalah, isi tas, dan koin tetap.
     */
    fun regenerateWorldKeepProgress() {
        synchronized(lock) {
            if (inArena) exitArena()
            arenaRun.stop()
            ensureMiningWorld(WorldMap.DEFAULT_WIDTH, WorldMap.DEFAULT_HEIGHT)
            world = miningWorld
            world.generate(System.nanoTime())
            monsters.clear(); clearArrows(); clearTaps(); bossDirector.reset()
            player.respawn(world)
            invuln = 1.5f
            rebuildMap(); reveal()
            autoSave.markImportant()
            systemMsg("[SISTEM] Dunia baru terbentuk: 4 area, 4 penjaga alien, dan portal pulang di dasar dunia. Buka PETA (M).")
            flushProgress()
        }
        notifyHud(); notifyWorld()
    }

    /** Ganti dunia tambang (dan bitmap peta) bila ukurannya berbeda. Dipanggil di dalam lock. */
    private fun ensureMiningWorld(w: Int, h: Int) {
        if (miningWorld.width == w && miningWorld.height == h) return
        val wasActive = world === miningWorld
        miningWorld = WorldMap(w, h)
        if (wasActive) world = miningWorld
        val old = mapBmp
        mapBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        mapPixels = IntArray(w * h)
        if (!old.isRecycled) old.recycle()
    }

    // ===================== Arena stage =====================
    /** Masuk arena stage aktif (dari tombol ARENA). Hanya saat bermain di dunia tambang. */
    fun enterArena(): Boolean {
        synchronized(lock) {
            if (inArena || state != GameState.PLAYING) return false
            val st = progress.stageDef ?: return false
            val spec = st.arena ?: return false
            returnX = player.x; returnY = player.y
            monsters.clear(); clearArrows(); clearTaps()
            arenaWorld.generateArena(spec.seed)
            world = arenaWorld
            player.x = ARENA_SPAWN_TX * TILE_SIZE + (TILE_SIZE - player.width) / 2f
            player.y = world.surfaceY(ARENA_SPAWN_TX) * TILE_SIZE - player.height - 1f
            player.vx = 0f; player.vy = 0f
            invuln = 1.5f
            arenaRun.start(spec)
            systemMsg("[SISTEM] Arena ${st.name}: bertahan ${spec.waves.size} gelombang alien!")
            SoundManager.updateBgmForDepth(ARENA_BGM_DEPTH)
            flushProgress()
        }
        notifyArena(); notifyHud()
        return true
    }

    /** Kabur dari arena (tombol KABUR): misi SURVIVE diulang dari awal, item tetap aman. */
    fun leaveArena() {
        synchronized(lock) {
            if (!inArena) return
            progress.onArenaFailed()
            systemMsg("Kamu mundur dari arena. Gelombang diulang dari awal saat masuk lagi.")
            exitArena()
            flushProgress()
        }
        notifyHud()
    }

    /** Kembali ke dunia tambang di posisi sebelum masuk arena. Dipanggil di dalam lock. */
    private fun exitArena() {
        arenaRun.stop()
        monsters.clear(); clearArrows(); clearTaps()
        world = miningWorld
        player.x = returnX; player.y = returnY
        player.vx = 0f; player.vy = 0f
        invuln = 1.5f
        lastRx = -1; lastRy = -1           // paksa buka kabut minimap di posisi kembali
        progressDirty = true               // HUD progres + status tombol arena ikut diperbarui
    }

    /** Pemain tumbang di arena: tanpa layar game over, kembali ke dunia tambang dengan HP penuh. */
    private fun failArena() {
        progress.onArenaFailed()
        systemMsg("Kamu tumbang di arena. Kembali ke dunia tambang. Siapkan perlengkapan, lalu coba lagi.")
        player.health = player.maxHealth
        exitArena()
        notifyHud()
    }

    /** Langkah arena per frame (di dalam lock). */
    private fun updateArena(dt: Float) {
        var alive = 0
        for (i in monsters.indices) if (monsters[i].type.isAlien) alive++
        when (arenaRun.update(dt, alive)) {
            ArenaEvent.NONE -> {}
            ArenaEvent.WAVE_START -> systemMsg("Gelombang ${arenaRun.waveIndex + 1}/${arenaRun.waveCount} datang!")
            ArenaEvent.SPAWN -> spawnArenaEnemy(arenaRun.spawnType)
            ArenaEvent.WAVE_CLEARED -> {
                collectProgress(progress.onWaveCleared())
                systemMsg("Gelombang bersih! Bersiap untuk gelombang berikutnya...")
            }
            ArenaEvent.ARENA_CLEARED -> {
                collectProgress(progress.onWaveCleared())
                systemMsg("ARENA BERSIH! Kembali ke dunia tambang...")
            }
            ArenaEvent.EXIT -> exitArena()
        }
    }

    /** Musuh arena muncul di sisi yang berlawanan dengan pemain (drone melayang di atas). */
    private fun spawnArenaEnemy(type: MonsterType) {
        val tx = if (player.centerX > world.width * TILE_SIZE / 2f) 3 else world.width - 4
        val ty = if (type == MonsterType.DRONE) world.surfaceY(tx) - 6 else world.surfaceY(tx) - 1
        monsters.add(Monster(type, tx * TILE_SIZE + 4f, (ty + 1) * TILE_SIZE - type.h - 1f))
    }

    /** Pesan SISTEM untuk banner (dikirim bersama progres berikutnya). */
    private fun systemMsg(text: String) {
        pendingMsgs.add(text)
        progressDirty = true
    }

    private fun notifyArena() {
        val (can, inA) = synchronized(lock) { Pair(!inArena && progress.stageDef?.arena != null, inArena) }
        main.post { listener?.onArenaChanged(can, inA) }
    }

    fun respawn() {
        synchronized(lock) {
            if (inArena) exitArena()
            monsters.clear(); clearArrows()
            player.respawn(world)
            invuln = 1.5f
            state = GameState.PLAYING
            SoundManager.updateBgmForDepth(0)
        }
        notifyState(); notifyHud()
    }

    fun pauseGame() {
        if (state == GameState.PLAYING || state == GameState.BAG || state == GameState.MAP) setState(GameState.PAUSE)
    }
    fun resumeGame() { if (state == GameState.PAUSE) setState(GameState.PLAYING) }

    fun applyCloudSave(payload: CloudSavePayload) {
        synchronized(lock) {
            profile = payload.profile
            for (i in 0 until Inventory.SIZE) {
                if (i < payload.invIds.size) {
                    inventory.ids[i] = payload.invIds[i]
                    inventory.counts[i] = payload.invCounts[i]
                }
            }
            inventory.selected = payload.invSelected.coerceIn(0, Inventory.HOTBAR - 1)
            // Payload lama (tanpa progres) tidak menghapus progres lokal
            if (payload.progress.isNotEmpty()) progress.restore(payload.progress)
            applyLevelStats(healOnLevelUp = false)
            if (payload.playerHealth > 0) {
                player.health = payload.playerHealth.coerceAtMost(player.maxHealth)
            }
        }
        notifyState(); notifyHud(); notifyInv(); notifyProgress()
    }
    fun toggleBag() {
        if (state == GameState.PLAYING) setState(GameState.BAG)
        else if (state == GameState.BAG) setState(GameState.PLAYING)
    }
    fun toggleMap() {
        if (inArena) return                      // peta hanya untuk dunia tambang
        if (state == GameState.PLAYING) { mapZoom = 1; panX = 0f; panY = 0f; setState(GameState.MAP) }
        else if (state == GameState.MAP) setState(GameState.PLAYING)
    }
    fun mapZoomIn() { mapZoom = min(8, mapZoom * 2) }
    fun mapZoomOut() { mapZoom = max(1, mapZoom / 2); if (mapZoom == 1) { panX = 0f; panY = 0f } }

    fun selectSlot(i: Int) { inventory.selected = i; notifyInv() }
    fun craftRecipe(i: Int): Boolean {
        val r = Items.recipes[i]
        val ok = synchronized(lock) {
            val crafted = inventory.craft(r)
            if (crafted) {
                collectProgress(progress.onCraft(r.result, r.count)); flushProgress()
                autoSave.markImportant()
            }
            crafted
        }
        if (ok) notifyInv()
        return ok
    }

    private fun notifyState() { val s = state; main.post { listener?.onStateChanged(s) } }
    private fun notifyInv() { autoSave.markDirty(); main.post { listener?.onInventoryChanged() } }
    private fun notifyHud() {
        val h = player.health; val mh = player.maxHealth; val t = timeText()
        main.post { listener?.onHudChanged(h, mh, t) }
    }

    /** Kirim HUD progres (+ pesan jika ada) ke UI. Panggil dari dalam atau luar lock. */
    private fun notifyProgress(messages: List<String> = emptyList()) {
        val info = synchronized(lock) { progress.hud() }
        main.post {
            listener?.onProgressChanged(info)
            if (messages.isNotEmpty()) listener?.onProgressMessages(messages)
        }
        notifyArena()
    }

    /** HP maks mengikuti level. Naik level = HP penuh. Dipanggil di dalam lock. */
    private fun applyLevelStats(healOnLevelUp: Boolean) {
        val before = player.maxHealth
        player.maxHealth = Player.MAX_HEALTH + (progress.level - 1) * Progress.HP_PER_LEVEL + armorBonus()
        if (healOnLevelUp && player.maxHealth > before) player.health = player.maxHealth
        player.health = min(player.health, player.maxHealth)
    }

    /** Kumpulkan hasil event progres (di dalam lock). Dikirim ke UI oleh flushProgress(). */
    private fun collectProgress(result: List<String>?) {
        if (result == null) return
        // Daftar kosong = progres misi bertambah; berisi pesan = misi/stage selesai atau naik level
        if (result.isEmpty()) autoSave.markDirty() else autoSave.markImportant()
        applyLevelStats(healOnLevelUp = true)
        pendingMsgs.addAll(result)
        progressDirty = true
    }

    private fun flushProgress() {
        if (!progressDirty) return
        progressDirty = false
        val msgs = ArrayList(pendingMsgs)
        pendingMsgs.clear()
        notifyProgress(msgs)
    }

    // ===================== Siang / malam =====================
    private fun daylight(): Float {
        // sin positif = siang, negatif = malam. Diperbesar agar siang & malam terasa panjang,
        // dan transisi (senja/fajar) singkat. Hasil 0 (gelap) .. 1 (terang)
        val l = sin(dayTime / DAY_LEN * TWO_PI)
        return (l * 2f + 0.5f).coerceIn(0f, 1f)
    }

    private fun timeText(): String {
        val hrs = ((dayTime / DAY_LEN) * 24f + 6f) % 24f     // 0 detik = 06:00
        val hh = hrs.toInt()
        val mm = ((hrs - hh) * 60f).toInt()
        val label = when (hh) { in 6..9 -> "Pagi"; in 10..14 -> "Siang"; in 15..17 -> "Sore"; else -> "Malam" }
        return "%02d:%02d %s".format(hh, mm, label)
    }

    // ===================== Dunia, peta, save =====================
    private fun newWorld() {
        arenaRun.stop()
        bossDirector.reset()
        endingTimer = 0f
        ensureMiningWorld(WorldMap.DEFAULT_WIDTH, WorldMap.DEFAULT_HEIGHT)
        world = miningWorld
        world.generate(System.nanoTime())
        inventory.clear()
        clearTaps(); monsters.clear(); clearArrows()
        dayTime = DAY_LEN * 0.05f
        invuln = 0f; spawnTimer = 0f; autoSave.markSaved()
        progress.reset()
        applyLevelStats(healOnLevelUp = false)
        player.respawn(world)
        rebuildMap()
        repeat(8) {
            var tx = rnd.nextInt(5, world.width - 5)
            if (abs(tx - world.width / 2) < 8) tx += 14
            tx = tx.coerceIn(2, world.width - 3)
            monsters.add(Monster(MonsterType.SLIME, tx * TILE_SIZE + 4f,
                world.surfaceY(tx) * TILE_SIZE - MonsterType.SLIME.h - 1f))
        }
    }

    private fun tileMapColor(t: Int, x: Int, y: Int): Int = when (t) {
        Tiles.AIR -> if (y > miningWorld.surfaceY(x) + 1) 0xFF2A1E16.toInt() else 0xFFA9D8F0.toInt()
        Tiles.DIRT -> 0xFF8B5A2B.toInt()
        Tiles.GRASS -> 0xFF3FA535.toInt()
        Tiles.STONE -> 0xFF808080.toInt()
        Tiles.COPPER -> 0xFFFF8F3F.toInt()
        Tiles.WOOD -> 0xFF5A3A1A.toInt()
        Tiles.LEAVES -> 0xFF2F8F3A.toInt()
        Tiles.PLANK -> 0xFFC8924F.toInt()
        Tiles.COAL -> 0xFF000000.toInt()
        Tiles.IRON -> 0xFFE8C8B0.toInt()
        Tiles.GOLD -> 0xFFFFD700.toInt()
        Tiles.DIAMOND -> 0xFF26E0F0.toInt()
        Tiles.SAND -> 0xFFE0C870.toInt()
        Tiles.SNOW, Tiles.ICE -> 0xFFD8F0F8.toInt()
        Tiles.WATER -> 0xFF1976D2.toInt()
        Tiles.LAVA -> 0xFFFF3D00.toInt()
        Tiles.CRYSTAL -> 0xFFAB47BC.toInt()
        Tiles.MOSS_STONE -> 0xFF4E7D53.toInt()
        Tiles.MUSHROOM -> 0xFFE53935.toInt()
        Tiles.PORTAL -> 0xFF00E5FF.toInt()
        Tiles.CHEST -> 0xFFFFB300.toInt()
        else -> FOG
    }

    private fun rebuildMap() {
        val mw = miningWorld
        val w = mw.width
        // Peta memperlihatkan seluruh dunia (tanpa kabut hitam)
        for (x in 0 until w) for (y in 0 until mw.height) mapPixels[y * w + x] = tileMapColor(mw.get(x, y), x, y)
        mapBmp.setPixels(mapPixels, 0, w, 0, 0, w, mw.height)
        lastRx = -1; lastRy = -1
    }

    private fun refreshPixel(x: Int, y: Int) {
        if (inArena) return                      // minimap = dunia tambang saja
        if (x in 0 until world.width && y in 0 until world.height)
            mapBmp.setPixel(x, y, tileMapColor(world.get(x, y), x, y))
    }

    /**
     * Menandai tile di sekitar pemain sebagai sudah dijelajahi (elips 33 x 21 tile; data ikut save).
     * Peta sendiri sudah memperlihatkan seluruh dunia. Hanya dihitung saat pemain pindah tile.
     */
    private fun reveal() {
        if (inArena) return
        val ptx = (player.centerX / TILE_SIZE).toInt()
        val pty = (player.centerY / TILE_SIZE).toInt()
        if (ptx == lastRx && pty == lastRy) return
        lastRx = ptx; lastRy = pty
        for (dx in -16..16) for (dy in -10..10) {
            if (dx * dx / 256f + dy * dy / 100f > 1f) continue
            val x = ptx + dx; val y = pty + dy
            if (x !in 0 until world.width || y !in 0 until world.height) continue
            if (world.explored[x][y].toInt() == 0) world.explored[x][y] = 1
        }
    }

    /** Data class snapshot immutable — dibuat cepat di dalam lock, ditulis ke disk di IO thread */
    private data class SaveSnapshot(
        val tilesCopy: Array<ByteArray>,
        val exploredCopy: Array<ByteArray>,
        val surfaceCopy: IntArray,
        val px: Float, val py: Float, val health: Int,
        val invIds: IntArray, val invCounts: IntArray, val invSelected: Int,
        val dayTime: Float,
        val progress: IntArray,
        val seed: Long,
        val layout: Int,
        val worldW: Int,
        val worldH: Int
    )

    /** Ambil snapshot cepat di dalam lock (<0.5ms), lalu tulis ke disk di IO thread (non-blocking). */
    fun saveNow(): Boolean {
        val f = saveFile ?: return false
        if (!started) return false
        // Buat snapshot di dalam lock — hanya copy data primitif, sangat cepat
        val snap = synchronized(lock) {
            SaveSnapshot(
                // Arena tidak disimpan: selalu simpan dunia tambang & posisi kembali
                tilesCopy = Array(miningWorld.width) { miningWorld.tileCopy(it) },
                exploredCopy = Array(miningWorld.width) { miningWorld.exploredCopy(it) },
                surfaceCopy = miningWorld.surfaceCopy(),
                px = if (inArena) returnX else player.x,
                py = if (inArena) returnY else player.y,
                health = player.health,
                invIds = inventory.ids.copyOf(),
                invCounts = inventory.counts.copyOf(),
                invSelected = inventory.selected,
                dayTime = dayTime,
                progress = progress.snapshot(),
                seed = miningWorld.currentSeed,
                layout = miningWorld.layout,
                worldW = miningWorld.width,
                worldH = miningWorld.height
            ).also {
                savedX = player.x; savedY = player.y
                autoSave.markSaved()
            }
        }
        // Tulis ke disk di background — tidak memblokir game thread
        ioScope.launch {
            try {
                val tmp = File(f.parentFile, f.name + ".tmp")
                DataOutputStream(BufferedOutputStream(GZIPOutputStream(FileOutputStream(tmp)))).use { out ->
                    out.writeInt(SAVE_VERSION)
                    out.writeInt(snap.worldW); out.writeInt(snap.worldH)
                    for (x in 0 until snap.worldW) { out.write(snap.tilesCopy[x]); out.write(snap.exploredCopy[x]) }
                    for (x in 0 until snap.worldW) out.writeInt(snap.surfaceCopy[x])
                    out.writeFloat(snap.px); out.writeFloat(snap.py); out.writeInt(snap.health)
                    for (i in 0 until Inventory.SIZE) { out.writeInt(snap.invIds[i]); out.writeInt(snap.invCounts[i]) }
                    out.writeInt(snap.invSelected)
                    out.writeFloat(snap.dayTime)
                    // v2: progres cerita (stage, misi, EXP, level)
                    out.writeInt(snap.progress.size)
                    for (v in snap.progress) out.writeInt(v)
                    // v3: seed dunia (bioma bawah tanah konsisten setelah load)
                    out.writeLong(snap.seed)
                    // v4: versi tata letak dunia (1 = lama tanpa boss, 2 = berzona dengan arena boss)
                    out.writeInt(snap.layout)
                }
                tmp.renameTo(f)
            } catch (_: Exception) {}
        }
        return true
    }

    private fun loadFrom(f: File): Boolean = try {
        DataInputStream(BufferedInputStream(GZIPInputStream(FileInputStream(f)))).use { inp ->
            val version = inp.readInt()
            if (version !in 1..SAVE_VERSION) return@use false
            // Ukuran dunia mengikuti save: dunia lama 720 x 200 tetap dimuat apa adanya
            val w = inp.readInt(); val h = inp.readInt()
            if (w !in 16..4096 || h !in 16..1024) return@use false
            ensureMiningWorld(w, h)
            world = miningWorld
            miningWorld.readBody(inp)
            player.x = inp.readFloat(); player.y = inp.readFloat(); player.health = inp.readInt()
            player.vx = 0f; player.vy = 0f
            for (i in 0 until Inventory.SIZE) { inventory.ids[i] = inp.readInt(); inventory.counts[i] = inp.readInt() }
            inventory.selected = inp.readInt().coerceIn(0, Inventory.HOTBAR - 1)
            dayTime = inp.readFloat()
            // Save v1 belum punya progres -> mulai dari Stage 1
            if (version >= 2) {
                val n = inp.readInt()
                if (n !in 0..64) return@use false
                progress.restore(IntArray(n) { inp.readInt() })
            } else progress.reset()
            miningWorld.restoreSeed(if (version >= 3) inp.readLong() else 0L)
            // Save sebelum v4 = dunia lama (tanpa area & arena boss)
            miningWorld.restoreLayout(if (version >= 4) inp.readInt() else WorldMap.LAYOUT_OLD)
            endingTimer = 0f
            applyLevelStats(healOnLevelUp = false)
            invuln = 1f
            true
        }
    } catch (e: Exception) { false }

    // ===================== Update (game thread) =====================
    fun update(dt: Float) { synchronized(lock) { step(dt) } }

    private fun step(dt: Float) {
        if (state != GameState.PLAYING) { clearTaps(); return }
        dayTime = (dayTime + dt) % DAY_LEN
        invuln -= dt; attackCd -= dt; bowCd -= dt; staffCd -= dt
        processTaps()
        if (attackHeld) attackFacing()
        // Helm / zirah terbaik di tas menambah HP maks; hitung ulang hanya jika berubah
        val armorHp = armorBonus()
        if (armorHp != lastArmorHp) { lastArmorHp = armorHp; applyLevelStats(healOnLevelUp = false); notifyHud() }

        val dir = (if (rightHeld) 1 else 0) - (if (leftHeld) 1 else 0)
        player.update(dt, world, dir, wantJump)
        reveal()

        // Cek bahaya lingkungan (kaktus, lava). Air ditangani terpisah: hanya tenggelam yang melukai.
        val minTx = (player.x / TILE_SIZE).toInt()
        val maxTx = ((player.x + player.width) / TILE_SIZE).toInt()
        val minTy = (player.y / TILE_SIZE).toInt()
        val maxTy = ((player.y + player.height) / TILE_SIZE).toInt()
        for (ty in minTy..maxTy) {
            for (tx in minTx..maxTx) {
                if (tx in 0 until world.width && ty in 0 until world.height &&
                    player.overlapsTile(tx, ty) && world.isDamaging(tx, ty)) {
                    val tile = world.get(tx, ty)
                    if (tile == Tiles.WATER) continue
                    val hazardDmg = when (tile) {
                        Tiles.LAVA -> 25
                        Tiles.CACTUS -> 8
                        else -> 4
                    }
                    hurtPlayer(hazardDmg)
                }
            }
        }
        // Tenggelam: kepala pemain berada di dalam air
        val headTx = (player.centerX / TILE_SIZE).toInt()
        val headTy = ((player.y + 8f) / TILE_SIZE).toInt()
        if (world.get(headTx, headTy) == Tiles.WATER) hurtPlayer(4)

        val light = daylight()
        val night = light < 0.4f
        val ptx = (player.centerX / TILE_SIZE).toInt()
        val pty = (player.centerY / TILE_SIZE).toInt()
        val currentDepth = (pty - world.surfaceY(ptx)).coerceAtLeast(0)
        SoundManager.updateBgmForDepth(if (inArena) ARENA_BGM_DEPTH else currentDepth)

        // Boss area: muncul saat pemain masuk arena boss yang belum kalah (dunia tambang saja)
        if (!inArena) when (bossDirector.update(dt, world, player, monsters, progress.bossMask)) {
            BossEvent.NONE -> {}
            BossEvent.SPAWNED -> {
                val def = Bosses.get(bossDirector.lastSite?.boss ?: 0)
                systemMsg(if (def.index == Bosses.FINAL)
                    "[SISTEM] ${def.title} (Lv ${def.level}) berdiri di depan portal. Ini pertarungan terakhir!"
                    else "[SISTEM] ${def.title} (Lv ${def.level}) menghadang di ${def.zone.title}!")
            }
            BossEvent.SEALED -> systemMsg("[SISTEM] Portal pulang tersegel. Kalahkan keempat penjaga area dulu " +
                "(${Bosses.areaBossesDefeated(progress.bossMask)}/4).")
        }

        // Monster
        for (i in monsters.indices) {
            val m = monsters[i]
            m.update(dt, world, player)
            if (m.overlaps(player) && hurtPlayer(m.dmg)) m.onHitPlayer()
            if (m.slamLanded) bossSlam(m)
            if (m.summonNow) { m.summonNow = false; pendingSummons += 2 }
            // Zombie terbakar jika terkena matahari di permukaan
            if (m.type == MonsterType.ZOMBIE && light > 0.75f &&
                m.centerY < (world.surfaceY((m.centerX / TILE_SIZE).toInt()) + 1) * TILE_SIZE) {
                m.burn += dt * 20f
                if (m.burn >= 1f) { val b = m.burn.toInt(); m.hp -= b; m.burn -= b }
            }
        }

        if (pendingSummons > 0) summonDrones()

        // Panah: gravitasi ringan, berhenti jika kena blok atau monster
        for (i in arrows.indices.reversed()) {
            val a = arrows[i]
            if (!a.magic) a.vy += 500f * dt          // bola sihir terbang lurus
            a.x += a.vx * dt; a.y += a.vy * dt; a.life -= dt
            var dead = a.life <= 0f
            if (!dead && world.isSolid(floor(a.x / TILE_SIZE).toInt(), floor(a.y / TILE_SIZE).toInt())) dead = true
            if (!dead) for (m in monsters) {
                if (m.containsPoint(a.x, a.y, 4f)) {
                    m.hurt(a.damage, if (a.vx > 0f) 1 else -1)
                    SpritePool.emitDamage(m.centerX, m.y - 12f, "-${a.damage}",
                        if (a.magic) 0xFFE1BEE7.toInt() else 0xFF80D8FF.toInt())
                    if (a.magic) SpritePool.emitDust(a.x, a.y, 0xFFCE93D8.toInt(), 6)
                    dead = true; break
                }
            }
            if (dead) {
                Arrow.recycle(arrows.removeAt(i))
            }
        }

        // Partikel debu galian & angka damage melayang
        SpritePool.updateParticles(dt)
        SpritePool.updateDamageTexts(dt)

        // Monster mati -> efek partikel kekalahan & loot
        var killed = false
        for (i in monsters.indices.reversed()) {
            val m = monsters[i]
            if (m.hp <= 0) {
                val deathColor = when (m.type) {
                    MonsterType.SLIME -> 0xFF8BE594.toInt()
                    MonsterType.ZOMBIE -> 0xFF6FAF5A.toInt()
                    MonsterType.SKELETON -> 0xFFE8E8E0.toInt()
                    MonsterType.BAT -> 0xFF9C27B0.toInt()
                    MonsterType.SPIDER -> 0xFFE53935.toInt()
                    MonsterType.GOLEM -> 0xFF9E9E9E.toInt()
                    MonsterType.ALIEN_SCOUT -> 0xFF7CB342.toInt()
                    MonsterType.DRONE -> 0xFF00E5FF.toInt()
                    else -> Bosses.get(m.type.boss).color
                }
                SpritePool.emitDust(m.centerX, m.centerY, deathColor, if (m.type.isBoss) 40 else 10)
                LootTable.dropRewards(m, inventory,
                    onFull = { id -> systemMsg("Tas penuh! ${Items.info(id).name} tidak bisa diambil.") }) { earned ->
                    profile.coins += earned
                    notifyHud()
                }
                if (m.type.isBoss) onBossKilled(m)
                collectProgress(progress.onKill(m.type))
                monsters.removeAt(i)
                killed = true
                SoundManager.play(SoundManager.SFX_MONSTER_DIE)
            }
        }
        if (killed) notifyInv()

        // Misi kedalaman (tidak alokasi jika tidak berubah)
        if (inArena) {
            updateArena(dt)             // gelombang alien; tidak ada spawn alami / misi kedalaman
        } else {
            collectProgress(progress.onDepth(pty - world.surfaceY(ptx)))
            monsters.removeAll {
                abs(it.centerX - player.centerX) > TILE_SIZE * 45f || abs(it.centerY - player.centerY) > TILE_SIZE * 35f
            }
        }
        flushProgress()                 // kirim progres dari tambang / kill / kedalaman / arena frame ini

        // Spawn: malam lebih sering dan lebih banyak (dunia tambang saja)
        spawnTimer -= dt
        if (!inArena && spawnTimer <= 0f) {
            val underground = pty > world.surfaceY(ptx) + 10
            spawnTimer = if (night) 1.5f else if (underground) 3f else 6f
            val cap = if (night) 30 else if (underground) 20 else 14
            if (monsters.size < cap) trySpawn(night, underground, ptx, pty)
        }

        // Regenerasi 1 HP / 2 detik
        regenTimer += dt
        if (regenTimer >= 2f) { regenTimer = 0f; if (player.health < player.maxHealth) player.health++ }

        hudTimer += dt
        if (player.health != lastHealth || player.maxHealth != lastMaxHealth || hudTimer >= 1f) {
            lastHealth = player.health; lastMaxHealth = player.maxHealth; hudTimer = 0f; notifyHud()
        }

        // Autosave: tiap 30 detik bila ada perubahan, atau segera setelah event penting
        if (abs(player.x - savedX) + abs(player.y - savedY) > TILE_SIZE) autoSave.markDirty()
        // Jadwal autosave memakai waktu nyata: dt game dibatasi 33 ms/frame, jadi di HP yang lambat
        // "30 detik game" bisa jauh lebih lama dari 30 detik sungguhan.
        val nowNs = System.nanoTime()
        val realDt = if (lastSaveTickNs == 0L) dt else ((nowNs - lastSaveTickNs) / 1_000_000_000f).coerceIn(0f, 1f)
        lastSaveTickNs = nowNs
        val saveReason = autoSave.tick(realDt)
        if (saveReason != SaveReason.NONE && saveNow()) {
            val important = saveReason == SaveReason.IMPORTANT
            main.post { listener?.onAutoSaved(important) }
        }

        // Ending: beri waktu pesan "portal terbuka" tampil dulu
        if (endingTimer > 0f) {
            endingTimer -= dt
            if (endingTimer <= 0f) main.post { listener?.onEnding() }
        }

        if (player.health <= 0) {
            if (inArena) { failArena(); flushProgress() }
            else { player.health = 0; setState(GameState.GAME_OVER); notifyHud() }
        }
    }

    private fun trySpawn(night: Boolean, underground: Boolean, ptx: Int, pty: Int) {
        for (attempt in 0 until 10) {
            val side = if (rnd.nextBoolean()) 1 else -1
            val tx = (ptx + side * (16 + rnd.nextInt(12))).coerceIn(2, world.width - 3)
            var ty: Int
            val type: MonsterType
            if (underground) {
                ty = pty + rnd.nextInt(-8, 9)
                if (ty <= world.surfaceY(tx) + 8 || ty !in 2 until world.height - 2) continue
                if (world.get(tx, ty) != Tiles.AIR || world.get(tx, ty - 1) != Tiles.AIR || !world.isSolid(tx, ty + 1)) continue
                val depth = ty - world.surfaceY(tx)
                type = when {
                    depth > 35 && rnd.nextInt(10) < 3 -> MonsterType.GOLEM
                    rnd.nextInt(10) in 0..2 -> MonsterType.SPIDER
                    rnd.nextInt(10) in 3..5 -> MonsterType.SKELETON
                    rnd.nextInt(10) in 6..7 -> MonsterType.BAT
                    else -> MonsterType.ZOMBIE
                }
            } else {
                ty = world.surfaceY(tx) - 1
                type = if (!night) MonsterType.SLIME else when (rnd.nextInt(10)) {
                    in 0..3 -> MonsterType.ZOMBIE
                    in 4..5 -> MonsterType.SPIDER
                    in 6..7 -> MonsterType.SLIME
                    in 8..9 -> MonsterType.SKELETON
                    else -> MonsterType.BAT
                }
            }
            // Monster di Gua Kristal / Zona Inti lebih kuat (pengali area, lihat world/Zones)
            val m = Monster(type, tx * TILE_SIZE + 4f, (ty + 1) * TILE_SIZE - type.h - 1f)
            m.applyPower(Zones.at(ty - world.surfaceY(tx)).monsterMult)
            monsters.add(m)
            return
        }
    }

    // ===================== Alat uji (hanya dipanggil di build debug) =====================
    /** Pindahkan pemain ke tepi arena boss pertama yang belum kalah. */
    fun debugTeleportToNextBoss() {
        synchronized(lock) {
            if (inArena) return
            val s = miningWorld.bossSites.firstOrNull { !Bosses.isDefeated(progress.bossMask, it.boss) } ?: return
            val tx = s.left + 1
            player.x = tx * TILE_SIZE + (TILE_SIZE - player.width) / 2f
            player.y = s.floorY * TILE_SIZE - player.height - 1f
            player.vx = 0f; player.vy = 0f
            invuln = 1f
        }
    }

    /** Kalahkan boss yang sedang bertarung (HP jadi 0; hadiah & ending berjalan seperti biasa). */
    fun debugDefeatActiveBoss() { synchronized(lock) { bossDirector.active?.hp = 0 } }

    // ===================== Boss =====================
    /** Boss mendarat dari lompatan hantam: gelombang kejut melukai pemain yang berdiri di dekatnya. */
    private fun bossSlam(m: Monster) {
        m.slamLanded = false
        val footY = m.y + m.height
        for (k in -3..3) SpritePool.emitDust(m.centerX + k * TILE_SIZE, footY - 6f, 0xFFBCAAA4.toInt(), 3)
        SoundManager.play(SoundManager.SFX_MINE)
        if (player.onGround && abs(player.centerX - m.centerX) < TILE_SIZE * 5f &&
            abs(player.y + player.height - footY) < TILE_SIZE * 1.5f) hurtPlayer(m.dmg * 3 / 5)
    }

    /** Komandan fase 2 memanggil drone bantuan (kekuatan Zona Inti). Dipanggil di luar iterasi monster. */
    private fun summonDrones() {
        val boss = bossDirector.active
        val cx = boss?.centerX ?: player.centerX
        val cy = (boss?.y ?: player.y) - TILE_SIZE * 2f
        repeat(pendingSummons) { k ->
            val d = Monster(MonsterType.DRONE, cx + (if (k % 2 == 0) -3 else 3) * TILE_SIZE, cy)
            d.applyPower(Zone.CORE.monsterMult)
            monsters.add(d)
        }
        pendingSummons = 0
        systemMsg("Komandan memanggil drone bantuan!")
    }

    /** Boss kalah: tandai, beri EXP/misi; Komandan = portal terbuka -> ending. Di dalam lock. */
    private fun onBossKilled(m: Monster) {
        val def = Bosses.get(m.type.boss)
        systemMsg("[SISTEM] ${def.title} dikalahkan!")
        collectProgress(progress.onBossDefeated(def.index))
        autoSave.markImportant()
        if (def.index == Bosses.FINAL) {
            // Drone sisa ikut lenyap; portal pulang terbuka
            monsters.removeAll { it.type.isAlien }
            systemMsg("[SISTEM] Segel portal hancur. Portal pulang TERBUKA...")
            endingTimer = 3.5f
        } else if (Bosses.finalUnlocked(progress.bossMask) && !progress.finished) {
            systemMsg("[SISTEM] Keempat penjaga tumbang. Komandan Alien menunggu di portal, dasar dunia.")
        }
    }

    private fun chance(p: Float) = rnd.nextFloat() < p

    /** Perisai terbaik yang ada di tas / hotbar dipakai otomatis. */
    private fun bestShield(): Int {
        var best = 0; var pct = 0
        for (i in 0 until Inventory.SIZE) {
            if (inventory.counts[i] <= 0) continue
            val s = Items.info(inventory.ids[i]).shield
            if (s > pct) { pct = s; best = inventory.ids[i] }
        }
        return best
    }

    /** Helm & zirah terbaik di tas / hotbar dipakai otomatis (seperti perisai). Tanpa alokasi. */
    private fun bestArmor(slot: Int): Int {
        var best = 0; var hp = 0
        for (i in 0 until Inventory.SIZE) {
            if (inventory.counts[i] <= 0) continue
            val info = Items.info(inventory.ids[i])
            if (info.armorSlot == slot && info.armorHp > hp) { hp = info.armorHp; best = inventory.ids[i] }
        }
        return best
    }

    private fun armorBonus(): Int =
        Items.info(bestArmor(Items.SLOT_HELM)).armorHp + Items.info(bestArmor(Items.SLOT_CHEST)).armorHp

    /** @return true bila pemain benar-benar terluka (tidak sedang kebal). */
    private fun hurtPlayer(dmg: Int): Boolean {
        if (invuln > 0f) return false
        invuln = 0.8f
        val red = Items.info(bestShield()).shield
        val finalDmg = max(1, dmg * (100 - red) / 100)
        player.health -= finalDmg
        player.vy = -450f
        player.onGround = false
        SpritePool.emitDamage(player.centerX, player.y - 12f, "-$finalDmg", 0xFFFF1744.toInt())
        SoundManager.play(SoundManager.SFX_HURT)
        return true
    }

    private fun shoot(wx: Float, wy: Float) {
        if (bowCd > 0f) return
        if (!inventory.remove(Items.ARROW, 1)) return
        val sy = player.y + 30f
        val dx = wx - player.centerX; val dy = wy - sy
        val d = max(1f, hypot(dx, dy))
        arrows.add(Arrow.obtain(player.centerX, sy, dx / d * ARROW_SPEED, dy / d * ARROW_SPEED,
            Progress.scaleDamage(Arrow.ARROW_DAMAGE, progress.level)))
        player.facing = if (dx >= 0f) 1 else -1
        bowCd = 0.4f
        SoundManager.play(SoundManager.SFX_ARROW)
        notifyInv()
    }

    /** Pukulan jarak dekat ke [m] (dipakai tap monster & tombol SERANG). */
    private fun meleeHit(m: Monster, weaponDamage: Int) {
        // Damage naik mengikuti level pemain (lihat Progress.attackPercent)
        val dmg = Progress.scaleDamage(if (weaponDamage > 0) weaponDamage else FIST_DAMAGE, progress.level)
        m.hurt(dmg, if (m.centerX > player.centerX) 1 else -1)
        SpritePool.emitDamage(m.centerX, m.y - 12f, "-$dmg", 0xFFFFD54F.toInt())
        attackCd = MELEE_COOLDOWN
        SoundManager.play(SoundManager.SFX_SWING)
    }

    /**
     * Tombol SERANG: serang musuh terdekat di arah hadap dengan senjata di tangan.
     * Busur menembak ke musuh itu (atau lurus ke depan bila tidak ada musuh);
     * pedang / tangan kosong memukul musuh dalam jangkauan. Ditahan = serang berulang
     * mengikuti cooldown senjata. Tap langsung ke monster tetap berfungsi seperti biasa.
     */
    private fun attackFacing() {
        val selId = inventory.selectedId()
        val cx = player.centerX; val cy = player.centerY
        if (selId == Items.BOW) {
            val t = AttackTargeting.nearestInFront(monsters, cx, cy, player.facing, ATTACK_BOW_RANGE, ATTACK_OVERLAP)
            if (t != null) shoot(t.centerX, t.centerY)
            else shoot(cx + player.facing * ATTACK_BOW_RANGE, player.y + 30f)
            return
        }
        if (selId == Items.STAFF_CRYSTAL) {
            val t = AttackTargeting.nearestInFront(monsters, cx, cy, player.facing, ATTACK_STAFF_RANGE, ATTACK_OVERLAP)
            if (t != null) castStaff(t.centerX, t.centerY)
            else castStaff(cx + player.facing * ATTACK_STAFF_RANGE, player.y + 30f)
            return
        }
        if (attackCd > 0f) return
        val t = AttackTargeting.nearestInFront(monsters, cx, cy, player.facing, ATTACK_MELEE_RANGE, ATTACK_OVERLAP)
        if (t != null) meleeHit(t, Items.info(selId).damage)
        else { attackCd = MELEE_COOLDOWN; SoundManager.play(SoundManager.SFX_SWING) }   // ayunan kosong
    }

    /** Tongkat kristal: bola sihir lurus ke (wx, wy). Tanpa amunisi, dibatasi jeda. */
    private fun castStaff(wx: Float, wy: Float) {
        if (staffCd > 0f) return
        val sy = player.y + 30f
        val dx = wx - player.centerX; val dy = wy - sy
        val d = max(1f, hypot(dx, dy))
        arrows.add(Arrow.obtain(player.centerX, sy, dx / d * STAFF_SPEED, dy / d * STAFF_SPEED,
            Progress.scaleDamage(Items.STAFF_DAMAGE, progress.level), magic = true, life = STAFF_LIFE))
        player.facing = if (dx >= 0f) 1 else -1
        staffCd = Items.STAFF_COOLDOWN
        SoundManager.play(SoundManager.SFX_ARROW)
    }

    private fun processTaps() {
        var changed = false
        while (true) {
            val t = taps.poll() ?: break
            // Layar -> dunia: tambah offset kamera
            val wx = t.x + camera.x
            val wy = t.y + camera.y
            SpritePool.TapPoint.recycle(t)
            val selId = inventory.selectedId()
            val info = Items.info(selId)

            // 1) Makan / minum ramuan
            if (info.heal > 0) {
                if (player.health < player.maxHealth) {
                    player.health = min(player.maxHealth, player.health + info.heal)
                    inventory.consumeSelected(); changed = true
                }
                continue
            }
            // 2) Busur / tongkat kristal: tembak ke arah tap (tidak perlu dekat)
            if (selId == Items.BOW) { shoot(wx, wy); continue }
            if (selId == Items.STAFF_CRYSTAL) { castStaff(wx, wy); continue }

            if (hypot(wx - player.centerX, wy - player.centerY) > REACH) continue

            // 3) Tap monster = serang (damage dari pedang yang dipegang, tangan kosong = 5)
            var hit = false
            for (m in monsters) {
                if (m.containsPoint(wx, wy)) {
                    if (attackCd <= 0f) meleeHit(m, info.damage)
                    hit = true; break
                }
            }
            if (hit) continue

            // 4) Hancurkan / pasang blok (tidak berlaku di arena: arena bukan tempat menambang)
            if (inArena) continue
            val tx = floor(wx / TILE_SIZE).toInt()
            val ty = floor(wy / TILE_SIZE).toInt()
            if (tx !in 0 until world.width || ty !in 0 until world.height) continue
            val cur = world.get(tx, ty)
            if (cur != Tiles.AIR) {
                if (ty == world.height - 1 || cur == Tiles.PORTAL) continue   // dasar dunia & portal tidak bisa ditambang
                val drop = when (cur) {
                    Tiles.GRASS -> Tiles.DIRT
                    Tiles.LEAVES -> if (chance(0.08f)) Items.APPLE else 0
                    Tiles.LAVA -> 0
                    else -> cur
                }
                if (drop != 0) { inventory.add(drop); SoundManager.play(SoundManager.SFX_PICKUP) }
                val oreCoin = when (cur.toInt()) {
                    Tiles.COPPER -> 1
                    Tiles.IRON -> 2
                    Tiles.GOLD -> 5
                    Tiles.DIAMOND -> 10
                    Tiles.CRYSTAL -> 8
                    else -> 0
                }
                if (oreCoin > 0) {
                    profile.coins += oreCoin
                    notifyHud()
                }
                val dustColor = when (cur.toInt()) {
                    Tiles.GRASS, Tiles.DIRT -> 0xFF8B5A2B.toInt()
                    Tiles.STONE, Tiles.COAL, Tiles.IRON -> 0xFF808080.toInt()
                    Tiles.COPPER -> 0xFFD2691E.toInt()
                    Tiles.GOLD -> 0xFFFFD700.toInt()
                    Tiles.DIAMOND -> 0xFF00E5FF.toInt()
                    Tiles.CRYSTAL -> 0xFFBA68C8.toInt()
                    Tiles.LAVA -> 0xFFFF3D00.toInt()
                    Tiles.MOSS_STONE -> 0xFF4E7D53.toInt()
                    Tiles.WOOD, Tiles.PLANK -> 0xFF7A5230.toInt()
                    Tiles.LEAVES -> 0xFF2E7D32.toInt()
                    Tiles.SAND -> 0xFFE0C068.toInt()
                    Tiles.SNOW, Tiles.ICE -> 0xFFE0F7FA.toInt()
                    else -> 0xFF808080.toInt()
                }
                SpritePool.emitDust(tx * TILE_SIZE + TILE_SIZE / 2f, ty * TILE_SIZE + TILE_SIZE / 2f, dustColor, 5)
                world.set(tx, ty, Tiles.AIR); refreshPixel(tx, ty)
                SoundManager.play(SoundManager.SFX_MINE)
                collectProgress(progress.onMine(cur))
                changed = true
            } else if (info.placeable) {
                val adjacent = world.get(tx - 1, ty) != Tiles.AIR || world.get(tx + 1, ty) != Tiles.AIR ||
                        world.get(tx, ty - 1) != Tiles.AIR || world.get(tx, ty + 1) != Tiles.AIR
                if (adjacent && !player.overlapsTile(tx, ty)) {
                    world.set(tx, ty, selId); refreshPixel(tx, ty)
                    inventory.consumeSelected()
                    SoundManager.play(SoundManager.SFX_PLACE)
                    changed = true
                }
            }
        }
        if (changed) notifyInv()
    }

    // ===================== Draw (game thread) =====================
    private fun rect(c: Canvas, color: Long, x: Float, y: Float, w: Float, h: Float) {
        paint.color = color.toInt()
        c.drawRect(x, y, x + w, y + h, paint)
    }

    private fun rectI(c: Canvas, color: Int, x: Float, y: Float, w: Float, h: Float) {
        paint.color = color
        c.drawRect(x, y, x + w, y + h, paint)
    }

    private fun lerpColor(a: Int, b: Int, t: Float): Int = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt()
    )

    fun drawGame(canvas: Canvas) { synchronized(lock) { render(canvas) } }

    private fun render(canvas: Canvas) {
        val vw = width; val vh = height
        if (vw == 0 || vh == 0) return
        if (state == GameState.MAP) { drawFullMap(canvas, vw, vh); return }

        camera.follow(player, vw, vh, world.width * TILE_SIZE, world.height * TILE_SIZE)
        val light = daylight()
        canvas.drawColor(if (inArena) lerpColor(0xFF140826.toInt(), 0xFF5E3A8C.toInt(), light)   // langit alien
                         else lerpColor(0xFF0B1030.toInt(), 0xFF87CEEB.toInt(), light))

        // Bintang (malam)
        if (light < 0.8f) {
            val a = ((1f - light) * 255f).toInt().coerceIn(0, 255)
            paint.color = Color.argb(a, 255, 255, 255)
            var i = 0
            while (i < stars.size) {
                val sx = stars[i] * vw; val sy = stars[i + 1] * vh * 0.6f
                canvas.drawRect(sx, sy, sx + 3f, sy + 3f, paint)
                i += 2
            }
        }
        // Matahari (0..0.5 hari) dan bulan (0.5..1) bergerak melengkung dari kiri ke kanan
        val sp = dayTime / DAY_LEN * 2f
        val isSun = sp <= 1f
        val q = if (isSun) sp else sp - 1f
        paint.color = if (isSun) 0xFFFFE066.toInt() else 0xFFEFEFF5.toInt()
        canvas.drawCircle(vw * q, vh * 0.55f - sin(q * 3.1415927f) * vh * 0.45f, if (isSun) 55f else 40f, paint)

        // Viewport culling & chunk loading: minta chunk yang terlihat di kamera + buffer margin
        val startX = max(0, floor(camera.x / TILE_SIZE).toInt())
        val endX = min(world.width - 1, floor((camera.x + vw) / TILE_SIZE).toInt())
        val startY = max(0, floor(camera.y / TILE_SIZE).toInt())
        val endY = min(world.height - 1, floor((camera.y + vh) / TILE_SIZE).toInt())

        val minCx = (startX / Chunk.SIZE - 1).coerceAtLeast(0)
        val maxCx = (endX / Chunk.SIZE + 1).coerceAtMost(world.chunkCols - 1)
        val minCy = (startY / Chunk.SIZE - 1).coerceAtLeast(0)
        val maxCy = (endY / Chunk.SIZE + 1).coerceAtMost(world.chunkRows - 1)
        world.requestChunks(minCx, maxCx, minCy, maxCy)

        canvas.save()
        canvas.translate(-camera.x, -camera.y)

        for (tx in startX..endX) for (ty in startY..endY) {
            val t = world.get(tx, ty)
            val l = tx * TILE_SIZE; val tp = ty * TILE_SIZE
            if (t == Tiles.AIR) {
                if (ty > world.surfaceY(tx) + 1) rect(canvas, 0xFF3B2A1E, l, tp, TILE_SIZE, TILE_SIZE)
            } else drawTile(canvas, t, l, tp, tx, ty)
        }

        for (i in monsters.indices) drawMonster(canvas, monsters[i])
        for (i in arrows.indices) {
            val a = arrows[i]
            if (a.magic) {
                // Bola sihir kristal: inti terang + pendar ungu (gaya kotak piksel)
                paint.color = 0x66BA68C8
                canvas.drawRect(a.x - 12f, a.y - 12f, a.x + 12f, a.y + 12f, paint)
                paint.color = 0xFFE1BEE7.toInt()
                canvas.drawRect(a.x - 6f, a.y - 6f, a.x + 6f, a.y + 6f, paint)
                continue
            }
            paint.color = 0xFFEEEEEE.toInt()
            canvas.drawLine(a.x - a.vx * 0.03f, a.y - a.vy * 0.03f, a.x, a.y, paint)
        }
        for (p in SpritePool.particles) {
            if (p.active) {
                paint.color = p.color
                canvas.drawRect(p.x, p.y, p.x + p.size, p.y + p.size, paint)
            }
        }
        for (d in SpritePool.damageTexts) {
            if (d.active) {
                textPaint.color = d.color
                textPaint.textSize = 14f * density
                textPaint.alpha = ((d.life / 0.65f).coerceIn(0f, 1f) * 255).toInt()
                canvas.drawText(d.text, d.x, d.y, textPaint)
            }
        }
        if (invuln <= 0f || (invuln * 10f).toInt() % 2 == 0) drawPlayer(canvas)
        canvas.restore()

        // Gelap: malam, dan makin dalam di bawah tanah
        val nightA = ((1f - light) * 150f).toInt()
        val ptx = (player.centerX / TILE_SIZE).toInt()
        val depth = max(0f, player.centerY / TILE_SIZE - world.surfaceY(ptx) - 4f)
        val depthA = min(110, (depth * 1.2f).toInt())
        val a = max(nightA, depthA)
        if (a > 0) {
            paint.color = Color.argb(a, 5, 8, 30)
            canvas.drawRect(0f, 0f, vw.toFloat(), vh.toFloat(), paint)
        }

        if (inArena) mmRect.setEmpty() else drawMiniMap(canvas)   // minimap hanya untuk dunia tambang
        drawBossBar(canvas, vw)
    }

    /** Bar HP boss besar di atas layar selama pertarungan boss. */
    private fun drawBossBar(c: Canvas, vw: Int) {
        val b = bossDirector.active ?: return
        if (b.hp <= 0) return
        val def = Bosses.get(b.type.boss)
        val d = density
        // Di celah atas antara minimap (kiri) dan tombol TAS/PETA/MENU (kanan, ~300dp), di atas pesan SISTEM.
        // Layar terlalu sempit: jatuh ke atas hotbar.
        val gapL = (if (mmRect.isEmpty) 0f else mmRect.right) + 20f * d
        val gapR = vw - 310f * d
        val bh = 12f * d
        val bw: Float; val left: Float; val top: Float
        if (gapR - gapL >= 240f * d) {
            bw = min(gapR - gapL, 460f * d); left = (gapL + gapR - bw) / 2f; top = 34f * d
        } else {
            bw = min(vw * 0.40f, 460f * d); left = (vw - bw) / 2f; top = c.height - 86f * d
        }
        bossBarPaint.textSize = 15f * d
        c.drawText(def.barLabel, left + bw / 2f, top - 8f * d, bossBarPaint)
        rect(c, 0xCC000000, left - 3f, top - 3f, bw + 6f, bh + 6f)
        rect(c, 0xFF4A0000, left, top, bw, bh)
        rectI(c, def.color, left, top, bw * (b.hp.toFloat() / b.maxHp).coerceIn(0f, 1f), bh)
        if (b.phase2) rect(c, 0x55FF1744, left, top, bw, bh)
    }

    private fun drawMiniMap(c: Canvas) {
        val d = density
        val mw = 150f * d; val mh = 90f * d; val left = 8f * d; val top = 8f * d
        mmRect.set(left, top, left + mw, top + mh)
        val ptx = (player.centerX / TILE_SIZE).toInt()
        val pty = (player.centerY / TILE_SIZE).toInt()
        val sl = (ptx - MINI_W / 2).coerceIn(0, world.width - MINI_W)
        val st = (pty - MINI_H / 2).coerceIn(0, world.height - MINI_H)
        srcRect.set(sl, st, sl + MINI_W, st + MINI_H)

        paint.color = Color.BLACK
        c.drawRect(left - 3f, top - 3f, left + mw + 3f, top + mh + 3f, paint)
        c.drawBitmap(mapBmp, srcRect, mmRect, mapPaint)

        val s = mw / MINI_W
        paint.color = 0xFFFF3B30.toInt()                       // monster = titik merah
        for (i in monsters.indices) {
            val m = monsters[i]
            val mx = m.centerX / TILE_SIZE - sl; val my = m.centerY / TILE_SIZE - st
            if (mx >= 0f && mx <= MINI_W && my >= 0f && my <= MINI_H) c.drawCircle(left + mx * s, top + my * s, 2.5f * d, paint)
        }
        paint.color = Color.WHITE                              // pemain = titik putih
        c.drawCircle(left + (player.centerX / TILE_SIZE - sl) * s, top + (player.centerY / TILE_SIZE - st) * s, 4f * d, paint)
    }

    private fun drawFullMap(c: Canvas, vw: Int, vh: Int) {
        val d = density
        // Latar: gradien biru malam -> ungu (bukan hitam polos) + bintang tipis
        if (mapBgH != vh) {
            mapBgH = vh
            mapBgPaint.shader = LinearGradient(0f, 0f, 0f, vh.toFloat(), 0xFF1B2A4A.toInt(), 0xFF2D1838.toInt(), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, vw.toFloat(), vh.toFloat(), mapBgPaint)
        paint.color = 0x55FFFFFF
        var si = 0
        while (si < stars.size) { c.drawRect(stars[si] * vw, stars[si + 1] * vh, stars[si] * vw + 2f, stars[si + 1] * vh + 2f, paint); si += 2 }

        val mw = miningWorld
        val s0 = min((vw - 40f * d) / mw.width, (vh - 56f * d) / mw.height)   // skala agar muat layar
        val scale = s0 * mapZoom
        mapScale = scale
        val ptx = if (inArena) returnX / TILE_SIZE else player.centerX / TILE_SIZE
        val pty = if (inArena) returnY / TILE_SIZE else player.centerY / TILE_SIZE
        // Zoom 1x = seluruh dunia. Zoom lebih besar = berpusat di pemain (+ geser).
        val cx = if (mapZoom == 1) mw.width / 2f else (ptx + panX).coerceIn(0f, mw.width.toFloat())
        val cy = if (mapZoom == 1) mw.height / 2f else (pty + panY).coerceIn(0f, mw.height.toFloat())
        val left = vw / 2f - cx * scale
        val top = vh / 2f - cy * scale
        dstRect.set(left, top, left + mw.width * scale, top + mw.height * scale)
        paint.color = 0xFF0E1424.toInt()
        c.drawRect(dstRect.left - 4f, dstRect.top - 4f, dstRect.right + 4f, dstRect.bottom + 4f, paint)
        c.drawBitmap(mapBmp, null, dstRect, mapPaint)
        c.drawRect(dstRect, borderPaint)

        textPaint.textSize = 12f * d
        if (mw.hasBossSites) {
            // Batas & nama area (garis putus-putus di kedalaman awal tiap area)
            for (z in Zones.list()) {
                val zy = top + (WorldMap.BASE_SURFACE + z.startDepth) * scale
                if (z != Zone.SURFACE) {
                    paint.color = 0x66FFFFFF
                    var dx = max(left, 0f)
                    val endX = min(left + mw.width * scale, vw.toFloat())
                    while (dx < endX) { c.drawRect(dx, zy, dx + 10f * d, zy + 1.5f * d, paint); dx += 18f * d }
                }
                textPaint.color = z.mapColor
                c.drawText(z.title, max(left, 0f) + 6f * d, (if (z == Zone.SURFACE) top + 14f * d else zy + 14f * d), textPaint)
            }
            // Penanda boss: ikon kepala alien + nama + level; yang sudah kalah dicentang & pudar
            val mask = progress.bossMask
            val sites = mw.bossSites
            for (i in sites.indices) {
                val st = sites[i]
                val def = Bosses.get(st.boss)
                val done = Bosses.isDefeated(mask, st.boss)
                val locked = st.boss == Bosses.FINAL && !Bosses.finalUnlocked(mask)
                val bx = left + (st.cx + 0.5f) * scale
                val by = top + (st.floorY - st.h / 2f) * scale
                drawBossMarker(c, bx, by, def.color, done, locked)
                val sub = when { done -> "✓ dikalahkan"; locked -> "tersegel (kalahkan 4 penjaga)"; else -> def.zone.title }
                val lx = bx + 13f * d
                // Label di atas penanda bila dekat tepi bawah peta; latar gelap agar terbaca di atas tile
                val ly = if (by > dstRect.bottom - 30f * d) by - 26f * d else by
                val lw = max(textPaint.measureText(def.mapLabel), textPaint.measureText(sub))
                paint.color = 0xB0000000.toInt()
                c.drawRoundRect(lx - 4f * d, ly - 15f * d, lx + lw + 4f * d, ly + 16f * d, 4f * d, 4f * d, paint)
                textPaint.color = if (done) 0x99FFFFFF.toInt() else Color.WHITE
                c.drawText(def.mapLabel, lx, ly - 2f * d, textPaint)
                textPaint.color = when { done -> 0xFF69F0AE.toInt(); locked -> 0xFFFFB74D.toInt(); else -> def.color }
                c.drawText(sub, lx, ly + 12f * d, textPaint)
            }
        } else {
            textPaint.color = 0xFFFFB74D.toInt()
            c.drawText("Dunia lama: belum ada area & arena boss. MENU (pause) > DUNIA BARU (PROGRES TETAP)",
                left + 8f * d, top + 16f * d, textPaint)
        }

        // Penanda pemain berkedip
        val px = left + ptx * scale; val py = top + pty * scale
        paint.color = Color.WHITE
        c.drawCircle(px, py, max(7f * d, scale * 2f), paint)
        paint.color = if ((System.currentTimeMillis() / 400) % 2L == 0L) 0xFFFF3B30.toInt() else 0xFFFFEB3B.toInt()
        c.drawCircle(px, py, max(5f * d, scale * 1.6f), paint)
        textPaint.color = Color.WHITE
        c.drawText(profile.nick, px + 9f * d, py - 8f * d, textPaint)

        textPaint.textSize = 14f * d
        textPaint.color = Color.WHITE
        val depth = (pty - mw.surfaceY(ptx.toInt())).toInt()
        c.drawText("Posisi X:${ptx.toInt()} Y:${pty.toInt()}  |  Kedalaman: ${max(0, depth)} (${Zones.at(depth).title})  |  Zoom ${mapZoom}x" +
                (if (mapZoom > 1) "  |  geser layar untuk menggeser peta" else ""), 16f * d, vh - 14f * d, textPaint)
    }

    /** Ikon boss di peta: kepala alien (lingkaran + mata). Kalah = pudar + centang, tersegel = gembok. */
    private fun drawBossMarker(c: Canvas, x: Float, y: Float, color: Int, done: Boolean, locked: Boolean) {
        val d = density
        val r = 9f * d
        markerPaint.color = Color.BLACK
        markerPaint.alpha = if (done) 110 else 255
        c.drawCircle(x, y, r + 2f * d, markerPaint)
        markerPaint.color = color
        markerPaint.alpha = if (done) 110 else 255
        c.drawCircle(x, y, r, markerPaint)
        markerPaint.color = Color.BLACK
        markerPaint.alpha = if (done) 110 else 255
        c.drawRect(x - 5f * d, y - 2f * d, x - 1.5f * d, y + 2f * d, markerPaint)
        c.drawRect(x + 1.5f * d, y - 2f * d, x + 5f * d, y + 2f * d, markerPaint)
        if (done) {
            markerPaint.color = 0xFF69F0AE.toInt()
            markerPaint.strokeWidth = 3f * d
            c.drawLine(x - 6f * d, y, x - 1f * d, y + 5f * d, markerPaint)
            c.drawLine(x - 1f * d, y + 5f * d, x + 8f * d, y - 6f * d, markerPaint)
        } else if (locked) {
            markerPaint.color = 0xFFFFB74D.toInt()
            c.drawRect(x + 4f * d, y + 3f * d, x + 12f * d, y + 10f * d, markerPaint)
        }
    }

    // Tekstur tile: pakai sprite sheet jika tersedia, fallback ke rect primitif
    private fun drawTile(c: Canvas, t: Int, l: Float, tp: Float, tx: Int, ty: Int) {
        // Coba render pakai spritesheet Kenney jika didukung
        if (TileRenderer.isReady && TileRenderer.drawTile(c, t, l, tp)) {
            return
        }
        // Fallback: rect primitif (zero-allocation)
        val h = (tx * 73856093) xor (ty * 19349663)
        val a = ((h ushr 4) and 3) * 8f
        val b = ((h ushr 9) and 3) * 8f
        val s = TILE_SIZE
        when (t) {
            Tiles.DIRT, Tiles.GRASS -> {
                rect(c, 0xFF8B5A2B, l, tp, s, s)
                rect(c, 0xFF6B4220, l + 6f + a, tp + 10f + b, 10f, 8f)
                rect(c, 0xFF6B4220, l + 40f - a, tp + 40f - b / 2f, 8f, 8f)
                rect(c, 0xFFA06A35, l + 12f + b / 2f, tp + 44f - a / 2f, 6f, 6f)
                if (t == Tiles.GRASS) {
                    rect(c, 0xFF2E7D32, l, tp + 12f, s, 6f)
                    rect(c, 0xFF3FA535, l, tp, s, 14f)
                    rect(c, 0xFF3FA535, l + 4f + a, tp + 14f, 8f, 8f)
                }
            }
            Tiles.STONE -> {
                rect(c, 0xFF808080, l, tp, s, s)
                rect(c, 0xFF666666, l + 8f + a, tp + 10f + b, 18f, 12f)
                rect(c, 0xFF9A9A9A, l + 30f - a, tp + 34f - b / 2f, 16f, 10f)
            }
            Tiles.COPPER -> drawOre(c, l, tp, a, b, 0xFFE07B39, 0xFFF5B27A)
            Tiles.COAL -> drawOre(c, l, tp, a, b, 0xFF1A1A1A, 0xFF444444)
            Tiles.IRON -> drawOre(c, l, tp, a, b, 0xFFD2A98C, 0xFFF0D5C0)
            Tiles.GOLD -> drawOre(c, l, tp, a, b, 0xFFFFC107, 0xFFFFF176)
            Tiles.DIAMOND -> drawOre(c, l, tp, a, b, 0xFF26C6DA, 0xFFB2EBF2)
            Tiles.WOOD -> {
                rect(c, 0xFF7A5230, l, tp, s, s)
                rect(c, 0xFF4E3419, l + 10f, tp, 6f, s)
                rect(c, 0xFF4E3419, l + 44f, tp, 6f, s)
                rect(c, 0xFF93653A, l + 26f, tp, 5f, s)
            }
            Tiles.LEAVES -> {
                rect(c, 0xFF2F8F3A, l, tp, s, s)
                rect(c, 0xFF1F6B2A, l + 8f + a, tp + 8f + b, 14f, 14f)
                rect(c, 0xFF1F6B2A, l + 38f - a, tp + 36f - b / 2f, 14f, 12f)
                rect(c, 0xFF52B857, l + 30f - b, tp + 6f + a, 10f, 10f)
            }
            Tiles.PLANK -> {
                rect(c, 0xFFC8924F, l, tp, s, s)
                rect(c, 0xFF8F6428, l, tp + 20f, s, 4f)
                rect(c, 0xFF8F6428, l, tp + 42f, s, 4f)
                rect(c, 0xFF8F6428, l + 32f, tp, 4f, 20f)
                rect(c, 0xFF5A3F1A, l + 6f, tp + 8f, 4f, 4f)
                rect(c, 0xFF5A3F1A, l + 54f, tp + 8f, 4f, 4f)
            }
            Tiles.SAND -> rect(c, 0xFFE0C870, l, tp, s, s)
            Tiles.SNOW -> rect(c, 0xFFF0F4F8, l, tp, s, s)
            Tiles.ICE -> {
                rect(c, 0xFFB0E0E6, l, tp, s, s)
                rect(c, 0xFFE0FFFF, l + 4f + a, tp + 4f + b, 12f, 8f)
            }
            Tiles.WATER -> rect(c, 0xFF1976D2, l, tp, s, s)
            Tiles.CACTUS -> {
                rect(c, 0xFF2E7D32, l + 12f, tp, 40f, s)
                rect(c, 0xFF1B5E20, l + 2f, tp + 16f, 10f, 12f)
                rect(c, 0xFF1B5E20, l + 52f, tp + 24f, 10f, 12f)
            }
            Tiles.MUSHROOM -> {
                rect(c, 0xFFD7CCC8, l + 26f, tp + 32f, 12f, 32f)
                rect(c, 0xFFD32F2F, l + 14f, tp + 12f, 36f, 22f)
                rect(c, 0xFFFFFFFF, l + 20f, tp + 16f, 6f, 6f)
                rect(c, 0xFFFFFFFF, l + 38f, tp + 20f, 6f, 6f)
            }
            Tiles.CHEST -> {
                rect(c, 0xFF795548, l + 8f, tp + 16f, 48f, 48f)
                rect(c, 0xFFFFD700, l + 28f, tp + 32f, 8f, 12f)
            }
            Tiles.LAVA -> {
                rect(c, 0xFFFF3D00, l, tp, s, s)
                rect(c, 0xFFFF9100, l + 6f + a, tp + 8f + b, 18f, 14f)
                rect(c, 0xFFFFEA00, l + 28f - a, tp + 28f - b, 14f, 10f)
            }
            Tiles.CRYSTAL -> {
                rect(c, 0xFF4A148C, l, tp, s, s)
                rect(c, 0xFFBA68C8, l + 10f + a, tp + 10f + b, 16f, 20f)
                rect(c, 0xFF00E5FF, l + 30f - a, tp + 24f - b, 12f, 16f)
                rect(c, 0xFFEDE7F6, l + 14f + a, tp + 14f + b, 6f, 8f)
            }
            Tiles.MOSS_STONE -> {
                rect(c, 0xFF616161, l, tp, s, s)
                rect(c, 0xFF2E7D32, l + 6f + a, tp + 6f + b, 18f, 12f)
                rect(c, 0xFF388E3C, l + 32f - a, tp + 32f - b, 16f, 12f)
            }
            Tiles.PORTAL -> {
                // Portal pulang: redup & bergaris saat tersegel, terang berdenyut setelah Komandan kalah
                val open = progress.finished
                val pulse = ((System.currentTimeMillis() / 120L + tx + ty) % 6L).toFloat()
                rect(c, if (open) 0xFF004D60 else 0xFF1A1030, l, tp, s, s)
                rect(c, if (open) 0xFF00E5FF else 0xFF5E35B1, l + 8f, tp + pulse * 4f, s - 16f, 18f)
                rect(c, if (open) 0xFFE0F7FA else 0xFF9575CD, l + 20f, tp + 30f - pulse * 2f, s - 40f, 10f)
                if (!open) rect(c, 0xAA000000, l, tp + 28f, s, 6f)
            }
        }
    }

    private fun drawOre(c: Canvas, l: Float, tp: Float, a: Float, b: Float, main: Long, shine: Long) {
        rect(c, 0xFF808080, l, tp, TILE_SIZE, TILE_SIZE)
        rect(c, 0xFF666666, l + 8f + a, tp + 10f + b, 18f, 12f)
        rect(c, main, l + 12f, tp + 12f, 14f, 14f)
        rect(c, main, l + 36f, tp + 22f, 14f, 14f)
        rect(c, main, l + 20f, tp + 40f, 14f, 14f)
        rect(c, shine, l + 15f, tp + 15f, 5f, 5f)
        rect(c, shine, l + 39f, tp + 25f, 5f, 5f)
    }

    private fun drawMonster(c: Canvas, m: Monster) {
        val x = m.x; val y = m.y; val w = m.width
        val f = m.facing
        if (m.type.isBoss) { drawBoss(c, m); return }
        when (m.type) {
            MonsterType.ALIEN_SCOUT -> {
                rect(c, 0xFF455A64, x + 6f, y + 26f, w - 12f, 34f)                      // zirah
                rect(c, 0xFF7CB342, x + 4f, y, w - 8f, 26f)                             // kepala hijau
                rect(c, 0xFF00E5FF, if (f > 0) x + w - 20f else x + 6f, y + 8f, 14f, 6f) // visor
                rect(c, 0xFF263238, x + 8f, y + 60f, 10f, 20f)
                rect(c, 0xFF263238, x + w - 18f, y + 60f, 10f, 20f)
            }
            MonsterType.DRONE -> {
                paint.color = 0xFF90A4AE.toInt()
                tmpRect.set(x, y + 8f, x + w, y + m.height)
                c.drawRoundRect(tmpRect, 10f, 10f, paint)
                rect(c, 0xFF37474F, x + 4f + (m.flap * 40f % 8f), y, w - 16f, 6f)        // baling-baling
                rect(c, 0xFFFF1744, x + w / 2f - 4f, y + 14f, 8f, 8f)                    // lampu sensor
            }
            MonsterType.SLIME -> {
                paint.color = 0xFF3FA84A.toInt()
                tmpRect.set(x, y + 6f, x + w, y + m.height)
                c.drawRoundRect(tmpRect, 18f, 18f, paint)
                rect(c, 0xFF8BE594, x + 10f, y + 12f, 14f, 8f)
                rect(c, 0xFF000000, x + 14f, y + 22f, 8f, 10f)
                rect(c, 0xFF000000, x + 36f, y + 22f, 8f, 10f)
            }
            MonsterType.ZOMBIE -> {
                rect(c, 0xFF2B3A67, x + 4f, y + 58f, 12f, 26f)
                rect(c, 0xFF2B3A67, x + w - 16f, y + 58f, 12f, 26f)
                rect(c, 0xFF3E7F8F, x, y + 26f, w, 34f)
                rect(c, 0xFF6FAF5A, x + 4f, y, w - 8f, 26f)
                rect(c, 0xFF6FAF5A, if (f > 0) x + w else x - 22f, y + 30f, 22f, 8f)
                rect(c, 0xFFD50000, if (f > 0) x + w - 14f else x + 6f, y + 10f, 8f, 8f)
            }
            MonsterType.SKELETON -> {
                rect(c, 0xFFE8E8E0, x + 8f, y + 58f, 6f, 26f)
                rect(c, 0xFFE8E8E0, x + w - 14f, y + 58f, 6f, 26f)
                rect(c, 0xFFE8E8E0, x + 10f, y + 24f, w - 20f, 36f)
                for (i in 0..2) rect(c, 0xFF555555, x + 10f, y + 30f + i * 8f, w - 20f, 3f)
                rect(c, 0xFFE8E8E0, x + 2f, y, w - 4f, 24f)
                rect(c, 0xFF222222, x + 8f, y + 8f, 6f, 6f)
                rect(c, 0xFF222222, x + w - 14f, y + 8f, 6f, 6f)
                rect(c, 0xFFE8E8E0, if (f > 0) x + w - 6f else x - 14f, y + 28f, 20f, 5f)
            }
            MonsterType.BAT -> {
                val flap = sin(m.flap * 18f) * 8f
                rect(c, 0xFF3A2A4D, x - 8f, y + 4f + flap, 20f, 8f)
                rect(c, 0xFF3A2A4D, x + w - 12f, y + 4f - flap, 20f, 8f)
                paint.color = 0xFF4A3563.toInt()
                tmpRect.set(x + 8f, y + 4f, x + w - 8f, y + m.height)
                c.drawRoundRect(tmpRect, 8f, 8f, paint)
                rect(c, 0xFFFF1744, x + 12f, y + 10f, 4f, 4f)
                rect(c, 0xFFFF1744, x + w - 16f, y + 10f, 4f, 4f)
            }
            MonsterType.SPIDER -> {
                paint.color = 0xFF212121.toInt()
                tmpRect.set(x + 6f, y + 6f, x + w - 6f, y + m.height)
                c.drawRoundRect(tmpRect, 10f, 10f, paint)
                rect(c, 0xFFFF1744, if (f > 0) x + w - 14f else x + 6f, y + 10f, 4f, 4f)
                rect(c, 0xFFFF1744, if (f > 0) x + w - 8f else x + 12f, y + 10f, 4f, 4f)
                rect(c, 0xFF424242, x - 4f, y + 14f, 6f, 16f)
                rect(c, 0xFF424242, x + w - 2f, y + 14f, 6f, 16f)
            }
            MonsterType.GOLEM -> {
                rect(c, 0xFF546E7A, x + 4f, y + 20f, w - 8f, 42f)
                rect(c, 0xFF78909C, x + 8f, y, w - 16f, 22f)
                rect(c, 0xFFFFD54F, if (f > 0) x + w - 18f else x + 10f, y + 8f, 6f, 6f)
                rect(c, 0xFF455A64, if (f > 0) x + w - 6f else x - 12f, y + 24f, 16f, 36f)
                rect(c, 0xFF37474F, x + 6f, y + 62f, 16f, 30f)
                rect(c, 0xFF37474F, x + w - 22f, y + 62f, 16f, 30f)
            }
            else -> {}
        }
        // Monster area dalam (lebih kuat) diberi aura tipis
        if (m.maxHp > m.type.hp) rect(c, 0x33FF5722, x - 2f, y - 2f, w + 4f, m.height + 4f)
        if (m.hp < m.maxHp) {
            val barW = w
            val barH = 5f
            val barX = x
            val barY = y - 10f
            rect(c, 0xFF000000, barX - 1f, barY - 1f, barW + 2f, barH + 2f)
            rect(c, 0xFF550000, barX, barY, barW, barH)
            val pct = (m.hp.toFloat() / m.maxHp).coerceIn(0f, 1f)
            val hpColor = if (pct > 0.4f) 0xFF4CAF50 else 0xFFE53935
            rect(c, hpColor, barX, barY, barW * pct, barH)
        }
    }

    /** Gambar 5 boss alien (gaya kotak piksel). Ancang-ancang serangan = tubuh berkedip putih. */
    private fun drawBoss(c: Canvas, m: Monster) {
        val x = m.x; val y = m.y; val w = m.width; val h = m.height
        val f = m.facing
        val front = if (f > 0) x + w else x            // sisi depan
        when (m.type) {
            MonsterType.BOSS_ZORGATH -> {               // alien buas berotot, zirah kawah, cakar
                rect(c, 0xFF33691E, x + 14f, y + 78f, 18f, 26f); rect(c, 0xFF33691E, x + w - 32f, y + 78f, 18f, 26f)
                rect(c, 0xFF558B2F, x + 4f, y + 30f, w - 8f, 50f)
                rect(c, 0xFF37474F, x + 10f, y + 40f, w - 20f, 22f)
                rect(c, 0xFF7CB342, x + 12f, y, w - 24f, 32f)
                rect(c, 0xFFFFEB3B, if (f > 0) x + w - 30f else x + 16f, y + 10f, 14f, 8f)
                rect(c, 0xFF7CB342, if (f > 0) x + w - 4f else x - 18f, y + 44f, 22f, 12f)
                for (k in 0..2) rect(c, 0xFFEEEEEE, if (f > 0) x + w + 14f else x - 22f, y + 42f + k * 6f, 8f, 3f)
                rect(c, 0xFF8BC34A, x + 18f, y - 8f, 6f, 10f); rect(c, 0xFF8BC34A, x + w - 24f, y - 8f, 6f, 10f)
            }
            MonsterType.BOSS_KRELL -> {                 // alien penggali berlapis baja dengan lengan bor
                rect(c, 0xFF455A64, x + 10f, y + 72f, 22f, 24f); rect(c, 0xFF455A64, x + w - 32f, y + 72f, 22f, 24f)
                rect(c, 0xFF78909C, x + 2f, y + 24f, w - 4f, 50f)
                for (k in 0..3) rect(c, 0xFF546E7A, x + 2f, y + 30f + k * 12f, w - 4f, 3f)
                rect(c, 0xFF607D8B, x + 16f, y, w - 32f, 28f)
                rect(c, 0xFFFF6F00, if (f > 0) x + w - 34f else x + 18f, y + 10f, 16f, 6f)
                val bx = if (f > 0) x + w - 4f else x - 40f
                rect(c, 0xFF9E9E9E, bx, y + 40f, 44f, 18f)
                rect(c, 0xFFBDBDBD, if (f > 0) bx + 44f else bx - 14f, y + 44f, 14f, 10f)
                rect(c, 0xFF616161, bx + ((m.flap * 120f) % 36f), y + 40f, 4f, 18f)
            }
            MonsterType.BOSS_VYREX -> {                 // ratu kristal bersayap
                val flap = sin(m.flap * 10f) * 10f
                rect(c, 0x99CE93D8, x - 22f, y + 8f + flap, 34f, 26f); rect(c, 0x99CE93D8, x + w - 12f, y + 8f - flap, 34f, 26f)
                rect(c, 0xFF6A1B9A, x + 14f, y + 18f, w - 28f, h - 18f)
                rect(c, 0xFFBA68C8, x + 22f, y + 24f, w - 44f, 18f)
                rect(c, 0xFF8E24AA, x + 24f, y, w - 48f, 22f)
                rect(c, 0xFF00E5FF, if (f > 0) x + w - 40f else x + 30f, y + 8f, 10f, 6f)
                for (k in 0..2) rect(c, 0xFFE1BEE7, x + 28f + k * 12f, y - 10f + (k % 2) * 4f, 6f, 12f)   // mahkota
            }
            MonsterType.BOSS_MAGMOR -> {                // titan batu lava
                rect(c, 0xFF3E2723, x + 10f, y + 88f, 28f, 32f); rect(c, 0xFF3E2723, x + w - 38f, y + 88f, 28f, 32f)
                rect(c, 0xFF4E342E, x, y + 30f, w, 60f)
                rect(c, 0xFFFF6D00, x + 14f, y + 44f, w - 50f, 4f); rect(c, 0xFFFF9100, x + 40f, y + 60f, 4f, 24f)
                rect(c, 0xFFFF3D00, x + 20f, y + 74f, 30f, 4f)
                rect(c, 0xFF5D4037, x + 20f, y, w - 40f, 34f)
                rect(c, 0xFFFFEA00, if (f > 0) x + w - 40f else x + 26f, y + 12f, 14f, 8f)
                rect(c, 0xFF4E342E, if (f > 0) x + w - 6f else x - 24f, y + 36f, 30f, 40f)
            }
            MonsterType.BOSS_COMMANDER -> {             // komandan berzirah hitam, jubah merah, pedang energi
                rect(c, 0xFFB71C1C, if (f > 0) x - 10f else x + w - 8f, y + 30f, 18f, 70f)      // jubah
                rect(c, 0xFF212121, x + 12f, y + 84f, 18f, 32f); rect(c, 0xFF212121, x + w - 30f, y + 84f, 18f, 32f)
                rect(c, 0xFF263238, x + 4f, y + 30f, w - 8f, 56f)
                rect(c, 0xFFFFD600, x + 4f, y + 30f, w - 8f, 4f); rect(c, 0xFFFFD600, x + w / 2f - 3f, y + 34f, 6f, 50f)
                rect(c, 0xFF37474F, x + 12f, y, w - 24f, 32f)
                rect(c, 0xFFFF1744, if (f > 0) x + w - 32f else x + 14f, y + 12f, 18f, 6f)        // visor
                rect(c, 0xFF455A64, x + 20f, y - 10f, w - 40f, 10f)
                rect(c, 0xFF616161, front - (if (f > 0) 0f else 10f), y + 48f, 10f, 10f)
                rect(c, if (m.phase2) 0xFFFF1744 else 0xFF00E5FF, if (f > 0) front + 8f else front - 58f, y + 50f, 50f, 6f)
            }
            else -> {}
        }
        if (m.telegraph > 0f && ((m.telegraph * 20f).toInt() % 2 == 0)) rect(c, 0x88FFFFFF, x, y, w, h)
        // Nama + level di atas boss
        val def = Bosses.get(m.type.boss)
        namePaint.textSize = 13f * density
        namePaint.color = def.color
        c.drawText(def.mapLabel, m.centerX, y - 18f, namePaint)
        namePaint.color = Color.WHITE
    }

    private fun drawPlayer(c: Canvas) {
        val px = player.x; val py = player.y; val w = player.width
        val d = player.facing

        // Perisai terbaik di punggung
        val sh = bestShield()
        if (sh != 0) {
            val sx = if (d > 0) px - 14f else px + w - 2f
            rect(c, 0xFF3E2A12, sx - 2f, py + 34f, 20f, 40f)
            rectI(c, Items.info(sh).color, sx, py + 36f, 16f, 36f)
        }

        CharacterRenderer.draw(c, paint, profile, px, py, d)

        // Armor terpakai: zirah menutup badan, helm menutup atas kepala (warna bahan)
        val chest = bestArmor(Items.SLOT_CHEST)
        if (chest != 0) {
            rect(c, 0xFF2A2A2A, px - 1f, py + 29f, w + 2f, 22f)
            rectI(c, Items.info(chest).color, px + 1f, py + 30f, w - 2f, 19f)
            rect(c, 0x33FFFFFF, px + 4f, py + 32f, w - 8f, 4f)
        }
        val helm = bestArmor(Items.SLOT_HELM)
        if (helm != 0) {
            rect(c, 0xFF2A2A2A, px + 2f, py - 5f, 36f, 13f)
            rectI(c, Items.info(helm).color, px + 3f, py - 4f, 34f, 11f)
            rect(c, 0x33FFFFFF, px + 6f, py - 3f, 28f, 3f)
        }

        // Item di tangan: pedang atau busur
        val sel = inventory.selectedId()
        val info = Items.info(sel)
        if (info.damage > 0) {
            if (d > 0) {
                rect(c, 0xFF5B3A1E, px + w - 4f, py + 44f, 10f, 8f)
                rectI(c, info.color, px + w + 6f, py + 42f, 34f, 6f)
            } else {
                rect(c, 0xFF5B3A1E, px - 6f, py + 44f, 10f, 8f)
                rectI(c, info.color, px - 40f, py + 42f, 34f, 6f)
            }
        } else if (sel == Items.STAFF_CRYSTAL) {
            // Tongkat: gagang kayu + kristal di ujung
            val sx = if (d > 0) px + w + 4f else px - 10f
            rect(c, 0xFF6B4423, sx, py + 18f, 6f, 46f)
            rect(c, 0xFF7B1FA2, sx - 4f, py + 6f, 14f, 14f)
            rect(c, 0xFFE1BEE7, sx - 1f, py + 9f, 6f, 6f)
        } else if (sel == Items.BOW) {
            val bx = if (d > 0) px + w + 8f else px - 14f
            rect(c, 0xFF6B4423, bx, py + 26f, 6f, 40f)
            rect(c, 0xFFEEEEEE, bx + (if (d > 0) -3f else 8f), py + 28f, 2f, 36f)
        }

        namePaint.textSize = 14f * density
        c.drawText(profile.nick, player.centerX, py - 14f - CharacterRenderer.headroom(profile), namePaint)   // naik bila topi tinggi
    }

    // ===================== Input sentuh (UI thread) =====================
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (state == GameState.MAP) {                       // geser peta
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { lastTouchX = e.x; lastTouchY = e.y }
                MotionEvent.ACTION_MOVE -> if (mapZoom > 1) {
                    panX -= (e.x - lastTouchX) / mapScale
                    panY -= (e.y - lastTouchY) / mapScale
                    lastTouchX = e.x; lastTouchY = e.y
                }
            }
            return true
        }
        if (e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
            val i = e.actionIndex
            val x = e.getX(i); val y = e.getY(i)
            if (state == GameState.PLAYING && mmRect.contains(x, y)) { toggleMap(); return true }  // tap minimap = buka peta
            taps.add(SpritePool.TapPoint.obtain(x, y))
        }
        return true
    }

    // ===================== Lifecycle Surface =====================
    override fun surfaceCreated(holder: SurfaceHolder) {
        TileRenderer.init(context)
        thread = GameThread(holder, this).also { it.running = true; it.start() }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {}

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        val t = thread ?: return
        t.running = false
        var retry = true
        while (retry) {
            try { t.join(500); retry = false } catch (_: InterruptedException) {}
        }
        thread = null
        TileRenderer.release()
    }

    /**
     * Membersihkan resource memori (Arrow pool, Tap pool, partikel, bitmap minimap)
     * saat activity ditutup untuk meminimalkan beban Garbage Collector.
     */
    fun release() {
        clearArrows()
        clearTaps()
        Arrow.clearPool()
        SpritePool.TapPoint.clearPool()
        SpritePool.clearParticles()
        if (!mapBmp.isRecycled) {
            mapBmp.recycle()
        }
    }
}