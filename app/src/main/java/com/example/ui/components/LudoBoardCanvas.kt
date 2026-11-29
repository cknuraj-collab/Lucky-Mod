package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.LudoGameEngine
import com.example.model.LudoGameState
import com.example.model.PlayerColor
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CrimsonCore
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PlayerCyan
import com.example.ui.theme.PlayerEmerald
import com.example.ui.theme.PlayerGold
import com.example.ui.theme.PlayerRed
import com.example.ui.theme.TextPrimary
import kotlin.math.hypot

@Composable
fun LudoBoardCanvas(
  gameState: LudoGameState,
  onTokenTap: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val boardDescription = stringResource(R.string.cd_ludo_board)
  val infinite = rememberInfiniteTransition(label = "token_halo")
  val haloPulse by infinite.animateFloat(
    initialValue = 0.7f,
    targetValue = 1.28f,
    animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
    label = "halo_scale",
  )

  // Animate each of the 16 tokens smoothly across grid coordinates
  val animatedPositions =
    gameState.tokens.map { token ->
      val target = LudoGameEngine.tokenToGridPoint(token)
      val animCol by animateFloatAsState(
        targetValue = target.col,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "col_${token.id}",
      )
      val animRow by animateFloatAsState(
        targetValue = target.row,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "row_${token.id}",
      )
      token to (animCol to animRow)
    }

  Canvas(
    modifier =
      modifier
        .fillMaxWidth()
        .aspectRatio(1f)
        .clip(RoundedCornerShape(18.dp))
        .background(ObsidianVoid)
        .border(1.5.dp, CrimsonCore.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
        .semantics { contentDescription = boardDescription }
        .testTag("ludo_board_canvas")
        .pointerInput(gameState.tokens, gameState.validTokenIds, gameState.activeGlobalMode) {
          detectTapGestures { offset ->
            val cell = size.width / 15f
            val tapCol = (offset.x / cell) - 0.5f
            val tapRow = (offset.y / cell) - 0.5f

            val candidates =
              gameState.tokens
                .filter { token ->
                  token.id in gameState.validTokenIds ||
                    (gameState.activeGlobalMode == com.example.model.TestingMode.GOD_MODE && !token.isFinished)
                }
                .map { token ->
                  val pt = LudoGameEngine.tokenToGridPoint(token)
                  val dist = hypot(pt.col - tapCol, pt.row - tapRow)
                  token to dist
                }
                .filter { it.second <= 1.25f }
                .sortedWith(
                  compareBy<Pair<com.example.model.LudoToken, Float>> {
                    if (it.first.id in gameState.validTokenIds) 0 else 1
                  }.thenBy { it.second }
                )

            candidates.firstOrNull()?.let { (token, _) -> onTokenTap(token.id) }
          }
        }
  ) {
    val cell = size.width / 15f

    // 1. Base grid track cells
    for (r in 0..14) {
      for (c in 0..14) {
        val inYard = (c < 6 && r < 6) || (c >= 9 && r < 6) || (c < 6 && r >= 9) || (c >= 9 && r >= 9)
        val inCenter = c in 6..8 && r in 6..8
        if (!inYard && !inCenter) {
          drawRect(
            color = ObsidianCard,
            topLeft = Offset(c * cell, r * cell),
            size = Size(cell, cell),
          )
          drawRect(
            color = BorderSubtle,
            topLeft = Offset(c * cell, r * cell),
            size = Size(cell, cell),
            style = Stroke(width = 1.2f),
          )
        }
      }
    }

    // 2. Colored home stretches + start cells
    drawColoredCell(1, 6, cell, PlayerRed.copy(alpha = 0.72f))
    for (c in 1..5) drawColoredCell(c, 7, cell, PlayerRed.copy(alpha = 0.42f))

    drawColoredCell(8, 1, cell, PlayerGold.copy(alpha = 0.72f))
    for (r in 1..5) drawColoredCell(7, r, cell, PlayerGold.copy(alpha = 0.42f))

    drawColoredCell(13, 8, cell, PlayerCyan.copy(alpha = 0.72f))
    for (c in 9..13) drawColoredCell(c, 7, cell, PlayerCyan.copy(alpha = 0.42f))

    drawColoredCell(6, 13, cell, PlayerEmerald.copy(alpha = 0.72f))
    for (r in 9..13) drawColoredCell(7, r, cell, PlayerEmerald.copy(alpha = 0.42f))

    // 3. Safe star indicators on global safe squares
    LudoGameEngine.safeGlobalIndices.forEach { idx ->
      val (c, r) = LudoGameEngine.outerTrackCoords[idx]
      drawSafeDiamond(c, r, cell)
    }

    // 4. Four corner yards
    drawYard(0, 0, cell, PlayerRed, gameState.currentTurn == PlayerColor.RED)
    drawYard(9, 0, cell, PlayerGold, gameState.currentTurn == PlayerColor.GOLD)
    drawYard(9, 9, cell, PlayerCyan, gameState.currentTurn == PlayerColor.CYAN)
    drawYard(0, 9, cell, PlayerEmerald, gameState.currentTurn == PlayerColor.EMERALD)

    // 5. Center finish triangles (6..8, 6..8)
    val left = 6f * cell
    val top = 6f * cell
    val right = 9f * cell
    val bottom = 9f * cell
    val cx = 7.5f * cell
    val cy = 7.5f * cell

    drawTriangle(Offset(left, top), Offset(left, bottom), Offset(cx, cy), PlayerRed.copy(alpha = 0.75f))
    drawTriangle(Offset(left, top), Offset(right, top), Offset(cx, cy), PlayerGold.copy(alpha = 0.75f))
    drawTriangle(Offset(right, top), Offset(right, bottom), Offset(cx, cy), PlayerCyan.copy(alpha = 0.75f))
    drawTriangle(Offset(left, bottom), Offset(right, bottom), Offset(cx, cy), PlayerEmerald.copy(alpha = 0.75f))
    drawRect(
      color = TextPrimary.copy(alpha = 0.35f),
      topLeft = Offset(left, top),
      size = Size(3f * cell, 3f * cell),
      style = Stroke(width = 2f),
    )

    // 6. Group overlapping tokens slightly so stacked tokens remain visible
    val grouped = animatedPositions.groupBy { (_, pos) -> "${(pos.first * 2).toInt()}_${(pos.second * 2).toInt()}" }

    grouped.values.forEach { cluster ->
      cluster.forEachIndexed { idx, (token, pos) ->
        val stackOffset =
          if (cluster.size <= 1) Offset.Zero
          else {
            val angle = (idx * 2f * Math.PI / cluster.size).toFloat()
            Offset(kotlin.math.cos(angle) * cell * 0.16f, kotlin.math.sin(angle) * cell * 0.16f)
          }
        val center = Offset((pos.first + 0.5f) * cell, (pos.second + 0.5f) * cell) + stackOffset
        val isMovable = token.id in gameState.validTokenIds
        val radius = cell * 0.33f

        if (isMovable) {
          drawCircle(
            color = token.player.color.copy(alpha = 0.45f),
            radius = radius * 1.45f * haloPulse,
            center = center,
          )
          drawCircle(
            color = TextPrimary,
            radius = radius * 1.18f,
            center = center,
            style = Stroke(width = 2.5f),
          )
        }

        // Token shadow & body
        drawCircle(color = ObsidianVoid.copy(alpha = 0.85f), radius = radius * 1.06f, center = center + Offset(0f, 2.5f))
        drawCircle(color = token.player.color, radius = radius, center = center)
        drawCircle(color = TextPrimary.copy(alpha = 0.85f), radius = radius * 0.44f, center = center)
        drawCircle(color = ObsidianVoid, radius = radius * 0.22f, center = center)
      }
    }
  }
}

private fun DrawScope.drawColoredCell(col: Int, row: Int, cell: Float, color: Color) {
  drawRect(color = color, topLeft = Offset(col * cell, row * cell), size = Size(cell, cell))
  drawRect(color = BorderSubtle, topLeft = Offset(col * cell, row * cell), size = Size(cell, cell), style = Stroke(1.2f))
}

private fun DrawScope.drawSafeDiamond(col: Int, row: Int, cell: Float) {
  val cx = (col + 0.5f) * cell
  val cy = (row + 0.5f) * cell
  val r = cell * 0.24f
  val path =
    Path().apply {
      moveTo(cx, cy - r)
      lineTo(cx + r, cy)
      lineTo(cx, cy + r)
      lineTo(cx - r, cy)
      close()
    }
  drawPath(path, color = TextPrimary.copy(alpha = 0.55f), style = Stroke(width = 1.8f))
}

private fun DrawScope.drawYard(startCol: Int, startRow: Int, cell: Float, color: Color, isActiveTurn: Boolean) {
  val left = startCol * cell
  val top = startRow * cell
  val sizePx = 6f * cell
  drawRect(color = color.copy(alpha = if (isActiveTurn) 0.28f else 0.16f), topLeft = Offset(left, top), size = Size(sizePx, sizePx))
  drawRect(
    color = if (isActiveTurn) color else color.copy(alpha = 0.5f),
    topLeft = Offset(left + 2f, top + 2f),
    size = Size(sizePx - 4f, sizePx - 4f),
    style = Stroke(width = if (isActiveTurn) 3.5f else 1.8f),
  )
  // Inner pad
  val pad = cell * 0.9f
  drawRoundRect(
    color = ObsidianElevated.copy(alpha = 0.92f),
    topLeft = Offset(left + pad, top + pad),
    size = Size(sizePx - pad * 2f, sizePx - pad * 2f),
    cornerRadius = CornerRadius(cell * 0.4f, cell * 0.4f),
  )
  // 4 slot sockets
  val slots = listOf(1.5f to 1.5f, 3.5f to 1.5f, 1.5f to 3.5f, 3.5f to 3.5f)
  slots.forEach { (dc, dr) ->
    val center = Offset((startCol + dc + 0.5f) * cell, (startRow + dr + 0.5f) * cell)
    drawCircle(color = color.copy(alpha = 0.45f), radius = cell * 0.42f, center = center)
    drawCircle(color = color, radius = cell * 0.42f, center = center, style = Stroke(1.8f))
  }
}

private fun DrawScope.drawTriangle(p1: Offset, p2: Offset, p3: Offset, color: Color) {
  val path =
    Path().apply {
      moveTo(p1.x, p1.y)
      lineTo(p2.x, p2.y)
      lineTo(p3.x, p3.y)
      close()
    }
  drawPath(path, color = color)
}
