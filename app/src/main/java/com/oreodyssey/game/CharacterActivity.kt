// app/src/main/java/com/oreodyssey/game/CharacterActivity.kt
package com.oreodyssey.game

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.oreodyssey.game.data.Palettes
import com.oreodyssey.game.data.Profile
import com.oreodyssey.game.data.Session
import com.oreodyssey.game.data.Store
import com.oreodyssey.game.ui.CharacterPreview

class CharacterActivity : AppCompatActivity() {

    private lateinit var profile: Profile
    private lateinit var preview: CharacterPreview
    private lateinit var btnMale: Button
    private lateinit var btnFemale: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_character)

        val edit = intent.getBooleanExtra("edit", false)
        profile = Session.profile?.copy() ?: Profile(nick = Session.suggestedNick ?: "")

        preview = findViewById(R.id.preview)
        preview.profile = profile
        val etNick = findViewById<EditText>(R.id.etNick)
        etNick.setText(profile.nick)
        val tvMsg = findViewById<TextView>(R.id.tvMsg)
        btnMale = findViewById(R.id.btnMale)
        btnFemale = findViewById(R.id.btnFemale)

        // Ganti gender: model celana bawaan ikut menyesuaikan (celana panjang <-> rok pendek)
        btnMale.setOnClickListener {
            profile.female = false
            if (profile.pantsStyle == Palettes.PANTS_SKIRT_SHORT) profile.pantsStyle = Palettes.PANTS_LONG
            refreshGender()
        }
        btnFemale.setOnClickListener {
            profile.female = true
            if (profile.pantsStyle == Palettes.PANTS_LONG) profile.pantsStyle = Palettes.PANTS_SKIRT_SHORT
            refreshGender()
        }

        // 12 kategori, model & warna dipisah
        val rows = findViewById<LinearLayout>(R.id.rows)
        addRow(rows, "Gaya rambut", Palettes.hairStyleNames, { profile.hairStyle }, { profile.hairStyle = it })
        addRow(rows, "Warna rambut", Palettes.hairNames, { profile.hairColor }, { profile.hairColor = it })
        addRow(rows, "Warna kulit", Palettes.skinNames, { profile.skin }, { profile.skin = it })
        addRow(rows, "Model mata", Palettes.eyeNames, { profile.eyes }, { profile.eyes = it })
        addRow(rows, "Model baju", Palettes.shirtStyleNames, { profile.shirtStyle }, { profile.shirtStyle = it })
        addRow(rows, "Warna baju", Palettes.shirtNames, { profile.shirt }, { profile.shirt = it })
        addRow(rows, "Celana / rok", Palettes.pantsStyleNames, { profile.pantsStyle }, { profile.pantsStyle = it })
        addRow(rows, "Warna celana", Palettes.pantsNames, { profile.pants }, { profile.pants = it })
        addRow(rows, "Model sepatu", Palettes.shoeStyleNames, { profile.shoeStyle }, { profile.shoeStyle = it })
        addRow(rows, "Warna sepatu", Palettes.shoeNames, { profile.shoeColor }, { profile.shoeColor = it })
        addRow(rows, "Topi / aksesoris", Palettes.hatNames, { profile.hat }, { profile.hat = it })
        addRow(rows, "Ransel / tas", Palettes.backpackNames, { profile.backpack }, { profile.backpack = it })
        refreshGender()

        findViewById<Button>(R.id.btnStart).setOnClickListener {
            val err = Store.validateNick(etNick.text.toString())
            if (err != null) { tvMsg.text = err; return@setOnClickListener }
            profile.nick = etNick.text.toString().trim()
            Session.profile = profile
            val id = Session.accountId
            if (id != null) Store.saveProfile(this, id, profile)     // tamu tidak disimpan
            if (!edit) startActivity(Intent(this, MainActivity::class.java))
            finish()
        }
    }

    /** Penyegar label tiap baris (dipanggil lagi saat ganti gender mengubah model celana). */
    private val rowRefreshers = ArrayList<() -> Unit>()

    private fun refreshGender() {
        btnMale.alpha = if (profile.female) 0.4f else 1f
        btnFemale.alpha = if (profile.female) 1f else 0.4f
        rowRefreshers.forEach { it() }
        preview.invalidate()
    }

    /** Baris pilihan: tombol kiri, "Label: Nama (n/total)", tombol kanan. */
    private fun addRow(
        parent: LinearLayout, label: String, names: Array<String>,
        get: () -> Int, set: (Int) -> Unit
    ) {
        val count = names.size
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val tv = TextView(this).apply {
            gravity = Gravity.CENTER; setTextColor(Color.WHITE); textSize = 14f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        fun refresh() {
            val v = get().coerceIn(0, count - 1)
            tv.text = "$label: ${names[v]}  (${v + 1}/$count)"
            preview.invalidate()
        }
        rowRefreshers.add(::refresh)
        // Tombol ringkas agar 12 baris tetap nyaman di-scroll
        val dp = resources.displayMetrics.density
        fun arrow(t: String) = Button(this).apply {
            text = t; minHeight = 0; minimumHeight = 0; minWidth = 0; minimumWidth = 0
            layoutParams = LinearLayout.LayoutParams((64 * dp).toInt(), (40 * dp).toInt())
        }
        val left = arrow("◀")
        val right = arrow("▶")
        left.setOnClickListener { set((get() - 1 + count) % count); refresh() }
        right.setOnClickListener { set((get() + 1) % count); refresh() }
        row.addView(left); row.addView(tv); row.addView(right)
        parent.addView(row)
        refresh()
    }
}