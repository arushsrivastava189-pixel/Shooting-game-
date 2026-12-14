package com.example.game

import com.example.data.GameCatalog
import com.example.data.GameMode
import com.example.data.OperatorSpec
import com.example.data.PlayerProfile
import com.example.data.RoomPlayerState
import com.example.data.WeaponSpec
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class CombatEngine(
    val mode: GameMode,
    private val profile: PlayerProfile,
    private val localUid: String,
    val isMultiplayer: Boolean = false,
    val roomId: String? = null,
    initialRemotePlayers: List<RoomPlayerState> = emptyList(),
) {
    private val operator: OperatorSpec = GameCatalog.operatorById(profile.operatorId)
    private var primaryWeapon: WeaponSpec = GameCatalog.weaponById(profile.primaryWeaponId)
    private var secondaryWeapon: WeaponSpec = GameCatalog.weaponById(profile.secondaryWeaponId)
    private var activeSlot: Int = 0

    private val magAmmo = intArrayOf(primaryWeapon.magSize, secondaryWeapon.magSize)
    private val reserveAmmo = intArrayOf(primaryWeapon.magSize * 4, secondaryWeapon.magSize * 4)

    var medkits: Int = 2
        private set
    var glooWallsLeft: Int = operator.startingGlooWalls
        private set

    private var reloadStartMs: Long = 0L
    private var isReloading: Boolean = false
    private var healStartMs: Long = 0L
    private var isHealing: Boolean = false
    private var dashCooldownUntilMs: Long = 0L
    private var dashActiveUntilMs: Long = 0L

    private var matchStartMs: Long = 0L
    private val parachuteDurationMs: Long = if (mode == GameMode.BATTLE_ROYALE) 2000L else 0L

    // Storm / Safe Zone state
    var zoneCenterX: Float = WORLD_SIZE / 2f
        private set
    var zoneCenterY: Float = WORLD_SIZE / 2f
        private set
    var zoneRadius: Float = if (mode == GameMode.BATTLE_ROYALE) 860f else 620f
        private set
    var targetZoneRadius: Float = if (mode == GameMode.BATTLE_ROYALE) 580f else 380f
        private set
    private var zonePhase: Int = 1
    private var lastZoneTickMs: Long = 0L
    private var lastSupplyDropMs: Long = 0L

    // Map geometry
    val obstacles: List<MapObstacle> = buildArenaObstacles()
    val bushes: List<MapObstacle> = buildBushZones()
    val barrels: MutableList<ExplosiveBarrel> = buildBarrels()
    val lootDrops: MutableList<LootDrop> = buildInitialLoot()
    val glooWalls: MutableList<GlooWall> = mutableListOf()
    val bullets: MutableList<BulletProjectile> = mutableListOf()
    val particles: MutableList<ParticleEffect> = mutableListOf()
    val popups: MutableList<FloatingNumber> = mutableListOf()
    val killFeed: MutableList<KillFeedEntry> = mutableListOf()

    val combatants: MutableList<Combatant> = mutableListOf()

    var cameraX: Float = WORLD_SIZE / 2f
        private set
    var cameraY: Float = WORLD_SIZE / 2f
        private set
    var screenShake: Float = 0f
        private set

    private var nextId: Long = 1L
    private var damageDealt: Int = 0
    private var matchSummary: MatchResultSummary? = null
    private var bannerMessage: String? =
        if (mode == GameMode.BATTLE_ROYALE) "DROP ZONE INBOUND" else "CLASH SQUAD: ELIMINATE ENEMIES"
    private var bannerExpiresAtMs: Long = 0L

    // Pending multiplayer events callback hooks (polled by screen)
    private val pendingEvents = mutableListOf<PendingRoomEvent>()

    data class PendingRoomEvent(
        val type: String,
        val actor: String,
        val target: String,
        val x: Float,
        val y: Float,
        val damage: Int,
    )

    // Input state
    var moveX: Float = 0f
    var moveY: Float = 0f
    var aimX: Float = 0f
    var aimY: Float = 0f
    var isFiringInput: Boolean = false

    val localPlayer: Combatant
        get() = combatants.first { it.isLocalPlayer }

    init {
        spawnCombatants(initialRemotePlayers)
    }

    private fun spawnCombatants(remotePlayers: List<RoomPlayerState>) {
        val localRemoteState = remotePlayers.firstOrNull { it.uid == localUid }
        val localTeam = localRemoteState?.team ?: 0
        val startPos = findSafeSpawn(
            preferredX = if (mode == GameMode.CLASH_SQUAD) 420f else 900f + Random.nextFloat() * 140f - 70f,
            preferredY = if (mode == GameMode.CLASH_SQUAD) 900f else 900f + Random.nextFloat() * 140f - 70f,
        )
        val local = Combatant(
            id = localUid,
            name = profile.callsign,
            isLocalPlayer = true,
            isHumanRemote = false,
            team = if (mode == GameMode.CLASH_SQUAD) localTeam else 0,
            x = startPos.first,
            y = startPos.second,
            aimAngle = 0f,
            hp = 200,
            armor = 50,
            weaponId = primaryWeapon.id,
            operatorId = profile.operatorId,
        )
        combatants.add(local)
        cameraX = local.x
        cameraY = local.y

        // Add remote multiplayer humans
        remotePlayers.filter { it.uid != localUid }.forEach { rp ->
            val teamId = if (mode == GameMode.CLASH_SQUAD) rp.team else (combatants.size + 1)
            combatants.add(
                Combatant(
                    id = rp.uid,
                    name = rp.callsign,
                    isLocalPlayer = false,
                    isHumanRemote = true,
                    team = teamId,
                    x = rp.x.coerceIn(80f, WORLD_SIZE - 80f),
                    y = rp.y.coerceIn(80f, WORLD_SIZE - 80f),
                    aimAngle = rp.aimAngle,
                    hp = rp.hp,
                    armor = rp.armor,
                    alive = rp.alive,
                    kills = rp.kills,
                    weaponId = rp.weaponId,
                    operatorId = rp.operatorId,
                )
            )
        }

        // Fill remaining slots with smart tactical AI bots
        val botNames = listOf(
            "Vortex", "Blaze99", "KobraX", "GhostOps", "SniperWolf",
            "TitanZero", "ApexFox", "Mamba", "Shadow7", "Reaper",
            "NovaStrike", "Falcon", "Draco", "Cypher", "Riptide",
            "Javelin", "Specter", "Hydra", "Valiant", "Crimson"
        )
        val targetTotal = if (mode == GameMode.CLASH_SQUAD) 8 else 18
        var idx = 0
        while (combatants.size < targetTotal && idx < botNames.size) {
            val botTeam = if (mode == GameMode.CLASH_SQUAD) {
                val allyCount = combatants.count { it.team == localTeam }
                if (allyCount < 4) localTeam else (localTeam + 1) % 2
            } else {
                combatants.size + 10
            }
            val pos = if (mode == GameMode.CLASH_SQUAD) {
                val baseX = if (botTeam == 0) 360f else 1440f
                findSafeSpawn(baseX + Random.nextFloat() * 140f - 70f, 550f + Random.nextFloat() * 700f)
            } else {
                val angle = (idx.toFloat() / targetTotal) * (2f * PI.toFloat())
                val dist = 360f + Random.nextFloat() * 440f
                findSafeSpawn(WORLD_SIZE / 2f + cos(angle) * dist, WORLD_SIZE / 2f + sin(angle) * dist)
            }
            val botWeapon = GameCatalog.weapons[Random.nextInt(4)].id
            val botOp = GameCatalog.operators[Random.nextInt(GameCatalog.operators.size)].id
            combatants.add(
                Combatant(
                    id = "bot_$idx",
                    name = botNames[idx],
                    isLocalPlayer = false,
                    isHumanRemote = false,
                    team = botTeam,
                    x = pos.first,
                    y = pos.second,
                    aimAngle = Random.nextFloat() * 6f - 3f,
                    hp = 175,
                    maxHp = 175,
                    armor = if (mode == GameMode.CLASH_SQUAD) 50 else 25,
                    weaponId = botWeapon,
                    operatorId = botOp,
                    aiTargetX = pos.first,
                    aiTargetY = pos.second,
                )
            )
            idx++
        }
    }

    fun syncRemotePlayers(remotePlayers: List<RoomPlayerState>) {
        if (!isMultiplayer) return
        remotePlayers.filter { it.uid != localUid }.forEach { rp ->
            val existing = combatants.firstOrNull { it.id == rp.uid }
            if (existing != null) {
                existing.x = rp.x
                existing.y = rp.y
                existing.aimAngle = rp.aimAngle
                existing.hp = rp.hp
                existing.armor = rp.armor
                existing.alive = rp.alive
                existing.kills = rp.kills
                existing.weaponId = rp.weaponId
            }
        }
    }

    fun applyRemoteZone(remoteRadius: Double, remotePhase: Int) {
        if (!isMultiplayer) return
        if (remoteRadius > 0) {
            zoneRadius = remoteRadius.toFloat()
            zonePhase = remotePhase
        }
    }

    fun consumePendingEvents(): List<PendingRoomEvent> {
        if (pendingEvents.isEmpty()) return emptyList()
        val copy = pendingEvents.toList()
        pendingEvents.clear()
        return copy
    }

    fun activeWeapon(): WeaponSpec = if (activeSlot == 0) primaryWeapon else secondaryWeapon

    fun swapWeapon(slot: Int = if (activeSlot == 0) 1 else 0) {
        if (slot == activeSlot) return
        activeSlot = slot
        isReloading = false
        localPlayer.weaponId = activeWeapon().id
    }

    fun startReload(nowMs: Long) {
        val weapon = activeWeapon()
        if (isReloading) return
        if (magAmmo[activeSlot] >= weapon.magSize || reserveAmmo[activeSlot] <= 0) return
        isReloading = true
        reloadStartMs = nowMs
    }

    fun startMedkit(nowMs: Long) {
        val p = localPlayer
        if (!p.alive || isHealing || medkits <= 0 || p.hp >= p.maxHp) return
        isHealing = true
        healStartMs = nowMs
        showBanner("HEALING...", nowMs + 2000L)
    }

    fun deployGlooWall(nowMs: Long) {
        val p = localPlayer
        if (!p.alive || glooWallsLeft <= 0) return
        glooWallsLeft--
        val dist = 48f
        val gx = (p.x + cos(p.aimAngle) * dist).coerceIn(40f, WORLD_SIZE - 40f)
        val gy = (p.y + sin(p.aimAngle) * dist).coerceIn(40f, WORLD_SIZE - 40f)
        val maxWallHp = 220 + operator.glooBonusHp
        glooWalls.add(
            GlooWall(
                id = "gloo_${nextId++}",
                x = gx,
                y = gy,
                angle = p.aimAngle,
                hp = maxWallHp,
                maxHp = maxWallHp,
                expiresAtMs = nowMs + 14_000L,
                ownerId = p.id,
            )
        )
        spawnParticles(gx, gy, 0xFF00E5FF, 10, 140f)
        if (isMultiplayer) {
            pendingEvents.add(PendingRoomEvent("GLOO_WALL", p.name, "", gx, gy, 0))
        }
    }

    fun triggerDash(nowMs: Long) {
        if (!localPlayer.alive || nowMs < dashCooldownUntilMs) return
        dashActiveUntilMs = nowMs + 260L
        dashCooldownUntilMs = nowMs + 3800L
        spawnParticles(localPlayer.x, localPlayer.y, 0xFFFFB020, 8, 120f)
    }

    fun step(dtSec: Float, nowMs: Long): CombatHudState {
        if (matchStartMs == 0L) {
            matchStartMs = nowMs
            lastZoneTickMs = nowMs
            lastSupplyDropMs = nowMs
            bannerExpiresAtMs = nowMs + 2400L
        }

        val dt = dtSec.coerceIn(0.001f, 0.05f)
        val elapsedMatchMs = nowMs - matchStartMs
        val isParachuting = elapsedMatchMs < parachuteDurationMs
        val parachuteProgress = if (parachuteDurationMs > 0L) {
            (elapsedMatchMs.toFloat() / parachuteDurationMs).coerceIn(0f, 1f)
        } else 1f

        if (bannerMessage != null && nowMs > bannerExpiresAtMs) {
            bannerMessage = null
        }

        if (matchSummary == null) {
            updateZone(dt, nowMs)
            if (!isParachuting) {
                updateLocalPlayer(dt, nowMs)
                updateBots(dt, nowMs)
            }
            updateBullets(dt, nowMs)
            updateLootPickups(nowMs)
            glooWalls.removeAll { it.hp <= 0 || nowMs > it.expiresAtMs }
            if (mode == GameMode.BATTLE_ROYALE && nowMs - lastSupplyDropMs > 22_000L) {
                lastSupplyDropMs = nowMs
                spawnAirSupplyDrop(nowMs)
            }
            checkMatchEnd(nowMs)
        }

        updateParticlesAndPopups(dt)
        killFeed.removeAll { nowMs - it.timestampMs > 5500L }

        val p = localPlayer
        cameraX += (p.x - cameraX) * min(1f, dt * 10f)
        cameraY += (p.y - cameraY) * min(1f, dt * 10f)
        screenShake = max(0f, screenShake - dt * 28f)

        val weapon = activeWeapon()
        val reloadProg = if (isReloading) {
            ((nowMs - reloadStartMs).toFloat() / weapon.reloadMs).coerceIn(0f, 1f)
        } else 0f
        val healProg = if (isHealing) {
            ((nowMs - healStartMs).toFloat() / 2000f).coerceIn(0f, 1f)
        } else 0f
        val dashProg = if (nowMs >= dashCooldownUntilMs) 1f else {
            (1f - (dashCooldownUntilMs - nowMs).toFloat() / 3800f).coerceIn(0f, 1f)
        }
        val aliveCount = combatants.count { it.alive }
        val outside = hypot(p.x - zoneCenterX, p.y - zoneCenterY) > zoneRadius

        return CombatHudState(
            mode = mode,
            isMultiplayer = isMultiplayer,
            roomId = roomId,
            phaseLabel = "ZONE $zonePhase",
            zoneCountdownSec = max(0, (35 - ((elapsedMatchMs / 1000L) % 35L)).toInt()),
            aliveCount = aliveCount,
            totalCount = combatants.size,
            playerHp = p.hp,
            playerMaxHp = p.maxHp,
            playerArmor = p.armor,
            playerKills = p.kills,
            playerDamageDealt = damageDealt,
            primaryWeapon = primaryWeapon,
            secondaryWeapon = secondaryWeapon,
            activeSlot = activeSlot,
            magAmmo = magAmmo[activeSlot],
            reserveAmmo = reserveAmmo[activeSlot],
            isReloading = isReloading,
            reloadProgress = reloadProg,
            medkits = medkits,
            isHealing = isHealing,
            healProgress = healProg,
            glooWalls = glooWallsLeft,
            dashCooldownProgress = dashProg,
            isParachuting = isParachuting,
            parachuteProgress = parachuteProgress,
            isOutsideZone = outside,
            bannerMessage = bannerMessage,
            killFeed = killFeed.takeLast(4),
            matchSummary = matchSummary,
        )
    }

    private fun updateZone(dt: Float, nowMs: Long) {
        val shrinkSpeed = if (mode == GameMode.BATTLE_ROYALE) 8.5f else 6f
        if (zoneRadius > targetZoneRadius) {
            zoneRadius = max(targetZoneRadius, zoneRadius - shrinkSpeed * dt)
        } else if (zonePhase < 4 && nowMs - matchStartMs > zonePhase * 28_000L) {
            zonePhase++
            targetZoneRadius = max(130f, targetZoneRadius * 0.6f)
            showBanner("SAFE ZONE $zonePhase SHRINKING!", nowMs + 2600L)
        }

        if (nowMs - lastZoneTickMs >= 1000L) {
            lastZoneTickMs = nowMs
            val stormDmg = 4 + zonePhase * 3
            combatants.filter { it.alive && !it.isHumanRemote }.forEach { c ->
                val dist = hypot(c.x - zoneCenterX, c.y - zoneCenterY)
                if (dist > zoneRadius) {
                    c.hp = max(0, c.hp - stormDmg)
                    if (c.isLocalPlayer) {
                        popups.add(FloatingNumber(nextId++, c.x, c.y - 24f, "-$stormDmg STORM", 0xFFFF3B5C, 700L))
                    }
                    if (c.hp <= 0) {
                        handleElimination(null, c, "Storm Zone", nowMs)
                    }
                }
            }
        }
    }

    private fun updateLocalPlayer(dt: Float, nowMs: Long) {
        val p = localPlayer
        if (!p.alive) return

        val weapon = activeWeapon()

        // Complete reload
        if (isReloading && nowMs - reloadStartMs >= weapon.reloadMs) {
            val needed = weapon.magSize - magAmmo[activeSlot]
            val load = min(needed, reserveAmmo[activeSlot])
            magAmmo[activeSlot] += load
            reserveAmmo[activeSlot] -= load
            isReloading = false
        }

        // Complete medkit
        if (isHealing) {
            if (hypot(moveX, moveY) > 0.55f || isFiringInput) {
                isHealing = false
                showBanner("HEAL CANCELLED", nowMs + 900L)
            } else if (nowMs - healStartMs >= 2000L) {
                p.hp = min(p.maxHp, p.hp + 95)
                medkits = max(0, medkits - 1)
                isHealing = false
                popups.add(FloatingNumber(nextId++, p.x, p.y - 26f, "+95 HP", 0xFF00E676, 900L))
                spawnParticles(p.x, p.y, 0xFF00E676, 12, 110f)
            }
        }

        // Movement
        val baseSpeed = 205f * operator.speedMultiplier
        val speed = when {
            nowMs < dashActiveUntilMs -> baseSpeed * 2.1f
            isHealing -> baseSpeed * 0.35f
            else -> baseSpeed
        }
        val mag = hypot(moveX, moveY)
        if (mag > 0.08f) {
            val nx = moveX / max(1f, mag)
            val ny = moveY / max(1f, mag)
            moveWithCollision(p, nx * speed * dt, ny * speed * dt)
        }

        // Aiming: manual aim stick OR auto-assist toward nearest enemy when firing
        val aimMag = hypot(aimX, aimY)
        if (aimMag > 0.15f) {
            p.aimAngle = atan2(aimY, aimX)
        } else if (isFiringInput) {
            val nearest = findNearestEnemy(p, weapon.range * 1.05f)
            if (nearest != null) {
                p.aimAngle = atan2(nearest.y - p.y, nearest.x - p.x)
            } else if (mag > 0.2f) {
                p.aimAngle = atan2(moveY, moveX)
            }
        } else if (mag > 0.25f) {
            p.aimAngle = atan2(moveY, moveX)
        }

        // Firing
        if (isFiringInput && !isReloading) {
            if (magAmmo[activeSlot] <= 0) {
                startReload(nowMs)
            } else if (nowMs - p.lastFireAtMs >= weapon.fireRateMs) {
                fireWeapon(p, weapon, nowMs, isPlayer = true)
                magAmmo[activeSlot]--
                if (magAmmo[activeSlot] == 0 && reserveAmmo[activeSlot] > 0) {
                    startReload(nowMs)
                }
            }
        }
    }

    private fun updateBots(dt: Float, nowMs: Long) {
        for (bot in combatants) {
            if (!bot.alive || bot.isLocalPlayer || bot.isHumanRemote) continue
            val weapon = GameCatalog.weaponById(bot.weaponId)
            val enemy = findNearestEnemy(bot, 480f)
            val distFromZone = hypot(bot.x - zoneCenterX, bot.y - zoneCenterY)

            if (distFromZone > zoneRadius * 0.88f) {
                val angle = atan2(zoneCenterY - bot.y, zoneCenterX - bot.x)
                moveWithCollision(bot, cos(angle) * 165f * dt, sin(angle) * 165f * dt)
                bot.aimAngle = angle
            } else if (enemy != null) {
                val dist = hypot(enemy.x - bot.x, enemy.y - bot.y)
                val targetAngle = atan2(enemy.y - bot.y, enemy.x - bot.x)
                bot.aimAngle = targetAngle

                if (nowMs - bot.aiDecisionAtMs > 1200L) {
                    bot.aiDecisionAtMs = nowMs
                    bot.strafeDir = if (Random.nextBoolean()) 1f else -1f
                }

                val desiredDist = weapon.range * 0.55f
                val approach = when {
                    dist > desiredDist + 40f -> 1f
                    dist < desiredDist - 50f -> -0.7f
                    else -> 0f
                }
                val perpAngle = targetAngle + (PI.toFloat() / 2f) * bot.strafeDir
                val vx = (cos(targetAngle) * approach + cos(perpAngle) * 0.65f) * 145f
                val vy = (sin(targetAngle) * approach + sin(perpAngle) * 0.65f) * 145f
                moveWithCollision(bot, vx * dt, vy * dt)

                if (dist <= weapon.range * 0.95f && nowMs - bot.lastFireAtMs >= (weapon.fireRateMs * 2.1f).toLong()) {
                    if (hasLineOfSight(bot.x, bot.y, enemy.x, enemy.y)) {
                        fireWeapon(bot, weapon, nowMs, isPlayer = false)
                    }
                }
            } else {
                if (nowMs - bot.aiDecisionAtMs > 2400L || hypot(bot.aiTargetX - bot.x, bot.aiTargetY - bot.y) < 35f) {
                    bot.aiDecisionAtMs = nowMs
                    val rAngle = Random.nextFloat() * 6.28f
                    val rDist = Random.nextFloat() * min(zoneRadius * 0.7f, 450f)
                    bot.aiTargetX = (zoneCenterX + cos(rAngle) * rDist).coerceIn(80f, WORLD_SIZE - 80f)
                    bot.aiTargetY = (zoneCenterY + sin(rAngle) * rDist).coerceIn(80f, WORLD_SIZE - 80f)
                }
                val a = atan2(bot.aiTargetY - bot.y, bot.aiTargetX - bot.x)
                bot.aimAngle = a
                moveWithCollision(bot, cos(a) * 125f * dt, sin(a) * 125f * dt)
            }
        }
    }

    private fun fireWeapon(shooter: Combatant, weapon: WeaponSpec, nowMs: Long, isPlayer: Boolean) {
        shooter.lastFireAtMs = nowMs
        if (isPlayer) {
            screenShake = max(screenShake, if (weapon.id == "m1887" || weapon.id == "awm") 7f else 2.2f)
        }
        val muzzleX = shooter.x + cos(shooter.aimAngle) * 24f
        val muzzleY = shooter.y + sin(shooter.aimAngle) * 24f
        spawnParticles(muzzleX, muzzleY, 0xFFFFB020, 3, 90f)

        repeat(weapon.pellets) {
            val spread = (Random.nextFloat() - 0.5f) * 2f * weapon.spreadRad * (if (isPlayer) 1f else 1.55f)
            val angle = shooter.aimAngle + spread
            val isCrit = isPlayer && Random.nextFloat() < (0.12f + operator.critBonus)
            val finalDmg = if (isCrit) (weapon.damage * 1.45f).toInt() else weapon.damage
            bullets.add(
                BulletProjectile(
                    id = nextId++,
                    ownerId = shooter.id,
                    ownerName = shooter.name,
                    ownerTeam = shooter.team,
                    x = muzzleX,
                    y = muzzleY,
                    startX = muzzleX,
                    startY = muzzleY,
                    vx = cos(angle) * weapon.projectileSpeed,
                    vy = sin(angle) * weapon.projectileSpeed,
                    damage = finalDmg,
                    maxRange = weapon.range,
                    colorHex = weapon.tierColorHex,
                    isCrit = isCrit,
                )
            )
        }
    }

    private fun updateBullets(dt: Float, nowMs: Long) {
        val iterator = bullets.iterator()
        while (iterator.hasNext()) {
            val b = iterator.next()
            b.x += b.vx * dt
            b.y += b.vy * dt

            if (b.x < 0f || b.x > WORLD_SIZE || b.y < 0f || b.y > WORLD_SIZE ||
                hypot(b.x - b.startX, b.y - b.startY) >= b.maxRange
            ) {
                iterator.remove()
                continue
            }

            // Check obstacle collision
            if (obstacles.any { !it.isCoverOnly && b.x in it.x..(it.x + it.width) && b.y in it.y..(it.y + it.height) }) {
                spawnParticles(b.x, b.y, 0xFFFFB020, 4, 80f)
                iterator.remove()
                continue
            }

            // Check Gloo Wall collision
            val hitWall = glooWalls.firstOrNull { hypot(b.x - it.x, b.y - it.y) < 34f && it.ownerId != b.ownerId }
            if (hitWall != null) {
                hitWall.hp = max(0, hitWall.hp - b.damage)
                spawnParticles(b.x, b.y, 0xFF00E5FF, 5, 110f)
                iterator.remove()
                continue
            }

            // Check Explosive Barrel collision
            val hitBarrel = barrels.firstOrNull { !it.exploded && hypot(b.x - it.x, b.y - it.y) < 20f }
            if (hitBarrel != null) {
                hitBarrel.hp -= b.damage
                spawnParticles(b.x, b.y, 0xFFFF5A1F, 4, 90f)
                if (hitBarrel.hp <= 0) {
                    detonateBarrel(hitBarrel, b.ownerId, b.ownerName, nowMs)
                }
                iterator.remove()
                continue
            }

            // Check Combatant collision
            val target = combatants.firstOrNull { c ->
                c.alive && c.id != b.ownerId && (mode != GameMode.CLASH_SQUAD || c.team != b.ownerTeam) &&
                    hypot(b.x - c.x, b.y - c.y) <= PLAYER_RADIUS + 4f
            }
            if (target != null) {
                applyHit(b, target, nowMs)
                iterator.remove()
            }
        }
    }

    private fun applyHit(bullet: BulletProjectile, target: Combatant, nowMs: Long) {
        val armorAbsorb = min(target.armor, (bullet.damage * 0.4f).toInt())
        target.armor -= armorAbsorb
        val hpDmg = max(1, bullet.damage - armorAbsorb)
        target.hp = max(0, target.hp - hpDmg)

        val shooter = combatants.firstOrNull { it.id == bullet.ownerId }
        if (shooter?.isLocalPlayer == true) {
            damageDealt += hpDmg
            popups.add(
                FloatingNumber(
                    id = nextId++,
                    x = target.x,
                    y = target.y - 22f,
                    text = if (bullet.isCrit) "$hpDmg CRIT!" else "$hpDmg",
                    colorHex = if (bullet.isCrit) 0xFFFFB020 else 0xFFFFFFFF,
                    lifeMs = 650L,
                )
            )
        }
        spawnParticles(bullet.x, bullet.y, 0xFFFF3B5C, 6, 130f)

        if (target.hp <= 0) {
            val weaponName = shooter?.let { GameCatalog.weaponById(it.weaponId).name } ?: "Firearm"
            handleElimination(shooter, target, weaponName, nowMs)
        }
    }

    private fun detonateBarrel(barrel: ExplosiveBarrel, attackerId: String, attackerName: String, nowMs: Long) {
        barrel.exploded = true
        screenShake = max(screenShake, 12f)
        spawnParticles(barrel.x, barrel.y, 0xFFFF5A1F, 24, 240f)
        spawnParticles(barrel.x, barrel.y, 0xFFFFB020, 14, 180f)
        val attacker = combatants.firstOrNull { it.id == attackerId }
        combatants.filter { it.alive && hypot(it.x - barrel.x, it.y - barrel.y) < 130f }.forEach { c ->
            val dist = hypot(c.x - barrel.x, c.y - barrel.y)
            val dmg = ((1f - dist / 130f) * 115f).toInt().coerceAtLeast(25)
            c.hp = max(0, c.hp - dmg)
            if (attacker?.isLocalPlayer == true && !c.isLocalPlayer) {
                damageDealt += dmg
                popups.add(FloatingNumber(nextId++, c.x, c.y - 22f, "$dmg BOOM!", 0xFFFF5A1F, 850L))
            }
            if (c.hp <= 0) {
                handleElimination(attacker, c, "Explosive Barrel", nowMs)
            }
        }
    }

    private fun handleElimination(killer: Combatant?, victim: Combatant, weaponName: String, nowMs: Long) {
        if (!victim.alive) return
        victim.alive = false
        spawnParticles(victim.x, victim.y, 0xFFFF5A1F, 16, 170f)

        // Drop loot crate at victim location
        lootDrops.add(
            LootDrop(
                id = "drop_${nextId++}",
                x = victim.x,
                y = victim.y,
                type = LootType.MEDKIT,
                amount = 1,
            )
        )

        if (killer != null && killer.id != victim.id) {
            killer.kills++
            if (killer.isLocalPlayer) {
                if (operator.healOnKill > 0) {
                    killer.hp = min(killer.maxHp, killer.hp + operator.healOnKill)
                    popups.add(FloatingNumber(nextId++, killer.x, killer.y - 26f, "+${operator.healOnKill} HP", 0xFF00E676, 850L))
                }
                showBanner("ELIMINATED ${victim.name.uppercase()}!", nowMs + 1600L)
            }
        }

        val killerLabel = killer?.name ?: "Zone"
        killFeed.add(KillFeedEntry(nextId++, killerLabel, victim.name, weaponName, nowMs))
        if (isMultiplayer && killer?.isLocalPlayer == true) {
            pendingEvents.add(
                PendingRoomEvent("ELIMINATION", killer.name, victim.name, victim.x, victim.y, 0)
            )
        }
    }

    private fun updateLootPickups(nowMs: Long) {
        val p = localPlayer
        if (!p.alive) return
        val iter = lootDrops.iterator()
        while (iter.hasNext()) {
            val drop = iter.next()
            if (hypot(p.x - drop.x, p.y - drop.y) <= 32f) {
                when (drop.type) {
                    LootType.MEDKIT -> {
                        medkits = min(5, medkits + drop.amount)
                        popups.add(FloatingNumber(nextId++, p.x, p.y - 24f, "+1 MEDKIT", 0xFF00E676, 800L))
                    }
                    LootType.ARMOR -> {
                        p.armor = min(p.maxArmor, p.armor + drop.amount)
                        popups.add(FloatingNumber(nextId++, p.x, p.y - 24f, "+${drop.amount} ARMOR", 0xFF00E5FF, 800L))
                    }
                    LootType.GLOO_WALL -> {
                        glooWallsLeft = min(6, glooWallsLeft + drop.amount)
                        popups.add(FloatingNumber(nextId++, p.x, p.y - 24f, "+${drop.amount} GLOO", 0xFF00E5FF, 800L))
                    }
                    LootType.AMMO -> {
                        reserveAmmo[activeSlot] += drop.amount
                        popups.add(FloatingNumber(nextId++, p.x, p.y - 24f, "+${drop.amount} AMMO", 0xFFFFB020, 800L))
                    }
                    LootType.WEAPON -> {
                        val newSpec = GameCatalog.weaponById(drop.weaponId ?: "groza")
                        if (activeSlot == 0) primaryWeapon = newSpec else secondaryWeapon = newSpec
                        magAmmo[activeSlot] = newSpec.magSize
                        reserveAmmo[activeSlot] = newSpec.magSize * 4
                        p.weaponId = newSpec.id
                        isReloading = false
                        showBanner("EQUIPPED ${newSpec.name.uppercase()}", nowMs + 1600L)
                    }
                }
                iter.remove()
            }
        }
    }

    private fun spawnAirSupplyDrop(nowMs: Long) {
        val angle = Random.nextFloat() * 6.28f
        val dist = Random.nextFloat() * zoneRadius * 0.55f
        val pos = findSafeSpawn(zoneCenterX + cos(angle) * dist, zoneCenterY + sin(angle) * dist)
        val eliteWeapon = if (Random.nextBoolean()) "groza" else "awm"
        lootDrops.add(
            LootDrop(
                id = "airdrop_${nextId++}",
                x = pos.first,
                y = pos.second,
                type = LootType.WEAPON,
                weaponId = eliteWeapon,
                isSupplyDrop = true,
            )
        )
        showBanner("AIR SUPPLY DROP INBOUND", nowMs + 2200L)
    }

    private fun checkMatchEnd(nowMs: Long) {
        val p = localPlayer
        if (!p.alive) {
            val remainingAlive = combatants.count { it.alive }
            matchSummary = MatchResultSummary(
                mode = mode,
                placement = remainingAlive + 1,
                totalCombatants = combatants.size,
                kills = p.kills,
                damageDealt = damageDealt,
                booyah = false,
                weaponUsed = activeWeapon().id,
                isMultiplayer = isMultiplayer,
            )
            return
        }

        val enemiesAlive = combatants.count {
            it.alive && it.id != p.id && (mode != GameMode.CLASH_SQUAD || it.team != p.team)
        }
        if (enemiesAlive == 0) {
            matchSummary = MatchResultSummary(
                mode = mode,
                placement = 1,
                totalCombatants = combatants.size,
                kills = p.kills,
                damageDealt = damageDealt,
                booyah = true,
                weaponUsed = activeWeapon().id,
                isMultiplayer = isMultiplayer,
            )
            showBanner("BOOYAH!! VICTORY!", nowMs + 5000L)
        }
    }

    private fun updateParticlesAndPopups(dt: Float) {
        val dtMs = (dt * 1000f).toLong().coerceAtLeast(1L)
        val pIter = particles.iterator()
        while (pIter.hasNext()) {
            val pt = pIter.next()
            pt.x += pt.vx * dt
            pt.y += pt.vy * dt
            pt.vx *= 0.92f
            pt.vy *= 0.92f
            pt.lifeMs -= dtMs
            if (pt.lifeMs <= 0L) pIter.remove()
        }
        val fIter = popups.iterator()
        while (fIter.hasNext()) {
            val pop = fIter.next()
            pop.y -= 28f * dt
            pop.lifeMs -= dtMs
            if (pop.lifeMs <= 0L) fIter.remove()
        }
    }

    private fun spawnParticles(x: Float, y: Float, colorHex: Long, count: Int, speed: Float) {
        repeat(count) {
            val a = Random.nextFloat() * 6.28f
            val sp = (0.35f + Random.nextFloat() * 0.65f) * speed
            particles.add(
                ParticleEffect(
                    x = x,
                    y = y,
                    vx = cos(a) * sp,
                    vy = sin(a) * sp,
                    lifeMs = 260L + Random.nextLong(220L),
                    maxLifeMs = 480L,
                    radius = 2.5f + Random.nextFloat() * 3.5f,
                    colorHex = colorHex,
                )
            )
        }
    }

    private fun moveWithCollision(c: Combatant, dx: Float, dy: Float) {
        val tryX = (c.x + dx).coerceIn(PLAYER_RADIUS + 8f, WORLD_SIZE - PLAYER_RADIUS - 8f)
        if (!collidesWithObstacle(tryX, c.y)) {
            c.x = tryX
        }
        val tryY = (c.y + dy).coerceIn(PLAYER_RADIUS + 8f, WORLD_SIZE - PLAYER_RADIUS - 8f)
        if (!collidesWithObstacle(c.x, tryY)) {
            c.y = tryY
        }
    }

    private fun collidesWithObstacle(x: Float, y: Float): Boolean {
        for (o in obstacles) {
            if (o.isCoverOnly) continue
            val closestX = x.coerceIn(o.x, o.x + o.width)
            val closestY = y.coerceIn(o.y, o.y + o.height)
            if (hypot(x - closestX, y - closestY) < PLAYER_RADIUS) {
                return true
            }
        }
        return false
    }

    private fun findSafeSpawn(preferredX: Float, preferredY: Float): Pair<Float, Float> {
        var x = preferredX.coerceIn(70f, WORLD_SIZE - 70f)
        var y = preferredY.coerceIn(70f, WORLD_SIZE - 70f)
        var attempts = 0
        while (collidesWithObstacle(x, y) && attempts < 20) {
            x = (preferredX + Random.nextFloat() * 140f - 70f).coerceIn(70f, WORLD_SIZE - 70f)
            y = (preferredY + Random.nextFloat() * 140f - 70f).coerceIn(70f, WORLD_SIZE - 70f)
            attempts++
        }
        return x to y
    }

    private fun findNearestEnemy(self: Combatant, maxDist: Float): Combatant? {
        var best: Combatant? = null
        var bestDist = maxDist
        for (c in combatants) {
            if (!c.alive || c.id == self.id) continue
            if (mode == GameMode.CLASH_SQUAD && c.team == self.team) continue
            val d = hypot(c.x - self.x, c.y - self.y)
            if (d < bestDist) {
                bestDist = d
                best = c
            }
        }
        return best
    }

    private fun hasLineOfSight(x1: Float, y1: Float, x2: Float, y2: Float): Boolean {
        val steps = 8
        for (i in 1 until steps) {
            val t = i.toFloat() / steps
            val px = x1 + (x2 - x1) * t
            val py = y1 + (y2 - y1) * t
            if (obstacles.any { !it.isCoverOnly && px in it.x..(it.x + it.width) && py in it.y..(it.y + it.height) }) {
                return false
            }
        }
        return true
    }

    private fun showBanner(msg: String, untilMs: Long) {
        bannerMessage = msg
        bannerExpiresAtMs = untilMs
    }

    private fun buildArenaObstacles(): List<MapObstacle> = listOf(
        // Central Clock Tower Compound
        MapObstacle("ct_n", 780f, 700f, 240f, 28f, "CLOCK TOWER"),
        MapObstacle("ct_s", 780f, 1070f, 240f, 28f),
        MapObstacle("ct_w", 750f, 760f, 28f, 260f),
        MapObstacle("ct_e", 1020f, 760f, 28f, 260f),
        // North-West Hangar
        MapObstacle("nw_1", 280f, 300f, 200f, 44f, "HANGAR"),
        MapObstacle("nw_2", 280f, 440f, 44f, 150f),
        MapObstacle("nw_3", 460f, 390f, 70f, 70f),
        // North-East Factory
        MapObstacle("ne_1", 1260f, 280f, 220f, 46f, "FACTORY"),
        MapObstacle("ne_2", 1430f, 380f, 46f, 180f),
        MapObstacle("ne_3", 1230f, 440f, 80f, 60f),
        // South-West Pochinok Houses
        MapObstacle("sw_1", 310f, 1260f, 170f, 42f, "OUTPOST"),
        MapObstacle("sw_2", 310f, 1410f, 170f, 42f),
        MapObstacle("sw_3", 550f, 1300f, 56f, 110f),
        // South-East Refinery
        MapObstacle("se_1", 1250f, 1250f, 200f, 42f, "REFINERY"),
        MapObstacle("se_2", 1250f, 1410f, 200f, 42f),
        MapObstacle("se_3", 1140f, 1300f, 54f, 110f),
        // Tactical crates scattered in lanes
        MapObstacle("c_1", 610f, 540f, 54f, 54f),
        MapObstacle("c_2", 1140f, 540f, 54f, 54f),
        MapObstacle("c_3", 610f, 1180f, 54f, 54f),
        MapObstacle("c_4", 1140f, 1180f, 54f, 54f),
        MapObstacle("c_5", 870f, 430f, 64f, 40f),
        MapObstacle("c_6", 870f, 1340f, 64f, 40f),
    )

    private fun buildBushZones(): List<MapObstacle> = listOf(
        MapObstacle("b_1", 520f, 760f, 95f, 95f, isCoverOnly = true),
        MapObstacle("b_2", 1190f, 890f, 95f, 95f, isCoverOnly = true),
        MapObstacle("b_3", 860f, 560f, 90f, 90f, isCoverOnly = true),
        MapObstacle("b_4", 840f, 1170f, 90f, 90f, isCoverOnly = true),
        MapObstacle("b_5", 430f, 1080f, 85f, 85f, isCoverOnly = true),
        MapObstacle("b_6", 1320f, 680f, 85f, 85f, isCoverOnly = true),
    )

    private fun buildBarrels(): MutableList<ExplosiveBarrel> = mutableListOf(
        ExplosiveBarrel("bar_1", 695f, 740f),
        ExplosiveBarrel("bar_2", 1095f, 1030f),
        ExplosiveBarrel("bar_3", 480f, 490f),
        ExplosiveBarrel("bar_4", 1340f, 470f),
        ExplosiveBarrel("bar_5", 495f, 1360f),
        ExplosiveBarrel("bar_6", 1360f, 1350f),
    )

    private fun buildInitialLoot(): MutableList<LootDrop> {
        val drops = mutableListOf<LootDrop>()
        val spots = listOf(
            380f to 380f, 1360f to 360f, 400f to 1350f, 1360f to 1340f,
            890f to 880f, 650f to 620f, 1140f to 620f, 650f to 1140f,
            1140f to 1140f, 890f to 340f, 890f to 1450f, 340f to 890f, 1460f to 890f,
        )
        spots.forEachIndexed { idx, (x, y) ->
            val type = when (idx % 5) {
                0 -> LootType.WEAPON
                1 -> LootType.MEDKIT
                2 -> LootType.ARMOR
                3 -> LootType.GLOO_WALL
                else -> LootType.AMMO
            }
            val wId = if (type == LootType.WEAPON) GameCatalog.weapons[(idx + 1) % GameCatalog.weapons.size].id else null
            val amt = when (type) {
                LootType.MEDKIT -> 1
                LootType.ARMOR -> 50
                LootType.GLOO_WALL -> 2
                LootType.AMMO -> 45
                LootType.WEAPON -> 1
            }
            drops.add(LootDrop("loot_$idx", x, y, type, weaponId = wId, amount = amt))
        }
        return drops
    }
}
