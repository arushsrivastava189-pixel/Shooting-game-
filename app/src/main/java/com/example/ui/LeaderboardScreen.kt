package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.GameCatalog
import com.example.data.LeaderboardEntry
import com.example.data.MatchHistoryRecord
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BlazeOrange
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.TacticalEmerald

@Composable
fun LeaderboardScreen(
    currentUserId: String,
    leaderboardState: UiState<List<LeaderboardEntry>>,
    matchHistoryState: UiState<List<MatchHistoryRecord>>,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeTab by remember { mutableIntStateOf(0) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        leadingIcon = { Icon(Icons.Default.EmojiEvents, contentDescription = null) },
                        label = { Text("GLOBAL RANKS") },
                        modifier = Modifier.height(48.dp).testTag("tab_global_ranks"),
                    )
                    FilterChip(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
                        label = { Text("HISTORY") },
                        modifier = Modifier.height(48.dp).testTag("tab_match_history"),
                    )
                }

                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.height(48.dp).testTag("sign_out_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign out", tint = CrimsonAlert, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("LOG OUT", color = CrimsonAlert, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        if (activeTab == 0) {
            when (leaderboardState) {
                is UiState.Loading -> {
                    item { CircularProgressIndicator(color = AmberGold) }
                }
                is UiState.Error -> {
                    item { Text(leaderboardState.message, color = CrimsonAlert) }
                }
                is UiState.Success -> {
                    val entries = leaderboardState.data
                    if (entries.isEmpty()) {
                        item {
                            EmptySectionCard("No ranked combatants yet. Deploy into a match to claim #1!")
                        }
                    } else {
                        itemsIndexed(entries, key = { _, item -> item.userId }) { index, entry ->
                            val isSelf = entry.userId == currentUserId
                            val rankColor = when (index) {
                                0 -> AmberGold
                                1 -> ElectricCyan
                                2 -> BlazeOrange
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Surface(
                                color = if (isSelf) BlazeOrange.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .widthIn(max = 640.dp)
                                    .fillMaxWidth()
                                    .border(
                                        width = if (isSelf) 1.5.dp else 1.dp,
                                        color = if (isSelf) BlazeOrange else MaterialTheme.colorScheme.outline,
                                        shape = RoundedCornerShape(14.dp),
                                    ),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(14.dp),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(rankColor.copy(alpha = 0.18f)),
                                    ) {
                                        Text("#${index + 1}", style = MaterialTheme.typography.labelLarge, color = rankColor)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isSelf) "${entry.callsign} (YOU)" else entry.callsign,
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                        Text(
                                            text = "${GameCatalog.rankTierName(entry.rankPoints.toInt())} • ${entry.wins} Booyahs • ${entry.kills} Kills",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = "${entry.rankPoints} RP",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = AmberGold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            when (matchHistoryState) {
                is UiState.Loading -> {
                    item { CircularProgressIndicator(color = ElectricCyan) }
                }
                is UiState.Error -> {
                    item { Text(matchHistoryState.message, color = CrimsonAlert) }
                }
                is UiState.Success -> {
                    val records = matchHistoryState.data
                    if (records.isEmpty()) {
                        item {
                            EmptySectionCard("No combat logs recorded yet. Drop in and finish a match!")
                        }
                    } else {
                        items(records, key = { it.id }) { rec ->
                            val accent = if (rec.booyah) AmberGold else ElectricCyan
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .widthIn(max = 640.dp)
                                    .fillMaxWidth()
                                    .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.padding(14.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (rec.booyah) "BOOYAH! • #1" else "RANK #${rec.placement}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (rec.booyah) AmberGold else MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = "${rec.mode.replace("_", " ")} • ${GameCatalog.weaponById(rec.weaponUsed).name}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("${rec.kills} KILLS • ${rec.damage} DMG", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                                        Text("+${rec.rankPointsEarned} RP", style = MaterialTheme.typography.labelSmall, color = TacticalEmerald)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptySectionCard(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(22.dp),
        )
    }
}
