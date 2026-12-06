// app/src/main/java/com/oreodyssey/game/LoginActivity.kt
package com.oreodyssey.game

import android.content.Intent
import android.content.res.ColorStateList
import android.text.Editable
import android.text.TextWatcher
import android.widget.ProgressBar
import com.oreodyssey.game.data.PasswordPolicy
import android.os.Bundle
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.credentials.CredentialManagerCallback
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.oreodyssey.game.data.Session
import com.oreodyssey.game.data.Store
import com.oreodyssey.game.ui.StarfieldView

class LoginActivity : AppCompatActivity() {

    companion object {
        private const val TAB_ON = 0xFFFFFFFF.toInt()
        private const val TAB_OFF = 0xFF9AA3B8.toInt()
        // Warna bar kekuatan: kosong, lemah, sedang, kuat, sangat kuat
        private val STRENGTH_COLORS = intArrayOf(
            0xFF2A2F3D.toInt(), 0xFFE53935.toInt(), 0xFFFFB300.toInt(), 0xFF43A047.toInt(), 0xFF00C853.toInt()
        )
        // "Web client ID" dari Google Cloud Console, diisi lewat local.properties:
        //   GOOGLE_WEB_CLIENT_ID=xxxxxxxx.apps.googleusercontent.com
        private val WEB_CLIENT_ID = BuildConfig.GOOGLE_WEB_CLIENT_ID
    }

    private lateinit var etUser: EditText
    private lateinit var etPass: EditText
    private lateinit var tvMsg: TextView
    private lateinit var starfield: StarfieldView
    private var introPending = false

    // Mode form: MASUK (akun terdaftar) atau BUAT AKUN (akun baru)
    private var registerMode = false
    private lateinit var etPass2: EditText
    private lateinit var tabLogin: TextView
    private lateinit var tabRegister: TextView
    private lateinit var pbStrength: ProgressBar
    private lateinit var tvPwRules: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)
        etUser = findViewById(R.id.etUser)
        etPass = findViewById(R.id.etPass)
        tvMsg = findViewById(R.id.tvMsg)

        etPass2 = findViewById(R.id.etPass2)
        tabLogin = findViewById(R.id.tabLogin)
        tabRegister = findViewById(R.id.tabRegister)
        pbStrength = findViewById(R.id.pbStrength)
        tvPwRules = findViewById(R.id.tvPwRules)
        tabLogin.setOnClickListener { setMode(register = false) }
        tabRegister.setOnClickListener { setMode(register = true) }
        etPass.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { if (registerMode) updatePasswordHints() }
        })
        setMode(register = savedInstanceState?.getBoolean("registerMode") ?: false)

        findViewById<Button>(R.id.btnLogin).setOnClickListener { doLogin() }
        findViewById<Button>(R.id.btnRegister).setOnClickListener { doRegister() }
        findViewById<Button>(R.id.btnGoogle).setOnClickListener { googleSignIn() }
        findViewById<Button>(R.id.btnGuest).setOnClickListener { playAsGuest() }

        starfield = findViewById(R.id.starfield)
        if (savedInstanceState == null) prepareIntroAnimation()   // hanya sekali saat halaman dibuka
    }

    // ===================== Tampilan (tanpa logika login) =====================
    override fun onResume() {
        super.onResume()
        starfield.resumeAnimation()
    }

    override fun onPause() {
        starfield.pauseAnimation()       // hemat baterai: bintang berhenti saat tidak di depan
        super.onPause()
    }

    /** Sembunyikan kartu & bintang dulu; animasi dimulai saat window tampil (setelah splash sistem). */
    private fun prepareIntroAnimation() {
        val card = findViewById<View>(R.id.loginCard)
        card.alpha = 0f
        card.translationY = 28f * resources.displayMetrics.density
        starfield.hide()
        introPending = true
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && introPending) { introPending = false; playIntroAnimation() }
    }

    /** Kartu fade-in + naik pelan dari bawah, bintang memudar masuk (±500 ms). */
    private fun playIntroAnimation() {
        val card = findViewById<View>(R.id.loginCard)
        card.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(80)
            .setDuration(500)
            .setInterpolator(DecelerateInterpolator(1.6f))
            .start()
        starfield.fadeIn(600)
    }

    private fun show(msg: String) {
        tvMsg.text = msg
        tvMsg.visibility = if (msg.isEmpty()) View.GONE else View.VISIBLE   // tidak makan tempat saat kosong
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("registerMode", registerMode)
    }

    // ===================== Mode MASUK / BUAT AKUN =====================
    private fun setMode(register: Boolean) {
        registerMode = register
        val vis = if (register) View.VISIBLE else View.GONE
        val hide = if (register) View.GONE else View.VISIBLE
        etPass2.visibility = vis
        pbStrength.visibility = vis
        tvPwRules.visibility = vis
        findViewById<View>(R.id.btnRegister).visibility = vis
        findViewById<View>(R.id.btnLogin).visibility = hide
        // Saat mendaftar, pilihan lain (Google / tamu) disembunyikan agar form tetap muat di layar
        findViewById<View>(R.id.orDivider).visibility = hide
        findViewById<View>(R.id.btnGoogle).visibility = hide
        findViewById<View>(R.id.btnGuest).visibility = hide
        tabLogin.setBackgroundResource(if (register) 0 else R.drawable.bg_tab_selected)
        tabRegister.setBackgroundResource(if (register) R.drawable.bg_tab_selected else 0)
        tabLogin.setTextColor(if (register) TAB_OFF else TAB_ON)
        tabRegister.setTextColor(if (register) TAB_ON else TAB_OFF)
        etPass.hint = if (register) "Password baru" else "Password"
        etPass.setText("")
        etPass2.setText("")
        show("")
        if (register) updatePasswordHints()
    }

    /** Indikator kekuatan + daftar aturan password (centang hijau = terpenuhi). */
    private fun updatePasswordHints() {
        val pw = etPass.text.toString()
        val score = PasswordPolicy.strength(pw)
        pbStrength.progress = score
        pbStrength.progressTintList = ColorStateList.valueOf(STRENGTH_COLORS[score])
        // Satu baris ringkas: "Kekuatan: Sedang · ✓ 8+ karakter  ✗ A-Z  ✓ a-z  ✓ 0-9"
        val rules = PasswordPolicy.rules(pw).joinToString("  ") { (if (it.ok) "✓ " else "✗ ") + it.short }
        val label = PasswordPolicy.strengthLabel(score)
        tvPwRules.text = if (label.isEmpty()) "Wajib: $rules" else "Kekuatan: $label  ·  $rules"
    }

    private fun doLogin() {
        val err = Store.login(this, etUser.text.toString(), etPass.text.toString())
        if (err != null) { show(err); return }        // akun tidak ada / password salah -> tidak bisa masuk
        enter("u:" + Store.normalize(etUser.text.toString()), null)
    }

    private fun doRegister() {
        val pw = etPass.text.toString()
        if (pw != etPass2.text.toString()) { show("Ulangi password tidak sama dengan password."); return }
        val err = Store.register(this, etUser.text.toString(), pw)
        if (err != null) { show(err); return }
        Toast.makeText(this, "Akun dibuat! Sekarang beri nama karaktermu.", Toast.LENGTH_SHORT).show()
        enter("u:" + Store.normalize(etUser.text.toString()), null)
    }

    private fun playAsGuest() {
        Session.logout()          // tamu: accountId null -> tidak ada penyimpanan
        startActivity(Intent(this, CharacterActivity::class.java))
        finish()
    }

    /** Masuk ke game. Jika akun sudah punya karakter langsung main, jika belum buat karakter dulu. */
    private fun enter(accountId: String, suggestedNick: String?) {
        Session.accountId = accountId
        Session.suggestedNick = suggestedNick
        val pr = Store.loadProfile(this, accountId)
        Session.profile = pr
        startActivity(Intent(this, if (pr != null) MainActivity::class.java else CharacterActivity::class.java))
        finish()
    }

    /** Pesan error login Google yang bisa dipahami pemain (dan petunjuk konfigurasi untuk developer). */
    private fun googleErrorMessage(e: GetCredentialException): String = when (e) {
        is GetCredentialCancellationException -> "Login Google dibatalkan."
        is NoCredentialException ->
            "Tidak ada akun Google yang bisa dipakai. Tambahkan akun Google di Setelan HP, " +
                "atau cek SHA-1 & package name di Google Cloud Console."
        else -> "Login Google gagal: ${e.message ?: e.type}"
    }

    private fun googleSignIn() {
        if (WEB_CLIENT_ID.isBlank()) {
            show("Login Google belum dikonfigurasi: isi GOOGLE_WEB_CLIENT_ID di local.properties (lihat README).")
            return
        }
        // Pemilih akun: semua akun Google di HP ini (bukan hanya yang pernah login ke game)
        val option = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(WEB_CLIENT_ID)
            .setAutoSelectEnabled(false)
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()

        CredentialManager.create(this).getCredentialAsync(
            this, request, null, ContextCompat.getMainExecutor(this),
            object : CredentialManagerCallback<GetCredentialResponse, GetCredentialException> {
                override fun onResult(result: GetCredentialResponse) {
                    val cred = result.credential
                    if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                        try {
                            val g = GoogleIdTokenCredential.createFrom(cred.data)
                            enter("g:" + g.id.lowercase(), g.displayName)
                        } catch (e: GoogleIdTokenParsingException) {
                            show("Gagal membaca akun Google")
                        }
                    } else show("Jenis kredensial tidak dikenali")
                }

                override fun onError(e: GetCredentialException) {
                    show(googleErrorMessage(e))
                }
            }
        )
    }
}