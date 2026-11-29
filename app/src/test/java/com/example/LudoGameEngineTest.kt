package com.example

import com.example.engine.LudoGameEngine
import com.example.model.PlayerColor
import com.example.model.TestingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LudoGameEngineTest {

  @Test
  fun manualDiceSelectionShowsExactFaceAndAppliesMove() {
    var state = LudoGameEngine.createInitialState(TestingMode.NORMAL_MODE)
    state = LudoGameEngine.executeDiceRoll(state, targetPlayer = PlayerColor.RED, manualFace = 6)
    assertEquals(6, state.lastRoll)
    assertEquals(PlayerColor.RED, state.lastRollPlayer)
    // Auto-move or valid tokens ready; move token 0 if awaiting
    if (state.awaitingMove) {
      state = LudoGameEngine.moveToken(state, state.validTokenIds.first())
    }
    val redActive = state.tokens.count { it.player == PlayerColor.RED && it.isActiveOnBoard }
    assertEquals(1, redActive)
  }

  @Test
  fun modeZeroBlocksRollingSix() {
    val sim =
      LudoGameEngine.runBatchSimulation(
        player = PlayerColor.RED,
        weights = TestingMode.MODE_0.defaultWeights,
        useRandomUniform = false,
        sampleSize = 300,
      )
    assertEquals(0, sim.actualCounts[5])
    assertEquals(300, sim.actualCounts.sum())
  }

  @Test
  fun mode75HeavilyBiasesSix() {
    val sim =
      LudoGameEngine.runBatchSimulation(
        player = PlayerColor.GOLD,
        weights = TestingMode.MODE_75.defaultWeights,
        useRandomUniform = false,
        sampleSize = 400,
      )
    assertTrue("Expected > 240 sixes in 75 Mode, got ${sim.actualCounts[5]}", sim.actualCounts[5] > 240)
  }

  @Test
  fun godModeUnlocksYardOnNonSixRoll() {
    var state = LudoGameEngine.createInitialState(TestingMode.GOD_MODE)
    state = LudoGameEngine.executeDiceRoll(state, targetPlayer = PlayerColor.RED, manualFace = 3)
    assertEquals(3, state.lastRoll)
    assertTrue(state.validTokenIds.isNotEmpty())
  }

  @Test
  fun mode25AndMode10RespectConfiguredSixWeights() {
    assertEquals(25, TestingMode.MODE_25.defaultWeights[5])
    assertEquals(10, TestingMode.MODE_10.defaultWeights[5])
    assertEquals(100, TestingMode.MODE_25.defaultWeights.sum())
    assertEquals(100, TestingMode.MODE_10.defaultWeights.sum())
    assertEquals(100, TestingMode.NORMAL_MODE.defaultWeights.sum())
  }

  @Test
  fun separatePlayerManualDiceDoesNotAlterOtherPlayersConfig() {
    var state = LudoGameEngine.createInitialState(TestingMode.NORMAL_MODE)
    val goldConfigBefore = state.perPlayerConfigs[PlayerColor.GOLD]
    state = LudoGameEngine.executeDiceRoll(state, targetPlayer = PlayerColor.RED, manualFace = 5)
    assertEquals(5, state.lastRoll)
    assertEquals(PlayerColor.RED, state.lastRollPlayer)
    assertEquals(goldConfigBefore, state.perPlayerConfigs[PlayerColor.GOLD])
  }
}
