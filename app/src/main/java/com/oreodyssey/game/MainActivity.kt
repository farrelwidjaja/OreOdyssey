// app/src/main/java/com/oreodyssey/game/MainActivity.kt
package com.oreodyssey.game

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.daimajia.androidanimations.library.Techniques
import com.daimajia.androidanimations.library.YoYo
import com.facebook.shimmer.ShimmerFrameLayout
import com.oreodyssey.game.ai.AiCompanionManager
import com.oreodyssey.game.ai.AiContextPayload
import com.oreodyssey.game.audio.SoundManager
import com.oreodyssey.game.core.GameState
import com.oreodyssey.game.ui.CharacterPreview
import com.oreodyssey.game.ui.TileRenderer
import com.oreodyssey.game.core.GameView
import com.oreodyssey.game.data.CloudAutoSync
import android.app.AlertDialog
import android.text.InputFilter
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import com.oreodyssey.game.ui.ItemIcons
import com.oreodyssey.game.data.CloudSaveManager
import com.oreodyssey.game.data.CloudSavePayload
import com.oreodyssey.game.data.Session
import com.oreodyssey.game.data.Store
import com.oreodyssey.game.data.SyncResolution
import com.oreodyssey.game.entities.Inventory
import com.oreodyssey.game.entities.Items
import com.oreodyssey.game.entities.Player
import com.oreodyssey.game.quest.ProgressHud
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity(), GameView.Listener {

    private lateinit var gameView: GameView
    private lateinit var hudLayer: View
    private lateinit var bagPanel: View
    private lateinit var mapControls: View
    private lateinit var overlay: View
    private lateinit var sageDialog: LinearLayout
    private lateinit var sageShimmer: ShimmerFrameLayout
    private lateinit var tvSageResponse: TextView
    private lateinit var tvTitle: TextView
    private lateinit var tvSub: TextView
    private lateinit var tvHp: TextView
    private lateinit var tvTime: TextView
    private lateinit var hpBar: ProgressBar
    private lateinit var tvLevel: TextView
    private lateinit var expBar: ProgressBar
    private lateinit var tvMission: TextView
    private lateinit var tvBanner: TextView
    private val bannerQueue = ArrayDeque<String>()
    private var bannerShowing = false
    private lateinit var charAvatar: CharacterPreview
    private lateinit var tvPlayerNick: TextView
    private lateinit var tvDepth: TextView
    private lateinit var tvCoins: TextView
    private lateinit var tvBagCoins: TextView
    private lateinit var itemTooltipCard: View
    private lateinit var tvTooltipName: TextView
    private lateinit var tvTooltipStats: TextView
    private lateinit var audioSettingsDialog: LinearLayout
    private lateinit var sbMasterVol: SeekBar
    private lateinit var sbBgmVol: SeekBar
    private lateinit var sbSfxVol: SeekBar
    private lateinit var tvMasterVol: TextView
    private lateinit var tvBgmVol: TextView
    private lateinit var tvSfxVol: TextView
    private var lastPlayerHp = Player.MAX_HEALTH
    private val hideTooltipRunnable = Runnable { itemTooltipCard.visibility = View.GONE }
    private lateinit var btnAction: Button
    private lateinit var btnNew: Button
    private lateinit var btnChar: Button
    private lateinit var btnExit: Button
    private lateinit var btnStory: Button
    private lateinit var btnArena: Button
    private lateinit var hotbar: LinearLayout
    private lateinit var bagGrid: GridLayout
    private lateinit var recipeList: LinearLayout
    private val hotbarBtns = ArrayList<Button>()
    private val bagBtns = ArrayList<Button>()
    private val recipeBtns = ArrayList<Button>()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private val ICON_DP = 22                       // ukuran ikon piksel perlengkapan di slot & resep
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val profile = Session.profile
        if (profile == null) {          // sesi hilang (mis. app dimatikan sistem) -> kembali ke login
            startActivity(Intent(this, LoginActivity::class.java)); finish(); return
        }
        setContentView(R.layout.activity_main)
        enterFullscreen()
        SoundManager.init(this)
        TileRenderer.init(this)

        gameView = findViewById(R.id.gameView)
        hudLayer = findViewById(R.id.hudLayer)
        bagPanel = findViewById(R.id.bagPanel)
        mapControls = findViewById(R.id.mapControls)
        overlay = findViewById(R.id.overlay)
        sageDialog = findViewById(R.id.sageDialog)
        sageShimmer = findViewById(R.id.sageShimmer)
        tvSageResponse = findViewById(R.id.tvSageResponse)
        tvTitle = findViewById(R.id.tvTitle)
        tvSub = findViewById(R.id.tvSub)
        tvHp = findViewById(R.id.tvHp)
        tvTime = findViewById(R.id.tvTime)
        hpBar = findViewById(R.id.hpBar)
        tvLevel = findViewById(R.id.tvLevel)
        expBar = findViewById(R.id.expBar)
        tvMission = findViewById(R.id.tvMission)
        tvBanner = findViewById(R.id.tvBanner)
        charAvatar = findViewById(R.id.charAvatar)
        tvPlayerNick = findViewById(R.id.tvPlayerNick)
        tvDepth = findViewById(R.id.tvDepth)
        tvCoins = findViewById(R.id.tvCoins)
        tvBagCoins = findViewById(R.id.tvBagCoins)
        itemTooltipCard = findViewById(R.id.itemTooltipCard)
        tvTooltipName = findViewById(R.id.tvTooltipName)
        tvTooltipStats = findViewById(R.id.tvTooltipStats)

        charAvatar.profile = profile
        tvPlayerNick.text = profile.nick
        // Ketuk avatar / nama di HUD = ganti nama karakter (progres tidak berubah)
        charAvatar.setOnClickListener { showRenameDialog() }
        tvPlayerNick.setOnClickListener { showRenameDialog() }
        tvCoins.text = "🪙 ${profile.coins}"
        tvBagCoins.text = "🪙 ${profile.coins}"

        btnAction = findViewById(R.id.btnAction)
        btnNew = findViewById(R.id.btnNew)
        btnChar = findViewById(R.id.btnChar)
        btnExit = findViewById(R.id.btnExit)
        btnStory = findViewById(R.id.btnStory)
        hotbar = findViewById(R.id.hotbar)
        bagGrid = findViewById(R.id.bagGrid)
        recipeList = findViewById(R.id.recipeList)

        gameView.profile = profile
        gameView.saveFile = if (Session.isGuest) null else Store.saveFile(this, Session.accountId!!)

        buildHotbar(); buildBag(); buildRecipes()

        // Tombol Crystal Sage
        findViewById<Button>(R.id.btnSage).setOnClickListener { openSageDialog() }
        findViewById<Button>(R.id.btnSageClose).setOnClickListener {
            sageShimmer.stopShimmer()
            sageDialog.visibility = View.GONE
        }

        // Tombol gerak layar sentuh (aktif selama ditahan)
        holdButton(findViewById(R.id.btnLeft)) { gameView.setLeft(it) }
        holdButton(findViewById(R.id.btnRight)) { gameView.setRight(it) }
        holdButton(findViewById(R.id.btnJump)) { gameView.setJump(it) }
        holdButton(findViewById(R.id.btnAttack)) { gameView.setAttack(it) }

        findViewById<Button>(R.id.btnPause).setOnClickListener { gameView.pauseGame() }
        findViewById<Button>(R.id.btnBag).setOnClickListener { gameView.toggleBag() }
        findViewById<Button>(R.id.btnMap).setOnClickListener { gameView.toggleMap() }
        btnArena = findViewById(R.id.btnArena)
        btnArena.setOnClickListener {
            if (gameView.inArena) gameView.leaveArena() else gameView.enterArena()
        }
        findViewById<Button>(R.id.btnBagClose).setOnClickListener { gameView.toggleBag() }
        findViewById<Button>(R.id.btnMapIn).setOnClickListener { gameView.mapZoomIn() }
        findViewById<Button>(R.id.btnMapOut).setOnClickListener { gameView.mapZoomOut() }
        findViewById<Button>(R.id.btnMapClose).setOnClickListener { gameView.toggleMap() }

        // Dialog Pengaturan Audio (BGM & SFX)
        audioSettingsDialog = findViewById(R.id.audioSettingsDialog)
        sbMasterVol = findViewById(R.id.sbMasterVol)
        sbBgmVol = findViewById(R.id.sbBgmVol)
        sbSfxVol = findViewById(R.id.sbSfxVol)
        tvMasterVol = findViewById(R.id.tvMasterVol)
        tvBgmVol = findViewById(R.id.tvBgmVol)
        tvSfxVol = findViewById(R.id.tvSfxVol)

        findViewById<Button>(R.id.btnAudioSettings).setOnClickListener { openAudioSettings() }
        findViewById<Button>(R.id.btnAudioSettingsHud).setOnClickListener { openAudioSettings() }
        findViewById<Button>(R.id.btnCloseAudioSettings).setOnClickListener {
            audioSettingsDialog.visibility = View.GONE
        }
        findViewById<Button>(R.id.btnTestSfx).setOnClickListener {
            SoundManager.play(SoundManager.SFX_PICKUP)
        }

        sbMasterVol.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    SoundManager.setMasterVolume(progress / 100f)
                    tvMasterVol.text = "$progress%"
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        sbBgmVol.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    SoundManager.setBgmVolume(progress / 100f)
                    tvBgmVol.text = "$progress%"
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        sbSfxVol.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    SoundManager.setSfxVolume(progress / 100f)
                    tvSfxVol.text = "$progress%"
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        btnAction.setOnClickListener {
            when (gameView.state) {
                GameState.PAUSE -> gameView.resumeGame()
                GameState.GAME_OVER -> gameView.respawn()
                else -> {                                // MENU: lanjut save jika ada
                    val localTs = gameView.saveFile?.lastModified() ?: 0L
                    gameView.startGame(true)
                    pullCloudIfNewer(localTs)            // akun Google: pakai data cloud bila lebih baru
                }
            }
        }
        btnNew.setOnClickListener { gameView.saveFile?.delete(); gameView.startGame(false) }
        btnChar.setOnClickListener {
            startActivity(Intent(this, CharacterActivity::class.java).putExtra("edit", true))
        }
        btnStory.setOnClickListener { startActivity(Intent(this, IntroActivity::class.java)) }
        findViewById<Button>(R.id.btnNewWorldKeep).setOnClickListener { confirmNewWorldKeepProgress() }
        findViewById<Button>(R.id.btnCloudSync).setOnClickListener { doCloudSync() }
        btnExit.setOnClickListener {
            gameView.saveNow()
            pushCloud(force = true)
            Session.accountId?.let { id ->
                Session.profile?.coins = gameView.profile.coins
                Store.saveProfile(this, id, gameView.profile)
            }
            Session.logout()
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (audioSettingsDialog.visibility == View.VISIBLE) {
                    audioSettingsDialog.visibility = View.GONE
                    return
                }
                when (gameView.state) {
                    GameState.PLAYING -> gameView.pauseGame()
                    GameState.BAG -> gameView.toggleBag()
                    GameState.MAP -> gameView.toggleMap()
                    else -> { isEnabled = false; onBackPressedDispatcher.onBackPressed() }
                }
            }
        })

        refreshInventoryUi()
        onHudChanged(Player.MAX_HEALTH, Player.MAX_HEALTH, "")
        gameView.listener = this
        onStateChanged(gameView.state)

        // Intro cerita: tampil sekali saat game pertama dibuka (per akun)
        if (savedInstanceState == null && !Store.isIntroSeen(this, Session.accountId)) {
            startActivity(Intent(this, IntroActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        SoundManager.resumeBgm()
        if (SoundManager.activeTrack == SoundManager.BGM_NONE) {
            SoundManager.playBgm(SoundManager.BGM_SURFACE)
        }
        Session.profile?.let {
            if (::gameView.isInitialized) gameView.profile = it
            if (::charAvatar.isInitialized) {
                charAvatar.profile = it
                charAvatar.invalidate()
            }
            if (::tvPlayerNick.isInitialized) tvPlayerNick.text = it.nick
            if (::tvCoins.isInitialized) tvCoins.text = "🪙 ${it.coins}"
            if (::tvBagCoins.isInitialized) tvBagCoins.text = "🪙 ${it.coins}"
        }
    }

    // ===================== Keyboard (laptop / PC) =====================
    // Lewat dispatchKeyEvent supaya tombol SPACE tidak "menekan" tombol yang sedang fokus.
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (!::gameView.isInitialized) return super.dispatchKeyEvent(e)
        val down = e.action == KeyEvent.ACTION_DOWN
        val first = down && e.repeatCount == 0
        when (e.keyCode) {
            KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_LEFT -> { gameView.setLeft(down); return true }
            KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_RIGHT -> { gameView.setRight(down); return true }
            KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_DPAD_UP -> { gameView.setJump(down); return true }
            KeyEvent.KEYCODE_J, KeyEvent.KEYCODE_X -> { gameView.setAttack(down); return true }   // SERANG
            KeyEvent.KEYCODE_B -> { if (first) gameView.toggleBag(); return true }
            KeyEvent.KEYCODE_M -> { if (first) gameView.toggleMap(); return true }
            // Alat uji khusus build debug (tidak ada di rilis): F9 = ke arena boss berikutnya, F10 = kalahkan boss aktif
            KeyEvent.KEYCODE_F9 -> { if (first && BuildConfig.DEBUG) gameView.debugTeleportToNextBoss(); return true }
            KeyEvent.KEYCODE_F10 -> { if (first && BuildConfig.DEBUG) gameView.debugDefeatActiveBoss(); return true }
            KeyEvent.KEYCODE_ESCAPE -> {
                if (first) when (gameView.state) {
                    GameState.PLAYING -> gameView.pauseGame()
                    GameState.PAUSE -> gameView.resumeGame()
                    GameState.BAG -> gameView.toggleBag()
                    GameState.MAP -> gameView.toggleMap()
                    else -> {}
                }
                return true
            }
            in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_8 -> {
                if (first) gameView.selectSlot(e.keyCode - KeyEvent.KEYCODE_1)
                return true
            }
        }
        return super.dispatchKeyEvent(e)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun holdButton(b: Button, onHold: (Boolean) -> Unit) {
        b.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> onHold(true)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> onHold(false)
            }
            true
        }
    }

    // ===================== Cloud Save Synchronization =====================
    private fun doCloudSync() {
        val accountId = Session.accountId
        val profile = Session.profile
        if (accountId == null || profile == null || Session.isGuest) {
            toast("Mode Tamu tidak dapat melakukan sinkronisasi cloud.")
            return
        }

        toast("Menyinkronkan data ke Cloud...")
        lifecycleScope.launch {
            val localPayload = CloudSaveManager.buildLocalPayload(accountId, profile, gameView)
            val result = CloudSaveManager.sync(this@MainActivity, localPayload)
            toast(result.message)
            if (result.resolution == SyncResolution.DOWNLOADED_CLOUD_TO_LOCAL && result.downloadedPayload != null) {
                applyDownloaded(result.downloadedPayload)
            }
        }
    }

    /** Terapkan data cloud ke game & UI (dipakai sync manual dan sync otomatis). */
    private fun applyDownloaded(p: CloudSavePayload) {
        Session.profile = p.profile
        gameView.applyCloudSave(p)
        charAvatar.profile = p.profile
        charAvatar.invalidate()
        tvCoins.text = "🪙 ${p.profile.coins}"
        tvBagCoins.text = "🪙 ${p.profile.coins}"
    }

    // ===================== Sinkron cloud otomatis (akun Google) =====================
    /** Unggah state terbaru ke cloud. Berkala dibatasi 1x/menit; [force] untuk event penting & jeda. */
    private fun pushCloud(force: Boolean) {
        val id = Session.accountId ?: return
        if (!CloudAutoSync.isEligible(id) || !::gameView.isInitialized) return
        CloudAutoSync.push(this, CloudSaveManager.buildLocalPayload(id, gameView.profile, gameView), force)
    }

    /** Saat game dilanjutkan: pakai data cloud jika lebih baru dari save lokal ([localTs]). */
    private fun pullCloudIfNewer(localTs: Long) {
        val id = Session.accountId ?: return
        if (!CloudAutoSync.isEligible(id)) return
        lifecycleScope.launch {
            val cloud = CloudAutoSync.pullIfNewer(this@MainActivity, id, localTs) ?: return@launch
            Store.saveProfile(this@MainActivity, id, cloud.profile)
            applyDownloaded(cloud)
            gameView.saveNow()
            toast("☁️ Data Cloud lebih baru dipulihkan ke perangkat ini.")
        }
    }

    override fun onAutoSaved(important: Boolean) {
        saveProfileNow()                  // profil (nama, kustomisasi, koin) ikut autosave
        pushCloud(force = important)
    }

    /** Simpan profil akun (tamu tidak punya penyimpanan). */
    private fun saveProfileNow() {
        val id = Session.accountId ?: return
        Session.profile = gameView.profile
        Store.saveProfile(this, id, gameView.profile)
    }

    // ===================== Ganti nama karakter =====================
    private fun showRenameDialog() {
        val input = EditText(this).apply {
            setText(gameView.profile.nick)
            setSelection(text.length)
            filters = arrayOf(InputFilter.LengthFilter(Store.NICK_MAX))
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
        }
        val box = FrameLayout(this).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(input) }
        val dlg = AlertDialog.Builder(this)
            .setTitle("Ganti nama karakter")
            .setMessage(if (Session.isGuest) "Mode tamu: nama hanya berlaku sampai game ditutup."
                        else "Nama baru langsung tersimpan. Level, item, dan progres tidak berubah.")
            .setView(box)
            .setPositiveButton("SIMPAN", null)
            .setNegativeButton("BATAL", null)
            .create()
        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val err = Store.validateNick(input.text.toString())
                if (err != null) { input.error = err; return@setOnClickListener }
                applyNick(input.text.toString().trim())
                dlg.dismiss()
            }
        }
        dlg.show()
    }

    private fun applyNick(nick: String) {
        gameView.profile.nick = nick           // dipakai label di atas karakter
        tvPlayerNick.text = nick
        charAvatar.invalidate()
        saveProfileNow()
        pushCloud(force = true)
        toast("Nama karakter: $nick")
    }

    // ===================== Audio Settings Dialog =====================
    private fun openAudioSettings() {
        sbMasterVol.progress = (SoundManager.masterVolume * 100).toInt()
        sbBgmVol.progress = (SoundManager.bgmVolume * 100).toInt()
        sbSfxVol.progress = (SoundManager.sfxVolume * 100).toInt()
        tvMasterVol.text = "${sbMasterVol.progress}%"
        tvBgmVol.text = "${sbBgmVol.progress}%"
        tvSfxVol.text = "${sbSfxVol.progress}%"
        audioSettingsDialog.visibility = View.VISIBLE
        YoYo.with(Techniques.ZoomIn).duration(200).playOn(audioSettingsDialog)
    }

    // ===================== Crystal Sage AI Dialog =====================
    private fun openSageDialog() {
        // Hanya bisa dibuka saat game berjalan atau tas terbuka
        val gs = gameView.state
        if (gs != GameState.PLAYING && gs != GameState.BAG) return

        sageDialog.visibility = View.VISIBLE
        tvSageResponse.visibility = View.GONE
        sageShimmer.visibility = View.VISIBLE
        sageShimmer.startShimmer()

        // Ambil daftar item yang ada di inventaris
        val inv = gameView.inventory
        val heldItems = (0 until Inventory.SIZE)
            .filter { inv.counts[it] > 0 }
            .map { Items.info(inv.ids[it]).name }
            .distinct()
            .take(6)

        val ctx = AiContextPayload(
            playerHp = gameView.playerHealth,
            playerMaxHp = gameView.playerMaxHealth,
            depthBelowSurface = gameView.playerDepth,
            timeOfDay = gameView.currentTimeLabel,
            isDaytime = gameView.isDaytime,
            inventoryItems = heldItems,
            nearbyMonsters = gameView.nearbyMonsterNames,
            playerName = Session.profile?.nick ?: "Petualang",
            currentBiome = gameView.currentBiome,
            equippedItem = gameView.currentEquippedItemName,
            surroundingEvent = gameView.currentSurroundingEvent
        )

        CoroutineScope(Dispatchers.Main).launch {
            val response = AiCompanionManager.ask(ctx)
            sageShimmer.stopShimmer()
            sageShimmer.visibility = View.GONE
            tvSageResponse.visibility = View.VISIBLE
            tvSageResponse.alpha = 0f
            tvSageResponse.text = response
            tvSageResponse.animate()
                .alpha(1f)
                .setDuration(350)
                .start()
            SoundManager.play(SoundManager.SFX_PICKUP)
        }
    }

    // ===================== Inventory UI =====================
    private fun makeCell(): Button = Button(this).apply {
        isAllCaps = false; textSize = 9f
        setPadding(0, 0, 0, 0)
        minWidth = 0; minHeight = 0; minimumWidth = 0; minimumHeight = 0
        includeFontPadding = false
        stateListAnimator = null
    }

    private fun showItemTooltip(itemId: Int) {
        if (itemId == 0) {
            itemTooltipCard.removeCallbacks(hideTooltipRunnable)
            itemTooltipCard.visibility = View.GONE
            return
        }
        val info = Items.info(itemId)
        tvTooltipName.text = info.name
        val stats = ArrayList<String>()
        if (info.damage > 0) stats.add("⚔️ Serangan +${info.damage}")
        if (info.magic > 0) stats.add("✨ Sihir +${info.magic} (jeda ${Items.STAFF_COOLDOWN} dtk, tanpa amunisi)")
        if (info.shield > 0) stats.add("🛡️ Pertahanan +${info.shield}%")
        if (info.armorHp > 0) stats.add("❤️ HP maks +${info.armorHp} (otomatis dipakai)")
        if (info.heal > 0) stats.add("❤️ Pulihkan +${info.heal} HP")
        if (info.placeable) stats.add("🧱 Dapat diletakkan")
        if (stats.isEmpty()) stats.add("📦 Bahan Kerajinan")
        tvTooltipStats.text = stats.joinToString("  •  ")

        itemTooltipCard.removeCallbacks(hideTooltipRunnable)
        itemTooltipCard.visibility = View.VISIBLE
        YoYo.with(Techniques.FadeIn).duration(150).playOn(itemTooltipCard)
        itemTooltipCard.postDelayed(hideTooltipRunnable, 2500)
    }

    private fun buildHotbar() {
        for (i in 0 until Inventory.HOTBAR) {
            val b = makeCell()
            b.layoutParams = LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(2) }
            b.setOnClickListener {
                YoYo.with(Techniques.Pulse).duration(150).playOn(b)
                val inv = gameView.inventory
                if (gameView.state == GameState.BAG) {            // tas terbuka: kembalikan item ke tas
                    inv.moveToBag(i); refreshInventoryUi()
                } else {
                    gameView.selectSlot(i)
                    if (inv.counts[i] > 0) showItemTooltip(inv.ids[i])
                }
            }
            b.setOnLongClickListener {
                val inv = gameView.inventory
                if (inv.counts[i] > 0) toast(Items.info(inv.ids[i]).name); true
            }
            hotbar.addView(b); hotbarBtns.add(b)
        }
    }

    private fun buildBag() {
        for (i in 0 until Inventory.BAG) {
            val slot = Inventory.HOTBAR + i
            val b = makeCell()
            b.layoutParams = GridLayout.LayoutParams().apply {
                width = dp(46); height = dp(46); setMargins(dp(1), dp(1), dp(1), dp(1))
            }
            b.setOnClickListener {
                YoYo.with(Techniques.Pulse).duration(150).playOn(b)
                val inv = gameView.inventory
                if (inv.counts[slot] > 0) showItemTooltip(inv.ids[slot])
                inv.moveToHotbar(slot); refreshInventoryUi()
            }
            b.setOnLongClickListener {
                val inv = gameView.inventory
                if (inv.counts[slot] > 0) toast(Items.info(inv.ids[slot]).name); true
            }
            bagGrid.addView(b); bagBtns.add(b)
        }
    }

    private fun buildRecipes() {
        Items.recipes.forEachIndexed { i, r ->
            val b = Button(this).apply {
                isAllCaps = false; textSize = 11f; gravity = Gravity.START or Gravity.CENTER_VERTICAL
                val need = r.needs.joinToString(" + ") { "${it.second} ${Items.info(it.first).name}" }
                text = "${Items.info(r.result).name} x${r.count}\n$need"
                ItemIcons.drawable(resources, r.result, dp(ICON_DP))?.let {
                    setCompoundDrawables(it, null, null, null); compoundDrawablePadding = dp(6)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                setOnClickListener {
                    toast(if (gameView.craftRecipe(i)) "Berhasil: ${Items.info(r.result).name}" else "Bahan kurang / tas penuh")
                }
            }
            recipeList.addView(b); recipeBtns.add(b)
        }
    }

    private fun styleCell(b: Button, id: Int, n: Int, selected: Boolean) {
        val bg = GradientDrawable()
        bg.cornerRadius = dp(10).toFloat()      // gaya slot: sudut membulat (docs/screenshots)
        val icon = if (n > 0) ItemIcons.drawable(resources, id, dp(ICON_DP)) else null
        if (n > 0 && icon != null) {
            // Perlengkapan: ikon piksel di atas latar gelap senada warna bahan
            val info = Items.info(id)
            bg.setColor(ItemIcons.mix(info.color, 0xFF1E2230.toInt(), 0.72f))
            b.text = if (n > 1) "${info.short} x$n" else info.short
            b.setTextColor(Color.WHITE)
        } else if (n > 0) {
            val info = Items.info(id)
            bg.setColor(info.color)
            b.text = "${info.short}\n$n"
            val lum = (Color.red(info.color) * 299 + Color.green(info.color) * 587 + Color.blue(info.color) * 114) / 1000
            b.setTextColor(if (lum > 140) Color.BLACK else Color.WHITE)
        } else {
            bg.setColor(0xE62E3140.toInt())     // slot kosong: slate gelap
            b.text = ""
        }
        b.setCompoundDrawables(null, icon, null, null)
        // Slot terpilih: border emas; lainnya border gelap tipis
        bg.setStroke(dp(if (selected) 3 else 1), if (selected) 0xFFFFE066.toInt() else 0xFF1A1D27.toInt())
        b.background = bg
    }

    private fun refreshInventoryUi() {
        val inv = gameView.inventory
        for (i in 0 until Inventory.HOTBAR) styleCell(hotbarBtns[i], inv.ids[i], inv.counts[i], i == inv.selected)
        for (i in 0 until Inventory.BAG) {
            val s = Inventory.HOTBAR + i
            styleCell(bagBtns[i], inv.ids[s], inv.counts[s], false)
        }
        Items.recipes.forEachIndexed { i, r -> recipeBtns[i].alpha = if (inv.canCraft(r)) 1f else 0.4f }
    }

    // ===================== Callback dari GameView (UI thread) =====================
    override fun onInventoryChanged() { refreshInventoryUi() }

    override fun onHudChanged(health: Int, maxHealth: Int, timeText: String) {
        if (hpBar.max != maxHealth) hpBar.max = maxHealth
        hpBar.progress = health.coerceIn(0, maxHealth)
        tvHp.text = "HP $health/$maxHealth"
        tvTime.text = timeText
        tvDepth.text = "⛏️ ${gameView.playerDepth}m"
        val coins = gameView.profile.coins
        tvCoins.text = "🪙 $coins"
        tvBagCoins.text = "🪙 $coins"

        if (health < lastPlayerHp && health > 0) {
            YoYo.with(Techniques.Shake).duration(300).playOn(hpBar)
        }
        lastPlayerHp = health
    }

    override fun onProgressChanged(info: ProgressHud) {
        tvLevel.text = if (info.expNext > 0) "Lv ${info.level}   EXP ${info.exp}/${info.expNext}" else "Lv ${info.level} (MAKS)"
        expBar.max = if (info.expNext > 0) info.expNext else 1
        expBar.progress = if (info.expNext > 0) info.exp else 1
        tvMission.text = "${info.stageTitle}\n▸ ${info.missionText}"
        tvMission.visibility = View.VISIBLE
    }

    override fun onArenaChanged(canEnter: Boolean, inArena: Boolean) {
        btnArena.visibility = if (canEnter || inArena) View.VISIBLE else View.GONE
        btnArena.text = if (inArena) "KABUR" else "⚔ ARENA"
        findViewById<View>(R.id.btnMap).visibility = if (inArena) View.GONE else View.VISIBLE
    }

    // ===================== Dunia baru & ending =====================
    private var worldOfferShown = false

    override fun onWorldChanged(needsUpgrade: Boolean) {
        findViewById<View>(R.id.btnNewWorldKeep).visibility =
            if (needsUpgrade && gameView.state == GameState.PAUSE) View.VISIBLE else View.GONE
        // Tawarkan sekali per sesi saat dunia lama dimuat
        if (needsUpgrade && !worldOfferShown) { worldOfferShown = true; confirmNewWorldKeepProgress() }
    }

    /** Dunia lama tanpa arena boss: buat dunia baru, progres (level, stage, tas, koin) tetap. */
    private fun confirmNewWorldKeepProgress() {
        AlertDialog.Builder(this)
            .setTitle("Dunia baru tersedia")
            .setMessage("Duniamu dibuat sebelum pembaruan, jadi belum punya 4 area, arena boss, dan portal pulang.\n\n" +
                "Buat dunia baru (2,4x lebih luas)? Level, EXP, stage, isi tas, dan koin TETAP. " +
                "Bangunan & galian di dunia lama akan hilang.")
            .setPositiveButton("BUAT DUNIA BARU") { _, _ ->
                gameView.regenerateWorldKeepProgress()
                gameView.resumeGame()
                toast("Dunia baru dibuat. Buka PETA untuk melihat lokasi boss.")
            }
            .setNegativeButton("NANTI", null)
            .show()
    }

    override fun onEnding() {
        // Simpan status TAMAT di profil (akun), lalu tampilkan layar kemenangan; setelah itu main bebas
        gameView.profile.finished = true
        saveProfileNow()
        gameView.saveNow()
        pushCloud(force = true)
        startActivity(Intent(this, EndingActivity::class.java)
            .putExtra(EndingActivity.EXTRA_LEVEL, gameView.progressSnapshot.firstOrNull() ?: 1))
    }

    override fun onProgressMessages(messages: List<String>) {
        bannerQueue.addAll(messages)
        if (!bannerShowing) showNextBanner()
    }

    /** Tampilkan pesan SISTEM satu per satu, masing-masing ~2,4 detik. */
    private fun showNextBanner() {
        val msg = bannerQueue.removeFirstOrNull()
        if (msg == null) { bannerShowing = false; tvBanner.visibility = View.GONE; return }
        bannerShowing = true
        tvBanner.text = msg
        tvBanner.setTextColor(if (msg.startsWith("NAIK LEVEL")) 0xFFFFE066.toInt() else 0xFF4DD0E1.toInt())
        tvBanner.visibility = View.VISIBLE
        tvBanner.postDelayed({ showNextBanner() }, 2400L)
    }

    override fun onStateChanged(state: GameState) {
        hudLayer.visibility = if (state == GameState.MAP) View.GONE else View.VISIBLE
        mapControls.visibility = if (state == GameState.MAP) View.VISIBLE else View.GONE
        bagPanel.visibility = if (state == GameState.BAG) View.VISIBLE else View.GONE
        // Tutup dialog Sage jika game keluar dari state PLAYING/BAG
        if (state != GameState.PLAYING && state != GameState.BAG) {
            sageDialog.visibility = View.GONE
        }
        when (state) {
            GameState.PLAYING, GameState.BAG, GameState.MAP -> overlay.visibility = View.GONE
            else -> showOverlay(state)
        }
        if (state == GameState.BAG) {
            refreshInventoryUi()
            YoYo.with(Techniques.FadeIn).duration(200).playOn(bagPanel)
        }
    }

    private fun showOverlay(state: GameState) {
        tvTitle.text = when (state) { GameState.GAME_OVER -> "KAMU MATI"; GameState.PAUSE -> "PAUSE"; else -> "ORE ODYSSEY" }
        btnAction.text = when (state) { GameState.GAME_OVER -> "BANGKIT"; GameState.PAUSE -> "LANJUT"; else -> "MAIN" }
        tvSub.text = when {
            state == GameState.GAME_OVER -> "Kamu dikalahkan monster."
            Session.isGuest -> "Mode TAMU: progres TIDAK tersimpan"
            gameView.profile.finished -> "★ TAMAT ★  ${gameView.profile.nick} sudah pulang. Mode bebas: progres tetap tersimpan."
            else -> "Halo, ${Session.profile?.nick}! Progres tersimpan otomatis."
        }
        findViewById<View>(R.id.btnNewWorldKeep).visibility =
            if (state == GameState.PAUSE && gameView.needsWorldUpgrade) View.VISIBLE else View.GONE
        val saveExists = gameView.saveFile?.exists() == true
        btnNew.visibility = if (state == GameState.MENU && saveExists) View.VISIBLE else View.GONE
        btnChar.visibility = if (state == GameState.MENU || state == GameState.PAUSE) View.VISIBLE else View.GONE
        btnStory.visibility = if (state == GameState.MENU) View.VISIBLE else View.GONE
        btnExit.text = if (Session.isGuest) "KELUAR (tanpa simpan)" else "SIMPAN & KELUAR AKUN"
        overlay.visibility = View.VISIBLE
    }

    private fun enterFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onPause() {
        super.onPause()
        SoundManager.pauseBgm()
        if (::gameView.isInitialized) {
            gameView.pauseGame()
            gameView.saveNow()
            Session.accountId?.let { id ->
                Session.profile?.coins = gameView.profile.coins
                Store.saveProfile(this, id, gameView.profile)
            }
            pushCloud(force = true)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::gameView.isInitialized) {
            gameView.release()
        }
        SoundManager.release()
        TileRenderer.release()
    }
}