---
name: ore-odyssey-canon
description: Kitab cerita dan desain gameplay Ore Odyssey — plot utama, peran Sistem, struktur stage/misi/EXP, loop mining-crafting, dan aturan drop. Wajib dibaca sebelum mengubah fitur gameplay, cerita, misi, atau konten game apa pun di proyek ini.
---

# Ore Odyssey — Canon Cerita & Gameplay

Acuan tunggal desain game ini. Kalau GAME_DESIGN.md dan skill ini berbeda, tanyakan ke user — jangan diam-diam memilih sendiri.

## Premis cerita (TERKUNCI)

- Karakter utama hidup damai bersama keluarganya.
- Alien menyerang dan menghancurkan tempat tinggalnya; dia terlempar lewat **portal** ke tempat asing yang kosong, jauh dari keluarganya.
- Di awal game, sebuah **Sistem** memberitahu syarat pulang: selesaikan beberapa **stage** sampai **boss terakhir — komandan alien penjaga portal pulang**.
- Motivasi karakter selalu: **pulang dan berkumpul lagi dengan keluarganya**. Bukan ambisi kekuasaan, bukan balas dendam sebagai tujuan akhir.
- Nuansa: harapan dan keteguhan, bukan kelam tanpa harapan. Momen keluarga (kenangan, pesan, foto) boleh dipakai sebagai penguat emosi di antara stage.

## Struktur permainan

- **Stage**: rangkaian stage dengan kesulitan naik bertahap; stage terakhir berisi boss portal.
- **Misi per stage**: tiap stage punya tahapan misi yang jelas (contoh: capai kedalaman X, kumpulkan material Y, kalahkan Z monster, temukan chest, bertahan, dst.). Menyelesaikan misi memberi **EXP**; EXP menaikkan **level** karakter.
- **Mining santai**: di sela stage, pemain bebas menjelajah dan menambang di dunia prosedural (sudah menjadi inti game ini: bioma + lapisan kedalaman tambang).
- **Crafting & upgrade**: material hasil mining dipakai untuk crafting dan upgrade senjata/armor agar cukup kuat untuk stage berikutnya.
- **Jalur alternatif selain crafting**: item bisa didapat dari **drop monster** dan **chest** yang ditemukan saat mining. Pemain yang tidak mau crafting tetap bisa maju.
- **Boss terakhir**: komandan alien di portal pulang; mengalahkannya = akhir cerita utama (karakter pulang ke keluarganya).

## Yang sudah ada di game (jangan dianggap belum ada)

- Dunia prosedural Simplex Noise dengan bioma dan lapisan kedalaman (`world/WorldMap.kt`, `world/SimplexNoise.kt`).
- Combat melee + proyektil panah, monster di kedalaman tambang (`entities/`).
- Mining ore, Inventory, Store (`entities/Inventory.kt`, `entities/Items.kt`, `data/Store.kt`).
- Kustomisasi karakter (`CharacterActivity`, `ui/CharacterRenderer.kt`).
- **Crystal Sage**: pendamping AI (Gemini + fallback rule-based offline) di `ai/AiCompanionManager.kt`. Dia pendamping/pemandu pemain — kalau Sistem perlu "bersuara" di dalam game, pertimbangkan Crystal Sage sebagai penyampainya, tetapi jangan mengubah perannya tanpa persetujuan user.

## Aturan saat menambah konten

1. Setiap fitur baru harus menjawab: "ini membantu perjalanan pulang karakter, atau memperkuat loop mining → craft → stage?" Kalau tidak keduanya, jangan ditambah tanpa persetujuan user.
2. Misi baru harus selalu menyatakan dengan jelas: target, hadiah EXP, dan hadiah item (kalau ada).
3. Jangan menulis dialog/cerita yang bertentangan dengan premis terkunci di atas.
4. Istilah di dalam game memakai Bahasa Indonesia yang natural untuk pemain kasual.
