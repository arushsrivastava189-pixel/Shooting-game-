package com.example.game

import com.example.data.GameMode
import com.example.data.WeaponSpec

const val WORLD_SIZE = 1800f
const val PLAYER_RADIUS = 18f

data class MapObstacle(
    val id: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val label: String = "",
    val isCoverOnly: Boolean = false,
)

data class ExplosiveBarrel(
    val id: String,
    val x: Float,
    val y: Float,
    var hp: Int = 60,
    var exploded: Boolean = false,
)

data class GlooWall(
    val id: String,
    val x: Float,
    val y: Float,
    val angle: Float,
    var hp: Int,
    val maxHp: Int,
    val expiresAtMs: Long,
    val ownerId: String,
)

enum class LootType {
    WEAPON,
    MEDKIT,
    ARMOR,
    GLOO_WALL,
    AMMO,
}

data class LootDrop(
    val id: String,
    val x: Float,
    val y: Float,
    val type: LootType,
    val weaponId: String? = null,
    val amount: Int = 1,
    val isSupplyDrop: Boolean = false,
)

data class Combatant(
    val id: String,
    val name: String,
    val isLocalPlayer: Boolean,
    val isHumanRemote: Boolean,
    val team: Int,
    var x: Float,
    var y: Float,
    var aimAngle: Float = 0f,
    var hp: Int = 200,
    val maxHp: Int = 200,
    var armor: Int = 50,
    val maxArmor: Int = 150,
    var alive: Boolean = true,
    var kills: Int = 0,
    var weaponId: String = "m4a1",
    var operatorId: String = "vanguard",
    var lastFireAtMs: Long = 0L,
    var aiTargetX: Float = 900f,
    var aiTargetY: Float = 900f,
    var aiDecisionAtMs: Long = 0L,
    var strafeDir: Float = 1f,
)

data class BulletProjectile(
    val id: Long,
    val ownerId: String,
    val ownerName: String,
    val ownerTeam: Int,
    var x: Float,
    var y: Float,
    val startX: Float,
    val startY: Float,
    val vx: Float,
    val vy: Float,
    val damage: Int,
    val maxRange: Float,
    val colorHex: Long,
    val isCrit: Boolean = false,
)

data class ParticleEffect(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var lifeMs: Long,
    val maxLifeMs: Long,
    val radius: Float,
    val colorHex: Long,
)

data class FloatingNumber(
    val id: Long,
    var x: Float,
    var y: Float,
    val text: String,
    val colorHex: Long,
    var lifeMs: Long,
)

data class KillFeedEntry(
    val id: Long,
    val killer: String,
    val victim: String,
    val weaponName: String,
    val timestampMs: Long,
)

data class MatchResultSummary(
    val mode: GameMode,
    val placement: Int,
    val totalCombatants: Int,
    val kills: Int,
    val damageDealt: Int,
    val booyah: Boolean,
    val weaponUsed: String,
    val isMultiplayer: Boolean,
)

data class CombatHudState(
    val mode: GameMode = GameMode.BATTLE_ROYALE,
    val isMultiplayer: Boolean = false,
    val roomId: String? = null,
    val phaseLabel: String = "ZONE 1",
    val zoneCountdownSec: Int = 25,
    val aliveCount: Int = 20,
    val totalCount: Int = 20,
    val playerHp: Int = 200,
    val playerMaxHp: Int = 200,
    val playerArmor: Int = 50,
    val playerKills: Int = 0,
    val playerDamageDealt: Int = 0,
    val primaryWeapon: WeaponSpec,
    val secondaryWeapon: WeaponSpec,
    val activeSlot: Int = 0,
    val magAmmo: Int = 30,
    val reserveAmmo: Int = 120,
    val isReloading: Boolean = false,
    val reloadProgress: Float = 0f,
    val medkits: Int = 2,
    val isHealing: Boolean = false,
    val healProgress: Float = 0f,
    val glooWalls: Int = 2,
    val dashCooldownProgress: Float = 1f,
    val isParachuting: Boolean = true,
    val parachuteProgress: Float = 0f,
    val isOutsideZone: Boolean = false,
    val bannerMessage: String? = "PARACHUTING TO DROP ZONE",
    val killFeed: List<KillFeedEntry> = emptyList(),
    val matchSummary: MatchResultSummary? = null,
)
