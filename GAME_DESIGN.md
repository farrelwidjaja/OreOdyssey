# Ore Odyssey — Game Design Document

Dokumen ini adalah **acuan utama pengembangan** Ore Odyssey. Setiap fitur baru harus
sejalan dengan desain di sini. Jika desain berubah, perbarui dokumen ini lebih dulu.

---

## 1. Cerita

### Premis
Sang tokoh utama (nama = nickname pemain) hidup damai bersama keluarganya di sebuah desa
kecil. Suatu hari **alien menyerang**: kapal-kapal turun dari langit dan menghancurkan
tempat tinggalnya. Di tengah kekacauan, sebuah **portal** terbuka dan melemparkannya ke
**tempat asing yang kosong**, jauh dari keluarganya.

### Sistem
Saat ia sadar, sebuah entitas bernama **SISTEM** muncul dan memberi tahu:

> Untuk bisa pulang dan berkumpul lagi dengan keluargamu, selesaikan setiap **stage**
> hingga akhir. Portal pulang dijaga oleh **Komandan Alien**. Kalahkan dia.

SISTEM adalah "pemandu" yang memberi misi, mengumumkan stage baru, naik level, dan
hadiah. Gaya bahasanya singkat, formal, dan selalu diawali `[SISTEM]`.

### Akhir
Setelah Komandan Alien dikalahkan, portal pulang terbuka dan tokoh utama kembali
berkumpul dengan keluarganya (cutscene penutup `EndingActivity`: 4 panel cerita + layar
kemenangan **TAMAT**). Status TAMAT tersimpan di profil akun (`Profile.finished`); setelah
itu game berlanjut dalam **mode bebas** di dunia yang sama.

### Nada
Petualangan hangat dengan sedikit ketegangan. Motivasi emosional = **keluarga**.
Dunia asing terasa sepi di awal, lalu makin "hidup" seiring pemain makin kuat.

---

## 2. Loop Gameplay

```
   ┌──────────────── STAGE (misi bertahap) ────────────────┐
   │  selesaikan misi -> EXP -> naik level                  │
   │  stage selesai -> bonus EXP -> stage berikutnya terbuka│
   └───────────────▲───────────────────────────┬────────────┘
                   │ cukup kuat                 │ butuh gear lebih baik
                   │                            ▼
   ┌──────────────┴──── MODE MINING (santai) ───────────────┐
   │  jelajah dunia prosedural (OpenSimplex)                 │
   │  tambang ore & material, temukan chest, lawan monster   │
   │  crafting & upgrade senjata / armor                     │
   └─────────────────────────────────────────────────────────┘
```

### 2.1 Stage & Misi
- Game dibagi menjadi beberapa **stage** berurutan. Tiap stage punya **daftar misi**
  yang harus diselesaikan **berurutan** (satu misi aktif dalam satu waktu).
- Jenis misi:
  | Jenis   | Contoh                                | Status        |
  |---------|---------------------------------------|---------------|
  | MINE    | Tambang 10 batu                       | Fase 1        |
  | KILL    | Kalahkan 3 slime / 5 monster apa saja | Fase 1        |
  | CRAFT   | Buat Pedang Kayu                      | Fase 1        |
  | DEPTH   | Turun ke kedalaman 15                 | Fase 1        |
  | COLLECT | Kumpulkan 5 Gel Slime                 | Fase berikut  |
  | SURVIVE | Bertahan 3 gelombang alien            | Fase 2 ✅     |
  | BOSS    | Kalahkan boss area (misi puncak stage) | Fase 5 ✅    |
- Menyelesaikan misi memberi **EXP**. Menyelesaikan seluruh misi stage memberi
  **bonus EXP** dan membuka stage berikutnya.

### 2.2 EXP & Level
- EXP untuk naik dari level `L` ke `L+1`: `round(100 * L^1.5)` → 100, 283, 520, 800, … (target: ±1 level per stage di awal game).
- Level maksimum: 50.
- Bonus level (dasar): **HP maksimum +10 per level** (HP dasar 100). Naik level
  memulihkan HP penuh.
- **Serangan +4% per level** untuk semua senjata (pedang/tinju, panah, tongkat):
  `damage = round(dasar × (100 + 4·(L−1)) / 100)` → Lv 1 = 100%, Lv 10 = 136%, Lv 20 = 176%.
- Rumus kekuatan pemain per level: **HP maks = 100 + 10·(L−1) + bonus armor**,
  **damage = dasar senjata × (1 + 0,04·(L−1))**. Level tampil di HUD seperti biasa.

### 2.3 Mode Mining
- Dunia 2D prosedural **1080 × 320 tile** (2,4× luas dunia lama 720 × 200). Permukaan
  punya bioma gurun / hutan / tundra; bawah tanah dibagi **4 area** menurut kedalaman
  (`world/Zones.kt`). Siang/malam memengaruhi jenis & jumlah monster.

  | Area            | Kedalaman | Ciri                                   | Monster |
  |-----------------|-----------|----------------------------------------|---------|
  | Permukaan       | 0–11      | bioma, pohon, kolam dangkal            | ×1,00   |
  | Gua Batu        | 12–89     | gua cacing, jamur, tembaga/besi/emas   | ×1,00   |
  | Gua Kristal     | 90–169    | dinding kristal, kristal (≥90), berlian (≥130) | ×1,35 |
  | Zona Inti Lava  | 170–dasar | kantong lava, berlian dekat lava       | ×1,75   |

  Pengali monster = HP & damage monster biasa di area itu.
- Peta (M) memperlihatkan **seluruh dunia tanpa kabut** di atas latar gradien malam,
  dengan garis & nama area, penanda tiap boss (ikon + nama + level; ✓/pudar bila
  sudah kalah, tersegel untuk boss terakhir) dan penanda pemain. Zoom +/- tetap ada.
- Tujuan: mengumpulkan material untuk crafting/upgrade, menemukan chest, dan bersantai
  di sela stage. Mining tidak punya batas waktu.

### 2.4 Crafting & Upgrade
- Material (kayu, batu, tembaga, besi, emas, berlian, gel, dst.) diolah menjadi bar,
  senjata, perisai, dan ramuan.
- Fase 3 menambah **slot equipment** (senjata, perisai/armor) dan **upgrade +1..+5**
  yang menaikkan stat dengan biaya material.

### 2.5 Jalur Tanpa Crafting
Pemain yang malas crafting tetap bisa maju:
- **Drop monster**: monster punya tabel loot (material, kadang senjata/armor jadi).
- **Chest**: tersebar di dunia mining (lebih banyak & lebih baik di kedalaman), berisi
  material, ramuan, dan kadang equipment.
- Crafting tetap jalur **paling cepat & terkontrol**; drop/chest jalur acak.

### 2.6 Kurva Kesulitan
| Stage | Nama                     | Ancaman utama                       | Gear yang disarankan |
|-------|--------------------------|-------------------------------------|----------------------|
| 1     | Tanah Asing              | Slime (tutorial)                    | Kayu                 |
| 2     | Jejak di Bawah Tanah     | Monster gua, laba-laba, kedalaman   | Batu / Tembaga       |
| 3     | Malam Para Penjaga       | Zombie, skeleton, golem, kedalaman 40 | Tembaga / Besi       |
| 4     | Pengintai dari Langit    | Alien Scout & Drone (Fase 2)        | Besi                 |
| 5     | Sarang Kristal           | Gua Kristal (×1,35), boss Vyrex     | Emas / Kristal       |
| 6     | Jantung Magma            | Zona Inti Lava (×1,75), boss Magmor | Kristal / Berlian    |
| 7     | Portal Pulang (FINAL)    | **Komandan Alien** (boss terakhir)  | Berlian              |

HP & damage musuh naik per area. Boss punya pola serangan khas.

### 2.7 Area & Boss
Tiap area punya **satu boss alien unik** di **arena khusus** (ruang 31 × 12 tile dengan
pintu di kedua sisi; arena permukaan berupa dataran rata). Boss muncul saat pemain
masuk arena dan belum mengalahkannya. Misi puncak stage = kalahkan boss area itu;
stage berikutnya terbuka setelah boss kalah. Boss yang dikalahkan di luar misi
aktifnya tetap tercatat dan memberi EXP bonus.

| # | Boss                               | Area           | Lv | HP   | Dmg | Pola khas                         | Stage |
|---|------------------------------------|----------------|----|------|-----|-----------------------------------|-------|
| 1 | Zorgath, Pemburu Kawah             | Permukaan      | 3  | 240  | 18  | terjang cepat 2,4×                | 1     |
| 2 | Krell, Penggali Baja               | Gua Batu       | 5  | 480  | 30  | lompat-hantam (gelombang kejut)   | 3     |
| 3 | Vyrex, Ratu Kristal                | Gua Kristal    | 7  | 680  | 38  | terbang, menukik                  | 5     |
| 4 | Magmor, Titan Lava                 | Zona Inti Lava | 9  | 900  | 46  | terjang + hantam bergantian       | 6     |
| 5 | Komandan Xal'Vorr, Penjaga Portal  | dasar dunia    | 12 | 1300 | 52  | fase 2 (≤50% HP): 1,3× cepat, panggil 2 drone | 7 |

- **Boss terakhir**: arena di dasar dunia (baris terbawah, Zona Inti) dengan **portal
  pulang**. Portal **tersegel** sampai keempat boss area kalah. Setelah itu Komandan
  muncul saat pemain masuk arena; mengalahkannya membuka portal lalu ending.
- **Hadiah boss** (dijamin, lewat `Inventory.add`; tas penuh → pesan "Tas penuh!"):
  Zorgath = Pedang Batu + 2 Ramuan + 60 koin; Krell = Pedang Besi + Perisai Tembaga +
  6 Bijih Besi + 150 koin; Vyrex = Pedang Emas + Helm Kristal + 8 Kristal + 3 Ramuan +
  300 koin; Magmor = Perisai & Zirah Kristal + 2 Berlian + 3 Ramuan + 500 koin;
  Komandan = 5 Berlian + 5 Ramuan + 1000 koin. Gear terbaik (berlian) tetap dari crafting.

---

## 3. Arsitektur Teknis (ringkas)

| Bagian            | File / package                         |
|-------------------|----------------------------------------|
| Game loop & render| `core/GameView.kt`, `core/GameThread.kt` |
| State game        | `core/GameState.kt`                    |
| Dunia prosedural  | `world/WorldMap.kt`, `world/SimplexNoise.kt` |
| Entitas           | `entities/*` (Player, Monster, Items, Inventory) |
| Akun & profil     | `data/Store.kt`, `data/Profile.kt`     |
| Cerita & misi     | `quest/Stages.kt`, `quest/Progress.kt` (Fase 1) |
| Intro cerita      | `IntroActivity.kt`, `res/layout/activity_intro.xml` (Fase 1) |
| Area & boss       | `world/Zones.kt`, `quest/Bosses.kt`, `core/BossDirector.kt` |
| Ending            | `EndingActivity.kt` (memakai layout intro) |

Aturan:
- Semua logika game berjalan di **game thread** di dalam `synchronized(lock)` milik
  `GameView`. UI diperbarui lewat `GameView.Listener` (di-`post` ke main thread).
- Progres misi/level disimpan di **file save yang sama** dengan dunia (format versi 4:
  + versi tata letak dunia; snapshot progres + `bossMask`). Save versi 1–3 tetap bisa
  dibaca: dunia lama dimuat apa adanya (720 × 200, tanpa area & arena boss) dan game
  menawarkan **DUNIA BARU (PROGRES TETAP)** — sekali saat dimuat dan lewat menu pause.
  Level, EXP, stage, boss yang kalah, isi tas, dan koin dipertahankan.
- Data stage/misi bersifat **data-driven** (`quest/Stages.kt`): menambah stage cukup
  menambah entri, bukan mengubah logika.

---

## 4. Rencana Implementasi Bertahap

### Fase 1 — Fondasi Cerita & Progres ✅ (dikerjakan)
- [x] Intro cerita pembuka (beberapa panel + pesan SISTEM), tampil sekali per akun saat
      game pertama dibuka; bisa dilewati; bisa diputar ulang dari menu (tombol CERITA).
- [x] Kerangka data stage & misi (`Stage`, `Mission`, `MissionKind`), stage 1–3 memakai
      mekanik yang sudah ada (tambang, bunuh monster, crafting, kedalaman).
- [x] Pelacakan progres misi dari event game (tambang blok, monster mati, crafting,
      kedalaman).
- [x] EXP & level dasar (kurva EXP, HP maks +10/level, heal penuh saat naik level).
- [x] HUD: level, bar EXP, stage & misi aktif; banner pesan SISTEM.
- [x] Simpan/muat progres (save versi 2, kompatibel dengan versi 1).

### Fase 2 — Mode Stage vs Mode Mining ✅ (dikerjakan)
- [x] Pemisahan mode: dunia mining tetap; Stage 1–3 tetap dimainkan di dunia mining,
      Stage 4+ dimainkan di **arena stage** (peta 80×40, seed tetap per stage) yang
      dimasuki lewat tombol **⚔ ARENA** di HUD (muncul saat stage aktif punya arena).
      Arena tidak disimpan; format save tetap v3.
- [x] Musuh alien pertama: Pengintai Alien (darat, menerjang) & Drone Alien (terbang,
      menukik). Hanya muncul di arena. Misi SURVIVE (gelombang) lewat `quest/ArenaRun`.
- [x] Kembali ke dunia mining (posisi semula) setelah arena bersih, kalah (HP dipulihkan,
      tanpa layar game over), atau kabur (tombol KABUR). Item tidak hilang. Kalah/kabur
      mengulang hitungan misi SURVIVE dari gelombang pertama.
- [x] Stage 4 "Pengintai dari Langit" dapat dimainkan:
      Bertahan 3 gelombang (+150 EXP), Kalahkan 5 Drone Alien (+100 EXP), bonus stage +200 EXP.
      Gelombang: 3 scout → 3 scout + 2 drone → 4 scout + 3 drone.
- [x] Stage 2 + misi "Kalahkan Laba-laba 3" (+40 EXP); Stage 3 + misi "Kalahkan Golem Batu 1"
      (+80 EXP), sesuai tabel kurva kesulitan.

Angka musuh alien (skill progression-balance, ±30% di atas musuh Stage 3):

| Musuh           | HP | Damage | Kecepatan | Koin | Drop                                   |
|-----------------|----|--------|-----------|------|----------------------------------------|
| Pengintai Alien | 65 | 18     | 190       | 12   | Bijih Besi 1–2 (25%), Ramuan (8%)      |
| Drone Alien     | 45 | 14     | 230       | 10   | Bijih Tembaga 1–2 (25%), Bijih Emas (5%) |

### Fase 3 — Equipment & Upgrade
- Slot equipment: senjata + armor (helm/baju/sepatu) di layar tas.
- Stat ATK/DEF, bonus level ke ATK/DEF.
- Upgrade +1..+5 dengan material; resep baru (material alien).

### Fase 4 — Loot: Chest & Drop
- Chest tersebar di dunia mining (generator dunia), isi berdasarkan kedalaman.
- Tabel drop monster diperluas: peluang equipment jadi, rarity (Biasa/Langka/Epik).
- Misi COLLECT.

### Fase 5 — Area, Boss & Boss Terakhir ✅ (dikerjakan)
- [x] Dunia 2,4× lebih luas, 4 area menurut kedalaman, monster area dalam lebih kuat.
- [x] 4 boss area + Komandan Alien (multi-fase), masing-masing di arena khusus.
- [x] Stage 5–6 (area Kristal & Inti), Stage 7 = boss terakhir; misi BOSS.
- [x] Kekuatan pemain per level (HP +10, serangan +4%).
- [x] Peta tanpa kabut dengan penanda boss & pemain.
- [x] Ending: portal terbuka → pulang → TAMAT (tersimpan di profil) → mode bebas.
- [x] Save v4 + tawaran dunia baru untuk save lama.

### Fase 6 — Polish
- Balancing kurva kesulitan & EXP, audio/musik per mode, efek visual level-up.
- Crystal Sage (AI) mengetahui stage & misi aktif untuk saran yang relevan.
- Statistik / pencapaian.
