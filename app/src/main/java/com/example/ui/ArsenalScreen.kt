package com.example.ui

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.GameCatalog
import com.example.data.PlayerProfile
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BlazeOrange
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.TacticalEmerald

@Composable
fun ArsenalScreen(
    profileState: UiState<PlayerProfile>,
    isBusy: Boolean,
    onSaveLoadout: (String, String, String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (profileState) {
        is UiState.Loading -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = BlazeOrange)
            }
        }
        is UiState.Error -> {
            Box(modifier = modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(profileState.message, color = MaterialTheme.colorScheme.error)
            }
        }
        is UiState.Success -> {
            val profile = profileState.data
            var callsign by remember(profile.id) { mutableStateOf(profile.callsign) }
            var selectedOperatorId by remember(profile.id) { mutableStateOf(profile.operatorId) }
            var primaryWeaponId by remember(profile.id) { mutableStateOf(profile.primaryWeaponId) }
            var secondaryWeaponId by remember(profile.id) { mutableStateOf(profile.secondaryWeaponId) }
            var selectingSlot by remember { mutableStateOf(0) }

            LaunchedEffect(profile.operatorId, profile.primaryWeaponId, profile.secondaryWeaponId, profile.callsign) {
                callsign = profile.callsign
                selectedOperatorId = profile.operatorId
                primaryWeaponId = profile.primaryWeaponId
                secondaryWeaponId = profile.secondaryWeaponId
            }

            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // 1. Callsign + Save Button
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp)),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Person, contentDescription = null, tint = ElectricCyan)
                                Spacer(Modifier.width(8.dp))
                                Text("OPERATOR CALLSIGN", style = MaterialTheme.typography.titleLarge)
                            }
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = callsign,
                                onValueChange = { if (it.length <= 24) callsign = it },
                                singleLine = true,
                                label = { Text("Callsign (2-24 chars)") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("callsign_input"),
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    onSaveLoadout(callsign, selectedOperatorId, primaryWeaponId, secondaryWeaponId)
                                },
                                enabled = !isBusy && callsign.trim().length >= 2,
                                colors = ButtonDefaults.buttonColors(containerColor = BlazeOrange),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("save_loadout_button"),
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, tint = Color.White)
                                Spacer(Modifier.width(8.dp))
                                Text("EQUIP & SAVE LOADOUT", style = MaterialTheme.typography.labelLarge, color = Color.White)
                            }
                        }
                    }
                }

                // 2. Tactical Operators
                item {
                    Column(
                        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "OPERATOR & ACTIVE SKILL",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        GameCatalog.operators.forEach { op ->
                            val selected = op.id == selectedOperatorId
                            val accent = Color(op.accentColorHex)
                            Surface(
                                color = if (selected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) accent else MaterialTheme.colorScheme.outline,
                                        shape = RoundedCornerShape(16.dp),
                                    )
                                    .clickable { selectedOperatorId = op.id }
                                    .testTag("operator_card_${op.id}"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(14.dp),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(accent.copy(alpha = 0.2f)),
                                    ) {
                                        Icon(Icons.Default.Shield, contentDescription = op.name, tint = accent)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${op.codename} • ${op.name}", style = MaterialTheme.typography.titleMedium)
                                        Text("${op.perkTitle}: ${op.perkDescription}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (selected) {
                                        Icon(Icons.Default.Check, contentDescription = "Selected", tint = accent)
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Primary & Secondary Weapon Slot Selector
                item {
                    Column(
                        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "WEAPON ARMORY",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            SlotSelectorPill(
                                title = "PRIMARY SLOT",
                                weaponName = GameCatalog.weaponById(primaryWeaponId).name,
                                selected = selectingSlot == 0,
                                accent = BlazeOrange,
                                modifier = Modifier.weight(1f).testTag("slot_primary_button"),
                                onClick = { selectingSlot = 0 },
                            )
                            SlotSelectorPill(
                                title = "SECONDARY SLOT",
                                weaponName = GameCatalog.weaponById(secondaryWeaponId).name,
                                selected = selectingSlot == 1,
                                accent = ElectricCyan,
                                modifier = Modifier.weight(1f).testTag("slot_secondary_button"),
                                onClick = { selectingSlot = 1 },
                            )
                        }
                    }
                }

                // 4. Weapon Cards
                items(GameCatalog.weapons, key = { it.id }) { weapon ->
                    val equippedAsPrimary = primaryWeaponId == weapon.id
                    val equippedAsSecondary = secondaryWeaponId == weapon.id
                    val accent = Color(weapon.tierColorHex)
                    val isActiveSelection = (selectingSlot == 0 && equippedAsPrimary) || (selectingSlot == 1 && equippedAsSecondary)

                    Surface(
                        color = if (isActiveSelection) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .border(
                                width = if (isActiveSelection) 2.dp else 1.dp,
                                color = if (isActiveSelection) accent else MaterialTheme.colorScheme.outline,
                                shape = RoundedCornerShape(16.dp),
                            )
                            .clickable {
                                if (selectingSlot == 0) primaryWeaponId = weapon.id
                                else secondaryWeaponId = weapon.id
                            }
                            .testTag("weapon_card_${weapon.id}"),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(weapon.name, style = MaterialTheme.typography.titleLarge, color = accent)
                                    Text("${weapon.category} • Mag ${weapon.magSize}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (equippedAsPrimary) {
                                        BadgeTag("PRIMARY", BlazeOrange)
                                    }
                                    if (equippedAsSecondary) {
                                        BadgeTag("SECONDARY", ElectricCyan)
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(weapon.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                StatMeter("DMG", (weapon.damage * weapon.pellets / 110f).coerceIn(0.15f, 1f), BlazeOrange, Modifier.weight(1f))
                                StatMeter("ROF", (1f - weapon.fireRateMs / 1000f).coerceIn(0.15f, 1f), AmberGold, Modifier.weight(1f))
                                StatMeter("RNG", (weapon.range / 850f).coerceIn(0.2f, 1f), TacticalEmerald, Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SlotSelectorPill(
    title: String,
    weaponName: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .height(62.dp)
            .border(if (selected) 2.dp else 1.dp, if (selected) accent else MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = accent)
            Text(weaponName, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
    }
}

@Composable
private fun BadgeTag(text: String, color: Color) {
    Surface(color = color.copy(alpha = 0.2f), shape = RoundedCornerShape(6.dp)) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = color, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
    }
}

@Composable
private fun StatMeter(label: String, value: Float, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(3.dp))
        LinearProgressIndicator(
            progress = { value },
            color = color,
            trackColor = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
        )
    }
}
