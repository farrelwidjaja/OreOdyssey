---
name: procedural-worldgen
description: Aturan generasi dunia prosedural Ore Odyssey — SimplexNoise, WorldMap, lapisan kedalaman, sebaran ore, bioma, penempatan chest dan monster. Wajib dipakai setiap mengubah WorldMap, SimplexNoise, tile, bioma, atau spawn.
---

# Generasi Dunia Prosedural Ore Odyssey

Sumber kebenaran: `world/WorldMap.kt` (generasi & data tile) dan `world/SimplexNoise.kt` (implementasi OpenSimplex proyek ini — pakai ini, jangan menambah library noise lain).

## Prinsip

1. **Deterministik dari seed**: dunia yang sama harus selalu dihasilkan dari seed yang sama. Jangan memakai `Random` tanpa seed, waktu sistem, atau urutan pemanggilan yang berubah-ubah untuk keputusan generasi (bentuk terrain, posisi ore, chest, gua).
2. **Lapisan kedalaman**: dunia tersusun atas lapisan (permukaan → dangkal → dalam → sangat dalam). Semakin dalam:
   - ore semakin langka dan berharga,
   - monster semakin kuat,
   - cahaya semakin sedikit / suasana semakin berbahaya.
   Perubahan distribusi harus menjaga kurva ini — jangan membuat ore langka muncul mudah di permukaan.
3. **Ore mengikuti kedalaman, bukan acak rata**: tiap jenis ore punya rentang kedalaman dan peluang munculnya sendiri. Ore untuk upgrade tingkat tinggi hanya di lapisan dalam, supaya loop "berani turun lebih dalam → dapat material lebih bagus" tetap hidup.
4. **Bioma**: variasi permukaan/bawah tanah mengikuti pola noise yang sudah ada di WorldMap; bioma baru harus punya: palet tile sendiri, ore khas, dan monster khas — jangan hanya mengganti warna.
5. **Chest**: ditempatkan saat generasi (bukan spawn acak saat bermain), jarang, dan lebih sering/lebih berharga di kedalaman. Isi chest mengikuti aturan drop di skill `progression-balance`.
6. **Spawn monster**: zona spawn mengikuti lapisan/bioma; jangan spawn di area awal pemain (zona aman radius wajar dari titik mulai) dan jangan spawn di dalam tile padat.
7. **Kompatibilitas save**: pemain lama menyimpan progres terhadap dunia mereka. Mengubah algoritma generasi dapat mengubah dunia pemain lama — kalau perubahan memang menggeser hasil generasi, naikkan versi dunia/save dan jelaskan dampaknya ke user sebelum menerapkan (lihat skill `save-and-inventory`).

## Saat mengubah generasi

- Uji minimal dua seed berbeda dan satu seed lama yang sudah dipakai, lalu bandingkan: titik mulai aman, ore tahap awal tetap terjangkau, ore langka tetap di dalam.
- Pastikan generasi satu dunia tetap cepat (tidak terasa loading lama di HP kelas menengah); hindari perhitungan noise berulang untuk tile yang sama — cache hasil per tile di WorldMap.
- Laporkan perubahan distribusi dalam angka (peluang/rentang kedalaman), bukan hanya "diubah".
