package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.ConnectionStatus
import com.example.model.TestingMode
import com.example.ui.theme.BorderCrimson
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonCore
import com.example.ui.theme.CrimsonDeep
import com.example.ui.theme.CrimsonGlow
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusOffline
import com.example.ui.theme.StatusOnline
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun TacticalCard(
  modifier: Modifier = Modifier,
  highlighted: Boolean = false,
  contentPadding: PaddingValues = PaddingValues(14.dp),
  content: @Composable ColumnScope.() -> Unit,
) {
  val borderColor by animateColorAsState(
    targetValue = if (highlighted) CrimsonCore else BorderSubtle,
    animationSpec = tween(220),
    label = "card_border",
  )
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = ObsidianCard,
    border = BorderStroke(1.dp, borderColor),
    tonalElevation = if (highlighted) 6.dp else 2.dp,
  ) {
    Column(
      modifier =
        Modifier.background(
          Brush.verticalGradient(
            listOf(
              if (highlighted) CrimsonGlow.copy(alpha = 0.14f) else Color.Transparent,
              Color.Transparent,
            )
          )
        ).padding(contentPadding),
      content = content,
    )
  }
}

@Composable
fun AnimatedCrimsonButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  testTag: String = "animated_crimson_button",
  enabled: Boolean = true,
  isSecondary: Boolean = false,
  leadingIcon: (@Composable () -> Unit)? = null,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (isPressed && enabled) 0.95f else 1f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
    label = "btn_scale",
  )

  Button(
    onClick = onClick,
    enabled = enabled,
    interactionSource = interactionSource,
    modifier = modifier.scale(scale).minimumInteractiveComponentSize().testTag(testTag),
    shape = RoundedCornerShape(12.dp),
    colors =
      ButtonDefaults.buttonColors(
        containerColor = if (isSecondary) ObsidianElevated else CrimsonCore,
        contentColor = TextPrimary,
        disabledContainerColor = ObsidianElevated.copy(alpha = 0.5f),
        disabledContentColor = TextSecondary,
      ),
    border = BorderStroke(1.dp, if (isSecondary) BorderSubtle else CrimsonBright.copy(alpha = 0.65f)),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
  ) {
    if (leadingIcon != null) {
      leadingIcon()
      Spacer(Modifier.width(8.dp))
    }
    Text(text = text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
  }
}

@Composable
fun LiveConnectionBadge(
  status: ConnectionStatus,
  peerCount: Int,
  modifier: Modifier = Modifier,
) {
  val infinite = rememberInfiniteTransition(label = "live_pulse")
  val pulseAlpha by infinite.animateFloat(
    initialValue = 0.35f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
    label = "pulse_alpha",
  )
  val dotColor =
    when (status) {
      ConnectionStatus.CONNECTED -> StatusOnline
      ConnectionStatus.HOSTING_READY, ConnectionStatus.DISCOVERING, ConnectionStatus.PAIRING_PENDING -> StatusWarning
      ConnectionStatus.ERROR -> StatusDanger
      ConnectionStatus.DISCONNECTED -> StatusOffline
    }
  val label =
    if (peerCount > 0) "$peerCount PAIRED" else status.label.uppercase()

  Row(
    modifier =
      modifier
        .clip(RoundedCornerShape(999.dp))
        .background(ObsidianElevated)
        .border(1.dp, dotColor.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
        .padding(horizontal = 10.dp, vertical = 5.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier =
        Modifier.size(8.dp)
          .clip(CircleShape)
          .background(dotColor.copy(alpha = if (status == ConnectionStatus.DISCONNECTED) 0.7f else pulseAlpha))
    )
    Spacer(Modifier.width(6.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = TextPrimary,
      fontWeight = FontWeight.Bold,
    )
  }
}

@Composable
fun AnimatedDiceCube(
  face: Int?,
  rollTick: Long,
  accentColor: Color,
  size: Dp = 64.dp,
  onClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val targetRot = (rollTick % 4L) * 90f
  val rotation by animateFloatAsState(
    targetValue = targetRot,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
    label = "dice_rot",
  )
  val popScale by animateFloatAsState(
    targetValue = if (rollTick > 0L) 1f else 0.96f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
    label = "dice_pop",
  )

  val activeFace = face ?: 6
  Box(
    modifier =
      modifier
        .size(size)
        .graphicsLayer {
          rotationZ = rotation
          scaleX = popScale
          scaleY = popScale
        }
        .clip(RoundedCornerShape(14.dp))
        .background(
          Brush.linearGradient(
            listOf(ObsidianElevated, ObsidianVoid)
          )
        )
        .border(2.dp, accentColor, RoundedCornerShape(14.dp))
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .semantics { contentDescription = "Dice showing $activeFace" }
        .testTag("animated_dice_cube"),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.size(size * 0.7f)) {
      val r = this.size.minDimension * 0.11f
      val left = this.size.width * 0.22f
      val center = this.size.width * 0.5f
      val right = this.size.width * 0.78f
      val top = this.size.height * 0.22f
      val mid = this.size.height * 0.5f
      val bottom = this.size.height * 0.78f

      val pips =
        when (activeFace) {
          1 -> listOf(Offset(center, mid))
          2 -> listOf(Offset(left, top), Offset(right, bottom))
          3 -> listOf(Offset(left, top), Offset(center, mid), Offset(right, bottom))
          4 -> listOf(Offset(left, top), Offset(right, top), Offset(left, bottom), Offset(right, bottom))
          5 -> listOf(Offset(left, top), Offset(right, top), Offset(center, mid), Offset(left, bottom), Offset(right, bottom))
          else -> listOf(Offset(left, top), Offset(right, top), Offset(left, mid), Offset(right, mid), Offset(left, bottom), Offset(right, bottom))
        }
      pips.forEach { pos ->
        drawCircle(color = accentColor.copy(alpha = 0.28f), radius = r * 1.55f, center = pos)
        drawCircle(color = if (activeFace == 6) CrimsonBright else TextPrimary, radius = r, center = pos)
      }
    }
  }
}

@Composable
fun ModeSwitchCard(
  mode: TestingMode,
  isEnabled: Boolean,
  onToggle: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val borderColor by animateColorAsState(
    targetValue = if (isEnabled) CrimsonCore else BorderSubtle,
    label = "mode_border",
  )
  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .clickable { onToggle(!isEnabled) }
        .testTag("mode_card_${mode.id}"),
    shape = RoundedCornerShape(14.dp),
    color = if (isEnabled) CrimsonDeep.copy(alpha = 0.28f) else ObsidianCard,
    border = BorderStroke(1.dp, borderColor),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = mode.label,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            fontWeight = FontWeight.Bold,
          )
          Spacer(Modifier.width(8.dp))
          Box(
            modifier =
              Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (isEnabled) CrimsonCore else ObsidianElevated)
                .border(1.dp, if (isEnabled) CrimsonBright else BorderCrimson, RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
          ) {
            Text(
              text = if (isEnabled) "ON • ${mode.shortLabel}" else "OFF",
              style = MaterialTheme.typography.labelSmall,
              color = TextPrimary,
            )
          }
        }
        Spacer(Modifier.height(3.dp))
        Text(
          text = mode.description,
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
      }
      Switch(
        checked = isEnabled,
        onCheckedChange = onToggle,
        modifier = Modifier.testTag("mode_switch_${mode.id}"),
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

@Composable
fun SegmentedPartSelector(
  parts: List<String>,
  selectedIndex: Int,
  onSelect: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(ObsidianElevated)
        .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
        .padding(4.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    parts.forEachIndexed { idx, label ->
      val active = idx == selectedIndex
      Box(
        modifier =
          Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) CrimsonCore else Color.Transparent)
            .clickable { onSelect(idx) }
            .padding(vertical = 10.dp, horizontal = 6.dp)
            .testTag("part_tab_${label.lowercase().replace(" ", "_")}"),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = label,
          style = MaterialTheme.typography.labelMedium,
          color = if (active) TextPrimary else TextSecondary,
          fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
          maxLines = 1,
        )
      }
    }
  }
}

