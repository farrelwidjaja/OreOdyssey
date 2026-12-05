// app/src/test/java/com/oreodyssey/game/world/WorldGenTest.kt
package com.oreodyssey.game.world

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldGenTest {

    @Test
    fun testChunkIndexingAndKeyPacking() {
        assertEquals(16, Chunk.SIZE)
        assertEquals(256, Chunk.TILE_COUNT)

        val cx = 12
        val cy = 7
        val key = Chunk.chunkKey(cx, cy)
        assertEquals(cx, Chunk.keyToCx(key))
        assertEquals(cy, Chunk.keyToCy(key))

        val chunk = Chunk(cx, cy)
        chunk.setLocal(5, 5, Tiles.DIAMOND.toByte())
        assertEquals(Tiles.DIAMOND, chunk.getLocal(5, 5).toInt())
        assertEquals(0, chunk.getLocal(0, 0).toInt())
    }

    @Test
    fun testChunkLruCacheEviction() {
        val cache = ChunkLruCache(maxSize = 3)
        val c1 = Chunk(0, 0)
        val c2 = Chunk(1, 0)
        val c3 = Chunk(2, 0)
        val c4 = Chunk(3, 0)

        cache.put(Chunk.chunkKey(0, 0), c1)
        cache.put(Chunk.chunkKey(1, 0), c2)
        cache.put(Chunk.chunkKey(2, 0), c3)
        assertEquals(3, cache.size())

        // Akses c1 agar menjadi yang paling baru digunakan (MRU)
        assertNotNull(cache.get(Chunk.chunkKey(0, 0)))

        // Tambah c4 -> harus mengeluarkan c2 (elemen paling lama tidak diakses)
        cache.put(Chunk.chunkKey(3, 0), c4)
        assertEquals(3, cache.size())

        assertNotNull(cache.get(Chunk.chunkKey(0, 0)))
        assertNull(cache.get(Chunk.chunkKey(1, 0))) // c2 terevicted!
        assertNotNull(cache.get(Chunk.chunkKey(2, 0)))
        assertNotNull(cache.get(Chunk.chunkKey(3, 0)))
    }

    @Test
    fun testUndergroundBiomesClassification() {
        val world = WorldMap(320, 160)
        world.generate(12345L)

        // Di dekat permukaan (kedalaman dangkal) selalu STANDARD_CAVE
        val shallowBiome = world.getUndergroundBiome(100, world.surfaceY(100) + 5)
        assertEquals(UndergroundBiome.STANDARD_CAVE, shallowBiome)

        // Verifikasi semua tipe bioma bawah tanah dapat terbentuk
        val biomesFound = mutableSetOf<UndergroundBiome>()
        for (x in 20..300 step 10) {
            for (y in (world.surfaceY(x) + 15) until 150 step 5) {
                biomesFound.add(world.getUndergroundBiome(x, y))
            }
        }

        assertTrue("Harus mengandung gua standar", biomesFound.contains(UndergroundBiome.STANDARD_CAVE))
        assertTrue("Harus ada variasi bioma gua lain (jamur/kristal/lava)", biomesFound.size >= 2)
    }

    @Test
    fun testNewTilesSolidAndDamageProperties() {
        val world = WorldMap(100, 100)

        // Tiles.LAVA adalah cairan berbahaya (tidak solid, memberi damage)
        world.set(10, 10, Tiles.LAVA)
        assertFalse("Lava tidak boleh solid", world.isSolid(10, 10))
        assertTrue("Lava harus memberikan damage", world.isDamaging(10, 10))

        // Tiles.CRYSTAL adalah padatan berharga (solid, tidak damage)
        world.set(10, 11, Tiles.CRYSTAL)
        assertTrue("Kristal harus padat / solid", world.isSolid(10, 11))
        assertFalse("Kristal tidak melukai pemain", world.isDamaging(10, 11))

        // Tiles.MOSS_STONE adalah batu solid
        world.set(10, 12, Tiles.MOSS_STONE)
        assertTrue("Batu lumut harus solid", world.isSolid(10, 12))
    }

    @Test
    fun testChunkGenerationAndCacheIntegration() {
        val world = WorldMap(320, 160)
        world.generate(99999L)

        // Pre-warm spawn area harus ada di cache
        val spawnCx = (world.width / 2) / Chunk.SIZE
        val spawnChunk = world.getChunk(spawnCx, 2)
        assertNotNull("Spawn chunk harus langsung tergenerasi", spawnChunk)
        assertTrue(spawnChunk!!.isGenerated)

        // Request chunks di viewport lain
        world.requestChunks(2, 4, 1, 3)
        // Tunggu sedikit agar coroutine Dispatchers.Default selesai
        Thread.sleep(150)

        val loadedChunk = world.getChunk(2, 2)
        assertNotNull("Chunk hasil request harus tersimpan di LRU cache", loadedChunk)
        assertTrue(loadedChunk!!.isGenerated)
    }

    @Test
    fun testWholeWorldGeneratedNotOnlySpawn() {
        val world = WorldMap(320, 160)
        world.generate(4242L)
        // Kolom jauh dari spawn harus sudah punya tanah padat di bawah permukaan
        for (x in listOf(5, 40, 300)) {
            val s = world.surfaceY(x)
            assertTrue("Kolom $x harus padat tepat di bawah permukaan", world.isSolid(x, s + 1))
        }
    }

    @Test
    fun testMinedTileSurvivesChunkEvictionAndReload() {
        val world = WorldMap(320, 160)
        world.generate(777L)
        // Cari tile padat jauh di bawah tanah, lalu "tambang"
        val x = 30
        var y = world.surfaceY(x) + 20
        while (!world.isSolid(x, y)) y++
        world.set(x, y, Tiles.AIR)

        // Muat seluruh dunia lewat cache kecil (160 chunk) -> chunk lama pasti ter-evict & dimuat ulang
        repeat(2) { world.requestChunks(0, world.chunkCols - 1, 0, world.chunkRows - 1) }
        assertEquals("Tile hasil tambang tidak boleh muncul lagi", Tiles.AIR, world.get(x, y))
        // Chunk target sudah ter-evict oleh sapuan di atas: muat ulang dari dunia
        world.requestChunks(x / Chunk.SIZE, x / Chunk.SIZE, y / Chunk.SIZE, y / Chunk.SIZE)
        val chunk = world.getChunk(x / Chunk.SIZE, y / Chunk.SIZE)
        assertNotNull(chunk)
        assertEquals(Tiles.AIR, chunk!!.getLocal(x % Chunk.SIZE, y % Chunk.SIZE).toInt())
    }

    @Test
    fun testSaveLoadKeepsTilesAndBiomes() {
        val world = WorldMap(320, 160)
        world.generate(31337L)
        world.set(150, world.surfaceY(150) + 12, Tiles.AIR)

        val bytes = java.io.ByteArrayOutputStream()
        java.io.DataOutputStream(bytes).use { world.write(it) }

        val loaded = WorldMap(320, 160)
        assertTrue(loaded.read(java.io.DataInputStream(java.io.ByteArrayInputStream(bytes.toByteArray()))))
        loaded.restoreSeed(world.currentSeed)
        loaded.requestChunks(0, loaded.chunkCols - 1, 0, loaded.chunkRows - 1)

        for (x in 0 until 320) for (y in 0 until 160) {
            if (loaded.get(x, y) != world.get(x, y)) throw AssertionError("Tile ($x,$y) berubah setelah load")
        }
        assertEquals(Biome.DESERT, loaded.getBiome(10))
        assertEquals(Biome.TUNDRA, loaded.getBiome(310))
        assertEquals(world.getUndergroundBiome(100, 120), loaded.getUndergroundBiome(100, 120))
    }

    @Test
    fun testPondsAreShallowAndSpawnIsDry() {
        for (seed in 1L..20L) {
            val world = WorldMap()
            world.generate(seed)
            var waterCols = 0
            for (x in 0 until world.width) {
                val s = world.surfaceY(x)
                if (world.get(x, s) == Tiles.WATER) {
                    waterCols++
                    assertTrue("Genangan hanya 1 blok (seed $seed, x $x)", world.isSolid(x, s + 1))
                }
            }
            assertTrue("Air tidak boleh membanjiri hutan (seed $seed: $waterCols kolom)", waterCols < world.width / 8)
            assertTrue("Spawn harus kering (seed $seed)", world.isDrySpawn(world.spawnColumn()))
        }
    }

    @Test
    fun testArenaHasWallsFloorAndIsDeterministic() {
        val a = WorldMap(80, 40)
        a.generateArena(4004L)
        for (y in 0 until 40) {
            assertTrue("Dinding kiri", a.isSolid(0, y))
            assertTrue("Dinding kanan", a.isSolid(79, y))
        }
        for (x in 2 until 78) assertTrue("Lantai padat di kolom $x", a.isSolid(x, a.surfaceY(x)))
        assertTrue("Posisi masuk pemain kering", a.isDrySpawn(40))
        // Undakan maks 1 tile agar musuh darat bisa melompat
        for (x in 3 until 77) assertTrue("Undakan > 1 tile di kolom $x",
            kotlin.math.abs(a.surfaceY(x) - a.surfaceY(x - 1)) <= 1)
        val b = WorldMap(80, 40)
        b.generateArena(4004L)
        for (x in 0 until 80) for (y in 0 until 40) assertEquals(a.get(x, y), b.get(x, y))
    }

    @Test
    fun testTileAndItemIdCollisionAndRegistration() {
        // Pastikan tidak ada bentrokan ID antara Tiles dan Items
        assertTrue("Lava ID harus berbeda dari Copper Bar", Tiles.LAVA != com.oreodyssey.game.entities.Items.COPPER_BAR)
        assertTrue("Crystal ID harus berbeda dari Iron Bar", Tiles.CRYSTAL != com.oreodyssey.game.entities.Items.IRON_BAR)
        assertTrue("Moss Stone ID harus berbeda dari Gold Bar", Tiles.MOSS_STONE != com.oreodyssey.game.entities.Items.GOLD_BAR)

        // Verifikasi pendaftaran item baru di Items.table
        val crystalInfo = com.oreodyssey.game.entities.Items.info(Tiles.CRYSTAL)
        assertEquals("Kristal", crystalInfo.name)
        assertTrue("Kristal dapat dipasang", crystalInfo.placeable)

        val mossInfo = com.oreodyssey.game.entities.Items.info(Tiles.MOSS_STONE)
        assertEquals("Batu Berlumut", mossInfo.name)
        assertTrue("Batu berlumut dapat dipasang", mossInfo.placeable)

        val mushroomInfo = com.oreodyssey.game.entities.Items.info(Tiles.MUSHROOM)
        assertEquals(10, mushroomInfo.heal)

        val cactusInfo = com.oreodyssey.game.entities.Items.info(Tiles.CACTUS)
        assertEquals("Kaktus", cactusInfo.name)
    }
}
