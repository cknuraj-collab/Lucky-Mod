package com.example.engine

import com.example.model.BatchSimulationResult
import com.example.model.DiceRollRecord
import com.example.model.LudoGameState
import com.example.model.LudoToken
import com.example.model.PlayerColor
import com.example.model.PlayerDiceConfig
import com.example.model.TestingMode
import java.security.SecureRandom
import kotlin.math.roundToInt

data class GridPoint(val col: Float, val row: Float)

object LudoGameEngine {

  private val secureRandom = SecureRandom()

  val safeGlobalIndices: Set<Int> = setOf(0, 8, 13, 21, 26, 34, 39, 47)

  // 52-cell clockwise outer loop on a 15x15 grid (0..14)
  val outerTrackCoords: List<Pair<Int, Int>> =
    listOf(
      // Left arm top row moving right (0..4)
      1 to 6, 2 to 6, 3 to 6, 4 to 6, 5 to 6,
      // Top arm left col moving up (5..10)
      6 to 5, 6 to 4, 6 to 3, 6 to 2, 6 to 1, 6 to 0,
      // Top edge center & right (11..12)
      7 to 0, 8 to 0,
      // Top arm right col moving down (13..17)
      8 to 1, 8 to 2, 8 to 3, 8 to 4, 8 to 5,
      // Right arm top row moving right (18..23)
      9 to 6, 10 to 6, 11 to 6, 12 to 6, 13 to 6, 14 to 6,
      // Right edge center & bottom (24..25)
      14 to 7, 14 to 8,
      // Right arm bottom row moving left (26..30)
      13 to 8, 12 to 8, 11 to 8, 10 to 8, 9 to 8,
      // Bottom arm right col moving down (31..36)
      8 to 9, 8 to 10, 8 to 11, 8 to 12, 8 to 13, 8 to 14,
      // Bottom edge center & left (37..38)
      7 to 14, 6 to 14,
      // Bottom arm left col moving up (39..43)
      6 to 13, 6 to 12, 6 to 11, 6 to 10, 6 to 9,
      // Left arm bottom row moving left (44..49)
      5 to 8, 4 to 8, 3 to 8, 2 to 8, 1 to 8, 0 to 8,
      // Left edge center & top (50..51)
      0 to 7, 0 to 6,
    )

  private val homeStretchMap: Map<PlayerColor, List<Pair<Int, Int>>> =
    mapOf(
      PlayerColor.RED to listOf(1 to 7, 2 to 7, 3 to 7, 4 to 7, 5 to 7),
      PlayerColor.GOLD to listOf(7 to 1, 7 to 2, 7 to 3, 7 to 4, 7 to 5),
      PlayerColor.CYAN to listOf(13 to 7, 12 to 7, 11 to 7, 10 to 7, 9 to 7),
      PlayerColor.EMERALD to listOf(7 to 13, 7 to 12, 7 to 11, 7 to 10, 7 to 9),
    )

  private val yardSlotsMap: Map<PlayerColor, List<GridPoint>> =
    mapOf(
      PlayerColor.RED to listOf(GridPoint(1.5f, 1.5f), GridPoint(3.5f, 1.5f), GridPoint(1.5f, 3.5f), GridPoint(3.5f, 3.5f)),
      PlayerColor.GOLD to listOf(GridPoint(10.5f, 1.5f), GridPoint(12.5f, 1.5f), GridPoint(10.5f, 3.5f), GridPoint(12.5f, 3.5f)),
      PlayerColor.CYAN to listOf(GridPoint(10.5f, 10.5f), GridPoint(12.5f, 10.5f), GridPoint(10.5f, 12.5f), GridPoint(12.5f, 12.5f)),
      PlayerColor.EMERALD to listOf(GridPoint(1.5f, 10.5f), GridPoint(3.5f, 10.5f), GridPoint(1.5f, 12.5f), GridPoint(3.5f, 12.5f)),
    )

  private val finishCenters: Map<PlayerColor, GridPoint> =
    mapOf(
      PlayerColor.RED to GridPoint(6.2f, 7.0f),
      PlayerColor.GOLD to GridPoint(7.0f, 6.2f),
      PlayerColor.CYAN to GridPoint(7.8f, 7.0f),
      PlayerColor.EMERALD to GridPoint(7.0f, 7.8f),
    )

  fun createInitialState(mode: TestingMode = TestingMode.NORMAL_MODE): LudoGameState {
    val tokens =
      PlayerColor.entries.flatMap { player ->
        (0..3).map { slot ->
          LudoToken(id = player.index * 4 + slot, player = player, slot = slot, progress = -1)
        }
      }
    val configs =
      PlayerColor.entries.associateWith { player ->
        PlayerDiceConfig(
          player = player,
          mode = mode,
          customWeights = mode.defaultWeights,
          useRandomMode = mode == TestingMode.NORMAL_MODE,
        )
      }
    return LudoGameState(
      tokens = tokens,
      activeGlobalMode = mode,
      perPlayerConfigs = configs,
      eventLog = listOf("Arena ready in ${mode.label}."),
    )
  }

  fun tokenToGridPoint(token: LudoToken): GridPoint {
    if (token.progress < 0) {
      return yardSlotsMap[token.player]?.get(token.slot) ?: GridPoint(1.5f, 1.5f)
    }
    if (token.progress in 0..50) {
      val globalIdx = (token.player.startTrackIndex + token.progress) % 52
      val (c, r) = outerTrackCoords[globalIdx]
      return GridPoint(c.toFloat(), r.toFloat())
    }
    if (token.progress in 51..55) {
      val (c, r) = homeStretchMap[token.player]?.get(token.progress - 51) ?: (7 to 7)
      return GridPoint(c.toFloat(), r.toFloat())
    }
    val center = finishCenters[token.player] ?: GridPoint(7f, 7f)
    val jitter = (token.slot - 1.5f) * 0.16f
    return when (token.player) {
      PlayerColor.RED, PlayerColor.CYAN -> GridPoint(center.col, center.row + jitter)
      PlayerColor.GOLD, PlayerColor.EMERALD -> GridPoint(center.col + jitter, center.row)
    }
  }

  fun globalTrackIndex(token: LudoToken): Int? {
    if (token.progress !in 0..50) return null
    return (token.player.startTrackIndex + token.progress) % 52
  }

  fun rollWeightedDie(weights: List<Int>, useRandomUniform: Boolean): Int {
    if (useRandomUniform || weights.size != 6 || weights.sum() <= 0) {
      return secureRandom.nextInt(6) + 1
    }
    val total = weights.sum()
    var ticket = secureRandom.nextInt(total)
    for (i in 0 until 6) {
      ticket -= weights[i].coerceAtLeast(0)
      if (ticket < 0) return i + 1
    }
    return 6
  }

  fun normalizeWeights(weights: List<Int>): List<Int> {
    if (weights.size != 6) return TestingMode.NORMAL_MODE.defaultWeights
    val sanitized = weights.map { it.coerceAtLeast(0) }
    val sum = sanitized.sum()
    if (sum <= 0) return TestingMode.NORMAL_MODE.defaultWeights
    val scaled = sanitized.map { ((it * 100f) / sum).roundToInt() }.toMutableList()
    val diff = 100 - scaled.sum()
    if (diff != 0) {
      val maxIdx = scaled.indices.maxByOrNull { scaled[it] } ?: 0
      scaled[maxIdx] = (scaled[maxIdx] + diff).coerceAtLeast(0)
    }
    return scaled
  }

  fun getValidTokenIds(
    state: LudoGameState,
    player: PlayerColor,
    roll: Int,
    config: PlayerDiceConfig,
  ): Set<Int> {
    val godUnlock = config.mode == TestingMode.GOD_MODE && state.godModeUnlockAnyRoll
    return state.tokens
      .filter { it.player == player && !it.isFinished }
      .filter { token ->
        if (token.isHome) {
          roll == 6 || godUnlock
        } else {
          token.progress + roll <= 56
        }
      }
      .map { it.id }
      .toSet()
  }

  fun executeDiceRoll(
    state: LudoGameState,
    targetPlayer: PlayerColor = state.currentTurn,
    manualFace: Int? = null,
  ): LudoGameState {
    if (state.winner != null) return state

    val config = state.perPlayerConfigs[targetPlayer] ?: PlayerDiceConfig(targetPlayer)
    val forced = manualFace ?: config.forcedNextRoll
    val wasManual = forced != null

    val roll =
      when {
        forced != null -> forced.coerceIn(1, 6)
        config.useRandomMode -> secureRandom.nextInt(6) + 1
        else -> rollWeightedDie(config.customWeights, useRandomUniform = false)
      }

    val updatedConfigs =
      if (config.forcedNextRoll != null && manualFace == null) {
        state.perPlayerConfigs + (targetPlayer to config.copy(forcedNextRoll = null))
      } else {
        state.perPlayerConfigs
      }

    val validIds = getValidTokenIds(state, targetPlayer, roll, config)
    val newHistory =
      (listOf(
        DiceRollRecord(
          id = System.nanoTime(),
          player = targetPlayer,
          face = roll,
          mode = config.mode,
          wasManual = wasManual,
          timestampMs = System.currentTimeMillis(),
        )
      ) + state.rollHistory)
        .take(80)

    val sourceTag = if (wasManual) "MANUAL" else if (config.useRandomMode) "RAND" else config.mode.shortLabel
    val logEntry = "${targetPlayer.displayName} rolled $roll [$sourceTag]"

    if (validIds.isEmpty()) {
      val nextTurn = nextPlayer(targetPlayer)
      return state.copy(
        currentTurn = nextTurn,
        lastRoll = roll,
        lastRollPlayer = targetPlayer,
        awaitingMove = false,
        validTokenIds = emptySet(),
        turnCount = state.turnCount + 1,
        consecutiveSixes = 0,
        perPlayerConfigs = updatedConfigs,
        rollHistory = newHistory,
        eventLog = (listOf("$logEntry — no valid move, turn -> ${nextTurn.displayName}") + state.eventLog).take(40),
        rollAnimationTick = state.rollAnimationTick + 1,
      )
    }

    val interimState =
      state.copy(
        currentTurn = targetPlayer,
        lastRoll = roll,
        lastRollPlayer = targetPlayer,
        awaitingMove = true,
        validTokenIds = validIds,
        perPlayerConfigs = updatedConfigs,
        rollHistory = newHistory,
        eventLog = (listOf(logEntry) + state.eventLog).take(40),
        rollAnimationTick = state.rollAnimationTick + 1,
      )

    if (state.autoMoveSingleOption && validIds.size == 1) {
      return moveToken(interimState, validIds.first())
    }
    return interimState
  }

  fun moveToken(state: LudoGameState, tokenId: Int): LudoGameState {
    val roll = state.lastRoll ?: return state
    if (!state.awaitingMove || tokenId !in state.validTokenIds) return state

    val movingToken = state.tokens.firstOrNull { it.id == tokenId } ?: return state
    val player = movingToken.player
    val config = state.perPlayerConfigs[player] ?: PlayerDiceConfig(player)

    val newProgress =
      if (movingToken.isHome) {
        0 // Enter onto start square
      } else {
        (movingToken.progress + roll).coerceAtMost(56)
      }

    var updatedTokens =
      state.tokens.map { token ->
        if (token.id == tokenId) token.copy(progress = newProgress) else token
      }

    val movedToken = updatedTokens.first { it.id == tokenId }
    val targetGlobalIdx = globalTrackIndex(movedToken)
    var capturedOpponent: PlayerColor? = null

    // Check capture on non-safe squares
    if (targetGlobalIdx != null && targetGlobalIdx !in safeGlobalIndices) {
      val victims =
        updatedTokens.filter { other ->
          other.player != player && globalTrackIndex(other) == targetGlobalIdx
        }
      if (victims.isNotEmpty()) {
        capturedOpponent = victims.first().player
        val victimIds = victims.map { it.id }.toSet()
        updatedTokens =
          updatedTokens.map { token ->
            if (token.id in victimIds) token.copy(progress = -1) else token
          }
      }
    }

    val finishedAll = updatedTokens.filter { it.player == player }.all { it.isFinished }
    val reachedFinish = newProgress == 56

    val bonusTurn =
      !finishedAll &&
        (roll == 6 || capturedOpponent != null || reachedFinish) &&
        !(roll == 6 && state.consecutiveSixes >= 2 && config.mode != TestingMode.GOD_MODE)

    val nextTurn = if (finishedAll) player else if (bonusTurn) player else nextPlayer(player)
    val nextSixStreak = if (roll == 6 && bonusTurn) state.consecutiveSixes + 1 else 0

    val moveNote =
      buildString {
        append("${player.displayName} #${movingToken.slot + 1} -> ")
        when {
          movingToken.isHome -> append("deployed to Start")
          reachedFinish -> append("HOME FINISH!")
          else -> append("step $newProgress/56")
        }
        if (capturedOpponent != null) append(" • CAPTURED ${capturedOpponent.displayName}!")
        if (bonusTurn) append(" • BONUS ROLL")
        if (finishedAll) append(" • VICTORY!")
      }

    return state.copy(
      tokens = updatedTokens,
      currentTurn = nextTurn,
      awaitingMove = false,
      validTokenIds = emptySet(),
      winner = if (finishedAll) player else null,
      turnCount = if (bonusTurn) state.turnCount else state.turnCount + 1,
      consecutiveSixes = nextSixStreak,
      eventLog = (listOf(moveNote) + state.eventLog).take(40),
    )
  }

  fun godModeAdvanceToken(state: LudoGameState, tokenId: Int, steps: Int): LudoGameState {
    val target = state.tokens.firstOrNull { it.id == tokenId } ?: return state
    val nextProgress =
      if (target.isHome) 0 else (target.progress + steps).coerceIn(0, 56)
    val updatedTokens =
      state.tokens.map { if (it.id == tokenId) it.copy(progress = nextProgress) else it }
    val won = updatedTokens.filter { it.player == target.player }.all { it.isFinished }
    return state.copy(
      tokens = updatedTokens,
      winner = if (won) target.player else state.winner,
      eventLog =
        (listOf("GOD MODE: ${target.player.displayName} #${target.slot + 1} boosted to $nextProgress/56") +
          state.eventLog)
          .take(40),
    )
  }

  fun runBatchSimulation(
    player: PlayerColor,
    weights: List<Int>,
    useRandomUniform: Boolean,
    sampleSize: Int,
  ): BatchSimulationResult {
    val start = System.currentTimeMillis()
    val counts = IntArray(6)
    val effectiveWeights =
      if (useRandomUniform) listOf(17, 17, 17, 17, 16, 16) else normalizeWeights(weights)
    repeat(sampleSize) {
      val face = rollWeightedDie(effectiveWeights, useRandomUniform = useRandomUniform)
      counts[face - 1]++
    }
    return BatchSimulationResult(
      player = player,
      sampleSize = sampleSize,
      targetWeights = if (useRandomUniform) listOf(17, 17, 17, 17, 16, 16) else effectiveWeights,
      actualCounts = counts.toList(),
      elapsedMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
    )
  }

  private fun nextPlayer(current: PlayerColor): PlayerColor {
    val all = PlayerColor.entries
    return all[(current.index + 1) % all.size]
  }
}
