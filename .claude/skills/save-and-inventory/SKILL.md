---
name: save-and-inventory
description: Aturan penyimpanan data dan inventory Ore Odyssey — Profile, Store, Inventory, Items; versi save, migrasi, dan keamanan progres pemain. Wajib dipakai setiap mengubah data yang disimpan, struktur item, atau inventory.
---

# Save Data & Inventory Ore Odyssey

Sumber kebenaran: `data/Profile.kt`, `data/Store.kt`, `entities/Inventory.kt`, `entities/Items.kt`. Ikuti mekanisme penyimpanan yang sudah dipakai Store — jangan memperkenalkan cara simpan baru (database/library lain) tanpa persetujuan user.

## Yang wajib tersimpan dengan benar

- Profil & karakter pemain (termasuk hasil kustomisasi karakter).
- Level, EXP, dan progres stage/misi (stage terbuka, misi selesai, boss kalah).
- Inventory: item, jumlah, tingkat upgrade senjata/armor yang dipakai dan yang disimpan.
- Seed dunia pemain dan posisi terakhir yang masuk akal (pemain tidak boleh muncul kembali di dalam tile padat atau di zona yang belum terbuka).
- Pengaturan (suara, dsb.) bila sudah disimpan oleh game.

## Aturan versi & migrasi

1. Setiap perubahan bentuk data simpan **wajib menaikkan versi save** dan menyediakan jalur migrasi dari versi sebelumnya.
2. Migrasi tidak boleh menghapus progres: field baru diberi nilai bawaan yang masuk akal (mis. stage baru = belum terbuka, EXP = 0 di level yang sama), bukan mengosongkan seluruh save.
3. Save rusak/versi tidak dikenal: jangan crash. Mundur ke nilai bawaan seperlunya dan pertahankan sebanyak mungkin data yang masih terbaca.
4. Uji setiap perubahan save dengan dua kasus: save baru (pemain pertama kali) dan save lama (dibuat sebelum perubahan).

## Aturan item & inventory

- Setiap item punya ID unik yang stabil di `Items.kt`; **jangan mengubah ID item yang sudah beredar di save pemain** — item baru selalu ID baru.
- Item bertumpuk (material/ore/konsumsi): nyatakan batas tumpukannya dengan jelas; item tidak bertumpuk (senjata/armor unik) selalu satu per slot.
- Senjata/armor menyimpan tingkat upgrade-nya bersama itemnya — upgrade tidak boleh hilang saat item dipindah, disimpan, atau game ditutup.
- Drop dari monster/chest masuk inventory lewat jalur yang sama seperti hasil mining (satu pintu: fungsi tambah-item di Inventory), supaya aturan tumpukan dan batas kapasitas selalu berlaku.
- Kalau inventory penuh, item tidak hilang diam-diam: beri tahu pemain di dalam game (pesan/HUD) dan jelaskan perilakunya (item tertinggal / tidak diambil).

## Keamanan data pemain

- Jangan menyimpan kunci API atau data sensitif di save game. Kunci Gemini tetap lewat `local.properties`/BuildConfig seperti yang sudah berjalan.
- Jangan menulis data pemain ke log.
