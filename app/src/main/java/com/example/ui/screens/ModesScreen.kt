package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.TestingMode
import com.example.ui.components.ModeSwitchCard
import com.example.ui.components.TacticalCard
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonCore
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MainDashboardState

@Composable
fun ModesScreen(
  state: MainDashboardState,
  onToggleModeSwitch: (TestingMode, Boolean) -> Unit,
  onToggleGodUnlock: (Boolean) -> Unit,
) {
  val game = state.gameState
  val activeMode = game.activeGlobalMode

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 780.dp).fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Part 1: Active Mode Telemetry Summary
      item {
        TacticalCard(highlighted = true) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "ACTIVE TESTING MODE",
                style = MaterialTheme.typography.labelMedium,
                color = CrimsonBright,
              )
              Spacer(Modifier.height(2.dp))
              Text(
                text = activeMode.label,
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = activeMode.description,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
              )
            }
          }

          Spacer(Modifier.height(12.dp))
          Text(
            text = "DICE PROBABILITY PROFILE (FACES 1–6)",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
          Spacer(Modifier.height(6.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            activeMode.defaultWeights.forEachIndexed { idx, pct ->
              Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                color = ObsidianVoid,
                border = BorderStroke(1.dp, if (pct >= 25) CrimsonCore else BorderSubtle),
              ) {
                Column(
                  modifier = Modifier.padding(vertical = 8.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Text(
                    text = "${idx + 1}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                  )
                  Text(
                    text = "$pct%",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (pct >= 25) CrimsonBright else TextPrimary,
                    fontWeight = FontWeight.Bold,
                  )
                }
              }
            }
          }
        }
      }

      // Part 2: Individual ON/OFF Switches for all 6 Modes
      item {
        Text(
          text = "GAME MODES (INDIVIDUAL ON / OFF)",
          style = MaterialTheme.typography.labelMedium,
          color = CrimsonBright,
        )
      }

      items(TestingMode.entries, key = { it.id }) { mode ->
        ModeSwitchCard(
          mode = mode,
          isEnabled = activeMode == mode,
          onToggle = { enabled -> onToggleModeSwitch(mode, enabled) },
        )
      }

      // Part 3: God Mode Extra Arena Rule Toggle
      item {
        TacticalCard(highlighted = activeMode == TestingMode.GOD_MODE) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Box(
                modifier =
                  Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(CrimsonCore.copy(alpha = 0.2f))
                    .border(1.dp, CrimsonCore, RoundedCornerShape(8.dp))
                    .padding(6.dp)
              ) {
                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = CrimsonBright)
              }
              Spacer(Modifier.width(10.dp))
              Column {
                Text(
                  text = "God Mode: Instant Yard Unlock",
                  style = MaterialTheme.typography.titleSmall,
                  color = TextPrimary,
                )
                Text(
                  text = "Allow tokens in yard to deploy on any roll (1–6) and tap tokens to boost +6.",
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                )
              }
            }
            Switch(
              checked = game.godModeUnlockAnyRoll,
              onCheckedChange = onToggleGodUnlock,
              modifier = Modifier.testTag("god_unlock_any_roll_switch"),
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
      }

      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}
