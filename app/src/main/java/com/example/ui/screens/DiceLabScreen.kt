package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.PlayerColor
import com.example.model.PlayerDiceConfig
import com.example.model.TestingMode
import com.example.ui.components.AnimatedCrimsonButton
import com.example.ui.components.AnimatedDiceCube
import com.example.ui.components.SegmentedPartSelector
import com.example.ui.components.TacticalCard
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonCore
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StatusOnline
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MainDashboardState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiceLabScreen(
  state: MainDashboardState,
  onSelectControlPlayer: (PlayerColor) -> Unit,
  onSelectManualNumber: (PlayerColor, Int) -> Unit,
  onRollPlayer: (PlayerColor) -> Unit,
  onToggleManualMode: (PlayerColor, Boolean) -> Unit,
  onToggleRandomMode: (PlayerColor, Boolean) -> Unit,
  onToggleAutoTesting: (Boolean) -> Unit,
  onSelectPlayerMode: (PlayerColor, TestingMode) -> Unit,
  onUpdatePlayerWeight: (PlayerColor, Int, Int) -> Unit,
  onRunBatchSimulation: (PlayerColor, Int) -> Unit,
) {
  val game = state.gameState
  val selectedPlayer = state.selectedControlPlayer
  val playerConfig = game.perPlayerConfigs[selectedPlayer] ?: PlayerDiceConfig(selectedPlayer)
  val isManualMode = selectedPlayer in state.manualDiceModePlayers
  var selectedPart by rememberSaveable { mutableIntStateOf(0) }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 780.dp).fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Part-by-Part Sub-Tabs
      item {
        SegmentedPartSelector(
          parts = listOf("1. Manual Pad", "2. Probability", "3. Auto & Sim"),
          selectedIndex = selectedPart,
          onSelect = { selectedPart = it },
        )
      }

      // Separate Player Selector (Shared across all Dice parts)
      item {
        TacticalCard(highlighted = true) {
          Text(
            text = "SEPARATE PLAYER DICE CONTROL",
            style = MaterialTheme.typography.labelMedium,
            color = CrimsonBright,
          )
          Spacer(Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            PlayerColor.entries.forEach { player ->
              val active = player == selectedPlayer
              Surface(
                modifier =
                  Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectControlPlayer(player) }
                    .testTag("dice_lab_player_${player.name.lowercase()}"),
                shape = RoundedCornerShape(12.dp),
                color = if (active) player.color.copy(alpha = 0.25f) else ObsidianVoid,
                border = BorderStroke(1.5.dp, if (active) player.color else BorderSubtle),
              ) {
                Row(
                  modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.Center,
                ) {
                  Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(player.color))
                  Spacer(Modifier.width(6.dp))
                  Text(
                    text = player.displayName,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                  )
                }
              }
            }
          }
        }
      }

      when (selectedPart) {
        0 -> {
          // PART 1: Manual 1-6 Selection + Manual/Random Mode Switches
          item {
            TacticalCard(highlighted = isManualMode) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "Manual Dice Control (${selectedPlayer.displayName})",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                  )
                  Text(
                    text = "Tap 1–6 to show & apply that exact face on the Ludo game dice.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                  )
                }
                Spacer(Modifier.width(10.dp))
                AnimatedDiceCube(
                  face = game.lastRoll,
                  rollTick = game.rollAnimationTick,
                  accentColor = selectedPlayer.color,
                  size = 56.dp,
                  onClick = { onRollPlayer(selectedPlayer) },
                )
              }

              Spacer(Modifier.height(12.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                (1..6).forEach { face ->
                  val isCurrentFace = game.lastRoll == face && game.lastRollPlayer == selectedPlayer
                  Surface(
                    modifier =
                      Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectManualNumber(selectedPlayer, face) }
                        .testTag("dice_control_select_$face"),
                    shape = RoundedCornerShape(12.dp),
                    color = if (isCurrentFace) CrimsonCore else ObsidianElevated,
                    border = BorderStroke(1.5.dp, if (isCurrentFace) CrimsonBright else selectedPlayer.color.copy(alpha = 0.5f)),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Text(
                        text = "$face",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                      )
                    }
                  }
                }
              }

              Spacer(Modifier.height(12.dp))
              AnimatedCrimsonButton(
                text = "Roll ${selectedPlayer.displayName} Die (${if (playerConfig.useRandomMode) "Random" else playerConfig.mode.shortLabel})",
                testTag = "dice_lab_roll_player_button",
                onClick = { onRollPlayer(selectedPlayer) },
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = { Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(18.dp)) },
              )
            }
          }

          item {
            TacticalCard {
              Text(
                text = "PLAYER DICE MODE SWITCHES",
                style = MaterialTheme.typography.labelMedium,
                color = CrimsonBright,
              )
              Spacer(Modifier.height(8.dp))
              ModeToggleRow(
                title = "Manual Dice Mode",
                subtitle = "Prioritize manual 1–6 control for ${selectedPlayer.displayName}",
                checked = isManualMode,
                testTag = "switch_manual_dice_mode",
                onCheckedChange = { onToggleManualMode(selectedPlayer, it) },
              )
              Spacer(Modifier.height(6.dp))
              ModeToggleRow(
                title = "Random Dice Mode",
                subtitle = "Fair 16.7% uniform distribution for ${selectedPlayer.displayName}",
                checked = playerConfig.useRandomMode,
                testTag = "switch_random_dice_mode",
                onCheckedChange = { onToggleRandomMode(selectedPlayer, it) },
              )
            }
          }
        }

        1 -> {
          // PART 2: Per-Player Mode Preset & 6-Face Probability Sliders
          item {
            TacticalCard {
              Text(
                text = "PROBABILITY WEIGHTS (${selectedPlayer.displayName.uppercase()})",
                style = MaterialTheme.typography.labelMedium,
                color = CrimsonBright,
              )
              Spacer(Modifier.height(8.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                TestingMode.entries.forEach { mode ->
                  val selected = !playerConfig.useRandomMode && playerConfig.mode == mode
                  FilterChip(
                    selected = selected,
                    onClick = { onSelectPlayerMode(selectedPlayer, mode) },
                    label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.testTag("player_mode_chip_${mode.id}"),
                    colors =
                      FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CrimsonCore,
                        selectedLabelColor = TextPrimary,
                        containerColor = ObsidianVoid,
                        labelColor = TextSecondary,
                      ),
                  )
                }
              }

              Spacer(Modifier.height(10.dp))
              playerConfig.customWeights.forEachIndexed { idx, weight ->
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "Face ${idx + 1}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    modifier = Modifier.width(56.dp),
                  )
                  Slider(
                    value = weight.toFloat(),
                    onValueChange = { onUpdatePlayerWeight(selectedPlayer, idx, it.roundToInt()) },
                    valueRange = 0f..100f,
                    modifier = Modifier.weight(1f).testTag("weight_slider_${idx + 1}"),
                    colors =
                      SliderDefaults.colors(
                        thumbColor = CrimsonBright,
                        activeTrackColor = CrimsonCore,
                        inactiveTrackColor = ObsidianVoid,
                      ),
                  )
                  Text(
                    text = "$weight%",
                    style = MaterialTheme.typography.labelMedium,
                    color = CrimsonBright,
                    modifier = Modifier.width(42.dp),
                  )
                }
              }
            }
          }
        }

        else -> {
          // PART 3: Automatic Dice Testing Mode + Batch Simulation + Roll Stream
          item {
            TacticalCard {
              Text(
                text = "AUTOMATIC DICE TESTING MODE",
                style = MaterialTheme.typography.labelMedium,
                color = CrimsonBright,
              )
              Spacer(Modifier.height(8.dp))
              ModeToggleRow(
                title = "Automatic Dice Testing Mode",
                subtitle = "Continuously auto-roll and execute moves across the Ludo arena",
                checked = state.autoDiceTestingActive,
                testTag = "switch_auto_dice_testing",
                onCheckedChange = onToggleAutoTesting,
              )
            }
          }

          item {
            TacticalCard {
              Text(
                text = "BATCH PROBABILITY VERIFICATION",
                style = MaterialTheme.typography.labelMedium,
                color = CrimsonBright,
              )
              Spacer(Modifier.height(8.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                AnimatedCrimsonButton(
                  text = "Simulate 100",
                  testTag = "simulate_100_button",
                  onClick = { onRunBatchSimulation(selectedPlayer, 100) },
                  modifier = Modifier.weight(1f),
                  isSecondary = true,
                  leadingIcon = { Icon(Icons.Rounded.Analytics, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
                AnimatedCrimsonButton(
                  text = "Simulate 500",
                  testTag = "simulate_500_button",
                  onClick = { onRunBatchSimulation(selectedPlayer, 500) },
                  modifier = Modifier.weight(1f),
                  leadingIcon = { Icon(Icons.Rounded.Analytics, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
              }

              state.batchSimulation?.let { sim ->
                Spacer(Modifier.height(12.dp))
                Text(
                  text = "${sim.sampleSize} rolls for ${sim.player.displayName} in ${sim.elapsedMs}ms",
                  style = MaterialTheme.typography.labelMedium,
                  color = StatusOnline,
                )
                Spacer(Modifier.height(8.dp))
                sim.actualCounts.forEachIndexed { idx, count ->
                  val actualPct = ((count * 100f) / sim.sampleSize).roundToInt()
                  val targetPct = sim.targetWeights[idx]
                  Column(modifier = Modifier.padding(vertical = 3.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                      Text("Face ${idx + 1}", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                      Text("Actual $actualPct% ($count) • Target $targetPct%", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    Spacer(Modifier.height(3.dp))
                    Box(
                      modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(ObsidianVoid)
                    ) {
                      Box(
                        modifier =
                          Modifier
                            .fillMaxWidth((actualPct / 100f).coerceIn(0.02f, 1f))
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (idx == 5) CrimsonCore else selectedPlayer.color)
                      )
                    }
                  }
                }
              }
            }
          }

          item {
            Text(
              text = "RECENT DICE ROLL STREAM",
              style = MaterialTheme.typography.labelMedium,
              color = TextSecondary,
            )
          }
          items(game.rollHistory.take(10)) { rec ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = ObsidianElevated,
              border = BorderStroke(1.dp, BorderSubtle),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(rec.player.color))
                  Spacer(Modifier.width(8.dp))
                  Text(
                    text = "${rec.player.displayName} rolled ${rec.face}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
                Text(
                  text = if (rec.wasManual) "MANUAL" else rec.mode.shortLabel,
                  style = MaterialTheme.typography.labelSmall,
                  color = CrimsonBright,
                )
              }
            }
          }
        }
      }

      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun ModeToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  testTag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(ObsidianVoid)
        .border(1.dp, if (checked) CrimsonCore else BorderSubtle, RoundedCornerShape(12.dp))
        .clickable { onCheckedChange(!checked) }
        .padding(horizontal = 12.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
      Text(text = title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
      Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
      colors =
        SwitchDefaults.colors(
          checkedThumbColor = TextPrimary,
          checkedTrackColor = CrimsonCore,
          uncheckedThumbColor = TextSecondary,
          uncheckedTrackColor = ObsidianElevated,
        ),
    )
  }
}
