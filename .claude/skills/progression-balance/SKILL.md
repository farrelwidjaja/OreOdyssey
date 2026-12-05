---
name: progression-balance
description: Aturan balancing progresi Ore Odyssey — kurva EXP dan level, kesulitan stage dan boss, biaya crafting/upgrade, serta tabel drop monster dan chest. Wajib dipakai setiap menambah misi, stage, item, monster, atau mengubah angka permainan apa pun.
---

# Balancing Progresi Ore Odyssey

Semua angka permainan (EXP, damage, HP, harga, peluang drop) diatur dari sini. Jangan menyebar angka ajaib (magic number) di kode gameplay — kumpulkan di satu tempat konfigurasi (mis. konstanta/objek `Balance` atau di `Items.kt`/`GameState.kt` sesuai pola proyek) supaya mudah diatur ulang.

## Kurva EXP & level

- Kebutuhan EXP naik tiap level dengan rumus tetap: `expButuh(level) = 100 * level^1.5` (dibulatkan). Contoh: L1→2 = 100, L2→3 = ±283, L3→4 = ±520, L4→5 = 800.
- Sumber EXP utama = menyelesaikan misi stage. Sumber kecil = mengalahkan monster (±10–20% dari jatah misi stage itu) dan menemukan chest. Mining biasa tidak memberi EXP (dia memberi material) — supaya pemain tidak grinding menambang untuk naik level.
- Target rasa: satu stage selesai ≈ naik 1 level (awal game) sampai 1,5 stage per level (akhir game).

## Kesulitan stage & boss

- HP dan damage monster naik ±25–35% per stage dari basis stage sebelumnya.
- Pemain diharapkan masuk stage N dengan senjata/armor hasil craft/upgrade dari material stage N−1 (atau drop setara). Uji kelayakan: pemain dengan gear "standar stage sebelumnya" harus bisa menyelesaikan stage dengan usaha, bukan mustahil dan bukan tanpa perlawanan.
- Boss (termasuk boss terakhir penjaga portal): HP ±8–10× monster biasa stage-nya, damage ±2×, punya minimal satu pola serangan khas. Boss terakhir adalah puncak — jangan ada musuh biasa yang lebih kuat darinya.

## Crafting & upgrade

- Biaya material naik bertahap: upgrade awal murah (pemain merasakan manfaat crafting dalam 10 menit pertama), upgrade akhir mahal dan butuh ore lapisan dalam.
- Setiap tingkat upgrade menaikkan stat ±15–20% dari tingkat sebelumnya. Tidak ada upgrade yang terasa percuma (<10%) atau merusak keseimbangan (>30%).
- Resep tidak boleh membutuhkan material dari stage yang belum bisa dijangkau pemain (urutan progresi terkunci dengan benar).

## Drop monster & chest

- Monster biasa: peluang drop item ±20–30%; mayoritas drop = material umum; item jadi (senjata/armor) jarang (±3–5%) dan setara gear stage itu atau satu tingkat di bawahnya.
- Chest: selalu berisi sesuatu yang berguna — campuran material langka, item jadi, atau konsumsi. Chest di kedalaman memberi hadiah lebih baik daripada chest permukaan.
- Jalur drop tidak boleh lebih cepat dari jalur crafting untuk gear terbaik: gear terbaik tetap hasil craft/upgrade; drop adalah jalan pintas yang layak, bukan jalan tercepat.

## Setiap mengubah angka

1. Tulis angka lama → angka baru dan alasannya.
2. Cek dampaknya ke: waktu menyelesaikan satu stage, kebutuhan grinding, dan kelayakan stage berikutnya.
3. Jangan mengubah kurva EXP, skala boss, dan harga craft dalam satu perubahan yang sama — satu tuas sekali ubah, supaya penyebab perubahan rasa permainan bisa dilacak.
