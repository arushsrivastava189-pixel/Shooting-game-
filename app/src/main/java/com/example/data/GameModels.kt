package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class GameMode(
    val id: String,
    val title: String,
    val subtitle: String,
    val maxCombatants: Int,
) {
    BATTLE_ROYALE(
        id = "BATTLE_ROYALE",
        title = "Battle Royale",
        subtitle = "20-combatant island drop • Shrinking safe zone",
        maxCombatants = 20,
    ),
    CLASH_SQUAD(
        id = "CLASH_SQUAD",
        title = "Clash Squad 4v4",
        subtitle = "Fast 4v4 tactical compound elimination",
        maxCombatants = 8,
    ),
}

data class WeaponSpec(
    val id: String,
    val name: String,
    val category: String,
    val damage: Int,
    val fireRateMs: Long,
    val magSize: Int,
    val reloadMs: Long,
    val range: Float,
    val spreadRad: Float,
    val pellets: Int = 1,
    val projectileSpeed: Float = 1150f,
    val tierColorHex: Long,
    val description: String,
)

data class OperatorSpec(
    val id: String,
    val name: String,
    val codename: String,
    val role: String,
    val perkTitle: String,
    val perkDescription: String,
    val accentColorHex: Long,
    val speedMultiplier: Float = 1f,
    val glooBonusHp: Int = 0,
    val startingGlooWalls: Int = 2,
    val critBonus: Float = 0f,
    val healOnKill: Int = 0,
)

object GameCatalog {
    val weapons: List<WeaponSpec> = listOf(
        WeaponSpec(
            id = "m4a1",
            name = "M4A1 Tactical",
            category = "Assault Rifle",
            damage = 26,
            fireRateMs = 135L,
            magSize = 30,
            reloadMs = 1500L,
            range = 560f,
            spreadRad = 0.045f,
            projectileSpeed = 1280f,
            tierColorHex = 0xFF00E5FF,
            description = "Balanced mid-range rifle with crisp recoil control.",
        ),
        WeaponSpec(
            id = "mp40",
            name = "MP40 Viper",
            category = "SMG",
            damage = 19,
            fireRateMs = 82L,
            magSize = 36,
            reloadMs = 1250L,
            range = 390f,
            spreadRad = 0.085f,
            projectileSpeed = 1160f,
            tierColorHex = 0xFFFF5A1F,
            description = "Blistering close-quarters fire rate that shreds armor.",
        ),
        WeaponSpec(
            id = "m1887",
            name = "M1887 Scatter",
            category = "Shotgun",
            damage = 18,
            fireRateMs = 560L,
            magSize = 6,
            reloadMs = 1650L,
            range = 280f,
            spreadRad = 0.24f,
            pellets = 6,
            projectileSpeed = 1040f,
            tierColorHex = 0xFFFFB020,
            description = "Devastating 6-pellet burst at point-blank range.",
        ),
        WeaponSpec(
            id = "awm",
            name = "AWM Dragon",
            category = "Sniper",
            damage = 96,
            fireRateMs = 950L,
            magSize = 5,
            reloadMs = 2000L,
            range = 820f,
            spreadRad = 0.008f,
            projectileSpeed = 1750f,
            tierColorHex = 0xFFFF3B5C,
            description = "High-caliber bolt sniper built for instant takedowns.",
        ),
        WeaponSpec(
            id = "scar",
            name = "SCAR Titan",
            category = "Assault Rifle",
            damage = 29,
            fireRateMs = 150L,
            magSize = 30,
            reloadMs = 1550L,
            range = 600f,
            spreadRad = 0.035f,
            projectileSpeed = 1320f,
            tierColorHex = 0xFF00E676,
            description = "Heavy-barrel precision rifle with superior stability.",
        ),
        WeaponSpec(
            id = "groza",
            name = "Groza Plasma",
            category = "Air-Drop AR",
            damage = 33,
            fireRateMs = 115L,
            magSize = 35,
            reloadMs = 1400L,
            range = 640f,
            spreadRad = 0.03f,
            projectileSpeed = 1400f,
            tierColorHex = 0xFFFFB020,
            description = "Elite supply-drop rifle with lethal stopping power.",
        ),
    )

    val operators: List<OperatorSpec> = listOf(
        OperatorSpec(
            id = "vanguard",
            name = "Kael",
            codename = "VANGUARD",
            role = "Rusher",
            perkTitle = "Adrenaline Surge",
            perkDescription = "+14% sprint speed and rapid tactical repositioning.",
            accentColorHex = 0xFFFF5A1F,
            speedMultiplier = 1.14f,
        ),
        OperatorSpec(
            id = "aegis",
            name = "Nova",
            codename = "AEGIS",
            role = "Defender",
            perkTitle = "Fortress Wall",
            perkDescription = "Start with 4 Gloo Walls (+100 shield durability).",
            accentColorHex = 0xFF00E5FF,
            glooBonusHp = 100,
            startingGlooWalls = 4,
        ),
        OperatorSpec(
            id = "phantom",
            name = "Raze",
            codename = "PHANTOM",
            role = "Marksman",
            perkTitle = "Deadeye",
            perkDescription = "+22% critical strike chance on accurate shots.",
            accentColorHex = 0xFFFFB020,
            critBonus = 0.22f,
        ),
        OperatorSpec(
            id = "medic",
            name = "Lyra",
            codename = "COMBAT MEDIC",
            role = "Support",
            perkTitle = "Combat Pulse",
            perkDescription = "Restore +25 HP instantly on every elimination.",
            accentColorHex = 0xFF00E676,
            healOnKill = 25,
        ),
    )

    fun weaponById(id: String): WeaponSpec =
        weapons.firstOrNull { it.id == id } ?: weapons.first()

    fun operatorById(id: String): OperatorSpec =
        operators.firstOrNull { it.id == id } ?: operators.first()

    fun rankTierName(rankPoints: Int): String = when {
        rankPoints >= 3200 -> "Grandmaster"
        rankPoints >= 2200 -> "Heroic"
        rankPoints >= 1400 -> "Diamond"
        rankPoints >= 800 -> "Platinum"
        rankPoints >= 400 -> "Gold"
        rankPoints >= 150 -> "Silver"
        else -> "Bronze"
    }
}

@Keep
@IgnoreExtraProperties
data class PlayerProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val callsign: String = "Striker",
    val operatorId: String = "vanguard",
    val primaryWeaponId: String = "m4a1",
    val secondaryWeaponId: String = "mp40",
    val kills: Long = 0L,
    val wins: Long = 0L,
    val matchesPlayed: Long = 0L,
    val totalDamage: Long = 0L,
    val rankPoints: Long = 100L,
    val coins: Long = 500L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class MatchHistoryRecord(
    @DocumentId val id: String = "",
    val mode: String = "BATTLE_ROYALE",
    val placement: Long = 1L,
    val kills: Long = 0L,
    val damage: Long = 0L,
    val booyah: Boolean = false,
    val weaponUsed: String = "m4a1",
    val rankPointsEarned: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class LeaderboardEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val callsign: String = "Striker",
    val operatorId: String = "vanguard",
    val rankPoints: Long = 100L,
    val wins: Long = 0L,
    val kills: Long = 0L,
    val matchesPlayed: Long = 0L,
    val visibility: String = "PUBLIC",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class RoomPlayerState(
    val uid: String = "",
    val callsign: String = "Striker",
    val operatorId: String = "vanguard",
    val weaponId: String = "m4a1",
    val ready: Boolean = false,
    val alive: Boolean = true,
    val hp: Int = 200,
    val armor: Int = 50,
    val kills: Int = 0,
    val x: Float = 900f,
    val y: Float = 900f,
    val aimAngle: Float = 0f,
    val team: Int = 0,
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "callsign" to callsign.take(24).ifBlank { "Striker" },
        "operatorId" to operatorId,
        "weaponId" to weaponId,
        "ready" to ready,
        "alive" to alive,
        "hp" to hp.coerceIn(0, 200),
        "armor" to armor.coerceIn(0, 150),
        "kills" to kills.coerceIn(0, 100),
        "x" to x.toDouble().coerceIn(-50.0, 2900.0),
        "y" to y.toDouble().coerceIn(-50.0, 2900.0),
        "aimAngle" to aimAngle.toDouble().coerceIn(-6.5, 6.5),
        "team" to team.coerceIn(0, 8),
    )

    companion object {
        fun fromRawMap(uid: String, raw: Map<*, *>): RoomPlayerState {
            return RoomPlayerState(
                uid = uid,
                callsign = (raw["callsign"] as? String) ?: "Striker",
                operatorId = (raw["operatorId"] as? String) ?: "vanguard",
                weaponId = (raw["weaponId"] as? String) ?: "m4a1",
                ready = (raw["ready"] as? Boolean) ?: false,
                alive = (raw["alive"] as? Boolean) ?: true,
                hp = (raw["hp"] as? Number)?.toInt() ?: 200,
                armor = (raw["armor"] as? Number)?.toInt() ?: 50,
                kills = (raw["kills"] as? Number)?.toInt() ?: 0,
                x = (raw["x"] as? Number)?.toFloat() ?: 900f,
                y = (raw["y"] as? Number)?.toFloat() ?: 900f,
                aimAngle = (raw["aimAngle"] as? Number)?.toFloat() ?: 0f,
                team = (raw["team"] as? Number)?.toInt() ?: 0,
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class MatchRoom(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val hostId: String = "",
    val hostName: String = "",
    val mode: String = "BATTLE_ROYALE",
    val status: String = "WAITING",
    val maxPlayers: Long = 4L,
    val playerCount: Long = 1L,
    val memberUids: List<String> = emptyList(),
    val players: Map<String, Map<String, Any>> = emptyMap(),
    val zoneRadius: Double = 900.0,
    val zonePhase: Long = 0L,
    val winnerUid: String? = null,
    val winnerName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun parsedPlayers(): List<RoomPlayerState> =
        players.entries.map { (uid, map) -> RoomPlayerState.fromRawMap(uid, map) }
}

@Keep
@IgnoreExtraProperties
data class RoomEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val eventType: String = "ELIMINATION",
    val actorName: String = "",
    val targetName: String = "",
    val x: Double = 0.0,
    val y: Double = 0.0,
    val damage: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
)
