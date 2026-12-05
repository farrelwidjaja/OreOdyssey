---
name: kotlin-game-dev
description: Pola teknis pengembangan game Ore Odyssey di Kotlin/Android — game loop GameView/GameThread, rendering Canvas, arsitektur paket, dan aturan performa. Wajib dipakai setiap menulis atau mengubah kode game di proyek ini.
---

# Pola Teknis Ore Odyssey (Kotlin Android)

## Peta arsitektur (ikuti, jangan bikin struktur tandingan)

- `core/` — `GameView.kt` (loop + rendering utama), `GameThread.kt`, `GameState.kt`.
- `world/` — `WorldMap.kt` (generasi dunia & tile), `SimplexNoise.kt`, `Camera.kt`.
- `entities/` — `Player.kt`, `Monster.kt`, `Arrow.kt`, `GameObject.kt`, `Inventory.kt`, `Items.kt`.
- `data/` — `Profile.kt`, `Store.kt` (penyimpanan).
- `ai/` — `AiCompanionManager.kt` (Crystal Sage), `AiContextPayload.kt`.
- `audio/` — `SoundManager.kt`. Semua bunyi lewat sini.
- `ui/` — `TileRenderer.kt`, `CharacterRenderer.kt`, `SpritePool.kt`, `CharacterPreview.kt`.
- Activity: `MainActivity.kt`, `LoginActivity.kt`, `CharacterActivity.kt`.

## Aturan emas

1. **`GameView.kt` sudah ±40 KB — jangan menumpuk sistem baru di dalamnya.** Sistem baru (stage, misi, quest, boss, dialog) dibuat sebagai kelas sendiri di paket yang sesuai (mis. `core/` atau paket baru `systems/`), lalu GameView hanya memanggil update/draw-nya.
2. **Game loop**: update dan draw dipisah; logika permainan tidak bergantung pada frame rate (pakai delta time yang sudah dipakai GameThread).
3. **Performa — nol alokasi di dalam loop**: jangan membuat objek, list, atau string baru di `update()`/`draw()` yang berjalan tiap frame. Pakai ulang objek, ikuti pola `ui/SpritePool.kt` untuk sprite/objek yang sering muncul (panah, partikel, drop item).
4. **Rendering Canvas**: gambar hanya tile/objek yang terlihat kamera (`world/Camera.kt`) — jangan menggambar seluruh WorldMap.
5. **Sentuhan & input**: semua input pemain masuk lewat jalur yang sudah ada di GameView/MainActivity; jangan menambah listener tandingan di Activity lain untuk gameplay.
6. **Thread**: jangan menyentuh View/Android UI dari GameThread. Perubahan UI (teks, dialog, HUD) dilempar ke main thread.
7. **Suara**: efek baru didaftarkan di `SoundManager`, bukan memutar MediaPlayer/SoundPool dari tempat acak.
8. **Bahasa & gaya kode**: Kotlin idiomatik sesuai gaya file yang sudah ada (penamaan, indentasi). Komentar seperlunya dalam Bahasa Indonesia, sama seperti kode yang sudah ada.

## Setiap selesai mengubah kode

1. Jalankan build: `gradlew assembleDebug` — perbaiki semua error sampai berhasil.
2. Sebutkan file apa saja yang diubah/dibuat dan kenapa.
3. Kalau perubahan menyentuh save data, cek aturan di skill `save-and-inventory` dulu.
4. Kalau perubahan menyentuh generasi dunia, cek skill `procedural-worldgen` dulu.
