package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class BlitzFireRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    fun observePlayerProfile(userId: String): Flow<PlayerProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "players/$uid"
        emitAll(
            db.collection("players").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            PlayerProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                }
        )
    }

    suspend fun ensurePlayerProfile(defaultCallsign: String): Result<PlayerProfile> {
        var docPath = "players/unknown"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("players").document(uid)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(
                    PlayerProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: PlayerProfile(id = uid, userId = uid)
                Result.success(existing)
            } else {
                val safeCallsign = sanitizeCallsign(defaultCallsign)
                val playerPayload = mapOf(
                    "userId" to uid,
                    "callsign" to safeCallsign,
                    "operatorId" to "vanguard",
                    "primaryWeaponId" to "m4a1",
                    "secondaryWeaponId" to "mp40",
                    "kills" to 0L,
                    "wins" to 0L,
                    "matchesPlayed" to 0L,
                    "totalDamage" to 0L,
                    "rankPoints" to 100L,
                    "coins" to 500L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(playerPayload).await()

                val lbRef = db.collection("leaderboard").document(uid)
                val lbPayload = mapOf(
                    "userId" to uid,
                    "callsign" to safeCallsign,
                    "operatorId" to "vanguard",
                    "rankPoints" to 100L,
                    "wins" to 0L,
                    "kills" to 0L,
                    "matchesPlayed" to 0L,
                    "visibility" to "PUBLIC",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                lbRef.set(lbPayload).await()

                val created = docRef.get().await().toObject(
                    PlayerProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: PlayerProfile(id = uid, userId = uid, callsign = safeCallsign)
                Result.success(created)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateLoadout(
        callsign: String,
        operatorId: String,
        primaryWeaponId: String,
        secondaryWeaponId: String,
    ): Result<Unit> {
        var docPath = "players/unknown"
        return try {
            val uid = requireUserId()
            val safeCallsign = sanitizeCallsign(callsign)
            require(GameCatalog.operators.any { it.id == operatorId }) { "Invalid operator" }
            require(GameCatalog.weapons.any { it.id == primaryWeaponId }) { "Invalid primary weapon" }
            require(GameCatalog.weapons.any { it.id == secondaryWeaponId }) { "Invalid secondary weapon" }

            val playerRef = db.collection("players").document(uid)
            docPath = playerRef.path
            playerRef.update(
                mapOf(
                    "callsign" to safeCallsign,
                    "operatorId" to operatorId,
                    "primaryWeaponId" to primaryWeaponId,
                    "secondaryWeaponId" to secondaryWeaponId,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val lbRef = db.collection("leaderboard").document(uid)
            val lbSnap = lbRef.get().await()
            if (lbSnap.exists()) {
                lbRef.update(
                    mapOf(
                        "callsign" to safeCallsign,
                        "operatorId" to operatorId,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordMatchResult(
        mode: String,
        placement: Int,
        kills: Int,
        damage: Int,
        booyah: Boolean,
        weaponUsed: String,
    ): Result<Long> {
        var docPath = "players/unknown"
        return try {
            val uid = requireUserId()
            val safeMode = if (mode in listOf("BATTLE_ROYALE", "CLASH_SQUAD", "MULTIPLAYER_BR", "MULTIPLAYER_CLASH")) {
                mode
            } else "BATTLE_ROYALE"
            val safePlacement = placement.coerceIn(1, 50)
            val safeKills = kills.coerceIn(0, 100)
            val safeDamage = damage.coerceIn(0, 50000)
            val safeWeapon = weaponUsed.take(30).ifBlank { "m4a1" }

            val rankDelta = (if (booyah) 65L else (25L - safePlacement * 3L)).coerceAtLeast(0L) + safeKills * 8L
            val coinsEarned = (if (booyah) 180L else 45L) + safeKills * 15L

            val playerRef = db.collection("players").document(uid)
            docPath = playerRef.path
            playerRef.update(
                mapOf(
                    "kills" to FieldValue.increment(safeKills.toLong()),
                    "wins" to FieldValue.increment(if (booyah) 1L else 0L),
                    "matchesPlayed" to FieldValue.increment(1L),
                    "totalDamage" to FieldValue.increment(safeDamage.toLong()),
                    "rankPoints" to FieldValue.increment(rankDelta),
                    "coins" to FieldValue.increment(coinsEarned),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val historyRef = playerRef.collection("match_history").document()
            historyRef.set(
                mapOf(
                    "mode" to safeMode,
                    "placement" to safePlacement.toLong(),
                    "kills" to safeKills.toLong(),
                    "damage" to safeDamage.toLong(),
                    "booyah" to booyah,
                    "weaponUsed" to safeWeapon,
                    "rankPointsEarned" to rankDelta,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val lbRef = db.collection("leaderboard").document(uid)
            val lbSnap = lbRef.get().await()
            if (lbSnap.exists()) {
                lbRef.update(
                    mapOf(
                        "rankPoints" to FieldValue.increment(rankDelta),
                        "wins" to FieldValue.increment(if (booyah) 1L else 0L),
                        "kills" to FieldValue.increment(safeKills.toLong()),
                        "matchesPlayed" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(rankDelta)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeMatchHistory(userId: String): Flow<List<MatchHistoryRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "players/$uid/match_history"
        emitAll(
            db.collection("players").document(uid).collection("match_history")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MatchHistoryRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }.take(20)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                }
        )
    }

    fun observeLeaderboard(): Flow<List<LeaderboardEntry>> = flow {
        val uid = requireUserId()
        val path = "leaderboard"
        emitAll(
            db.collection("leaderboard")
                .whereEqualTo("visibility", "PUBLIC")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        LeaderboardEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.rankPoints }.take(50)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                }
        )
    }

    fun observeOpenRooms(): Flow<List<MatchRoom>> = flow {
        val uid = requireUserId()
        val path = "match_rooms"
        emitAll(
            db.collection("match_rooms")
                .whereEqualTo("status", "WAITING")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MatchRoom::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                }
        )
    }

    fun observeRoom(roomId: String): Flow<MatchRoom?> = flow {
        val uid = requireUserId()
        val path = "match_rooms/$roomId"
        emitAll(
            db.collection("match_rooms").document(roomId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            MatchRoom::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, uid)
                }
        )
    }

    fun observeRoomEvents(roomId: String): Flow<List<RoomEvent>> = flow {
        val uid = requireUserId()
        val path = "match_rooms/$roomId/events"
        emitAll(
            db.collection("match_rooms").document(roomId).collection("events")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RoomEvent::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }.take(25)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                }
        )
    }

    suspend fun createMatchRoom(
        profile: PlayerProfile,
        mode: GameMode,
        maxPlayers: Int,
    ): Result<String> {
        var docPath = "match_rooms"
        return try {
            val uid = requireUserId()
            val roomRef = db.collection("match_rooms").document()
            docPath = roomRef.path
            val roomCode = generateRoomCode()
            val safeMax = maxPlayers.coerceIn(2, 8)
            val hostState = RoomPlayerState(
                uid = uid,
                callsign = sanitizeCallsign(profile.callsign),
                operatorId = profile.operatorId,
                weaponId = profile.primaryWeaponId,
                ready = true,
                alive = true,
                hp = 200,
                armor = 50,
                kills = 0,
                x = 900f,
                y = 900f,
                aimAngle = 0f,
                team = 0,
            )

            val payload = mapOf(
                "roomCode" to roomCode,
                "hostId" to uid,
                "hostName" to sanitizeCallsign(profile.callsign),
                "mode" to mode.id,
                "status" to "WAITING",
                "maxPlayers" to safeMax.toLong(),
                "playerCount" to 1L,
                "memberUids" to listOf(uid),
                "players" to mapOf(uid to hostState.toFirestoreMap()),
                "zoneRadius" to 900.0,
                "zonePhase" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            roomRef.set(payload).await()
            Result.success(roomRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinMatchRoom(roomId: String, profile: PlayerProfile): Result<Unit> {
        var docPath = "match_rooms/$roomId"
        return try {
            val uid = requireUserId()
            val roomRef = db.collection("match_rooms").document(roomId)
            docPath = roomRef.path
            db.runTransaction { tx ->
                val snap = tx.get(roomRef)
                val room = snap.toObject(MatchRoom::class.java)
                    ?: throw IllegalStateException("Room not found")
                if (uid in room.memberUids) return@runTransaction Unit
                require(room.status == "WAITING") { "Match already started" }
                require(room.memberUids.size < room.maxPlayers.toInt()) { "Room is full" }

                val newMembers = room.memberUids + uid
                val team = (newMembers.size - 1) % 2
                val playerState = RoomPlayerState(
                    uid = uid,
                    callsign = sanitizeCallsign(profile.callsign),
                    operatorId = profile.operatorId,
                    weaponId = profile.primaryWeaponId,
                    ready = false,
                    alive = true,
                    hp = 200,
                    armor = 50,
                    kills = 0,
                    x = if (team == 0) 420f else 1380f,
                    y = 900f,
                    aimAngle = 0f,
                    team = team,
                )
                tx.update(
                    roomRef,
                    mapOf(
                        "memberUids" to newMembers,
                        "playerCount" to newMembers.size.toLong(),
                        "players.$uid" to playerState.toFirestoreMap(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinRoomByCode(code: String, profile: PlayerProfile): Result<String> {
        val path = "match_rooms"
        return try {
            requireUserId()
            val normalized = code.trim().uppercase()
            require(normalized.length in 4..12) { "Enter a valid room code" }
            val snap = db.collection("match_rooms")
                .whereEqualTo("status", "WAITING")
                .whereEqualTo("roomCode", normalized)
                .get()
                .await()
            val doc = snap.documents.firstOrNull()
                ?: return Result.failure(IllegalStateException("No open room with code $normalized"))
            joinMatchRoom(doc.id, profile).map { doc.id }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun leaveMatchRoom(roomId: String, room: MatchRoom): Result<Unit> {
        var docPath = "match_rooms/$roomId"
        return try {
            val uid = requireUserId()
            val roomRef = db.collection("match_rooms").document(roomId)
            docPath = roomRef.path
            if (room.hostId == uid) {
                roomRef.delete().await()
            } else {
                val updatedMembers = room.memberUids.filterNot { it == uid }
                roomRef.update(
                    mapOf(
                        "memberUids" to updatedMembers,
                        "playerCount" to updatedMembers.size.toLong(),
                        "players.$uid" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMyRoomState(roomId: String, state: RoomPlayerState): Result<Unit> {
        val docPath = "match_rooms/$roomId"
        return try {
            val uid = requireUserId()
            db.collection("match_rooms").document(roomId)
                .update(
                    mapOf(
                        "players.$uid" to state.toFirestoreMap(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun startRoomMatch(roomId: String): Result<Unit> {
        val docPath = "match_rooms/$roomId"
        return try {
            requireUserId()
            db.collection("match_rooms").document(roomId)
                .update(
                    mapOf(
                        "status" to "PLAYING",
                        "zoneRadius" to 900.0,
                        "zonePhase" to 1L,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncRoomZone(roomId: String, zoneRadius: Double, zonePhase: Int): Result<Unit> {
        val docPath = "match_rooms/$roomId"
        return try {
            requireUserId()
            db.collection("match_rooms").document(roomId)
                .update(
                    mapOf(
                        "zoneRadius" to zoneRadius.coerceIn(0.0, 3000.0),
                        "zonePhase" to zonePhase.coerceIn(0, 10).toLong(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun finishRoomMatch(roomId: String, winnerUid: String, winnerName: String): Result<Unit> {
        val docPath = "match_rooms/$roomId"
        return try {
            requireUserId()
            db.collection("match_rooms").document(roomId)
                .update(
                    mapOf(
                        "status" to "FINISHED",
                        "winnerUid" to winnerUid.take(128),
                        "winnerName" to winnerName.take(30),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun postRoomEvent(
        roomId: String,
        memberUids: List<String>,
        eventType: String,
        actorName: String,
        targetName: String,
        x: Float,
        y: Float,
        damage: Int = 0,
    ): Result<Unit> {
        var docPath = "match_rooms/$roomId/events"
        return try {
            val uid = requireUserId()
            if (uid !in memberUids) return Result.success(Unit)
            val eventRef = db.collection("match_rooms").document(roomId).collection("events").document()
            docPath = eventRef.path
            eventRef.set(
                mapOf(
                    "userId" to uid,
                    "memberUids" to memberUids.take(8),
                    "eventType" to eventType,
                    "actorName" to actorName.take(30).ifBlank { "Striker" },
                    "targetName" to targetName.take(30),
                    "x" to x.toDouble().coerceIn(-50.0, 2900.0),
                    "y" to y.toDouble().coerceIn(-50.0, 2900.0),
                    "damage" to damage.coerceIn(0, 500).toLong(),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun handleFlowError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        uid: String,
    ): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    private fun sanitizeCallsign(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9_\\- ]"), "")
        return when {
            cleaned.length < 2 -> "Striker"
            cleaned.length > 24 -> cleaned.take(24)
            else -> cleaned
        }
    }

    private fun generateRoomCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return "BF" + (1..4).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }
}
