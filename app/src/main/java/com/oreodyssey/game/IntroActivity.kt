// app/src/main/java/com/oreodyssey/game/IntroActivity.kt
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
import com.oreodyssey.game.data.Store

/**
 * Intro cerita pembuka (lihat GAME_DESIGN.md bagian 1).
 * Teks muncul huruf demi huruf; tap layar = tampilkan penuh / lanjut panel berikutnya.
 * Setelah selesai atau dilewati, intro ditandai sudah ditonton untuk akun ini.
 */
class IntroActivity : AppCompatActivity() {

    private class Panel(val header: String, val text: String, val system: Boolean = false)

    companion object {
        private const val CHAR_DELAY_MS = 28L
        private const val COLOR_STORY = 0xFFFFE066.toInt()
        private const val COLOR_SYSTEM = 0xFF4DD0E1.toInt()
    }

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
        panels = listOf(
            Panel("DAHULU KALA",
                "Di sebuah desa kecil yang tenang, $nick hidup damai bersama keluarganya.\n" +
                        "Pagi diisi tawa, malam ditutup cerita di dekat perapian."),
            Panel("SUATU HARI",
                "Langit robek. Kapal-kapal alien turun tanpa peringatan dan menghujani desa dengan api.\n" +
                        "Rumah $nick runtuh dalam sekejap."),
            Panel("PORTAL",
                "Di tengah kekacauan, sebuah portal bercahaya terbuka di bawah kakinya.\n" +
                        "$nick terhisap masuk... sementara teriakan keluarganya makin jauh."),
            Panel("TEMPAT ASING",
                "Saat membuka mata, $nick berada di tempat asing yang sunyi.\n" +
                        "Tidak ada rumah. Tidak ada keluarga. Hanya tanah, batu, dan langit yang tak dikenal."),
            Panel("[ SISTEM ]",
                "Pengguna terdeteksi: $nick.\n" +
                        "Untuk kembali ke dunia asalmu dan berkumpul dengan keluargamu, selesaikan setiap STAGE.\n" +
                        "Portal pulang dijaga oleh KOMANDAN ALIEN. Kalahkan dia.", system = true),
            Panel("[ SISTEM ]",
                "Selesaikan misi untuk mendapat EXP dan naik level.\n" +
                        "Tambang material, buat senjata & perisai, dan jadilah cukup kuat.\n" +
                        "Misi pertama telah dikirim. Semoga berhasil.", system = true)
        )

        tvHeader = findViewById(R.id.tvIntroHeader)
        tvText = findViewById(R.id.tvIntroText)
        tvPage = findViewById(R.id.tvIntroPage)
        btnNext = findViewById(R.id.btnIntroNext)

        findViewById<android.view.View>(R.id.introRoot).setOnClickListener { advance() }
        btnNext.setOnClickListener { advance() }
        findViewById<Button>(R.id.btnIntroSkip).setOnClickListener { finishIntro() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { finishIntro() }
        })

        showPage(0)
    }

    private fun showPage(i: Int) {
        page = i
        val p = panels[i]
        tvHeader.text = p.header
        tvHeader.setTextColor(if (p.system) COLOR_SYSTEM else COLOR_STORY)
        tvText.setTextColor(if (p.system) COLOR_SYSTEM else 0xFFFFFFFF.toInt())
        tvPage.text = "${i + 1} / ${panels.size}"
        btnNext.text = if (i == panels.size - 1) "MULAI PETUALANGAN" else "LANJUT ▶"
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
        if (page + 1 < panels.size) showPage(page + 1) else finishIntro()
    }

    private fun finishIntro() {
        handler.removeCallbacks(typeStep)
        Store.markIntroSeen(this, Session.accountId)
        finish()
    }

    override fun onDestroy() {
        handler.removeCallbacks(typeStep)
        super.onDestroy()
    }
}
