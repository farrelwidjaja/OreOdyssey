# 💎 Ore Odyssey

<p align="center">
  <img src="docs/screenshots/02_gameplay_surface.png" alt="Ore Odyssey Banner" width="100%" />
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Language-Kotlin%20100%25-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Platform-Android%20(API%2024%2B)-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android" />
  <img src="https://img.shields.io/badge/AI-Google%20Gemini%201.5-4285F4?style=for-the-badge&logo=google&logoColor=white" alt="Google Gemini" />
  <img src="https://img.shields.io/badge/Auth-Credential%20Manager-FFB300?style=for-the-badge&logo=google-authenticator&logoColor=white" alt="Credential Manager" />
  <img src="https://img.shields.io/badge/License-MIT-blue?style=for-the-badge" alt="License" />
</p>

**Ore Odyssey** adalah game 2D *sandbox mining, crafting, dan survival adventure* berbasis Android yang dikembangkan sepenuhnya menggunakan bahasa **Kotlin**. Game ini memadukan eksplorasi dunia bawah tanah prosedural (*procedural world generation*), sistem pertarungan dinamis, kustomisasi karakter visual, tata suara multi-bioma adaptif, serta asisten petualangan pintar berbasis **Google Gemini AI** bernama *Crystal Sage*.

---

## 📸 Tampilan Antarmuka (Screenshots)

Berikut adalah dokumentasi tampilan antarmuka game pada berbagai kondisi permainan:

| 1. Layar Autentikasi & Login | 2. Eksplorasi & Menambang di Permukaan | 3. Gua Magma & Asisten AI Crystal Sage |
| :---: | :---: | :---: |
| <img src="docs/screenshots/01_login_screen.png" width="100%" alt="Login Screen" /> | <img src="docs/screenshots/02_gameplay_surface.png" width="100%" alt="Gameplay Surface" /> | <img src="docs/screenshots/03_gameplay_cave_sage.png" width="100%" alt="Gameplay Cave & Crystal Sage" /> |
| *Antarmuka login aman dengan Android Credential Manager & Guest Mode.* | *Dunia permukaan dengan siklus siang/malam, pohon, monster, & HUD.* | *Bioma gua kristal ungu, danau lava, serta dialog pintar Gemini AI.* |

---

## 🌟 Fitur-Fitur Utama

### 1. 🗺️ Procedural World Generation & Chunk Loading
- **Simplex Noise (OpenSimplex2)**: Menghasilkan kontur tanah, bukit, jaringan gua bawah tanah, dan urat bijih tambang yang unik pada setiap seed baru.
- **Sistem Grid Chunk 16×16 & LRU Cache**: Terrain digenerate per chunk 16×16; area sekitar kamera disimpan di LRU cache (maks. 160 chunk). Data dunia utama tetap satu peta tile, jadi blok yang sudah ditambang atau dipasang tidak pernah kembali saat chunk dimuat ulang.
- **Ragam Bioma Permukaan & Gua Bawah Tanah**:
  - *Permukaan*: Hutan lebat (*Forest*), Gurun berpasir (*Desert*), dan Tundra bersalju (*Tundra*).
  - *Bawah Tanah*: Gua Batu Standar, Gua Jamur Bercahaya (*Mushroom Grotto*), Gua Kristal Ungu (*Crystal Cave*), dan Gua Magma Panas (*Lava Cavern*).
- **Bahaya Lingkungan Interaktif**: Sengatan kaktus gurun berduri, risiko tenggelam di air, serta luka bakar akibat lahar panas (lava).

### 2. 🧙‍♂️ Pendamping Petualangan AI: *Crystal Sage*
- **Didukung Google Gemini AI (`gemini-1.5-flash`)**: Menganalisis kondisi pemain secara real-time—termasuk sisa HP, kedalaman tambang, waktu dunia (siang/malam), dan keberadaan monster di dekatnya—untuk memberikan saran survival kontekstual.
- **Sistem Fallback Offline Cerdas**: Jika koneksi internet terputus, game beralih otomatis ke *rule-based engine* lokal tanpa membuat game crash atau lagging.
- **Animasi Modern**: Indikator loading menggunakan **Facebook Shimmer Skeleton** dan ikon denyut energi berbasis **Airbnb Lottie Animation**.

### 3. ⚔️ Sistem Pertarungan & Ragam Monster
- **Varian Monster dengan Perilaku Unik**:
  - *Zombie*: Berpatroli lambat dan terbakar otomatis saat terkena terik matahari permukaan.
  - *Slime & Laba-laba*: Melompat melewati rintangan balok untuk mengejar pemain.
  - *Kelelawar (Bat)*: Terbang menembus ruang sempit di kedalaman gua.
  - *Golem Batu*: Monster tangguh dengan HP tinggi dan resistensi terhadap efek pentalan (*knockback*).
  - *Pengintai Alien & Drone Alien* (Stage 4, hanya di arena): pengintai mengejar dan menerjang dari jauh, drone melayang lalu menukik.
- **Mekanisme Tempur Lengkap**: Senjata jarak dekat (Pedang Kayu s.d. Berlian), senjata jarak jauh (Busur panah dengan lintasan fisika gravitasi), **Tongkat Kristal** (bola sihir lurus, tanpa amunisi, jeda 0,6 detik), teks damage melayang (*Floating Damage Text*), dan tabel jarahan (*Loot Table*).
- **Tombol SERANG (⚔)**: menyerang musuh terdekat di arah hadap dengan senjata di tangan (pedang/tangan kosong memukul, busur & tongkat menembak). Tahan untuk menyerang berulang. Ketuk langsung pada monster tetap berfungsi.
- **Armor & Perisai**: helm dan zirah (Kayu, Tembaga, Besi, Kristal, Berlian) menambah HP maksimum; perisai mengurangi damage. Yang terbaik di tas dipakai otomatis dan tampil di badan karakter.
- **Bahan per Kedalaman**: tembaga melimpah di lapisan dangkal (≤55 blok), kristal hanya di gua kristal sedalam ≥50 blok, berlian di lapisan terdalam dan lebih sering di gua lava dasar dunia.

### 4. 🎨 Kustomisasi Karakter & HUD Terpadu
- **Kustomisasi Karakter Real-time**: Kostumisasi lengkap mencakup warna kulit, gaya & warna rambut, kemeja, celana/rok, serta jenis kelamin.
- **Avatar HUD Interaktif**: Karakter yang dirancang tampil langsung di pojok kiri atas layar permainan, bersanding dengan bar nyawa (HP), indikator kedalaman tambang (meter), jumlah koin, dan waktu permainan.

### 5. 🎵 Tata Suara Adaptif & BGM Multi-Bioma
- **Crossfading Halus Antar-Kedalaman**: Memadukan 3 trek musik Ogg Vorbis yang berputar mulus sesuai kedalaman pemain (*Surface*, *Cave*, *Deep Lava Cavern*) menggunakan `ValueAnimator`.
- **Pengaturan Audio Mandiri**: Dialog pengaturan audio dalam game dengan slider *SeekBar* terpisah untuk Master Volume, Musik BGM, dan Efek Suara (SFX).

### 6. ☁️ Autosave, Cloud Save & Sinkronisasi
- **Autosave**: untuk akun lokal & Google, game menyimpan otomatis tiap 30 detik bila ada perubahan, saat game dijeda/ditutup, dan segera setelah misi/stage selesai, naik level, atau crafting. Mode tamu tidak menyimpan.
- **Sinkron Otomatis (akun Google)**: setiap autosave ikut diunggah ke cloud (berkala maks 1x per menit, event penting & jeda langsung). Saat menekan MAIN, data cloud dipakai bila lebih baru dari simpanan di HP.
- **Format Penyimpanan Kompak**: Serialisasi profil karakter, koin, inventori, HP, dan progres cerita (level, EXP, stage, misi) ke format JSON.
- **Resolusi Konflik Otomatis**: Mendeteksi versi penyimpanan terbaru berdasarkan stempel waktu (*timestamp*) antara penyimpanan lokal dan cloud.

### 7. 📖 Cerita, Misi & Progres Level
- **Intro Cerita**: Layar intro tampil otomatis sekali per akun saat pertama bermain, dan bisa ditonton ulang lewat tombol **CERITA** di menu.
- **4 Stage Cerita**: *Tanah Asing*, *Jejak di Bawah Tanah*, dan *Malam Para Penjaga* dimainkan di dunia tambang (misi menambang, crafting, mengalahkan monster, kedalaman). *Pengintai dari Langit* (Stage 4) dimainkan di **arena stage**.
- **Arena Stage**: Tombol **⚔ ARENA** muncul di HUD saat stage aktif punya arena. Di arena, bertahan dari 3 gelombang alien (misi SURVIVE). Menang, kalah, atau kabur (tombol **KABUR**), pemain selalu kembali ke posisi semula di dunia tambang tanpa kehilangan item.
- **Level & EXP**: Menyelesaikan misi memberi EXP. Setiap naik level menambah **+10 HP maksimum** dan memulihkan HP penuh (level maks 50).
- **HUD Progres**: Level, bar EXP, dan misi aktif tampil di panel kiri atas. Banner pesan muncul saat misi selesai, naik level, atau stage baru dimulai.
- **Save Kompatibel**: Format save v3 menyimpan progres cerita dan seed dunia; save lama (v1/v2) tetap bisa dimuat. Progres cerita juga ikut tersinkron lewat Cloud Save.
- Rancangan lengkap ada di [`GAME_DESIGN.md`](GAME_DESIGN.md).

### 8. ⚡ Optimasi Performa & Zero-Allocation Object Pooling
- **SpritePool Architecture**: Menghilangkan alokasi memori berulang (*garbage collection stutter*) untuk partikel debu galian, teks damage, panah tempur, dan tap point sentuhan.
- **Rendering 60 FPS Konstan**: Menggunakan zero-allocation array lookup pada canvas Android untuk pengalaman bermain yang responsif di berbagai spesifikasi ponsel.

---

## 🛠️ Tech Stack & Arsitektur

| Komponen | Teknologi |
| :--- | :--- |
| **Bahasa Pemrograman** | Kotlin (100% pure Kotlin) |
| **Arsitektur Kode** | Clean Modular Architecture (Game Loop, Entities, World, UI, Audio, Data) |
| **Platform Target** | Android 7.0 (API 24) s.d. Android 14 (API 34) |
| **Rendering Engine** | Custom Android Canvas Surface Game Loop & Pixel Tilemap Renderer |
| **AI Integration** | Google Generative AI SDK (`com.google.ai.client.generativeai`) |
| **Keamanan & Autentikasi**| AndroidX Credential Manager & AndroidX Security Crypto |
| **Animasi & UI** | Airbnb Lottie, Facebook Shimmer, AndroidViewAnimations (YoYo) |
| **Build System** | Gradle Version Catalog (`libs.versions.toml`) & Kotlin DSL (`build.gradle.kts`) |

---

## 🎮 Kontrol Permainan

| Tombol / Aksi | Kontrol Layar Sentuh | Pintasan Keyboard (Emulator / PC) |
| :--- | :--- | :--- |
| **Bergerak ke Kiri** | Tombol `◀` di kiri bawah | Tombol `A` atau Panah Kiri |
| **Bergerak ke Kanan** | Tombol `▶` di kiri bawah | Tombol `D` atau Panah Kanan |
| **Melompat** | Tombol `▲` di kanan bawah | Tombol `W` atau `Spasi` |
| **Gali / Pasang Balok** | Ketuk langsung pada balok di layar | Klik Kiri Mouse pada balok |
| **Menyerang Monster** | Ketuk langsung pada monster, atau tombol `⚔` di kanan bawah | Klik Kiri Mouse pada monster, atau tombol `J` / `X` |
| **Buka Tas / Inventori** | Tombol `TAS (B)` di kanan atas | Tombol `B` |
| **Buka Peta Dunia** | Tombol `PETA (M)` di kanan atas | Tombol `M` |
| **Masuk / Kabur Arena** | Tombol `⚔ ARENA` / `KABUR` di kanan atas (Stage 4) | - |
| **Pilih Slot Hotbar** | Ketuk slot hotbar | Tombol `1` s.d. `8` |
| **Jeda / Tutup Panel** | Tombol kembali (Back) | Tombol `Esc` |
| **Tanya Asisten AI** | Tombol melayang `🔮 SAGE` di kanan bawah | - |

---

## 🚀 Cara Menjalankan Project

### 1. Prasyarat
- **Android Studio** (Koala, Ladybug, atau versi yang lebih baru).
- **Java Development Kit (JDK)**: Versi 17 atau 21.
- **Perangkat Fisik / Emulator Android**: Minimal Android 7.0 (API level 24).

### 2. Kloning Repository
```bash
git clone https://github.com/farrelwidjaja/OreOdyssey.git
cd OreOdyssey
```

### 3. Konfigurasi Google Gemini API Key
Fitur asisten pintar *Crystal Sage* membutuhkan API key gratis dari Google AI Studio:
1. Kunjungi [Google AI Studio](https://aistudio.google.com/) dan buat API Key.
2. Buka atau buat file `local.properties` di folder utama (root) proyek `OreOdyssey/`.
3. Tambahkan baris berikut:
   ```properties
   GEMINI_API_KEY=masukkan_api_key_gemini_anda_di_sini
   ```
> **Catatan:** Jika Anda tidak mengisi API Key, game akan tetap berjalan dengan lancar menggunakan sistem *offline rule-based fallback*.

### 3b. Konfigurasi Login Google (Credential Manager)
Tombol **LOGIN DENGAN GOOGLE** memakai *Sign in with Google* lewat Android Credential Manager (pemilih akun Google yang ada di HP). Agar berfungsi:
1. Di [Google Cloud Console](https://console.cloud.google.com/) buat/pilih project, lalu isi **OAuth consent screen** (tipe *External*, tambahkan email penguji selama status *Testing*).
2. **Credentials → Create credentials → OAuth client ID → Android**: package name `com.oreodyssey.game` dan **SHA-1** sertifikat penandatangan. SHA-1 debug bisa dilihat dengan `./gradlew signingReport` (varian `debug`). Untuk build rilis / Play Store, tambahkan juga SHA-1 kunci rilis dan SHA-1 *App signing key* dari Play Console.
3. **Credentials → Create credentials → OAuth client ID → Web application**. Salin *Client ID*-nya.
4. Tambahkan ke `local.properties`:
   ```properties
   GOOGLE_WEB_CLIENT_ID=xxxxxxxxxxxx-xxxxxxxx.apps.googleusercontent.com
   ```
5. Build ulang. Tanpa nilai ini, tombol Google menampilkan pesan "Login Google belum dikonfigurasi".

### 4. Build dan Jalankan Aplikasi (Android Studio)
1. Buka folder `OreOdyssey` melalui **Android Studio**.
2. Tunggu proses **Gradle Sync** selesai mengunduh dependensi.
3. Sambungkan perangkat Android atau nyalakan Emulator.
4. Klik tombol **Run 'app'** (`Shift + F10`) pada toolbar Android Studio.

### 5. Build lewat Command Line
Pastikan `JAVA_HOME` mengarah ke JDK 17+ (misalnya JDK bawaan Android Studio di folder `jbr`).

```bash
# Windows: gradlew.bat assembleDebug
./gradlew assembleDebug          # hasil: app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # jalankan unit test (world gen, combat, quest, cloud save, dll.)
```

### 6. Menjalankan di Emulator
1. Buat emulator di Android Studio: **Device Manager → Create Virtual Device** (pilih ponsel dengan API 24 ke atas).
2. Nyalakan emulator dari Device Manager, atau lewat terminal:
   ```bash
   emulator -list-avds              # lihat nama emulator yang tersedia
   emulator -avd <nama_avd>
   ```
3. Pasang dan buka game:
   ```bash
   ./gradlew installDebug
   adb shell am start -n com.oreodyssey.game/.LoginActivity
   ```
4. Game berjalan dalam mode **landscape**. Putar emulator jika layar masih portrait. Keyboard laptop bisa dipakai untuk bergerak (lihat tabel kontrol di atas).

---

## 📂 Struktur Direktori

```text
OreOdyssey/
├── app/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/oreodyssey/game/
│   │   │   │   ├── ai/            # Google Gemini AI Companion, payload, & rule fallback
│   │   │   │   ├── audio/         # SoundManager, crossfading BGM, & efek suara Vorbis
│   │   │   │   ├── core/          # GameView (Surface loop 60 FPS), state, & kamera
│   │   │   │   ├── data/          # Profile, Palettes, Store, & CloudSaveManager
│   │   │   │   ├── combat/        # LootTable (jarahan monster & koin)
│   │   │   │   ├── entities/      # Player, Monster (AI varian), Panah, Item, & Inventori
│   │   │   │   ├── quest/         # Stage cerita, misi, EXP & level, gelombang arena (Progress, Stages, ArenaRun)
│   │   │   │   ├── ui/            # CharacterPreview, TileRenderer, SpritePool, & dialog
│   │   │   │   ├── world/         # WorldMap, SimplexNoise, & ChunkLruCache grid system
│   │   │   │   ├── CharacterActivity.kt  # Layar pemilihan & kustomisasi hero
│   │   │   │   ├── IntroActivity.kt      # Layar intro cerita
│   │   │   │   ├── LoginActivity.kt      # Layar masuk Google & akun lokal
│   │   │   │   └── MainActivity.kt       # Activity utama wadah GameView & HUD XML
│   │   │   └── res/
│   │   │       ├── drawable/      # Kenney tilemap packed & spritesheet karakter
│   │   │       ├── layout/        # activity_main.xml, activity_login.xml, dll.
│   │   │       ├── raw/           # BGM looping Vorbis & animasi Lottie json
│   │   │       └── values/        # Warna tema, style, dan resource teks
│   │   └── test/                  # Unit testing (Combat, WorldGen, Audio, AI, Save, Quest)
├── docs/
│   └── screenshots/               # Tangkapan layar dokumentasi aplikasi
├── .claude/skills/                # Panduan Claude Code: canon cerita, worldgen, balancing, save
├── gradle/
│   └── libs.versions.toml         # Gradle Version Catalog (dependensi terpusat)
├── CONTRIBUTING.md                # Panduan kontribusi
├── GAME_DESIGN.md                 # Dokumen desain game (cerita, stage, progres)
└── README.md
```

---

## 📜 Atribusi & Lisensi

- Dikembangkan sebagai proyek aplikasi mobile **Semester 5 Mobile Programming**.
- **Aset Grafis Sprite**: Diadaptasi dari *Kenney Pixel Platformer (Public Domain / CC0)*.
- **Implementasi Noise**: Algoritma 2D Noise berbasis open-source *OpenSimplex2*.
- **Font**: *Fredoka* dan *Nunito* dari Google Fonts, SIL Open Font License 1.1 (teks lisensi di [`docs/licenses/`](docs/licenses/)).
- **Lisensi**: Proyek ini dilisensikan di bawah [MIT License](LICENSE).
