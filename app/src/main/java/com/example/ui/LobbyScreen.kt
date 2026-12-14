package com.example.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GameCatalog
import com.example.data.GameMode
import com.example.data.PlayerProfile
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BlazeOrange
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.TacticalEmerald

@Composable
fun LobbyScreen(
    profileState: UiState<PlayerProfile>,
    selectedMode: GameMode,
    openRoomsCount: Int,
    onSelectMode: (GameMode) -> Unit,
    onDeployMatch: () -> Unit,
    onOpenMultiplayer: () -> Unit,
    onOpenArsenal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (profileState) {
        is UiState.Loading -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = BlazeOrange)
                    Spacer(Modifier.height(12.dp))
                    Text("SYNCING OPERATOR PROFILE...", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        is UiState.Error -> {
            Box(modifier = modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Surface(
                    color = CrimsonAlert.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.border(1.dp, CrimsonAlert, RoundedCornerShape(16.dp)),
                ) {
                    Text(
                        text = profileState.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = CrimsonAlert,
                        modifier = Modifier.padding(18.dp),
                    )
                }
            }
        }
        is UiState.Success -> {
            val profile = profileState.data
            val operator = GameCatalog.operatorById(profile.operatorId)
            val primaryWeapon = GameCatalog.weaponById(profile.primaryWeaponId)
            val secondaryWeapon = GameCatalog.weaponById(profile.secondaryWeaponId)
            val tierName = GameCatalog.rankTierName(profile.rankPoints.toInt())

            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // 1. Hero Drop-Zone Banner + Operator Profile Card
                item {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .height(216.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp)),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_lobby_hero),
                            contentDescription = "Bermuda Drop Zone Banner",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0xFF0A0E17).copy(alpha = 0.2f),
                                            Color(0xFF0A0E17).copy(alpha = 0.92f),
                                        )
                                    )
                                )
                        )

                        // Top rank & coins pills
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                                .align(Alignment.TopCenter),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                color = Color(0xFF0A0E17).copy(alpha = 0.82f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.border(1.dp, AmberGold.copy(alpha = 0.7f), RoundedCornerShape(10.dp)),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Icon(
                                        Icons.Default.EmojiEvents,
                                        contentDescription = "Rank tier",
                                        tint = AmberGold,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "${tierName.uppercase()} • ${profile.rankPoints} RP",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AmberGold,
                                    )
                                }
                            }

                            Surface(
                                color = Color(0xFF0A0E17).copy(alpha = 0.82f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.border(1.dp, ElectricCyan.copy(alpha = 0.6f), RoundedCornerShape(10.dp)),
                            ) {
                                Text(
                                    text = "${profile.coins} CREDITS",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ElectricCyan,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }

                        // Bottom Operator Identity & Stats
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .padding(14.dp),
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_operator_vanguard),
                                contentDescription = "Operator avatar",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .border(2.dp, Color(operator.accentColorHex), RoundedCornerShape(16.dp)),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.callsign.uppercase(),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${operator.codename} (${operator.name}) • ${operator.perkTitle}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(operator.accentColorHex),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        text = "BOOYAHS: ${profile.wins}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AmberGold,
                                    )
                                    Text(
                                        text = "KILLS: ${profile.kills}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan,
                                    )
                                    Text(
                                        text = "MATCHES: ${profile.matchesPlayed}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Equipped Loadout Quick Strip
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                            .clickable(onClick = onOpenArsenal)
                            .testTag("lobby_loadout_card"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(14.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "EQUIPPED LOADOUT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${primaryWeapon.name}  +  ${secondaryWeapon.name}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Tap to customize weapons & operator skill",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = "Customize arsenal",
                                tint = BlazeOrange,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                }

                // 3. Game Mode Selection
                item {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "SELECT COMBAT MODE",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        GameMode.entries.forEach { mode ->
                            val isSelected = mode == selectedMode
                            val accent = if (mode == GameMode.BATTLE_ROYALE) BlazeOrange else ElectricCyan
                            Surface(
                                color = if (isSelected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) accent else MaterialTheme.colorScheme.outline,
                                        shape = RoundedCornerShape(16.dp),
                                    )
                                    .clickable { onSelectMode(mode) }
                                    .testTag("mode_card_${mode.id.lowercase()}"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(16.dp),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(accent.copy(alpha = 0.18f)),
                                    ) {
                                        Icon(
                                            imageVector = if (mode == GameMode.BATTLE_ROYALE) {
                                                Icons.Default.LocalFireDepartment
                                            } else {
                                                Icons.Default.SportsEsports
                                            },
                                            contentDescription = mode.title,
                                            tint = accent,
                                        )
                                    }
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mode.title.uppercase(),
                                            style = MaterialTheme.typography.titleLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = mode.subtitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (isSelected) {
                                        Surface(
                                            color = accent,
                                            shape = RoundedCornerShape(8.dp),
                                        ) {
                                            Text(
                                                text = "READY",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Primary Launch Actions (Solo/Bot Drop + Real-Time Multiplayer)
                item {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onDeployMatch,
                            colors = ButtonDefaults.buttonColors(containerColor = BlazeOrange),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                                .testTag("deploy_match_button"),
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "DEPLOY TO ${selectedMode.title.uppercase()}",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                            )
                        }

                        OutlinedButton(
                            onClick = onOpenMultiplayer,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("open_multiplayer_button"),
                        ) {
                            Icon(Icons.Default.Groups, contentDescription = null, tint = ElectricCyan)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (openRoomsCount > 0) {
                                    "MULTIPLAYER SQUAD LOBBY ($openRoomsCount OPEN)"
                                } else {
                                    "CREATE / JOIN MULTIPLAYER ROOM"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = ElectricCyan,
                            )
                        }

                        Spacer(Modifier.height(4.dp))
                    }
                }

                // 5. Interactive Combat Mission Workflow
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                            .testTag("combat_workflow_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "COMBAT MISSION WORKFLOW",
                                style = MaterialTheme.typography.labelLarge,
                                color = AmberGold,
                            )
                            WorkflowStepRow(
                                stepNumber = "01",
                                title = "Equip Arsenal & Operator",
                                subtitle = "Pick primary/secondary firearms and active perk",
                                accent = BlazeOrange,
                                onClick = onOpenArsenal,
                            )
                            WorkflowStepRow(
                                stepNumber = "02",
                                title = "Form Squad or Solo Drop",
                                subtitle = "Host/join a room code or launch solo Battle Royale",
                                accent = ElectricCyan,
                                onClick = onOpenMultiplayer,
                            )
                            WorkflowStepRow(
                                stepNumber = "03",
                                title = "Loot, Shield & Reposition",
                                subtitle = "Collect air-drop weapons, deploy Gloo Walls, use Medkits",
                                accent = TacticalEmerald,
                                onClick = onDeployMatch,
                            )
                            WorkflowStepRow(
                                stepNumber = "04",
                                title = "Outlast Storm for Booyah!",
                                subtitle = "Eliminate rivals inside the safe zone to earn Rank Points",
                                accent = AmberGold,
                                onClick = onDeployMatch,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun WorkflowStepRow(
    stepNumber: String,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.18f))
                .border(1.dp, accent.copy(alpha = 0.7f), CircleShape),
        ) {
            Text(stepNumber, style = MaterialTheme.typography.labelMedium, color = accent)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
