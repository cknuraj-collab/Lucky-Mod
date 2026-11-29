package com.example.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.PlayerCyan
import com.example.ui.theme.PlayerEmerald
import com.example.ui.theme.PlayerGold
import com.example.ui.theme.PlayerRed

enum class PlayerColor(
  val index: Int,
  val displayName: String,
  val startTrackIndex: Int,
  val color: Color,
) {
  RED(0, "Red", 0, PlayerRed),
  GOLD(1, "Gold", 13, PlayerGold),
  CYAN(2, "Cyan", 26, PlayerCyan),
  EMERALD(3, "Emerald", 39, PlayerEmerald),
}

enum class TestingMode(
  val id: String,
  val label: String,
  val shortLabel: String,
  val description: String,
  val defaultWeights: List<Int>,
) {
  GOD_MODE(
    id = "god",
    label = "God Mode",
    shortLabel = "GOD",
    description = "70% six bias, any-roll yard unlock, unlimited six streak & tap-to-boost inside Ludo Arena.",
    defaultWeights = listOf(5, 5, 5, 5, 10, 70),
  ),
  MODE_75(
    id = "mode_75",
    label = "75 Mode",
    shortLabel = "75%",
    description = "75% probability of rolling 6 for rapid deployment & capture stress testing.",
    defaultWeights = listOf(5, 5, 5, 5, 5, 75),
  ),
  MODE_25(
    id = "mode_25",
    label = "25 Mode",
    shortLabel = "25%",
    description = "25% elevated 6-roll frequency for tactical edge-case testing.",
    defaultWeights = listOf(15, 15, 15, 15, 15, 25),
  ),
  MODE_10(
    id = "mode_10",
    label = "10 Mode",
    shortLabel = "10%",
    description = "10% suppressed 6-roll probability to test low-tempo board recovery.",
    defaultWeights = listOf(18, 18, 18, 18, 18, 10),
  ),
  MODE_0(
    id = "mode_0",
    label = "0 Mode",
    shortLabel = "0%",
    description = "Zero 6-roll lockdown (0% chance of rolling 6; faces 1–5 weighted 20% each).",
    defaultWeights = listOf(20, 20, 20, 20, 20, 0),
  ),
  NORMAL_MODE(
    id = "normal",
    label = "Normal Mode",
    shortLabel = "STD",
    description = "Standard balanced fair-die Ludo simulation across all 6 faces.",
    defaultWeights = listOf(17, 17, 17, 17, 16, 16),
  ),
}

data class LudoToken(
  val id: Int,
  val player: PlayerColor,
  val slot: Int,
  val progress: Int = -1,
) {
  val isHome: Boolean get() = progress < 0
  val isFinished: Boolean get() = progress >= 56
  val isActiveOnBoard: Boolean get() = progress in 0..55
}

data class PlayerDiceConfig(
  val player: PlayerColor,
  val mode: TestingMode = TestingMode.NORMAL_MODE,
  val customWeights: List<Int> = mode.defaultWeights,
  val useRandomMode: Boolean = mode == TestingMode.NORMAL_MODE,
  val forcedNextRoll: Int? = null,
)

data class DiceRollRecord(
  val id: Long,
  val player: PlayerColor,
  val face: Int,
  val mode: TestingMode,
  val wasManual: Boolean,
  val timestampMs: Long,
)

data class BatchSimulationResult(
  val player: PlayerColor,
  val sampleSize: Int,
  val targetWeights: List<Int>,
  val actualCounts: List<Int>,
  val elapsedMs: Long,
)

data class LudoGameState(
  val tokens: List<LudoToken> = emptyList(),
  val currentTurn: PlayerColor = PlayerColor.RED,
  val lastRoll: Int? = null,
  val lastRollPlayer: PlayerColor? = null,
  val awaitingMove: Boolean = false,
  val validTokenIds: Set<Int> = emptySet(),
  val winner: PlayerColor? = null,
  val turnCount: Int = 1,
  val consecutiveSixes: Int = 0,
  val activeGlobalMode: TestingMode = TestingMode.NORMAL_MODE,
  val perPlayerConfigs: Map<PlayerColor, PlayerDiceConfig> = emptyMap(),
  val rollHistory: List<DiceRollRecord> = emptyList(),
  val eventLog: List<String> = emptyList(),
  val rollAnimationTick: Long = 0L,
  val godModeUnlockAnyRoll: Boolean = true,
  val autoMoveSingleOption: Boolean = true,
) {
  fun progressPercentFor(player: PlayerColor): Int {
    val playerTokens = tokens.filter { it.player == player }
    if (playerTokens.isEmpty()) return 0
    val totalSteps = playerTokens.sumOf { it.progress.coerceIn(0, 56) }
    return ((totalSteps * 100f) / (playerTokens.size * 56f)).toInt().coerceIn(0, 100)
  }

  fun overallMatchProgressPercent(): Int {
    if (tokens.isEmpty()) return 0
    val totalSteps = tokens.sumOf { it.progress.coerceIn(0, 56) }
    return ((totalSteps * 100f) / (tokens.size * 56f)).toInt().coerceIn(0, 100)
  }
}
