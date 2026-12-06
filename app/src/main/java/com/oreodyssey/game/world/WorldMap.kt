// app/src/main/java/com/oreodyssey/game/world/WorldMap.kt
package com.oreodyssey.game.world

import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

const val TILE_SIZE = 64f

object Tiles {
    const val AIR       = 0
    const val DIRT      = 1
    const val STONE     = 2
    const val COPPER    = 3
    const val GRASS     = 4
    const val WOOD      = 5   // batang pohon (tidak padat)
    const val LEAVES    = 6   // daun (tidak padat)
    const val PLANK     = 7
    const val COAL      = 8
    const val IRON      = 9
    const val GOLD      = 10
    const val DIAMOND   = 11
    // Biome tiles
    const val SAND      = 12  // pasir gurun
    const val SNOW      = 13  // salju tundra
    const val ICE       = 14  // es (solid, licin)
    const val WATER     = 15  // air (tidak padat, bahaya)
    const val CACTUS    = 16  // kaktus gurun (tidak padat, damage)
    const val DEAD_WOOD = 17  // batang pohon mati gurun
    const val CHEST     = 18  // peti harta karun
    const val MUSHROOM  = 19  // jamur goa (tidak padat, bisa dimakan)
    // Underground biome tiles
    const val LAVA      = 60  // cairan lava pijar (tidak padat, damage)
    const val CRYSTAL   = 61  // kristal ungu bercahaya (padat, drop koin/permata)
    const val MOSS_STONE = 62 // batu gua berlumut (padat)
    const val PORTAL    = 63  // portal pulang di dasar dunia (tidak padat, tidak bisa ditambang)
}

/**
 * Arena boss di dunia tambang (layout v2). Interior = kolom [left..right], baris [top..floorY-1];
 * floorY = baris lantai padat. [boss] = indeks di quest/Bosses.
 */
class BossSite(val boss: Int, val cx: Int, val floorY: Int, val halfW: Int, val h: Int) {
    val left get() = cx - halfW
    val right get() = cx + halfW
    val top get() = floorY - h
    /** Pemain dianggap masuk arena bila tile-nya di dalam interior (+1 tile toleransi). */
    fun contains(tx: Int, ty: Int) = tx in left - 1..right + 1 && ty in top - 1..floorY
}

/** Jenis biome permukaan untuk tiap kolom */
enum class Biome { FOREST, DESERT, TUNDRA }

/** Jenis bioma bawah tanah untuk area gua */
enum class UndergroundBiome {
    STANDARD_CAVE,   // Gua batu standar (besi, batu bara, tembaga)
    MUSHROOM_GROTTO, // Gua jamur (jamur berlimpah, batu berlumut)
    CRYSTAL_CAVE,    // Gua kristal (kristal bercahaya, emas & berlian)
    LAVA_CAVERN      // Gua magma (kantung lava, batuan panas dasar bumi)
}

class WorldMap(val width: Int = DEFAULT_WIDTH, val height: Int = DEFAULT_HEIGHT) {

    private val tiles   = Array(width) { ByteArray(height) }
    private val surface = IntArray(width)
    val explored = Array(width) { ByteArray(height) }
    val biome = Array(width) { Biome.FOREST }

    // Sistem Grid Chunk 16x16.
    // `tiles` adalah satu-satunya sumber kebenaran dunia (ikut disimpan di save).
    // Chunk di LRU cache hanya salinan 16x16 dari `tiles` untuk area sekitar kamera,
    // sehingga chunk yang ter-evict lalu dimuat ulang TIDAK pernah menimpa hasil tambang.
    val chunkCols = (width + Chunk.SIZE - 1) / Chunk.SIZE
    val chunkRows = (height + Chunk.SIZE - 1) / Chunk.SIZE
    val chunkCache = ChunkLruCache(maxSize = 160)

    /** Seed dunia aktif. Disimpan di save (v3) agar bioma bawah tanah konsisten setelah load. */
    var currentSeed: Long = 0L
        private set

    /**
     * Versi tata letak dunia. 1 = dunia lama (720x200, tanpa area & arena boss),
     * 2 = dunia berzona dengan arena boss & portal. Disimpan di save v4.
     */
    var layout = LAYOUT_ZONED
        private set

    /** Arena boss (kosong untuk dunia lama / arena stage). Dihitung ulang dari permukaan setelah load. */
    val bossSites = ArrayList<BossSite>(SITE_FRACTION.size)
    val hasBossSites: Boolean get() = bossSites.isNotEmpty()

    companion object {
        // Dunia baru 1080 x 320 (2,4x luas dunia lama 720 x 200)
        const val DEFAULT_WIDTH = 1080
        const val DEFAULT_HEIGHT = 320
        const val LAYOUT_OLD = 1
        const val LAYOUT_ZONED = 2
        const val BASE_SURFACE = 50

        // Sebaran bijih per kedalaman (kedalaman = baris di bawah permukaan kolom).
        // Tembaga = lapisan dangkal, kristal = gua kristal yang dalam, berlian = terdalam & dekat lava.
        const val COPPER_SHALLOW_MAX = 55        // tembaga melimpah sampai kedalaman ini
        const val COPPER_SHALLOW_CHANCE = 0.026f
        const val COPPER_DEEP_CHANCE = 0.005f    // lebih dalam: tembaga jarang
        const val CRYSTAL_MIN_DEPTH = Zones.CRYSTAL_DEPTH   // kristal hanya di area Gua Kristal
        const val CRYSTAL_CHANCE = 0.05f
        const val DIAMOND_MIN_DEPTH = 130        // berlian biasa: separuh bawah Gua Kristal ke bawah
        const val DIAMOND_LAVA_ROWS = 40         // gua lava di 40 baris terbawah dunia: berlian lebih sering
        const val DIAMOND_LAVA_CHANCE = 0.008f

        // Arena boss: posisi x (pecahan lebar dunia) & kedalaman lantai per area.
        // 0 Permukaan, 1 Gua Batu, 2 Gua Kristal, 3 Zona Inti, 4 Portal (boss terakhir, di dasar dunia)
        private val SITE_FRACTION = floatArrayOf(0.30f, 0.70f, 0.22f, 0.80f, 0.50f)
        private val SITE_DEPTH = intArrayOf(0, 50, 128, 210, -1)
        private const val SITE_HALF_W = 15
        private const val SITE_H = 12
        private const val FINAL_HALF_W = 18
        private const val FINAL_H = 14
        const val FINAL_SITE = 4
        private const val POND_RADIUS = 3
        private const val ARENA_FLOOR_DEPTH = 12   // lantai arena = height - 12
        private const val ARENA_PLATFORMS = 4
    }

    /**
     * Bioma bawah tanah mengikuti area (lihat [Zones]) + variasi Simplex Noise 2D di dalam area:
     * Gua Batu = gua standar dengan kantung gua jamur, Gua Kristal = gua kristal (sedikit jamur),
     * Zona Inti = gua lava (sedikit gua standar). Hanya dipakai saat generasi dunia.
     */
    fun getUndergroundBiome(x: Int, y: Int): UndergroundBiome {
        val depth = y - surfaceY(x)
        if (depth <= 10) return UndergroundBiome.STANDARD_CAVE

        val nx = x.toDouble() / 45.0
        val ny = y.toDouble() / 35.0
        val bNoise = SimplexNoise.noise2(currentSeed + 333L, nx * 0.8, ny * 0.8)
        return when (Zones.at(depth)) {
            Zone.SURFACE, Zone.STONE_CAVE ->
                if (bNoise < -0.22f) UndergroundBiome.MUSHROOM_GROTTO else UndergroundBiome.STANDARD_CAVE
            Zone.CRYSTAL_CAVE ->
                if (bNoise < -0.4f) UndergroundBiome.MUSHROOM_GROTTO else UndergroundBiome.CRYSTAL_CAVE
            Zone.CORE ->
                if (SimplexNoise.noise2(currentSeed + 777L, nx, ny) > -0.3f) UndergroundBiome.LAVA_CAVERN
                else UndergroundBiome.STANDARD_CAVE
        }
    }

    /**
     * Memuat chunk di viewport kamera + buffer margin ke LRU cache.
     * Chunk yang belum ada di cache disalin dari `tiles` (256 byte, murah), bukan
     * digenerate ulang dari noise. Dipanggil dari render di dalam lock GameView.
     */
    fun requestChunks(minCx: Int, maxCx: Int, minCy: Int, maxCy: Int) {
        val cMinX = minCx.coerceIn(0, chunkCols - 1)
        val cMaxX = maxCx.coerceIn(0, chunkCols - 1)
        val cMinY = minCy.coerceIn(0, chunkRows - 1)
        val cMaxY = maxCy.coerceIn(0, chunkRows - 1)

        for (cx in cMinX..cMaxX) {
            for (cy in cMinY..cMaxY) {
                val key = Chunk.chunkKey(cx, cy)
                if (chunkCache.get(key) == null) chunkCache.put(key, chunkFromWorld(cx, cy))
            }
        }
    }

    /** Salin isi `tiles` ke sebuah Chunk 16x16. */
    private fun chunkFromWorld(cx: Int, cy: Int): Chunk {
        val chunk = Chunk(cx, cy)
        val startWx = cx * Chunk.SIZE
        val startWy = cy * Chunk.SIZE
        for (lx in 0 until Chunk.SIZE) {
            val wx = startWx + lx
            if (wx !in 0 until width) continue
            for (ly in 0 until Chunk.SIZE) {
                val wy = startWy + ly
                if (wy in 0 until height) chunk.setLocal(lx, ly, tiles[wx][wy])
            }
        }
        chunk.isGenerated = true
        return chunk
    }

    /**
     * Komputasi prosedural data tile untuk satu unit Chunk (16x16 blok).
     * Menerapkan Simplex Noise, sebaran bijih, gua, dan variasi bioma bawah tanah.
     * Fungsi murni: hanya mengisi `chunk`, tidak menyentuh `tiles` dunia.
     * Hanya dipakai saat membuat dunia baru (lihat generate()).
     */
    fun generateChunkData(chunk: Chunk, seed: Long) {
        val rnd = Random(seed xor ((chunk.cx.toLong() shl 16) or (chunk.cy.toLong() and 0xFFFFL)))
        val startWx = chunk.cx * Chunk.SIZE
        val startWy = chunk.cy * Chunk.SIZE

        for (lx in 0 until Chunk.SIZE) {
            val wx = startWx + lx
            if (wx !in 0 until width) continue
            val surfY = surface[wx]
            val b = biome[wx]

            val surfaceTile = when (b) {
                Biome.DESERT -> Tiles.SAND
                Biome.TUNDRA -> Tiles.SNOW
                Biome.FOREST -> Tiles.GRASS
            }
            val subSurfaceTile = when (b) {
                Biome.DESERT -> Tiles.SAND
                Biome.TUNDRA -> Tiles.DIRT
                Biome.FOREST -> Tiles.DIRT
            }

            for (ly in 0 until Chunk.SIZE) {
                val wy = startWy + ly
                if (wy !in 0 until height) continue

                // 1) Base Terrain
                var tile = when {
                    wy < surfY     -> Tiles.AIR
                    wy == surfY    -> surfaceTile
                    wy < surfY + 5 -> subSurfaceTile
                    wy < surfY + 8 -> if (b == Biome.TUNDRA) Tiles.ICE else Tiles.STONE
                    else           -> Tiles.STONE
                }

                // Bioma bawah tanah dihitung sekali per tile. Langkah 2-4 hanya berlaku
                // di bawah lapisan batu (tile dasar STONE), jadi tile lain tidak perlu sampel noise.
                val uBiome = if (tile == Tiles.STONE) getUndergroundBiome(wx, wy) else UndergroundBiome.STANDARD_CAVE

                // 2) Underground Biome Tile Adjustments
                if (tile == Tiles.STONE) {
                    when (uBiome) {
                        UndergroundBiome.MUSHROOM_GROTTO -> {
                            if (rnd.nextFloat() < 0.22f) tile = Tiles.MOSS_STONE
                        }
                        UndergroundBiome.CRYSTAL_CAVE -> {
                            if (wy - surfY >= CRYSTAL_MIN_DEPTH && rnd.nextFloat() < CRYSTAL_CHANCE) tile = Tiles.CRYSTAL
                        }
                        UndergroundBiome.LAVA_CAVERN -> {
                            if (rnd.nextFloat() < 0.03f) tile = Tiles.COAL
                        }
                        else -> {}
                    }
                }

                // 3) Sebaran Bijih Berdasarkan Kedalaman
                if (tile == Tiles.STONE || tile == Tiles.MOSS_STONE) {
                    val d = wy - surfY
                    val crystal = uBiome == UndergroundBiome.CRYSTAL_CAVE
                    val diamondChance = when (uBiome) {
                        UndergroundBiome.CRYSTAL_CAVE -> 0.003f
                        UndergroundBiome.LAVA_CAVERN -> 0.004f
                        else -> 0.002f
                    }
                    val goldChance = if (crystal) 0.015f else 0.007f
                    val nearLava = uBiome == UndergroundBiome.LAVA_CAVERN && wy >= height - DIAMOND_LAVA_ROWS
                    val copperChance = if (d <= COPPER_SHALLOW_MAX) COPPER_SHALLOW_CHANCE else COPPER_DEEP_CHANCE

                    val ore = when {
                        nearLava && rnd.nextFloat() < DIAMOND_LAVA_CHANCE -> Tiles.DIAMOND
                        d > DIAMOND_MIN_DEPTH && rnd.nextFloat() < diamondChance -> Tiles.DIAMOND
                        d > 65  && rnd.nextFloat() < goldChance    -> Tiles.GOLD
                        d > 35  && rnd.nextFloat() < 0.015f        -> Tiles.IRON
                        d > 12  && rnd.nextFloat() < 0.022f        -> Tiles.COAL
                        d > 8   && rnd.nextFloat() < copperChance  -> Tiles.COPPER
                        else -> 0
                    }
                    if (ore != 0) tile = ore
                }

                // 4) Cave Carving (Simplex Noise 2D)
                if (wy > surfY + 9 && wy < height - 2) {
                    val nx = wx.toDouble() / 80.0
                    val ny = wy.toDouble() / 50.0
                    val cn = SimplexNoise.noise2(seed + 999L, nx, ny)
                    if (cn > 0.20f) {
                        tile = when {
                            // Kantung lava di gua lava Zona Inti (bagian gua yang paling "dalam" noise-nya)
                            uBiome == UndergroundBiome.LAVA_CAVERN && wy - surfY > Zones.CORE_DEPTH + 8 && cn > 0.32f ->
                                Tiles.LAVA
                            else -> Tiles.AIR
                        }
                    }
                }

                chunk.setLocal(lx, ly, tile.toByte())
            }
        }
        chunk.isGenerated = true
    }

    /** Biome permukaan hanya bergantung pada posisi x, jadi bisa dihitung ulang setelah load. */
    private fun computeBiomes() {
        for (x in 0 until width) {
            biome[x] = when {
                x < width / 4     -> Biome.DESERT
                x > width * 3 / 4 -> Biome.TUNDRA
                else              -> Biome.FOREST
            }
        }
    }

    fun generate(seed: Long) {
        currentSeed = seed
        layout = LAYOUT_ZONED
        val rnd = Random(seed)
        // Jumlah gua cacing & peti mengikuti luas dunia (patokan: 50 gua & 30 peti untuk 720 x 200)
        val areaScale = (width.toFloat() * height) / (720f * 200f)
        for (row in explored) row.fill(0)
        chunkCache.clear()

        // ── 1) Tentukan Biome Permukaan per Kolom ─────────────────────────────
        computeBiomes()

        // ── 2) Heightmap Permukaan (Multi-Octave Simplex Noise) ────────────────
        for (x in 0 until width) {
            val nx = x.toDouble() / width.toDouble()
            val n1 = SimplexNoise.noise2(seed,      nx * 3.0,  0.0).toDouble()
            val n2 = SimplexNoise.noise2(seed + 1L, nx * 8.0,  0.0).toDouble()
            val n3 = SimplexNoise.noise2(seed + 2L, nx * 20.0, 0.0).toDouble()
            val noiseVal = n1 * 0.6 + n2 * 0.3 + n3 * 0.1
            val amplitude = when (biome[x]) { Biome.DESERT -> 8.0; Biome.TUNDRA -> 18.0; else -> 14.0 }
            val h = (BASE_SURFACE + noiseVal * amplitude).roundToInt()
                .coerceIn(BASE_SURFACE - 16, BASE_SURFACE + 20)
            surface[x] = h
        }

        // ── 3) Terrain dasar seluruh dunia, chunk demi chunk (synchronous) ─────
        // Harus selesai SEBELUM langkah 4-7: air, gua cacing, peti, dan pohon
        // ditulis di atas terrain ini dan tidak boleh tertimpa lagi.
        for (cx in 0 until chunkCols) {
            for (cy in 0 until chunkRows) {
                val chunk = Chunk(cx, cy)
                generateChunkData(chunk, seed)
                for (lx in 0 until Chunk.SIZE) {
                    val wx = cx * Chunk.SIZE + lx
                    if (wx !in 0 until width) continue
                    for (ly in 0 until Chunk.SIZE) {
                        val wy = cy * Chunk.SIZE + ly
                        if (wy in 0 until height) tiles[wx][wy] = chunk.getLocal(lx, ly)
                    }
                }
            }
        }

        // ── 4) Genangan Air Cekungan di Hutan ──────────────────────────────────
        // Hanya cekungan asli: ada tanah lebih tinggi di kiri DAN kanan (radius 3 kolom).
        // Tanah datar tidak lagi berubah jadi danau. Genangan sedalam 1 blok (bisa diseberangi).
        val pond = BooleanArray(width)
        for (x in width / 4 until width * 3 / 4) {
            if (biome[x] != Biome.FOREST) continue
            val s = surface[x]
            val higherLeft  = (1..POND_RADIUS).any { d -> x - d >= 0 && surface[x - d] < s }
            val higherRight = (1..POND_RADIUS).any { d -> x + d < width && surface[x + d] < s }
            pond[x] = higherLeft && higherRight
        }
        for (x in 0 until width) if (pond[x]) set(x, surface[x], Tiles.WATER)

        // ── 5) Worm Caves Tambahan ───────────────────────────────────────────
        repeat((50 * areaScale).toInt()) {
            var cx = rnd.nextInt(width)
            var cy = BASE_SURFACE + 18 + rnd.nextInt(height - BASE_SURFACE - 30)
            repeat(100) {
                for (dx in -1..1) for (dy in -1..1) {
                    val wx = cx + dx; val wy = cy + dy
                    if (wx in 0 until width && wy in 0 until height - 1)
                        set(wx, wy, Tiles.AIR)
                }
                cx = (cx + rnd.nextInt(3) - 1).coerceIn(1, width - 2)
                cy = (cy + rnd.nextInt(3) - 1).coerceIn(BASE_SURFACE + 12, height - 4)
            }
        }

        // ── 6a) Jamur di Lantai Gua (lebih rimbun di Gua Jamur) ─────────────────
        for (x in 1 until width - 1) {
            for (y in BASE_SURFACE + 15 until height - 2) {
                if (get(x, y) != Tiles.AIR || !isSolid(x, y + 1)) continue
                val p = if (getUndergroundBiome(x, y) == UndergroundBiome.MUSHROOM_GROTTO) 0.06f else 0.012f
                if (rnd.nextFloat() < p) set(x, y, Tiles.MUSHROOM)
            }
        }

        // ── 6b) Peti Harta Karun di Gua ───────────────────────────────────────
        var chestsPlaced = 0
        val maxChests = (30 * areaScale).toInt()
        for (attempt in 0 until maxChests * 17) {
            if (chestsPlaced >= maxChests) break
            val cx = rnd.nextInt(10, width - 10)
            val cy = rnd.nextInt(BASE_SURFACE + 20, height - 5)
            if (get(cx, cy) == Tiles.AIR && isSolid(cx, cy + 1) && get(cx - 1, cy) == Tiles.AIR) {
                set(cx, cy, Tiles.CHEST)
                chestsPlaced++
            }
        }

        // ── 7) Vegetasi Permukaan (Pohon, Kaktus) ─────────────────────────────
        growVegetation(rnd)

        // ── 7b) Arena boss tiap area + ruang portal di dasar dunia ────────────
        computeBossSites()
        for (i in bossSites.indices) carveBossSite(bossSites[i])

        // ── 8) Isi cache awal di sekitar spawn (tengah dunia) ─────────────────
        val spawnCx = (width / 2) / Chunk.SIZE
        requestChunks(spawnCx - 4, spawnCx + 4, 0, 7)
    }

    /**
     * Arena stage: lantai batu berkristal dengan sedikit undakan, dinding di kedua sisi,
     * dan beberapa platform papan. Seed tetap per stage, jadi arena selalu sama.
     * Tidak disimpan ke save (arena dibuat ulang setiap kali masuk).
     */
    fun generateArena(seed: Long) {
        currentSeed = seed
        bossSites.clear()
        val rnd = Random(seed)
        chunkCache.clear()
        for (x in 0 until width) { tiles[x].fill(Tiles.AIR.toByte()); explored[x].fill(1); biome[x] = Biome.FOREST }

        val floor = height - ARENA_FLOOR_DEPTH
        var h = floor
        for (x in 0 until width) {
            // Undakan kecil: naik/turun maks 1 tile dari segmen sebelumnya (musuh darat bisa melompatinya),
            // area tengah (posisi masuk pemain) dibiarkan rata
            if (x % 7 == 0 && abs(x - width / 2) > 6) h = (h + rnd.nextInt(-1, 2)).coerceIn(floor - 1, floor + 1)
            surface[x] = h
            for (y in h until height) {
                tiles[x][y] = when {
                    y == h && rnd.nextFloat() < 0.12f -> Tiles.CRYSTAL
                    y == h -> Tiles.MOSS_STONE
                    else -> Tiles.STONE
                }.toByte()
            }
        }
        // Dinding penahan (2 kolom) di kiri dan kanan setinggi seluruh arena
        for (x in listOf(0, 1, width - 2, width - 1)) for (y in 0 until height) tiles[x][y] = Tiles.STONE.toByte()

        // Platform papan untuk menghindari serangan / memanah drone
        repeat(ARENA_PLATFORMS) { i ->
            val px = width * (i + 1) / (ARENA_PLATFORMS + 1) + rnd.nextInt(-3, 4)
            val py = floor - 4 - rnd.nextInt(0, 3)
            for (dx in -2..2) if (px + dx in 2 until width - 2) tiles[px + dx][py] = Tiles.PLANK.toByte()
        }
    }

    // ===================== Arena boss =====================
    /**
     * Posisi arena boss: x tetap (pecahan lebar dunia), lantai = permukaan kolom tengah + kedalaman area.
     * Hanya bergantung pada lebar/tinggi & permukaan (ikut tersimpan), jadi bisa dihitung ulang setelah load.
     * Arena yang tidak muat (dunia kecil, mis. di tes) dilewati.
     */
    private fun computeBossSites() {
        bossSites.clear()
        for (i in SITE_FRACTION.indices) {
            val isFinal = i == FINAL_SITE
            val halfW = if (isFinal) FINAL_HALF_W else SITE_HALF_W
            val h = if (isFinal) FINAL_H else SITE_H
            val cx = (width * SITE_FRACTION[i]).toInt().coerceIn(halfW + 12, width - halfW - 13)
            val floorY = if (isFinal) height - 3 else surface[cx] + SITE_DEPTH[i]
            if (floorY + 2 >= height || floorY - h < 2) continue
            if (i != 0 && floorY - h - 2 <= BASE_SURFACE + 20) continue   // arena gua harus di bawah permukaan
            bossSites.add(BossSite(i, cx, floorY, halfW, h))
        }
    }

    private fun surfaceTileFor(b: Biome) = when (b) { Biome.DESERT -> Tiles.SAND; Biome.TUNDRA -> Tiles.SNOW; Biome.FOREST -> Tiles.GRASS }
    private fun subTileFor(b: Biome) = if (b == Biome.DESERT) Tiles.SAND else Tiles.DIRT

    /** Ubah tinggi permukaan satu kolom: kosongkan di atasnya (pohon ikut hilang), timbun tanah di bawahnya. */
    private fun setColumnSurface(x: Int, ns: Int) {
        if (x !in 0 until width) return
        val old = surface[x]
        val b = biome[x]
        for (y in 0 until ns) tiles[x][y] = Tiles.AIR.toByte()
        tiles[x][ns] = surfaceTileFor(b).toByte()
        for (y in ns + 1..minOf(height - 1, maxOf(old, ns) + 4)) {
            val t = tiles[x][y].toInt() and 0xFF
            if (t == Tiles.AIR || t == Tiles.WATER || t == Tiles.WOOD || t == Tiles.LEAVES || t == Tiles.CACTUS ||
                t == Tiles.DEAD_WOOD || t == Tiles.SNOW || t == Tiles.GRASS) tiles[x][y] = subTileFor(b).toByte()
        }
        surface[x] = ns
    }

    private fun carveBossSite(s: BossSite) {
        if (s.boss == 0) { carveSurfaceSite(s); return }
        // Lantai & dinding khas area. Kristal hanya sebagai hiasan jarang (bukan tambang kristal gratis).
        val wallTile = if (s.boss == 1) Tiles.MOSS_STONE else Tiles.STONE
        // Singkirkan lava di sekitar arena supaya pintu tidak langsung menghadap kolam lava
        for (x in s.left - 4..s.right + 4) for (y in s.top - 4..s.floorY + 3) {
            if (x in 0 until width && y in 0 until height && (tiles[x][y].toInt() and 0xFF) == Tiles.LAVA)
                tiles[x][y] = Tiles.STONE.toByte()
        }
        for (x in s.left - 1..s.right + 1) for (y in s.top - 1..s.floorY + 1) {
            if (x !in 0 until width || y !in 0 until height) continue
            val side = x == s.left - 1 || x == s.right + 1
            val floor = y >= s.floorY
            val door = side && y >= s.floorY - 3 && y < s.floorY      // pintu 3 tile di kedua sisi
            val t = when {
                floor -> if (s.boss == 2 && (x - s.cx) % 6 == 0) Tiles.CRYSTAL else Tiles.STONE
                door -> Tiles.AIR
                side || y == s.top - 1 -> wallTile
                else -> Tiles.AIR
            }
            tiles[x][y] = t.toByte()
        }
        if (s.boss == FINAL_SITE) {
            // Gerbang portal 3 x 5 di tengah ruangan
            for (dx in -1..1) for (y in s.floorY - 5 until s.floorY) tiles[s.cx + dx][y] = Tiles.PORTAL.toByte()
        }
    }

    /** Arena permukaan: lahan rata (lokasi jatuhnya kapal alien) dengan landai di kedua sisi. */
    private fun carveSurfaceSite(s: BossSite) {
        val g = s.floorY
        val edge = 3
        val ramp = 8
        for (x in s.left - edge..s.right + edge) {
            setColumnSurface(x, g)
            // Puing kapal alien (batu berlumut, bukan kristal: kristal hanya di Gua Kristal)
            if ((x - s.cx) % 5 == 0 && x in 0 until width) tiles[x][g] = Tiles.MOSS_STONE.toByte()
        }
        for (k in 1..ramp) {
            val t = k / (ramp + 1f)
            val lx = s.left - edge - k
            val rx = s.right + edge + k
            if (lx in 0 until width) setColumnSurface(lx, (g + (surface[lx] - g) * t).roundToInt())
            if (rx in 0 until width) setColumnSurface(rx, (g + (surface[rx] - g) * t).roundToInt())
        }
    }

    private fun growVegetation(rnd: Random) {
        var x = 3
        while (x < width - 3) {
            val ground = surface[x]
            when (biome[x]) {
                Biome.FOREST -> {
                    if (rnd.nextFloat() < 0.18f) {
                        val h = 4 + rnd.nextInt(3)
                        for (i in 1..h) {
                            if (ground - i >= 0) set(x, ground - i, Tiles.WOOD)
                        }
                        val crownY = ground - h
                        for (dx in -2..2) for (dy in -2..0) {
                            if (abs(dx) == 2 && dy == -2) continue
                            val lx = x + dx; val ly = crownY + dy
                            if (lx in 0 until width && ly in 0 until height && get(lx, ly) == Tiles.AIR)
                                set(lx, ly, Tiles.LEAVES)
                        }
                        x += 5; continue
                    }
                }
                Biome.DESERT -> {
                    if (rnd.nextFloat() < 0.06f && ground > 1) {
                        val h = 2 + rnd.nextInt(2)
                        for (i in 1..h) {
                            if (ground - i >= 0) set(x, ground - i, Tiles.CACTUS)
                        }
                        x += 4; continue
                    }
                    if (rnd.nextFloat() < 0.03f && ground > 1) {
                        val h = 3 + rnd.nextInt(2)
                        for (i in 1..h) {
                            if (ground - i >= 0) set(x, ground - i, Tiles.DEAD_WOOD)
                        }
                        x += 5; continue
                    }
                }
                Biome.TUNDRA -> {
                    if (rnd.nextFloat() < 0.07f && ground > 1) {
                        val h = 3 + rnd.nextInt(2)
                        for (i in 1..h) {
                            if (ground - i >= 0) set(x, ground - i, Tiles.WOOD)
                        }
                        val crownY = ground - h
                        for (dx in -1..1) for (dy in -2..0) {
                            val lx = x + dx; val ly = crownY + dy
                            if (lx in 0 until width && ly in 0 until height && get(lx, ly) == Tiles.AIR)
                                set(lx, ly, Tiles.SNOW)
                        }
                        x += 4; continue
                    }
                }
            }
            x++
        }
    }

    fun get(x: Int, y: Int): Int = when {
        x < 0 || x >= width -> Tiles.STONE
        y < 0               -> Tiles.AIR
        y >= height         -> Tiles.STONE
        else                -> tiles[x][y].toInt() and 0xFF
    }

    fun set(x: Int, y: Int, type: Int) {
        if (x in 0 until width && y in 0 until height) {
            tiles[x][y] = type.toByte()
            val cx = x / Chunk.SIZE
            val cy = y / Chunk.SIZE
            val key = Chunk.chunkKey(cx, cy)
            chunkCache.get(key)?.setLocal(x % Chunk.SIZE, y % Chunk.SIZE, type.toByte())
        }
    }

    fun getChunk(cx: Int, cy: Int): Chunk? = chunkCache.get(Chunk.chunkKey(cx, cy))

    fun isSolid(x: Int, y: Int): Boolean {
        val t = get(x, y)
        return t != Tiles.AIR && t != Tiles.WOOD && t != Tiles.LEAVES &&
               t != Tiles.WATER && t != Tiles.CACTUS && t != Tiles.DEAD_WOOD &&
               t != Tiles.MUSHROOM && t != Tiles.LAVA && t != Tiles.PORTAL
    }

    /** Tile yang melukai saat disentuh */
    fun isDamaging(x: Int, y: Int): Boolean {
        val t = get(x, y)
        return t == Tiles.CACTUS || t == Tiles.WATER || t == Tiles.LAVA
    }

    fun surfaceY(x: Int) = surface[x.coerceIn(0, width - 1)]

    /** Kolom aman untuk spawn: permukaan padat (bukan air) dan tidak ada bahaya tepat di atasnya. */
    fun isDrySpawn(x: Int): Boolean {
        val s = surfaceY(x)
        return isSolid(x, s) && !isDamaging(x, s - 1) && !isDamaging(x, s - 2)
    }

    /** Kolom spawn kering terdekat dari tengah dunia. */
    fun spawnColumn(): Int {
        val mid = width / 2
        for (d in 0 until width / 2) {
            if (isDrySpawn(mid + d)) return mid + d
            if (mid - d >= 0 && isDrySpawn(mid - d)) return mid - d
        }
        return mid
    }
    fun getBiome(x: Int) = biome[x.coerceIn(0, width - 1)]

    fun tileCopy(x: Int): ByteArray = tiles[x].copyOf()
    fun exploredCopy(x: Int): ByteArray = explored[x].copyOf()
    fun surfaceCopy(): IntArray = surface.copyOf()

    fun write(out: DataOutputStream) {
        out.writeInt(width); out.writeInt(height)
        for (x in 0 until width) { out.write(tiles[x]); out.write(explored[x]) }
        for (x in 0 until width) out.writeInt(surface[x])
    }

    fun read(inp: DataInputStream): Boolean {
        if (inp.readInt() != width || inp.readInt() != height) return false
        readBody(inp)
        return true
    }

    /** Baca isi dunia setelah ukuran (lebar, tinggi) dibaca & dicocokkan oleh pemanggil. */
    fun readBody(inp: DataInputStream) {
        for (x in 0 until width) { inp.readFully(tiles[x]); inp.readFully(explored[x]) }
        for (x in 0 until width) surface[x] = inp.readInt()
        computeBiomes()
        chunkCache.clear()
        layout = LAYOUT_OLD          // pemanggil memulihkan layout dari save (v4+) lewat restoreLayout()
        bossSites.clear()
    }

    /** Pulihkan versi tata letak dari save. Dunia berzona menghitung ulang posisi arena boss. */
    fun restoreLayout(l: Int) {
        layout = l
        bossSites.clear()
        if (l >= LAYOUT_ZONED) computeBossSites()
    }

    /** Pulihkan seed dunia dari save (v3+). Save lama tanpa seed tetap jalan; hanya bioma bawah tanah yang dihitung dari seed 0. */
    fun restoreSeed(seed: Long) { currentSeed = seed }
}
