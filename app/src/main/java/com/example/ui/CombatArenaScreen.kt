package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.GameCatalog
import com.example.data.GameMode
import com.example.data.MatchRoom
import com.example.data.PlayerProfile
import com.example.data.RoomEvent
import com.example.data.RoomPlayerState
import com.example.game.CombatEngine
import com.example.game.CombatHudState
import com.example.game.LootType
import com.example.game.MatchResultSummary
import com.example.game.PLAYER_RADIUS
import com.example.game.WORLD_SIZE
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BlazeOrange
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.TacticalEmerald
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun CombatArenaScreen(
    mode: GameMode,
    profile: PlayerProfile,
    currentUserId: String,
    activeRoom: MatchRoom? = null,
    roomEvents: List<RoomEvent> = emptyList(),
    onSyncPlayerState: (RoomPlayerState) -> Unit = {},
    onSyncZone: (Double, Int) -> Unit = { _, _ -> },
    onPostRoomEvent: (String, String, String, Float, Float, Int) -> Unit = { _, _, _, _, _, _ -> },
    onFinishRoomMatch: (String, String) -> Unit = { _, _ -> },
    onMatchCompleted: (MatchResultSummary) -> Unit,
    onExitMatch: () -> Unit,
) {
    val isMultiplayer = activeRoom != null
    val engine = remember(mode, currentUserId, activeRoom?.id) {
        CombatEngine(
            mode = mode,
            profile = profile,
            localUid = currentUserId,
            isMultiplayer = isMultiplayer,
            roomId = activeRoom?.id,
            initialRemotePlayers = activeRoom?.parsedPlayers().orEmpty(),
        )
    }

    var hudState by remember {
        mutableStateOf(
            engine.step(0.016f, System.currentTimeMillis())
        )
    }
    var frameTick by remember { mutableLongStateOf(0L) }
    var recordedMatchResult by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }

    BackHandler {
        if (hudState.matchSummary != null) {
            onExitMatch()
        } else {
            showExitConfirm = true
        }
    }

    // Apply incoming remote players & zone state
    LaunchedEffect(activeRoom) {
        if (activeRoom != null) {
            engine.syncRemotePlayers(activeRoom.parsedPlayers())
            if (activeRoom.hostId != currentUserId) {
                engine.applyRemoteZone(activeRoom.zoneRadius, activeRoom.zonePhase.toInt())
            }
        }
    }

    // Main 60fps simulation loop + periodic Firestore multiplayer sync
    LaunchedEffect(engine) {
        var lastNanos = withFrameNanos { it }
        var lastMultiplayerSyncMs = 0L
        while (true) {
            val nowNanos = withFrameNanos { it }
            val dtSec = ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            lastNanos = nowNanos
            val nowMs = System.currentTimeMillis()
            val nextHud = engine.step(dtSec, nowMs)
            hudState = nextHud
            frameTick = nowNanos

            // Multiplayer sync throttle (~450ms)
            if (isMultiplayer && nowMs - lastMultiplayerSyncMs >= 450L) {
                lastMultiplayerSyncMs = nowMs
                val lp = engine.localPlayer
                onSyncPlayerState(
                    RoomPlayerState(
                        uid = currentUserId,
                        callsign = lp.name,
                        operatorId = lp.operatorId,
                        weaponId = lp.weaponId,
                        ready = true,
                        alive = lp.alive,
                        hp = lp.hp,
                        armor = lp.armor,
                        kills = lp.kills,
                        x = lp.x,
                        y = lp.y,
                        aimAngle = lp.aimAngle,
                        team = lp.team,
                    )
                )
                if (activeRoom?.hostId == currentUserId) {
                    val phaseInt = nextHud.phaseLabel.removePrefix("ZONE ").toIntOrNull() ?: 1
                    onSyncZone(engine.zoneRadius.toDouble(), phaseInt)
                }
                engine.consumePendingEvents().forEach { ev ->
                    onPostRoomEvent(ev.type, ev.actor, ev.target, ev.x, ev.y, ev.damage)
                }
            }

            val summary = nextHud.matchSummary
            if (summary != null && !recordedMatchResult) {
                recordedMatchResult = true
                onMatchCompleted(summary)
                if (isMultiplayer && summary.booyah) {
                    onFinishRoomMatch(currentUserId, profile.callsign)
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // 1. Tactical 60fps World Canvas
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("combat_arena_canvas")
        ) {
            // Read frameTick to drive redraws every frame
            val tick = frameTick
            val shakeX = if (engine.screenShake > 0.2f) (Random.nextFloat() - 0.5f) * engine.screenShake else 0f
            val shakeY = if (engine.screenShake > 0.2f) (Random.nextFloat() - 0.5f) * engine.screenShake else 0f
            val camX = engine.cameraX + shakeX
            val camY = engine.cameraY + shakeY
            val scale = min(size.width, size.height) / 560f
            val offsetX = size.width / 2f - camX * scale
            val offsetY = size.height / 2f - camY * scale

            drawArenaWorld(engine, hudState, scale, offsetX, offsetY, tick)
        }

        // Storm outer danger edge pulse
        if (hudState.isOutsideZone && hudState.matchSummary == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(6.dp, CrimsonAlert.copy(alpha = 0.65f))
            )
        }

        // 2. HUD Overlay respecting Notch & System Navigation Insets
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // Top Bar: Status & Kill Feed (left) + Minimap (right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { showExitConfirm = true },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                .testTag("exit_match_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                                contentDescription = "Leave match",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        HudStatPill(label = "ALIVE", value = "${hudState.aliveCount}/${hudState.totalCount}", accent = ElectricCyan)
                        HudStatPill(label = "KILLS", value = "${hudState.playerKills}", accent = BlazeOrange)
                        HudStatPill(
                            label = hudState.phaseLabel,
                            value = "${hudState.zoneCountdownSec}s",
                            accent = if (hudState.isOutsideZone) CrimsonAlert else AmberGold,
                        )
                    }

                    // Live Kill Feed (Local + Remote Events)
                    val combinedFeed = remember(hudState.killFeed, roomEvents) {
                        val localFeed = hudState.killFeed.map { "${it.killer} ▸ ${it.victim}" }
                        val remoteFeed = roomEvents
                            .filter { it.eventType == "ELIMINATION" }
                            .take(2)
                            .map { "${it.actorName} ▸ ${it.targetName}" }
                        (localFeed + remoteFeed).distinct().takeLast(3)
                    }
                    combinedFeed.forEach { line ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = line,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                // Top-Right Tactical Minimap
                TacticalMinimap(
                    engine = engine,
                    frameTick = frameTick,
                    modifier = Modifier
                        .size(104.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
                        .border(1.5.dp, ElectricCyan.copy(alpha = 0.55f), RoundedCornerShape(14.dp)),
                )
            }

            // Center Announcement Banner (Drop zone, Zone shrinking, Elimination)
            hudState.bannerMessage?.let { msg ->
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 64.dp)
                        .border(1.dp, BlazeOrange.copy(alpha = 0.75f), RoundedCornerShape(12.dp)),
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelLarge,
                        color = AmberGold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }

            // Bottom Control Deck (Joysticks + Tactical Abilities + Weapon/HP HUD)
            if (hudState.matchSummary == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                ) {
                    // Left: Movement Virtual Joystick
                    VirtualJoystick(
                        label = "MOVE",
                        accentColor = ElectricCyan,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 6.dp, bottom = 8.dp)
                            .testTag("move_joystick"),
                        onVectorChange = { dx, dy, _ ->
                            engine.moveX = dx
                            engine.moveY = dy
                        },
                    )

                    // Center: HP / Armor / Weapon Card
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 4.dp),
                    ) {
                        if (hudState.isHealing || hudState.isReloading) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        text = if (hudState.isHealing) "MEDKIT..." else "RELOADING...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (hudState.isHealing) TacticalEmerald else AmberGold,
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    LinearProgressIndicator(
                                        progress = { if (hudState.isHealing) hudState.healProgress else hudState.reloadProgress },
                                        modifier = Modifier.width(108.dp).height(4.dp).clip(CircleShape),
                                        color = if (hudState.isHealing) TacticalEmerald else AmberGold,
                                    )
                                }
                            }
                        }

                        // Weapon Switcher Card
                        val activeWeapon = if (hudState.activeSlot == 0) hudState.primaryWeapon else hudState.secondaryWeapon
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .border(1.dp, Color(activeWeapon.tierColorHex).copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                                .clickable { engine.swapWeapon() }
                                .testTag("swap_weapon_button"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SwapHoriz,
                                    contentDescription = "Swap weapon",
                                    tint = Color(activeWeapon.tierColorHex),
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = activeWeapon.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${hudState.magAmmo} / ${hudState.reserveAmmo}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AmberGold,
                                    )
                                }
                            }
                        }

                        // Armor + HP Bars
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Column(
                                modifier = Modifier
                                    .width(156.dp)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (hudState.playerArmor > 0) {
                                    LinearProgressIndicator(
                                        progress = { (hudState.playerArmor / 150f).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                                        color = ElectricCyan,
                                        trackColor = MaterialTheme.colorScheme.outlineVariant,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "HP ${hudState.playerHp}/${hudState.playerMaxHp}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (hudState.playerHp < 60) CrimsonAlert else TacticalEmerald,
                                    )
                                    Text(
                                        text = "ARM ${hudState.playerArmor}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (hudState.playerHp.toFloat() / hudState.playerMaxHp).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                                    color = if (hudState.playerHp < 60) CrimsonAlert else TacticalEmerald,
                                    trackColor = MaterialTheme.colorScheme.outlineVariant,
                                )
                            }
                        }
                    }

                    // Right: Tactical Ability Ring + Aim & Fire Pad
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 6.dp, bottom = 8.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TacticalActionButton(
                                icon = Icons.Default.LocalHospital,
                                label = "${hudState.medkits}",
                                accent = TacticalEmerald,
                                enabled = hudState.medkits > 0 && !hudState.isHealing,
                                testTag = "medkit_button",
                                onClick = { engine.startMedkit(System.currentTimeMillis()) },
                            )
                            TacticalActionButton(
                                icon = Icons.Default.Shield,
                                label = "${hudState.glooWalls}",
                                accent = ElectricCyan,
                                enabled = hudState.glooWalls > 0,
                                testTag = "gloo_wall_button",
                                onClick = { engine.deployGlooWall(System.currentTimeMillis()) },
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                TacticalActionButton(
                                    icon = Icons.Default.Refresh,
                                    label = "RLD",
                                    accent = AmberGold,
                                    enabled = !hudState.isReloading,
                                    testTag = "reload_button",
                                    onClick = { engine.startReload(System.currentTimeMillis()) },
                                )
                                TacticalActionButton(
                                    icon = Icons.Default.Bolt,
                                    label = "DASH",
                                    accent = BlazeOrange,
                                    enabled = hudState.dashCooldownProgress >= 0.99f,
                                    progress = hudState.dashCooldownProgress,
                                    testTag = "dash_button",
                                    onClick = { engine.triggerDash(System.currentTimeMillis()) },
                                )
                            }

                            // Aim & Fire Dual-Function Pad
                            FireAimPad(
                                modifier = Modifier.testTag("fire_aim_pad"),
                                onAimFire = { ax, ay, firing ->
                                    engine.aimX = ax
                                    engine.aimY = ay
                                    engine.isFiringInput = firing
                                },
                            )
                        }
                    }
                }
            }
        }

        // 3. Match End Overlay (BOOYAH! or Eliminated)
        hudState.matchSummary?.let { summary ->
            MatchSummaryOverlay(
                summary = summary,
                onReturnToLobby = onExitMatch,
            )
        }

        // 4. Exit Confirmation Overlay
        if (showExitConfirm && hudState.matchSummary == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .padding(24.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp)),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(22.dp),
                    ) {
                        Text("RETREAT FROM DROP ZONE?", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Leaving now forfeits match progress and rank points.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(18.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(
                                onClick = { showExitConfirm = false },
                                modifier = Modifier.height(48.dp),
                            ) {
                                Text("STAY IN MATCH")
                            }
                            Button(
                                onClick = onExitMatch,
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                                modifier = Modifier.height(48.dp).testTag("confirm_exit_match_button"),
                            ) {
                                Text("LEAVE")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawArenaWorld(
    engine: CombatEngine,
    hud: CombatHudState,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    @Suppress("UNUSED_PARAMETER") frameTick: Long,
) {
    fun sx(wx: Float) = wx * scale + offsetX
    fun sy(wy: Float) = wy * scale + offsetY

    // Terrain base
    drawRect(
        color = Color(0xFF141D2B),
        topLeft = Offset(sx(0f), sy(0f)),
        size = Size(WORLD_SIZE * scale, WORLD_SIZE * scale),
    )

    // Tactical grid lines
    val gridStep = 150f
    var g = 0f
    while (g <= WORLD_SIZE) {
        drawLine(
            color = Color(0xFF1C273A),
            start = Offset(sx(g), sy(0f)),
            end = Offset(sx(g), sy(WORLD_SIZE)),
            strokeWidth = 1.2f,
        )
        drawLine(
            color = Color(0xFF1C273A),
            start = Offset(sx(0f), sy(g)),
            end = Offset(sx(WORLD_SIZE), sy(g)),
            strokeWidth = 1.2f,
        )
        g += gridStep
    }

    // Road cross lanes
    drawRect(
        color = Color(0xFF1B2434),
        topLeft = Offset(sx(845f), sy(0f)),
        size = Size(110f * scale, WORLD_SIZE * scale),
    )
    drawRect(
        color = Color(0xFF1B2434),
        topLeft = Offset(sx(0f), sy(845f)),
        size = Size(WORLD_SIZE * scale, 110f * scale),
    )

    // Bushes (Stealth foliage)
    engine.bushes.forEach { b ->
        drawCircle(
            color = Color(0xFF164A37).copy(alpha = 0.72f),
            radius = (b.width / 2f) * scale,
            center = Offset(sx(b.x + b.width / 2f), sy(b.y + b.height / 2f)),
        )
    }

    // Loot drops
    engine.lootDrops.forEach { drop ->
        val c = when (drop.type) {
            LootType.WEAPON -> if (drop.isSupplyDrop) AmberGold else BlazeOrange
            LootType.MEDKIT -> TacticalEmerald
            LootType.ARMOR -> ElectricCyan
            LootType.GLOO_WALL -> Color(0xFF40C4FF)
            LootType.AMMO -> Color(0xFFFFD54F)
        }
        val radius = if (drop.isSupplyDrop) 16f * scale else 10f * scale
        drawCircle(
            color = c.copy(alpha = 0.25f),
            radius = radius * 1.55f,
            center = Offset(sx(drop.x), sy(drop.y)),
        )
        drawRect(
            color = c,
            topLeft = Offset(sx(drop.x) - radius * 0.7f, sy(drop.y) - radius * 0.7f),
            size = Size(radius * 1.4f, radius * 1.4f),
        )
    }

    // Solid Obstacles / Buildings
    engine.obstacles.forEach { o ->
        drawRoundRect(
            color = Color(0xFF28344B),
            topLeft = Offset(sx(o.x), sy(o.y)),
            size = Size(o.width * scale, o.height * scale),
            cornerRadius = CornerRadius(6f * scale, 6f * scale),
        )
        drawRoundRect(
            color = Color(0xFF3E4E6D),
            topLeft = Offset(sx(o.x), sy(o.y)),
            size = Size(o.width * scale, o.height * scale),
            cornerRadius = CornerRadius(6f * scale, 6f * scale),
            style = Stroke(width = 2f),
        )
    }

    // Explosive Barrels
    engine.barrels.filter { !it.exploded }.forEach { bar ->
        drawCircle(
            color = CrimsonAlert,
            radius = 15f * scale,
            center = Offset(sx(bar.x), sy(bar.y)),
        )
        drawCircle(
            color = AmberGold,
            radius = 6f * scale,
            center = Offset(sx(bar.x), sy(bar.y)),
        )
    }

    // Gloo Walls (Curved tactical cyan energy barriers)
    engine.glooWalls.forEach { gw ->
        val alpha = (gw.hp.toFloat() / gw.maxHp).coerceIn(0.35f, 1f)
        rotate(degrees = Math.toDegrees(gw.angle.toDouble()).toFloat() + 90f, pivot = Offset(sx(gw.x), sy(gw.y))) {
            drawRoundRect(
                color = ElectricCyan.copy(alpha = 0.35f * alpha),
                topLeft = Offset(sx(gw.x) - 34f * scale, sy(gw.y) - 9f * scale),
                size = Size(68f * scale, 18f * scale),
                cornerRadius = CornerRadius(8f * scale, 8f * scale),
            )
            drawRoundRect(
                color = ElectricCyan.copy(alpha = alpha),
                topLeft = Offset(sx(gw.x) - 34f * scale, sy(gw.y) - 9f * scale),
                size = Size(68f * scale, 18f * scale),
                cornerRadius = CornerRadius(8f * scale, 8f * scale),
                style = Stroke(width = 3f),
            )
        }
    }

    // Bullets & Tracers
    engine.bullets.forEach { b ->
        val c = Color(b.colorHex)
        val tailX = b.x - b.vx * 0.018f
        val tailY = b.y - b.vy * 0.018f
        drawLine(
            color = c,
            start = Offset(sx(tailX), sy(tailY)),
            end = Offset(sx(b.x), sy(b.y)),
            strokeWidth = if (b.isCrit) 5f else 3.2f,
            cap = StrokeCap.Round,
        )
    }

    // Combatants
    val localTeam = engine.localPlayer.team
    engine.combatants.filter { it.alive }.forEach { c ->
        val cx = sx(c.x)
        val cy = sy(c.y)
        val bodyColor = when {
            c.isLocalPlayer -> BlazeOrange
            c.isHumanRemote && (hud.mode != GameMode.CLASH_SQUAD || c.team != localTeam) -> Color(0xFFFF4081)
            hud.mode == GameMode.CLASH_SQUAD && c.team == localTeam -> ElectricCyan
            else -> CrimsonAlert
        }

        // Parachute shadow if dropping
        if (c.isLocalPlayer && hud.isParachuting) {
            val chuteScale = 1f + (1f - hud.parachuteProgress) * 1.4f
            drawCircle(
                color = Color.Black.copy(alpha = 0.35f),
                radius = PLAYER_RADIUS * scale * 0.9f,
                center = Offset(cx + 16f * (1f - hud.parachuteProgress), cy + 20f * (1f - hud.parachuteProgress)),
            )
            drawCircle(
                color = BlazeOrange.copy(alpha = 0.45f),
                radius = PLAYER_RADIUS * scale * chuteScale * 1.6f,
                center = Offset(cx, cy),
                style = Stroke(width = 3f),
            )
        }

        // Direction aim cone for local player
        if (c.isLocalPlayer) {
            val coneLen = 58f * scale
            drawLine(
                color = ElectricCyan.copy(alpha = 0.45f),
                start = Offset(cx, cy),
                end = Offset(cx + cos(c.aimAngle) * coneLen, cy + sin(c.aimAngle) * coneLen),
                strokeWidth = 2f,
            )
        }

        // Gun barrel
        val barrelLen = (PLAYER_RADIUS + 11f) * scale
        drawLine(
            color = Color(0xFFCFD8DC),
            start = Offset(cx, cy),
            end = Offset(cx + cos(c.aimAngle) * barrelLen, cy + sin(c.aimAngle) * barrelLen),
            strokeWidth = 5f * scale,
            cap = StrokeCap.Round,
        )

        // Character body
        drawCircle(
            color = bodyColor,
            radius = PLAYER_RADIUS * scale,
            center = Offset(cx, cy),
        )
        drawCircle(
            color = Color.White,
            radius = PLAYER_RADIUS * scale,
            center = Offset(cx, cy),
            style = Stroke(width = if (c.isLocalPlayer) 3f else 1.8f),
        )

        // Mini HP bar above non-local combatants
        if (!c.isLocalPlayer) {
            val barW = 34f * scale
            val pct = (c.hp.toFloat() / c.maxHp).coerceIn(0f, 1f)
            drawRect(
                color = Color.Black.copy(alpha = 0.65f),
                topLeft = Offset(cx - barW / 2f, cy - PLAYER_RADIUS * scale - 10f * scale),
                size = Size(barW, 4.5f * scale),
            )
            drawRect(
                color = if (hud.mode == GameMode.CLASH_SQUAD && c.team == localTeam) ElectricCyan else CrimsonAlert,
                topLeft = Offset(cx - barW / 2f, cy - PLAYER_RADIUS * scale - 10f * scale),
                size = Size(barW * pct, 4.5f * scale),
            )
        }
    }

    // Particles
    engine.particles.forEach { pt ->
        val alpha = (pt.lifeMs.toFloat() / pt.maxLifeMs).coerceIn(0f, 1f)
        drawCircle(
            color = Color(pt.colorHex).copy(alpha = alpha),
            radius = pt.radius * scale,
            center = Offset(sx(pt.x), sy(pt.y)),
        )
    }

    // Safe Zone Circle (White/Cyan target + Red Storm Wall)
    drawCircle(
        color = Color.White.copy(alpha = 0.7f),
        radius = engine.targetZoneRadius * scale,
        center = Offset(sx(engine.zoneCenterX), sy(engine.zoneCenterY)),
        style = Stroke(width = 2f),
    )
    drawCircle(
        color = CrimsonAlert.copy(alpha = 0.85f),
        radius = engine.zoneRadius * scale,
        center = Offset(sx(engine.zoneCenterX), sy(engine.zoneCenterY)),
        style = Stroke(width = 4f),
    )
}

@Composable
private fun TacticalMinimap(
    engine: CombatEngine,
    @Suppress("UNUSED_PARAMETER") frameTick: Long,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val s = size.width / WORLD_SIZE
        engine.obstacles.forEach { o ->
            drawRect(
                color = Color(0xFF455A7D),
                topLeft = Offset(o.x * s, o.y * s),
                size = Size(o.width * s, o.height * s),
            )
        }
        // Safe zone ring
        drawCircle(
            color = CrimsonAlert,
            radius = engine.zoneRadius * s,
            center = Offset(engine.zoneCenterX * s, engine.zoneCenterY * s),
            style = Stroke(width = 1.5f),
        )
        // Supply drops
        engine.lootDrops.filter { it.isSupplyDrop }.forEach { d ->
            drawCircle(color = AmberGold, radius = 3.5f, center = Offset(d.x * s, d.y * s))
        }
        // Remote human combatants & teammates
        val localTeam = engine.localPlayer.team
        engine.combatants.filter { it.alive && !it.isLocalPlayer && (it.isHumanRemote || (engine.mode == GameMode.CLASH_SQUAD && it.team == localTeam)) }
            .forEach { c ->
                val dotColor = if (engine.mode == GameMode.CLASH_SQUAD && c.team == localTeam) ElectricCyan else CrimsonAlert
                drawCircle(color = dotColor, radius = 3f, center = Offset(c.x * s, c.y * s))
            }
        // Local player
        val lp = engine.localPlayer
        drawCircle(color = BlazeOrange, radius = 4f, center = Offset(lp.x * s, lp.y * s))
    }
}

@Composable
private fun HudStatPill(label: String, value: String, accent: Color) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = accent)
            Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun TacticalActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color,
    enabled: Boolean,
    progress: Float = 1f,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = if (enabled) 0.9f else 0.5f),
        modifier = Modifier
            .size(52.dp)
            .border(1.5.dp, accent.copy(alpha = if (enabled) 0.9f else 0.3f), CircleShape)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (progress < 0.99f) {
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxSize().padding(3.dp),
                    color = accent,
                    strokeWidth = 2.dp,
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (enabled) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun VirtualJoystick(
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onVectorChange: (Float, Float, Boolean) -> Unit,
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    val maxRadiusPx = 95f

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(116.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.52f))
            .border(2.dp, accentColor.copy(alpha = 0.45f), CircleShape)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { },
                    onDragEnd = {
                        knobOffset = Offset.Zero
                        onVectorChange(0f, 0f, false)
                    },
                    onDragCancel = {
                        knobOffset = Offset.Zero
                        onVectorChange(0f, 0f, false)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val raw = knobOffset + dragAmount
                        val dist = hypot(raw.x, raw.y)
                        val clamped = if (dist > maxRadiusPx) {
                            Offset(raw.x / dist * maxRadiusPx, raw.y / dist * maxRadiusPx)
                        } else raw
                        knobOffset = clamped
                        onVectorChange(clamped.x / maxRadiusPx, clamped.y / maxRadiusPx, true)
                    },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                color = accentColor.copy(alpha = 0.25f),
                radius = 18.dp.toPx(),
                center = center + knobOffset,
            )
            drawCircle(
                color = accentColor,
                radius = 14.dp.toPx(),
                center = center + knobOffset,
            )
        }
        if (knobOffset == Offset.Zero) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = accentColor.copy(alpha = 0.7f),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
            )
        }
    }
}

@Composable
private fun FireAimPad(
    modifier: Modifier = Modifier,
    onAimFire: (Float, Float, Boolean) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var aimOffset by remember { mutableStateOf(Offset.Zero) }
    val maxRadiusPx = 78f

    LaunchedEffect(isPressed) {
        if (!isPressed && aimOffset == Offset.Zero) {
            onAimFire(0f, 0f, false)
        } else if (isPressed) {
            onAimFire(aimOffset.x / maxRadiusPx, aimOffset.y / maxRadiusPx, true)
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(92.dp)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(BlazeOrange, BlazeOrange.copy(alpha = 0.72f))
                )
            )
            .border(2.5.dp, AmberGold, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {},
            )
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = {
                        onAimFire(0f, 0f, true)
                    },
                    onDragEnd = {
                        aimOffset = Offset.Zero
                        onAimFire(0f, 0f, false)
                    },
                    onDragCancel = {
                        aimOffset = Offset.Zero
                        onAimFire(0f, 0f, false)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val raw = aimOffset + dragAmount
                        val dist = hypot(raw.x, raw.y)
                        val clamped = if (dist > maxRadiusPx) {
                            Offset(raw.x / dist * maxRadiusPx, raw.y / dist * maxRadiusPx)
                        } else raw
                        aimOffset = clamped
                        onAimFire(clamped.x / maxRadiusPx, clamped.y / maxRadiusPx, true)
                    },
                )
            },
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "FIRE",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            Text(
                text = "HOLD / AIM",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.85f),
            )
        }
    }
}

@Composable
private fun MatchSummaryOverlay(
    summary: MatchResultSummary,
    onReturnToLobby: () -> Unit,
) {
    val accent = if (summary.booyah) AmberGold else CrimsonAlert
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.78f)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth()
                .border(2.dp, accent, RoundedCornerShape(22.dp)),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp),
            ) {
                Text(
                    text = if (summary.booyah) "BOOYAH!" else "ELIMINATED",
                    style = MaterialTheme.typography.displayLarge,
                    color = accent,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Rank #${summary.placement} of ${summary.totalCombatants} • ${summary.mode.title}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    SummaryStatBlock("ELIMINATIONS", "${summary.kills}", BlazeOrange)
                    SummaryStatBlock("DAMAGE", "${summary.damageDealt}", ElectricCyan)
                    SummaryStatBlock("WEAPON", GameCatalog.weaponById(summary.weaponUsed).name.substringBefore(" "), AmberGold)
                }
                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = onReturnToLobby,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("match_summary_continue_button"),
                ) {
                    Text("RETURN TO LOBBY", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun SummaryStatBlock(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
