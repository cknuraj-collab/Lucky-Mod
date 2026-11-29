package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.PlayerColor
import com.example.ui.components.AnimatedCrimsonButton
import com.example.ui.components.AnimatedDiceCube
import com.example.ui.components.LudoBoardCanvas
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

@Composable
fun ArenaScreen(
  state: MainDashboardState,
  onRollDice: (PlayerColor) -> Unit,
  onSelectManualDiceNumber: (PlayerColor, Int) -> Unit,
  onTokenTap: (Int) -> Unit,
  onResetGame: () -> Unit,
  onToggleAutoTesting: (Boolean) -> Unit,
  onOpenModesTab: () -> Unit,
) {
  val game = state.gameState
  val currentTurn = game.currentTurn

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 780.dp).fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // 1. Player Progress Strip
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          PlayerColor.entries.forEach { player ->
            val isTurn = player == currentTurn
            val finished = game.tokens.count { it.player == player && it.isFinished }
            val pct = game.progressPercentFor(player)
            Surface(
              modifier = Modifier.weight(1f).testTag("player_progress_${player.name.lowercase()}"),
              shape = RoundedCornerShape(12.dp),
              color = if (isTurn) player.color.copy(alpha = 0.2f) else ObsidianElevated,
              border = BorderStroke(1.dp, if (isTurn) player.color else BorderSubtle),
            ) {
              Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(player.color))
                  Spacer(Modifier.width(5.dp))
                  Text(
                    text = player.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                  )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                  text = "$pct% • $finished/4",
                  style = MaterialTheme.typography.labelSmall,
                  color = TextSecondary,
                )
              }
            }
          }
        }
      }

      // 2. Winner Banner
      item {
        AnimatedVisibility(visible = game.winner != null) {
          game.winner?.let { winner ->
            TacticalCard(highlighted = true) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "${winner.displayName.uppercase()} VICTORY",
                    style = MaterialTheme.typography.headlineSmall,
                    color = CrimsonBright,
                  )
                  Text(
                    text = "All 4 tokens reached center vault in ${game.turnCount} turns.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                  )
                }
                AnimatedCrimsonButton(
                  text = "New Match",
                  onClick = onResetGame,
                  testTag = "winner_reset_button",
                )
              }
            }
          }
        }
      }

      // 3. Interactive Ludo Board
      item {
        LudoBoardCanvas(
          gameState = game,
          onTokenTap = onTokenTap,
          modifier = Modifier.fillMaxWidth(),
        )
      }

      // 4. Tactical Dice HUD & Direct 1-6 Selector
      item {
        TacticalCard(highlighted = game.awaitingMove) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              AnimatedDiceCube(
                face = game.lastRoll,
                rollTick = game.rollAnimationTick,
                accentColor = currentTurn.color,
                size = 62.dp,
                onClick = { if (!game.awaitingMove) onRollDice(currentTurn) },
              )
              Spacer(Modifier.width(12.dp))
              Column {
                Text(
                  text = "${currentTurn.displayName} Turn • #${game.turnCount}",
                  style = MaterialTheme.typography.titleMedium,
                  color = TextPrimary,
                )
                Text(
                  text =
                    when {
                      game.awaitingMove -> "Tap glowing token to move ${game.lastRoll}"
                      game.lastRoll != null -> "Die shows ${game.lastRoll} • ${game.activeGlobalMode.label}"
                      else -> "Ready • ${game.activeGlobalMode.label}"
                    },
                  style = MaterialTheme.typography.bodySmall,
                  color = if (game.awaitingMove) CrimsonBright else TextSecondary,
                )
              }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = onResetGame,
                modifier = Modifier.testTag("arena_reset_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Refresh,
                  contentDescription = stringResource(R.string.cd_reset_game),
                  tint = TextSecondary,
                )
              }
              AnimatedCrimsonButton(
                text = if (game.awaitingMove) "MOVE" else "ROLL",
                testTag = "arena_roll_button",
                enabled = !game.awaitingMove && game.winner == null,
                onClick = { onRollDice(currentTurn) },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.Rounded.Casino,
                    contentDescription = stringResource(R.string.cd_roll_dice),
                    modifier = Modifier.size(18.dp),
                  )
                },
              )
            }
          }

          Spacer(Modifier.height(12.dp))
          Text(
            text = "DIRECT DICE SELECT (${currentTurn.displayName.uppercase()})",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
          Spacer(Modifier.height(6.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            (1..6).forEach { face ->
              val isSelected = game.lastRoll == face && game.lastRollPlayer == currentTurn
              Box(
                modifier =
                  Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSelected) CrimsonCore else ObsidianVoid)
                    .border(
                      1.dp,
                      if (isSelected) CrimsonBright else BorderSubtle,
                      RoundedCornerShape(10.dp),
                    )
                    .clickable(enabled = game.winner == null) {
                      onSelectManualDiceNumber(currentTurn, face)
                    }
                    .testTag("arena_manual_die_$face"),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = "$face",
                  style = MaterialTheme.typography.titleMedium,
                  color = TextPrimary,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }

          Spacer(Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                Icons.Rounded.AutoMode,
                contentDescription = null,
                tint = if (state.autoDiceTestingActive) StatusOnline else TextSecondary,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(8.dp))
              Text(
                text = "Auto Dice Testing",
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
              )
            }
            Switch(
              checked = state.autoDiceTestingActive,
              onCheckedChange = onToggleAutoTesting,
              modifier = Modifier.testTag("arena_auto_test_switch"),
              colors =
                SwitchDefaults.colors(
                  checkedThumbColor = TextPrimary,
                  checkedTrackColor = StatusOnline,
                  uncheckedThumbColor = TextSecondary,
                  uncheckedTrackColor = ObsidianElevated,
                ),
            )
          }
        }
      }

      // 5. Quick Link to Modes Part
      item {
        TacticalCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("ACTIVE MODE: ${game.activeGlobalMode.label.uppercase()}", style = MaterialTheme.typography.labelMedium, color = CrimsonBright)
              Text(game.activeGlobalMode.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            Spacer(Modifier.width(10.dp))
            AnimatedCrimsonButton(
              text = "Modes",
              testTag = "arena_open_modes_button",
              isSecondary = true,
              onClick = onOpenModesTab,
              leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp)) },
            )
          }
        }
      }

      // 6. Live Arena Event Feed
      item {
        Text(
          text = "ARENA TELEMETRY LOG",
          style = MaterialTheme.typography.labelMedium,
          color = TextSecondary,
        )
      }
      items(game.eventLog.take(6)) { entry ->
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = ObsidianElevated.copy(alpha = 0.7f),
          border = BorderStroke(1.dp, BorderSubtle),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = entry,
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
      }
      item { Spacer(Modifier.height(12.dp)) }
    }
  }
}
