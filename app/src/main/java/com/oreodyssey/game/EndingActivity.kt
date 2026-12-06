// app/src/main/java/com/oreodyssey/game/EndingActivity.kt
package com.oreodyssey.game

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.oreodyssey.game.data.Session

/**
 * Ending setelah Komandan Alien kalah (GAME_DESIGN.md bagian 1 "Akhir"): portal pulang terbuka,
 * sang tokoh kembali ke keluarganya, lalu layar kemenangan TAMAT. Menutup layar ini = lanjut
 * bermain bebas di dunia yang sama. Memakai layout intro (panel teks diketik huruf demi huruf).
 */
class EndingActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_LEVEL = "level"
        private const val CHAR_DELAY_MS = 30L
        private const val COLOR_STORY = 0xFFFFE066.toInt()
        private const val COLOR_SYSTEM = 0xFF4DD0E1.toInt()
        private const val COLOR_VICTORY = 0xFFFFD54F.toInt()
    }

    private class Panel(val header: String, val text: String, val kind: Int = 0)   // 0 cerita, 1 SISTEM, 2 kemenangan

    private lateinit var panels: List<Panel>
    private lateinit var tvHeader: TextView
    private lateinit var tvText: TextView
    private lateinit var tvPage: TextView
    private lateinit var btnNext: Button
    private val handler = Handler(Looper.getMainLooper())
    private var page = 0
    private var shown = 0
    private var typing = false

    private val typeStep = object : Runnable {
        override fun run() {
            val full = panels[page].text
            shown = minOf(full.length, shown + 1)
            tvText.text = full.substring(0, shown)
            if (shown < full.length) handler.postDelayed(this, CHAR_DELAY_MS) else typing = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_intro)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        val nick = Session.profile?.nick ?: "Petualang"
        val level = intent.getIntExtra(EXTRA_LEVEL, 1)
        panels = listOf(
            Panel("[ SISTEM ]",
                "Komandan Alien telah dikalahkan.\nSegel portal hancur. Jalur pulang terbuka untuk $nick.", kind = 1),
            Panel("PORTAL PULANG",
                "Cahaya biru memenuhi dasar dunia asing itu.\n$nick melangkah masuk, membawa semua yang telah dilaluinya: " +
                    "tanah asing, gua kristal, dan panas inti lava."),
            Panel("RUMAH",
                "Angin desa yang dikenalnya menyambut. Rumah memang harus dibangun lagi...\n" +
                    "tetapi di depan reruntuhan itu, keluarganya berdiri menunggu."),
            Panel("BERSAMA LAGI",
                "Pelukan pertama setelah sekian lama.\nTidak ada lagi portal, tidak ada lagi alien. " +
                    "Hanya tawa di pagi hari dan cerita di dekat perapian, seperti dulu."),
            Panel("★  TAMAT  ★",
                "SELAMAT, $nick!\nKamu pulang dan berkumpul lagi dengan keluargamu.\n\n" +
                    "Level akhir: $level   •   5 boss alien dikalahkan\n" +
                    (if (Session.isGuest) "Mode TAMU: status TAMAT tidak disimpan. " else "Status TAMAT tersimpan. ") +
                    "Dunia asing tetap terbuka untuk ditambang dan dijelajahi.", kind = 2)
        )

        tvHeader = findViewById(R.id.tvIntroHeader)
        tvText = findViewById(R.id.tvIntroText)
        tvPage = findViewById(R.id.tvIntroPage)
        btnNext = findViewById(R.id.btnIntroNext)

        findViewById<android.view.View>(R.id.introRoot).setOnClickListener { advance() }
        btnNext.setOnClickListener { advance() }
        findViewById<Button>(R.id.btnIntroSkip).setOnClickListener { showPage(panels.size - 1) }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (page < panels.size - 1) showPage(panels.size - 1) else finish()
            }
        })

        showPage(0)
    }

    private fun showPage(i: Int) {
        page = i
        val p = panels[i]
        val last = i == panels.size - 1
        tvHeader.text = p.header
        tvHeader.textSize = if (p.kind == 2) 30f else 14f
        tvHeader.setTextColor(when (p.kind) { 1 -> COLOR_SYSTEM; 2 -> COLOR_VICTORY; else -> COLOR_STORY })
        tvText.setTextColor(if (p.kind == 1) COLOR_SYSTEM else 0xFFFFFFFF.toInt())
        // Panel kemenangan: latar keemasan gelap
        findViewById<android.view.View>(R.id.introRoot).setBackgroundColor(if (p.kind == 2) 0xFF2A1F05.toInt() else 0xFF05060A.toInt())
        tvPage.text = "${i + 1} / ${panels.size}"
        btnNext.text = if (last) "LANJUT BERMAIN (MODE BEBAS)" else "LANJUT ▶"
        findViewById<Button>(R.id.btnIntroSkip).visibility = if (last) android.view.View.GONE else android.view.View.VISIBLE
        shown = 0
        typing = true
        tvText.text = ""
        handler.removeCallbacks(typeStep)
        handler.post(typeStep)
    }

    /** Tap pertama saat mengetik = tampilkan teks penuh; tap berikutnya = panel selanjutnya. */
    private fun advance() {
        if (typing) {
            handler.removeCallbacks(typeStep)
            typing = false
            shown = panels[page].text.length
            tvText.text = panels[page].text
            return
        }
        if (page + 1 < panels.size) showPage(page + 1) else finish()
    }

    override fun onDestroy() {
        handler.removeCallbacks(typeStep)
        super.onDestroy()
    }
}
