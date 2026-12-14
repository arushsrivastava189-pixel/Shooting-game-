package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BlitzFireRepository
import com.example.data.GameMode
import com.example.data.LeaderboardEntry
import com.example.data.MatchHistoryRecord
import com.example.data.MatchRoom
import com.example.data.PlayerProfile
import com.example.data.RoomEvent
import com.example.data.RoomPlayerState
import com.example.game.MatchResultSummary
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@OptIn(ExperimentalCoroutinesApi::class)
class BlitzFireViewModel(
    private val repository: BlitzFireRepository,
    private val currentUserId: String,
) : ViewModel() {

    private val _selectedMode = MutableStateFlow(GameMode.BATTLE_ROYALE)
    val selectedMode: StateFlow<GameMode> = _selectedMode.asStateFlow()

    private val _activeRoomId = MutableStateFlow<String?>(null)
    val activeRoomId: StateFlow<String?> = _activeRoomId.asStateFlow()

    private val _isInSoloMatch = MutableStateFlow(false)
    val isInSoloMatch: StateFlow<Boolean> = _isInSoloMatch.asStateFlow()

    private val _isInMultiplayerMatch = MutableStateFlow(false)
    val isInMultiplayerMatch: StateFlow<Boolean> = _isInMultiplayerMatch.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val profileState: StateFlow<UiState<PlayerProfile>> =
        repository.observePlayerProfile(currentUserId)
            .map<PlayerProfile?, UiState<PlayerProfile>> { profile ->
                if (profile != null) UiState.Success(profile) else UiState.Loading
            }
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing player profile", root)
                emit(UiState.Error(root.message ?: "Failed to load profile"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val leaderboardState: StateFlow<UiState<List<LeaderboardEntry>>> =
        repository.observeLeaderboard()
            .map<List<LeaderboardEntry>, UiState<List<LeaderboardEntry>>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing leaderboard", root)
                emit(UiState.Error(root.message ?: "Failed to load leaderboard"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val matchHistoryState: StateFlow<UiState<List<MatchHistoryRecord>>> =
        repository.observeMatchHistory(currentUserId)
            .map<List<MatchHistoryRecord>, UiState<List<MatchHistoryRecord>>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing match history", root)
                emit(UiState.Error(root.message ?: "Failed to load match history"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val openRoomsState: StateFlow<UiState<List<MatchRoom>>> =
        repository.observeOpenRooms()
            .map<List<MatchRoom>, UiState<List<MatchRoom>>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Error observing open rooms", root)
                emit(UiState.Error(root.message ?: "Failed to load rooms"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val activeRoomState: StateFlow<MatchRoom?> =
        _activeRoomId
            .flatMapLatest { roomId ->
                if (roomId.isNullOrBlank()) flowOf(null)
                else repository.observeRoom(roomId).catch { error ->
                    unwrapFirestoreError(error)
                    emit(null)
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = null,
            )

    val roomEventsState: StateFlow<List<RoomEvent>> =
        _activeRoomId
            .flatMapLatest { roomId ->
                if (roomId.isNullOrBlank()) flowOf(emptyList())
                else repository.observeRoomEvents(roomId).catch { error ->
                    unwrapFirestoreError(error)
                    emit(emptyList())
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList(),
            )

    init {
        viewModelScope.launch {
            val defaultName = Firebase.auth.currentUser?.displayName
                ?.substringBefore(" ")
                ?.takeIf { it.length >= 2 }
                ?: "Striker"
            repository.ensurePlayerProfile(defaultName)
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to initialize profile" }
        }
    }

    fun selectMode(mode: GameMode) {
        _selectedMode.value = mode
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun startSoloMatch() {
        _isInSoloMatch.value = true
    }

    fun exitCombatMatch() {
        _isInSoloMatch.value = false
        _isInMultiplayerMatch.value = false
    }

    fun saveLoadout(
        callsign: String,
        operatorId: String,
        primaryWeaponId: String,
        secondaryWeaponId: String,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateLoadout(callsign, operatorId, primaryWeaponId, secondaryWeaponId)
                .onSuccess { _statusMessage.value = "Loadout equipped and synced!" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Could not save loadout" }
            _isBusy.value = false
        }
    }

    fun createMultiplayerRoom(mode: GameMode, maxPlayers: Int) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.createMatchRoom(profile, mode, maxPlayers)
                .onSuccess { roomId ->
                    _activeRoomId.value = roomId
                    _statusMessage.value = "Squad room created!"
                }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to create room" }
            _isBusy.value = false
        }
    }

    fun joinMultiplayerRoom(roomId: String) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.joinMatchRoom(roomId, profile)
                .onSuccess { _activeRoomId.value = roomId }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to join room" }
            _isBusy.value = false
        }
    }

    fun joinRoomByCode(code: String) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.joinRoomByCode(code, profile)
                .onSuccess { roomId -> _activeRoomId.value = roomId }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Could not find room" }
            _isBusy.value = false
        }
    }

    fun leaveActiveRoom() {
        val roomId = _activeRoomId.value ?: return
        val room = activeRoomState.value
        _activeRoomId.value = null
        _isInMultiplayerMatch.value = false
        if (room != null) {
            viewModelScope.launch {
                repository.leaveMatchRoom(roomId, room)
            }
        }
    }

    fun toggleReadyInRoom() {
        val roomId = _activeRoomId.value ?: return
        val room = activeRoomState.value ?: return
        val myState = room.parsedPlayers().firstOrNull { it.uid == currentUserId } ?: return
        viewModelScope.launch {
            repository.updateMyRoomState(roomId, myState.copy(ready = !myState.ready))
        }
    }

    fun startMultiplayerMatch() {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.startRoomMatch(roomId)
                .onSuccess { _isInMultiplayerMatch.value = true }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to start match" }
            _isBusy.value = false
        }
    }

    fun enterStartedMultiplayerMatch() {
        _isInMultiplayerMatch.value = true
    }

    fun syncPlayerStateInRoom(state: RoomPlayerState) {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            repository.updateMyRoomState(roomId, state)
        }
    }

    fun syncZoneInRoom(radius: Double, phase: Int) {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            repository.syncRoomZone(roomId, radius, phase)
        }
    }

    fun postEventInRoom(
        eventType: String,
        actorName: String,
        targetName: String,
        x: Float,
        y: Float,
        damage: Int,
    ) {
        val room = activeRoomState.value ?: return
        viewModelScope.launch {
            repository.postRoomEvent(
                roomId = room.id,
                memberUids = room.memberUids,
                eventType = eventType,
                actorName = actorName,
                targetName = targetName,
                x = x,
                y = y,
                damage = damage,
            )
        }
    }

    fun finishMultiplayerRoom(winnerUid: String, winnerName: String) {
        val roomId = _activeRoomId.value ?: return
        viewModelScope.launch {
            repository.finishRoomMatch(roomId, winnerUid, winnerName)
        }
    }

    fun recordMatchCompleted(summary: MatchResultSummary) {
        viewModelScope.launch {
            val modeKey = when {
                summary.isMultiplayer && summary.mode == GameMode.CLASH_SQUAD -> "MULTIPLAYER_CLASH"
                summary.isMultiplayer -> "MULTIPLAYER_BR"
                else -> summary.mode.id
            }
            repository.recordMatchResult(
                mode = modeKey,
                placement = summary.placement,
                kills = summary.kills,
                damage = summary.damageDealt,
                booyah = summary.booyah,
                weaponUsed = summary.weaponUsed,
            ).onSuccess { pts ->
                _statusMessage.value = if (summary.booyah) {
                    "BOOYAH! +$pts Rank Points earned!"
                } else {
                    "Match logged! +$pts Rank Points"
                }
            }
        }
    }

    private fun unwrapFirestoreError(error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return firestoreError ?: error
    }

    private companion object {
        const val TAG = "BlitzFireVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
