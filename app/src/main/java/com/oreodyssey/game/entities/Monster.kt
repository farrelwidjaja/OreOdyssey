// app/src/main/java/com/oreodyssey/game/entities/Monster.kt
package com.oreodyssey.game.entities

import com.oreodyssey.game.world.TILE_SIZE
import com.oreodyssey.game.world.WorldMap
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

enum class MonsterType(
    val w: Float,
    val h: Float,
    val hp: Int,
    val dmg: Int,
    val speed: Float,
    val displayName: String,
    /** Indeks boss di quest/Bosses (-1 = monster biasa). */
    val boss: Int = -1
) {
    SLIME(56f, 44f, 30, 10, 240f, "Slime"),
    ZOMBIE(40f, 84f, 50, 15, 130f, "Zombie"),
    SKELETON(36f, 84f, 40, 12, 170f, "Skeleton"),
    BAT(40f, 28f, 20, 8, 200f, "Kelelawar"),
    SPIDER(48f, 32f, 35, 12, 210f, "Laba-laba"),
    GOLEM(56f, 92f, 120, 25, 85f, "Golem Batu"),
    // Alien Stage 4 (hanya muncul di arena). HP/damage ±30% di atas musuh Stage 3 (skill progression-balance).
    ALIEN_SCOUT(40f, 80f, 65, 18, 190f, "Pengintai Alien"),
    DRONE(44f, 30f, 45, 14, 230f, "Drone Alien"),

    // Boss alien tiap area (skill progression-balance): HP ±8-10x & damage ±2x monster biasa area itu.
    // Komandan = puncak; tidak ada musuh lain yang lebih kuat.
    BOSS_ZORGATH(76f, 104f, 240, 18, 170f, "Zorgath", boss = 0),
    BOSS_KRELL(80f, 96f, 480, 30, 150f, "Krell", boss = 1),
    BOSS_VYREX(88f, 64f, 680, 38, 220f, "Vyrex", boss = 2),
    BOSS_MAGMOR(96f, 120f, 900, 46, 140f, "Magmor", boss = 3),
    BOSS_COMMANDER(72f, 116f, 1300, 52, 200f, "Xal'Vorr", boss = 4);

    /** Musuh alien gelombang arena (tidak muncul di dunia tambang kecuali dipanggil Komandan). */
    val isAlien: Boolean get() = this == ALIEN_SCOUT || this == DRONE
    val isBoss: Boolean get() = boss >= 0
    val flies: Boolean get() = this == BAT || this == DRONE || this == BOSS_VYREX
}

class Monster(val type: MonsterType, x: Float, y: Float) : GameObject(x, y, type.w, type.h) {

    /** HP & damage setelah pengali area (monster di Gua Kristal / Zona Inti lebih kuat). */
    var maxHp = type.hp; private set
    var dmg = type.dmg; private set
    var hp = type.hp
    var burn = 0f
    var facing = 1
    var flap = 0f
    private var timer = 0f
    private var stun = 0f

    // ---- Boss ----
    /** Titik tengah arena; boss tidak mengejar keluar lebih jauh dari [leash]. NaN = bebas. */
    var homeX = Float.NaN
    var leash = 0f
    /** > 0 = sedang ancang-ancang serangan khas (digambar berkedip). */
    var telegraph = 0f; private set
    /** Diset saat boss mendarat dari lompatan hantam; GameView memberi damage gelombang kejut lalu mereset. */
    var slamLanded = false
    /** Komandan masuk fase 2: GameView memanggil drone bantuan lalu mereset. */
    var summonNow = false
    var phase2 = false; private set
    private var dashTime = 0f
    private var dashDir = 1
    private var slamming = false
    private var attackCount = 0

    init { if (type.flies) gravityScale = 0f }

    /** Terapkan pengali kekuatan area (dipanggil sekali saat muncul). */
    fun applyPower(mult: Float) {
        maxHp = (type.hp * mult).roundToInt()
        dmg = (type.dmg * mult).roundToInt()
        hp = maxHp
    }

    /** Knockback saat terkena serangan. Golem lebih kebal dorongan, laba-laba lebih terpental, boss nyaris tidak bergeser. */
    fun hurt(dmg: Int, dir: Int) {
        hp -= dmg
        if (type.isBoss) {
            // Boss tidak bisa dikunci terus-menerus dengan pukulan: hanya tersentak sebentar
            if (stun < 0.05f && dashTime <= 0f) stun = 0.08f
            if (!type.flies && onGround) vx = dir * 60f
            return
        }
        val knockbackScale = when (type) {
            MonsterType.GOLEM -> 0.35f
            MonsterType.SPIDER -> 1.25f
            MonsterType.BAT, MonsterType.DRONE -> 0.8f
            else -> 1.0f
        }
        vy = if (type == MonsterType.BAT || type == MonsterType.DRONE) -100f else -380f * knockbackScale
        vx = dir * 300f * knockbackScale
        stun = 0.35f
        onGround = false
    }

    /** Dipanggil saat sentuhan monster berhasil melukai pemain: boss mundur sejenak (jeda untuk membalas). */
    fun onHitPlayer() {
        if (!type.isBoss) return
        stun = 0.7f
        dashTime = 0f
        vx = -facing * 260f
    }

    /** Memeriksa apakah koordinat tap mengenai monster ini */
    fun containsPoint(px: Float, py: Float, padding: Float = 16f): Boolean {
        return px >= x - padding && px <= x + width + padding &&
                py >= y - padding && py <= y + height + padding
    }

    /**
     * AI Deteksi Rintangan: memeriksa balok 1 tile di depan langkah monster.
     * Jika di depan adalah balok solid dan ada ruang lompat di atas, monster melompat.
     */
    private fun shouldJumpOverObstacle(world: WorldMap): Boolean {
        if (!onGround) return false
        val checkX = if (facing > 0) x + width + 8f else x - 8f
        val tx = (checkX / TILE_SIZE).toInt()
        val footTy = ((y + height - 8f) / TILE_SIZE).toInt()
        val headTy = (y / TILE_SIZE).toInt()

        if (tx !in 0 until world.width) return false
        val obstacleInFront = world.isSolid(tx, footTy)
        val spaceAbove = !world.isSolid((centerX / TILE_SIZE).toInt(), headTy - 1)
        return obstacleInFront && spaceAbove
    }

    fun update(dt: Float, world: WorldMap, player: GameObject) {
        timer -= dt; stun -= dt; flap += dt
        val dx = player.centerX - centerX
        val dy = player.centerY - centerY
        if (dashTime <= 0f) facing = if (dx >= 0f) 1 else -1
        if (type.isBoss) { updateBoss(dt, world, dx, dy); return }

        when (type) {
            MonsterType.SLIME -> {
                // Melompat ke arah pemain jika jaraknya < 9 tile
                if (onGround && stun <= 0f) {
                    vx = 0f
                    if (timer <= 0f && abs(dx) < TILE_SIZE * 9f) {
                        vy = -720f; vx = facing * 240f; timer = 1.1f; onGround = false
                    }
                }
            }
            MonsterType.ZOMBIE, MonsterType.SKELETON -> {
                // Berjalan ke arah pemain, melompat jika ada rintangan atau menabrak tembok
                if (stun <= 0f) {
                    vx = if (abs(dx) < TILE_SIZE * 16f && abs(dx) > 8f) facing * type.speed else 0f
                    if (onGround && (hitWall || shouldJumpOverObstacle(world))) {
                        vy = -720f
                        onGround = false
                    }
                } else if (onGround) vx *= 0.9f
            }
            MonsterType.SPIDER -> {
                // Laba-laba lincah: melompat menerkam jika dekat, atau melompati balok
                if (stun <= 0f) {
                    vx = if (abs(dx) < TILE_SIZE * 16f && abs(dx) > 8f) facing * type.speed else 0f
                    if (onGround) {
                        if (abs(dx) < TILE_SIZE * 6f && timer <= 0f) {
                            vy = -850f; vx = facing * 290f; timer = 1.5f; onGround = false
                        } else if (hitWall || shouldJumpOverObstacle(world)) {
                            vy = -740f; onGround = false
                        }
                    }
                } else if (onGround) vx *= 0.9f
            }
            MonsterType.GOLEM -> {
                // Golem batu: lambat, melangkah berat, melompati undakan tanah
                if (stun <= 0f) {
                    vx = if (abs(dx) < TILE_SIZE * 14f && abs(dx) > 10f) facing * type.speed else 0f
                    if (onGround && (hitWall || shouldJumpOverObstacle(world))) {
                        vy = -680f; onGround = false
                    }
                } else if (onGround) vx *= 0.85f
            }
            MonsterType.ALIEN_SCOUT -> {
                // Pengintai: mengejar dari jauh (seluruh arena), menerjang cepat saat dekat
                if (stun <= 0f) {
                    vx = if (abs(dx) > 8f) facing * type.speed else 0f
                    if (onGround) {
                        if (abs(dx) < TILE_SIZE * 4f && timer <= 0f) {
                            vy = -520f; vx = facing * 430f; timer = 2f; onGround = false
                        } else if (hitWall || shouldJumpOverObstacle(world)) {
                            vy = -760f; onGround = false
                        }
                    }
                } else if (onGround) vx *= 0.9f
            }
            MonsterType.DRONE -> {
                // Drone: melayang ±2,5 tile di atas pemain, lalu menukik setiap beberapa detik
                if (stun <= 0f) {
                    val diving = timer > 1.6f
                    val tx = dx
                    val ty = if (diving) dy else dy - TILE_SIZE * 2.5f
                    val d = hypot(tx, ty)
                    if (d > 1f) {
                        val sp = if (diving) type.speed * 1.6f else type.speed
                        vx = tx / d * sp
                        vy = ty / d * sp + if (diving) 0f else sin(flap * 4f) * 60f
                    }
                    if (timer <= 0f && abs(dx) < TILE_SIZE * 3f) timer = 2.4f   // mulai menukik ±0,8 detik
                }
            }
            MonsterType.BAT -> {
                // Terbang lurus ke pemain + gerak naik-turun (sinus)
                if (stun <= 0f) {
                    val d = hypot(dx, dy)
                    if (d < TILE_SIZE * 14f && d > 1f) {
                        vx = dx / d * type.speed
                        vy = dy / d * type.speed + sin(flap * 6f) * 90f
                    } else { vx = 0f; vy = sin(flap * 3f) * 40f }
                }
            }
            else -> {}   // boss ditangani updateBoss()
        }
        physics(dt, world)
    }

    // ===================== Boss =====================
    /**
     * Pola serangan khas tiap boss (selalu didahului ancang-ancang [telegraph] 0,5 detik):
     *   Zorgath  : TERJANG — lari 2,4x kecepatan ke arah pemain.
     *   Krell    : LOMPAT HANTAM — melompat ke pemain, mendarat = gelombang kejut ±5 tile.
     *   Vyrex    : TUKIK — melayang di atas pemain lalu menukik cepat.
     *   Magmor   : bergantian terjang & lompat hantam.
     *   Komandan : fase 1 terjang; fase 2 (HP <= 50%) lebih cepat, terjang + hantam, memanggil 2 drone.
     */
    private fun updateBoss(dt: Float, world: WorldMap, dx: Float, dy: Float) {
        if (type == MonsterType.BOSS_COMMANDER && !phase2 && hp <= maxHp / 2) {
            phase2 = true; summonNow = true; timer = 1.2f
        }
        val speed = type.speed * (if (phase2) 1.3f else 1f)
        val wasAir = !onGround
        telegraph -= dt
        dashTime -= dt

        if (type.flies) {
            updateBossFlyer(dt, world, dx, dy, speed)
            return
        }

        when {
            stun > 0f -> if (onGround) vx *= 0.85f
            dashTime > 0f -> vx = dashDir * speed * 2.4f
            telegraph > 0f -> vx = 0f
            telegraph > -dt && telegraph <= 0f && !slamming -> startAttack(speed)   // ancang-ancang selesai
            else -> {
                vx = if (abs(dx) > 12f) facing * speed else 0f
                if (onGround && (hitWall || shouldJumpOverObstacle(world))) { vy = -760f; onGround = false }
                if (timer <= 0f && onGround && abs(dx) < TILE_SIZE * 12f) {
                    telegraph = 0.5f; timer = if (phase2) 2.6f else 3.4f
                }
            }
        }
        keepInArena()
        physics(dt, world)
        if (slamming && wasAir && onGround) { slamming = false; slamLanded = true; vx = 0f }
    }

    /** Pilih serangan setelah ancang-ancang. */
    private fun startAttack(speed: Float) {
        val slam = when (type) {
            MonsterType.BOSS_KRELL -> true
            MonsterType.BOSS_MAGMOR -> attackCount % 2 == 1
            MonsterType.BOSS_COMMANDER -> phase2 && attackCount % 2 == 1
            else -> false
        }
        attackCount++
        dashDir = facing
        if (slam && onGround) {
            vy = -980f; vx = facing * speed * 1.5f; onGround = false; slamming = true
        } else {
            dashTime = 0.7f
        }
    }

    private fun updateBossFlyer(dt: Float, world: WorldMap, dx: Float, dy: Float, speed: Float) {
        if (stun > 0f) { vx *= 0.9f; vy *= 0.9f; physics(dt, world); return }
        val diving = dashTime > 0f
        if (!diving && telegraph <= 0f && telegraph > -dt) { dashTime = 0.9f }   // ancang-ancang selesai -> tukik
        val ty = if (diving) dy else dy - TILE_SIZE * 3f
        val d = hypot(dx, ty)
        if (telegraph > 0f) { vx *= 0.8f; vy = sin(flap * 10f) * 40f }
        else if (d > 1f) {
            val sp = if (diving) speed * 1.9f else speed
            vx = dx / d * sp
            vy = ty / d * sp + if (diving) 0f else sin(flap * 4f) * 70f
        }
        if (!diving && telegraph <= 0f && timer <= 0f && abs(dx) < TILE_SIZE * 4f) { telegraph = 0.5f; timer = 3f }
        keepInArena()
        physics(dt, world)
    }

    /** Boss tidak keluar dari arenanya: berbalik saat melewati batas tali. */
    private fun keepInArena() {
        val home = homeX
        if (home.isNaN()) return
        val off = centerX - home
        if (abs(off) > leash && off * vx > 0f) { vx = 0f; dashTime = 0f }
    }
}