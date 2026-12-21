package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.NothingBlack
import com.example.ui.theme.NothingBorder
import com.example.ui.theme.NothingDarkGray
import com.example.ui.theme.NothingDarkSurface
import com.example.ui.theme.NothingGlass
import com.example.ui.theme.NothingGray
import com.example.ui.theme.NothingRed
import com.example.ui.theme.NothingSurfaceElevated
import com.example.ui.theme.NothingWhite

private val TOP_ENTER_SPEC = spring<androidx.compose.ui.unit.IntOffset>(
  dampingRatio = Spring.DampingRatioNoBouncy,
  stiffness = Spring.StiffnessMedium
)
private val BOTTOM_ENTER_SPEC = spring<androidx.compose.ui.unit.IntOffset>(
  dampingRatio = Spring.DampingRatioNoBouncy,
  stiffness = Spring.StiffnessMedium
)
private val DOCK_SLIDE_SPEC = spring<androidx.compose.ui.unit.Dp>(
  dampingRatio = Spring.DampingRatioNoBouncy,
  stiffness = 750f
)

@Composable
fun NothingLoadingBar(
  progressProvider: () -> Float,
  isLoading: Boolean,
  modifier: Modifier = Modifier
) {
  if (!isLoading) return
  LinearProgressIndicator(
    progress = progressProvider,
    modifier = modifier
      .fillMaxWidth()
      .height(2.dp),
    color = NothingRed,
    trackColor = Color.Transparent
  )
}

@Composable
fun NothingTopBar(
  visible: Boolean,
  isDesktopMode: Boolean,
  isLoading: Boolean,
  isRestrictedMode: Boolean,
  showOverflowMenu: Boolean,
  onNewPrompt: () -> Unit,
  onToggleDesktopMode: () -> Unit,
  onReloadOrStop: () -> Unit,
  onToggleOverflowMenu: (Boolean) -> Unit,
  onToggleRestrictedMode: () -> Unit,
  onOpenApiKeys: () -> Unit,
  onOpenInBrowser: () -> Unit,
  onRequestReset: () -> Unit,
  modifier: Modifier = Modifier
) {
  AnimatedVisibility(
    visible = visible,
    enter = slideInVertically(initialOffsetY = { -it }, animationSpec = TOP_ENTER_SPEC) + fadeIn(),
    exit = slideOutVertically(targetOffsetY = { -it }, animationSpec = TOP_ENTER_SPEC) + fadeOut(),
    modifier = modifier
  ) {
    Surface(
      modifier = Modifier.fillMaxWidth(),
      color = NothingGlass,
      shape = RoundedCornerShape(22.dp),
      border = BorderStroke(1.dp, NothingBorder)
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Box(
          modifier = Modifier
            .size(7.dp)
            .background(NothingRed, CircleShape)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "AI STUDIO //",
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            letterSpacing = 1.sp,
            color = NothingWhite
          )
          Text(
            text = if (isDesktopMode) "MODE: DESKTOP // aistudio.google.com" else "aistudio.google.com",
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            color = NothingGray,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }

        // New Prompt (+)
        Surface(
          onClick = onNewPrompt,
          shape = CircleShape,
          color = NothingSurfaceElevated,
          border = BorderStroke(1.dp, NothingBorder),
          modifier = Modifier
            .size(34.dp)
            .testTag("new_prompt_button")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.Add,
              contentDescription = "New Prompt",
              tint = NothingWhite,
              modifier = Modifier.size(18.dp)
            )
          }
        }

        Spacer(modifier = Modifier.width(6.dp))

        // Desktop / Mobile switcher pill
        Surface(
          onClick = onToggleDesktopMode,
          shape = RoundedCornerShape(12.dp),
          color = if (isDesktopMode) NothingRed.copy(alpha = 0.2f) else NothingSurfaceElevated,
          border = BorderStroke(1.dp, if (isDesktopMode) NothingRed else NothingBorder),
          modifier = Modifier
            .height(34.dp)
            .testTag("desktop_mode_toggle")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp)
          ) {
            Icon(
              painter = painterResource(
                if (isDesktopMode) R.drawable.ic_laptop else R.drawable.ic_smartphone
              ),
              contentDescription = "Desktop Mode",
              tint = if (isDesktopMode) NothingRed else NothingWhite,
              modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = if (isDesktopMode) "PC" else "MOB",
              fontFamily = FontFamily.Monospace,
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
              color = if (isDesktopMode) NothingRed else NothingWhite
            )
          }
        }

        Spacer(modifier = Modifier.width(6.dp))

        // Reload / Stop
        Surface(
          onClick = onReloadOrStop,
          shape = CircleShape,
          color = NothingSurfaceElevated,
          border = BorderStroke(1.dp, NothingBorder),
          modifier = Modifier
            .size(34.dp)
            .testTag("reload_button")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (isLoading) Icons.Default.Close else Icons.Default.Refresh,
              contentDescription = stringResource(R.string.reload),
              tint = NothingWhite,
              modifier = Modifier.size(16.dp)
            )
          }
        }

        Spacer(modifier = Modifier.width(6.dp))

        // Overflow menu
        Box {
          Surface(
            onClick = { onToggleOverflowMenu(true) },
            shape = CircleShape,
            color = NothingSurfaceElevated,
            border = BorderStroke(1.dp, NothingBorder),
            modifier = Modifier
              .size(34.dp)
              .testTag("more_options_button")
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = "Menu",
                tint = NothingWhite,
                modifier = Modifier.size(18.dp)
              )
            }
          }

          DropdownMenu(
            expanded = showOverflowMenu,
            onDismissRequest = { onToggleOverflowMenu(false) },
            modifier = Modifier
              .background(NothingDarkSurface)
              .border(1.dp, NothingBorder, RoundedCornerShape(12.dp))
          ) {
            DropdownMenuItem(
              text = {
                Text(
                  text = if (isRestrictedMode) "SECURITY: RESTRICTED" else "SECURITY: ALL DOMAINS",
                  fontFamily = FontFamily.Monospace,
                  fontSize = 11.sp,
                  color = NothingWhite
                )
              },
              leadingIcon = {
                Icon(
                  painter = painterResource(
                    if (isRestrictedMode) R.drawable.ic_shield else R.drawable.ic_security
                  ),
                  contentDescription = null,
                  tint = if (isRestrictedMode) NothingRed else NothingGray,
                  modifier = Modifier.size(20.dp)
                )
              },
              onClick = {
                onToggleOverflowMenu(false)
                onToggleRestrictedMode()
              }
            )

            DropdownMenuItem(
              text = {
                Text(
                  text = "API KEYS //",
                  fontFamily = FontFamily.Monospace,
                  fontSize = 11.sp,
                  color = NothingWhite
                )
              },
              leadingIcon = {
                Icon(
                  painter = painterResource(R.drawable.ic_key),
                  contentDescription = null,
                  tint = NothingWhite,
                  modifier = Modifier.size(20.dp)
                )
              },
              onClick = {
                onToggleOverflowMenu(false)
                onOpenApiKeys()
              }
            )

            DropdownMenuItem(
              text = {
                Text(
                  text = "OPEN IN BROWSER //",
                  fontFamily = FontFamily.Monospace,
                  fontSize = 11.sp,
                  color = NothingWhite
                )
              },
              leadingIcon = {
                Icon(
                  painter = painterResource(R.drawable.ic_open_in_new),
                  contentDescription = null,
                  tint = NothingWhite,
                  modifier = Modifier.size(20.dp)
                )
              },
              onClick = {
                onToggleOverflowMenu(false)
                onOpenInBrowser()
              }
            )

            DropdownMenuItem(
              text = {
                Text(
                  text = "RESET SESSION (CLEAR CACHE) //",
                  fontFamily = FontFamily.Monospace,
                  fontSize = 11.sp,
                  color = NothingRed
                )
              },
              leadingIcon = {
                Icon(
                  painter = painterResource(R.drawable.ic_delete_sweep),
                  contentDescription = null,
                  tint = NothingRed,
                  modifier = Modifier.size(20.dp)
                )
              },
              onClick = {
                onToggleOverflowMenu(false)
                onRequestReset()
              }
            )
          }
        }
      }
    }
  }
}

@Composable
fun NothingBottomDock(
  visible: Boolean,
  canGoBack: Boolean,
  canGoForward: Boolean,
  onGoBack: () -> Unit,
  onGoForward: () -> Unit,
  onGoHome: () -> Unit,
  onOpenApiKeys: () -> Unit,
  onHideBars: () -> Unit,
  modifier: Modifier = Modifier
) {
  AnimatedVisibility(
    visible = visible,
    enter = slideInVertically(initialOffsetY = { it }, animationSpec = BOTTOM_ENTER_SPEC) + fadeIn(),
    exit = slideOutVertically(targetOffsetY = { it }, animationSpec = BOTTOM_ENTER_SPEC) + fadeOut(),
    modifier = modifier
  ) {
    Surface(
      modifier = Modifier.fillMaxWidth(),
      color = NothingGlass,
      shape = RoundedCornerShape(26.dp),
      border = BorderStroke(1.dp, NothingBorder)
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Surface(
          onClick = onGoBack,
          enabled = canGoBack,
          shape = CircleShape,
          color = if (canGoBack) NothingSurfaceElevated else Color.Transparent,
          border = BorderStroke(1.dp, if (canGoBack) NothingBorder else NothingDarkGray),
          modifier = Modifier
            .size(38.dp)
            .testTag("nav_back_button")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Back",
              tint = if (canGoBack) NothingWhite else NothingDarkGray,
              modifier = Modifier.size(18.dp)
            )
          }
        }

        Surface(
          onClick = onGoForward,
          enabled = canGoForward,
          shape = CircleShape,
          color = if (canGoForward) NothingSurfaceElevated else Color.Transparent,
          border = BorderStroke(1.dp, if (canGoForward) NothingBorder else NothingDarkGray),
          modifier = Modifier
            .size(38.dp)
            .testTag("nav_forward_button")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowForward,
              contentDescription = "Forward",
              tint = if (canGoForward) NothingWhite else NothingDarkGray,
              modifier = Modifier.size(18.dp)
            )
          }
        }

        Surface(
          onClick = onGoHome,
          shape = RoundedCornerShape(16.dp),
          color = NothingSurfaceElevated,
          border = BorderStroke(1.dp, NothingBorder),
          modifier = Modifier
            .height(38.dp)
            .testTag("home_button")
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp)
          ) {
            Box(
              modifier = Modifier
                .size(5.dp)
                .background(NothingRed, CircleShape)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "HOME //",
              fontFamily = FontFamily.Monospace,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              letterSpacing = 1.sp,
              color = NothingWhite
            )
          }
        }

        Surface(
          onClick = onOpenApiKeys,
          shape = RoundedCornerShape(16.dp),
          color = NothingSurfaceElevated,
          border = BorderStroke(1.dp, NothingBorder),
          modifier = Modifier.height(38.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp)
          ) {
            Icon(
              painter = painterResource(R.drawable.ic_key),
              contentDescription = null,
              tint = NothingGray,
              modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = "KEYS",
              fontFamily = FontFamily.Monospace,
              fontSize = 11.sp,
              color = NothingGray
            )
          }
        }

        Surface(
          onClick = onHideBars,
          shape = CircleShape,
          color = NothingRed.copy(alpha = 0.15f),
          border = BorderStroke(1.dp, NothingRed.copy(alpha = 0.5f)),
          modifier = Modifier
            .size(38.dp)
            .testTag("hide_bars_button")
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.KeyboardArrowDown,
              contentDescription = stringResource(R.string.hide_controls),
              tint = NothingRed,
              modifier = Modifier.size(20.dp)
            )
          }
        }
      }
    }
  }
}

/**
 * Isolated draggable Nothing OS menu toggle tucked off the right edge by default.
 * Uses GPU-accelerated [graphicsLayer] translation so dragging & edge-tucking run
 * at full display refresh rate (120 FPS) with zero relayout and zero recompositions.
 */
@Composable
fun DraggableNothingMenuToggle(
  showBars: Boolean,
  containerWidthPx: Int,
  containerHeightPx: Int,
  onToggleBars: () -> Unit,
  modifier: Modifier = Modifier
) {
  val haptics = LocalHapticFeedback.current
  val density = androidx.compose.ui.platform.LocalDensity.current
  val topAllowPx = with(density) { 56.dp.toPx() }
  val topBasePx = with(density) { 72.dp.toPx() }
  val bottomMarginPx = with(density) { 48.dp.toPx() }
  var isDragging by remember { mutableStateOf(false) }
  var dragOffsetX by remember { mutableFloatStateOf(0f) }
  var dragOffsetY by remember { mutableFloatStateOf(0f) }
  var buttonWidthPx by remember { mutableIntStateOf(0) }
  var buttonHeightPx by remember { mutableIntStateOf(0) }
  var nodeCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

  val dockOffsetX by animateDpAsState(
    targetValue = if (showBars || isDragging) 0.dp else 78.dp,
    animationSpec = DOCK_SLIDE_SPEC,
    label = "dockOffsetX"
  )

  val borderColor by animateColorAsState(
    targetValue = when {
      isDragging -> NothingWhite
      showBars -> NothingRed
      else -> NothingBorder
    },
    label = "toggleBorderColor"
  )

  Surface(
    shape = RoundedCornerShape(22.dp),
    color = NothingGlass,
    border = BorderStroke(1.5.dp, borderColor),
    shadowElevation = if (isDragging) 14.dp else 8.dp,
    modifier = modifier
      .statusBarsPadding()
      .padding(top = 72.dp)
      .onSizeChanged { size ->
        buttonWidthPx = size.width
        buttonHeightPx = size.height
      }
      .graphicsLayer {
        translationX = dragOffsetX + dockOffsetX.toPx()
        translationY = dragOffsetY
      }
      .onGloballyPositioned { coords ->
        nodeCoords = coords
      }
      .pointerInput(containerWidthPx, containerHeightPx, buttonWidthPx, buttonHeightPx) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          val downRoot = nodeCoords?.localToRoot(down.position) ?: down.position
          var lastRoot = downRoot
          var didDrag = false
          val touchSlopSq = viewConfiguration.touchSlop * viewConfiguration.touchSlop

          while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (change.changedToUp()) {
              if (!didDrag) {
                change.consume()
                onToggleBars()
              }
              isDragging = false
              break
            }

            val currentRoot = nodeCoords?.localToRoot(change.position) ?: change.position
            val delta = currentRoot - lastRoot
            if (!didDrag) {
              val dist = currentRoot - downRoot
              if ((dist.x * dist.x + dist.y * dist.y) > touchSlopSq) {
                didDrag = true
                isDragging = true
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                lastRoot = currentRoot
              }
            } else {
              lastRoot = currentRoot
              change.consume()
              val minX = if (containerWidthPx > 0 && buttonWidthPx > 0) {
                -(containerWidthPx - buttonWidthPx).toFloat().coerceAtLeast(0f)
              } else {
                -1000f
              }
              val maxY = if (containerHeightPx > 0 && buttonHeightPx > 0) {
                (containerHeightPx - buttonHeightPx - topBasePx - bottomMarginPx).coerceAtLeast(0f)
              } else {
                1200f
              }
              dragOffsetX = (dragOffsetX + delta.x).coerceIn(minX, 0f)
              dragOffsetY = (dragOffsetY + delta.y).coerceIn(-topAllowPx, maxY)
            }
          }
        }
      }
      .testTag("toggle_controls_button")
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
      Icon(
        painter = painterResource(R.drawable.ic_drag_indicator),
        contentDescription = "Drag Handle",
        tint = if (isDragging) NothingWhite else NothingGray,
        modifier = Modifier.size(16.dp)
      )
      Spacer(modifier = Modifier.width(4.dp))
      Box(
        modifier = Modifier
          .size(7.dp)
          .background(NothingRed, CircleShape)
      )
      Spacer(modifier = Modifier.width(6.dp))
      if (showBars) {
        Icon(
          imageVector = Icons.Default.Close,
          contentDescription = stringResource(R.string.controls_toggle),
          tint = NothingRed,
          modifier = Modifier.size(16.dp)
        )
      } else {
        Icon(
          painter = painterResource(R.drawable.ic_tune),
          contentDescription = stringResource(R.string.controls_toggle),
          tint = NothingWhite,
          modifier = Modifier.size(16.dp)
        )
      }
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = if (showBars) "CLOSE //" else "MENU //",
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        color = if (showBars) NothingRed else NothingWhite
      )
    }
  }
}

@Composable
fun NothingErrorOverlay(
  message: String,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    modifier = modifier
      .fillMaxSize()
      .padding(24.dp),
    color = NothingBlack.copy(alpha = 0.95f),
    shape = RoundedCornerShape(20.dp),
    border = BorderStroke(1.dp, NothingRed)
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      Box(
        modifier = Modifier
          .size(54.dp)
          .background(NothingRed.copy(alpha = 0.15f), CircleShape)
          .border(1.dp, NothingRed, CircleShape),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Default.Close,
          contentDescription = null,
          tint = NothingRed,
          modifier = Modifier.size(28.dp)
        )
      }
      Spacer(modifier = Modifier.height(18.dp))
      Text(
        text = "ERROR // CONNECTION_FAILED",
        fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = NothingWhite
      )
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = message.ifEmpty { "Check connection and retry." },
        fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.bodySmall,
        color = NothingGray
      )
      Spacer(modifier = Modifier.height(24.dp))
      Button(
        onClick = onRetry,
        colors = ButtonDefaults.buttonColors(
          containerColor = NothingWhite,
          contentColor = NothingBlack
        ),
        shape = RoundedCornerShape(16.dp)
      ) {
        Icon(
          imageVector = Icons.Default.Refresh,
          contentDescription = null,
          modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("RETRY //", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
fun NothingResetDialog(
  onConfirm: () -> Unit,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = NothingDarkSurface,
    shape = RoundedCornerShape(20.dp),
    icon = {
      Box(
        modifier = Modifier
          .size(36.dp)
          .background(NothingRed.copy(alpha = 0.15f), CircleShape),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          painter = painterResource(R.drawable.ic_delete_sweep),
          contentDescription = null,
          tint = NothingRed,
          modifier = Modifier.size(20.dp)
        )
      }
    },
    title = {
      Text(
        text = "RESET SESSION //",
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        color = NothingWhite,
        fontSize = 16.sp
      )
    },
    text = {
      Text(
        text = stringResource(R.string.reset_chat_confirm),
        fontFamily = FontFamily.Monospace,
        color = NothingGray,
        fontSize = 13.sp
      )
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        colors = ButtonDefaults.buttonColors(
          containerColor = NothingRed,
          contentColor = NothingWhite
        ),
        shape = RoundedCornerShape(12.dp)
      ) {
        Text(
          text = "RESET",
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold
        )
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(
          text = "CANCEL",
          fontFamily = FontFamily.Monospace,
          color = NothingGray
        )
      }
    }
  )
}
