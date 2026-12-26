package com.aethercontrol.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.BitmapFactory
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.aethercontrol.layout.MloControl
import com.aethercontrol.layout.MloInputMapper
import com.aethercontrol.layout.MloLayout
import com.aethercontrol.network.NetworkManager
import com.aethercontrol.ui.theme.AetherColors
import java.io.File
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Dynamically renders any imported Monect (.mlo) control layout at its exact
 * normalized coordinates with multi-touch support, icon drawables, analog sticks,
 * triggers, D-pads, sliders, touchpads, and multi-page switching.
 */
@Composable
fun MloLayoutCanvas(
    layout: MloLayout,
    networkManager: NetworkManager,
    onSwitchLayout: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    var currentPageIndex by remember(layout.id) { mutableStateOf(0) }
    var showOverlayControls by remember { mutableStateOf(true) }

    // Apply layout orientation & fullscreen mode while this layout is active
    DisposableEffect(layout.id, layout.orientation, layout.isFullScreen) {
        val activity = context.findActivity()
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val window = activity?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }

        if (activity != null) {
            activity.requestedOrientation = when (layout.orientation.lowercase()) {
                "portrait" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                "landscape" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                else -> prevOrientation
            }
        }
        if (layout.isFullScreen && insetsController != null) {
            insetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
        }

        onDispose {
            activity?.requestedOrientation = prevOrientation
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val safePageIndex = currentPageIndex.coerceIn(0, (layout.pages.size - 1).coerceAtLeast(0))
    val page = layout.pages.getOrNull(safePageIndex)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(AetherColors.Background),
    ) {
        val canvasWidth = maxWidth
        val canvasHeight = maxHeight

        // Pre-assign fallback stick indices so sticks without explicit axis IDs map to LS then RS
        var joystickCounter = 0
        page?.controls?.forEach { control ->
            val shape = control.shape
            val x = canvasWidth * shape.left
            val y = canvasHeight * shape.top
            val w = (canvasWidth * shape.width).coerceAtLeast(16.dp)
            val h = (canvasHeight * shape.height).coerceAtLeast(16.dp)

            val controlModifier = Modifier
                .offset(x = x, y = y)
                .size(width = w, height = h)

            when (control) {
                is MloControl.Button -> MloButtonView(
                    control = control,
                    layout = layout,
                    networkManager = networkManager,
                    modifier = controlModifier,
                )
                is MloControl.Joystick -> {
                    val fallbackIndex = (joystickCounter++).coerceAtMost(1)
                    MloJoystickView(
                        control = control,
                        layout = layout,
                        fallbackStickIndex = fallbackIndex,
                        networkManager = networkManager,
                        modifier = controlModifier,
                    )
                }
                is MloControl.DPad -> MloDPadView(
                    control = control,
                    layout = layout,
                    networkManager = networkManager,
                    modifier = controlModifier,
                )
                is MloControl.Touchpad -> MloTouchpadView(
                    control = control,
                    layout = layout,
                    networkManager = networkManager,
                    modifier = controlModifier,
                )
                is MloControl.Slider -> MloSliderView(
                    control = control,
                    layout = layout,
                    networkManager = networkManager,
                    modifier = controlModifier,
                )
            }
        }

        // Compact floating overlay controls (top-center so corners remain clear for LT/RT/LB/RB)
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
                .alpha(if (showOverlayControls) 0.85f else 0.25f)
                .background(AetherColors.Surface.copy(alpha = 0.82f), RoundedCornerShape(20.dp))
                .border(1.dp, AetherColors.Border, RoundedCornerShape(20.dp))
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    Icons.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = AetherColors.TextPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }

            if (layout.pages.size > 1) {
                layout.pages.forEachIndexed { idx, p ->
                    val selected = idx == safePageIndex
                    TextButton(
                        onClick = { currentPageIndex = idx },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.height(26.dp),
                    ) {
                        Text(
                            text = p.name.ifBlank { "P${idx + 1}" },
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) AetherColors.PrimaryLight else AetherColors.TextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            } else {
                Text(
                    text = layout.name,
                    color = AetherColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            IconButton(
                onClick = onSwitchLayout,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    Icons.Filled.Layers,
                    contentDescription = "Switch Layout",
                    tint = AetherColors.PrimaryLight,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun MloButtonView(
    control: MloControl.Button,
    layout: MloLayout,
    networkManager: NetworkManager,
    modifier: Modifier,
) {
    var pressed by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val upBitmap = rememberDrawableBitmap(layout.resolveDrawable(control.upIcon))
    val downBitmap = rememberDrawableBitmap(layout.resolveDrawable(control.downIcon))
    val upBgBitmap = rememberDrawableBitmap(layout.resolveDrawable(control.upBackground))
    val downBgBitmap = rememberDrawableBitmap(layout.resolveDrawable(control.downBackground))

    val activeIcon = if (pressed) downBitmap ?: upBitmap else upBitmap ?: downBitmap
    val activeBg = if (pressed) downBgBitmap ?: upBgBitmap else upBgBitmap ?: downBgBitmap

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .then(
                if (activeIcon == null && activeBg == null) {
                    Modifier
                        .background(
                            if (pressed) AetherColors.Gamepad.copy(alpha = 0.55f)
                            else AetherColors.SurfaceVariant.copy(alpha = 0.72f),
                            RoundedCornerShape(10.dp),
                        )
                        .border(
                            1.5.dp,
                            if (pressed) AetherColors.Gamepad else AetherColors.Border,
                            RoundedCornerShape(10.dp),
                        )
                } else {
                    Modifier.alpha(if (pressed) 0.72f else 1f)
                }
            )
            .pointerInput(control) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    triggerGamepadHaptic(context)
                    MloInputMapper.dispatchActions(
                        actions = control.downInputs,
                        isDownFallback = true,
                        networkManager = networkManager,
                    )
                    waitForUpOrCancellation()
                    pressed = false
                    MloInputMapper.dispatchActions(
                        actions = control.upInputs,
                        isDownFallback = false,
                        networkManager = networkManager,
                    )
                }
            },
    ) {
        if (activeBg != null) {
            Image(
                bitmap = activeBg,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (activeIcon != null) {
            Image(
                bitmap = activeIcon,
                contentDescription = control.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (activeBg == null) {
            Text(
                text = control.name.ifBlank { "BTN" },
                color = AetherColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MloJoystickView(
    control: MloControl.Joystick,
    layout: MloLayout,
    fallbackStickIndex: Int,
    networkManager: NetworkManager,
    modifier: Modifier,
) {
    val bgBitmap = rememberDrawableBitmap(layout.resolveDrawable(control.background))
    val ballBitmap = rememberDrawableBitmap(layout.resolveDrawable(control.ball))
    val axisX = MloInputMapper.mapJoystickAxis(control.xAxis, isX = true, fallbackIndex = fallbackStickIndex)
    val axisY = MloInputMapper.mapJoystickAxis(control.yAxis, isX = false, fallbackIndex = fallbackStickIndex)

    var thumbOffset by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .pointerInput(control, axisX, axisY) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = (min(size.width, size.height) * 0.36f).coerceAtLeast(1f)

                    fun update(pos: Offset) {
                        val delta = pos - center
                        val dist = hypot(delta.x, delta.y)
                        val clamped = if (dist > maxRadius) {
                            Offset(delta.x / dist * maxRadius, delta.y / dist * maxRadius)
                        } else {
                            delta
                        }
                        thumbOffset = clamped
                        networkManager.sendGamepadAxis(axisX, (clamped.x / maxRadius).coerceIn(-1f, 1f))
                        networkManager.sendGamepadAxis(axisY, (clamped.y / maxRadius).coerceIn(-1f, 1f))
                    }

                    update(down.position)
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.pressed) {
                            update(change.position)
                            change.consume()
                        } else {
                            break
                        }
                    } while (true)

                    thumbOffset = Offset.Zero
                    networkManager.sendGamepadAxis(axisX, 0f)
                    networkManager.sendGamepadAxis(axisY, 0f)
                }
            },
    ) {
        val diameter = minOf(maxWidth, maxHeight)
        val thumbSize = diameter * 0.42f

        if (bgBitmap != null) {
            Image(
                bitmap = bgBitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                Modifier
                    .size(diameter)
                    .background(AetherColors.SurfaceVariant.copy(alpha = 0.55f), CircleShape)
                    .border(2.dp, AetherColors.Border.copy(alpha = 0.85f), CircleShape),
            )
        }

        val offsetPx = IntOffset(thumbOffset.x.roundToInt(), thumbOffset.y.roundToInt())
        if (ballBitmap != null) {
            Image(
                bitmap = ballBitmap,
                contentDescription = control.name.ifBlank { "Joystick" },
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .offset { offsetPx }
                    .size(thumbSize),
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset { offsetPx }
                    .size(thumbSize)
                    .background(AetherColors.Gamepad.copy(alpha = 0.85f), CircleShape)
                    .border(2.dp, Color.White.copy(alpha = 0.35f), CircleShape),
            ) {
                Text(
                    text = if (axisX == 0) "L" else if (axisX == 2) "R" else "",
                    color = Color.White,
                    fontSize = with(density) { (thumbSize.toPx() * 0.3f).toSp() },
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun MloDPadView(
    control: MloControl.DPad,
    layout: MloLayout,
    networkManager: NetworkManager,
    modifier: Modifier,
) {
    val bgBitmap = rememberDrawableBitmap(layout.resolveDrawable(control.background))
    var activeDir by remember { mutableStateOf(0) } // bitmask: 1=up, 2=down, 4=left, 8=right
    val context = LocalContext.current

    fun applyMask(newMask: Int) {
        if (newMask == activeDir) return
        val changed = activeDir xor newMask
        val added = newMask and activeDir.inv()
        if (added != 0) triggerGamepadHaptic(context)
        if (changed and 1 != 0) networkManager.sendGamepadButton(13, (newMask and 1) != 0)
        if (changed and 2 != 0) networkManager.sendGamepadButton(14, (newMask and 2) != 0)
        if (changed and 4 != 0) networkManager.sendGamepadButton(15, (newMask and 4) != 0)
        if (changed and 8 != 0) networkManager.sendGamepadButton(16, (newMask and 8) != 0)
        activeDir = newMask
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .then(
                if (bgBitmap == null) {
                    Modifier
                        .background(AetherColors.SurfaceVariant.copy(alpha = 0.5f), CircleShape)
                        .border(1.5.dp, AetherColors.Border, CircleShape)
                } else Modifier
            )
            .pointerInput(control) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val deadzone = min(size.width, size.height) * 0.14f

                    fun maskFor(pos: Offset): Int {
                        val dx = pos.x - cx
                        val dy = pos.y - cy
                        var m = 0
                        if (dy < -deadzone) m = m or 1
                        if (dy > deadzone) m = m or 2
                        if (dx < -deadzone) m = m or 4
                        if (dx > deadzone) m = m or 8
                        return m
                    }

                    applyMask(maskFor(down.position))
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.pressed) {
                            applyMask(maskFor(change.position))
                            change.consume()
                        } else {
                            break
                        }
                    } while (true)
                    applyMask(0)
                }
            },
    ) {
        if (bgBitmap != null) {
            Image(
                bitmap = bgBitmap,
                contentDescription = control.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = "✚",
                color = AetherColors.TextPrimary.copy(alpha = 0.85f),
                fontSize = 26.sp,
            )
        }
    }
}

@Composable
private fun MloTouchpadView(
    control: MloControl.Touchpad,
    layout: MloLayout,
    networkManager: NetworkManager,
    modifier: Modifier,
) {
    val bgBitmap = rememberDrawableBitmap(layout.resolveDrawable(control.background))
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(AetherColors.Surface.copy(alpha = 0.45f))
            .border(1.dp, AetherColors.Border.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .pointerInput(control) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var lastPos = down.position
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.pressed) {
                            val delta = change.position - lastPos
                            lastPos = change.position
                            val dx = (delta.x * 1.4f).roundToInt()
                            val dy = (delta.y * 1.4f).roundToInt()
                            if (dx != 0 || dy != 0) networkManager.sendMouseMove(dx, dy)
                            change.consume()
                        } else {
                            break
                        }
                    } while (true)
                }
            },
    ) {
        if (bgBitmap != null) {
            Image(
                bitmap = bgBitmap,
                contentDescription = control.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = control.name.ifBlank { "Touchpad" },
                color = AetherColors.TextMuted,
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun MloSliderView(
    control: MloControl.Slider,
    layout: MloLayout,
    networkManager: NetworkManager,
    modifier: Modifier,
) {
    val bgBitmap = rememberDrawableBitmap(layout.resolveDrawable(control.background))
    val axis = if (control.isVertical) {
        MloInputMapper.mapJoystickAxis(control.yAxis, isX = false)
    } else {
        MloInputMapper.mapJoystickAxis(control.xAxis, isX = true)
    }
    var progress by remember { mutableStateOf(0f) } // -1..1

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .background(AetherColors.SurfaceVariant.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .border(1.dp, AetherColors.Border, RoundedCornerShape(12.dp))
            .pointerInput(control, axis) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    fun update(pos: Offset) {
                        val norm = if (control.isVertical) {
                            ((pos.y / size.height.coerceAtLeast(1)) * 2f - 1f).coerceIn(-1f, 1f)
                        } else {
                            ((pos.x / size.width.coerceAtLeast(1)) * 2f - 1f).coerceIn(-1f, 1f)
                        }
                        progress = norm
                        networkManager.sendGamepadAxis(axis, norm)
                    }
                    update(down.position)
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.pressed) {
                            update(change.position)
                            change.consume()
                        } else break
                    } while (true)
                    progress = 0f
                    networkManager.sendGamepadAxis(axis, 0f)
                }
            },
    ) {
        if (bgBitmap != null) {
            Image(
                bitmap = bgBitmap,
                contentDescription = control.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = control.name.ifBlank { "Slider" },
                color = AetherColors.TextSecondary,
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun rememberDrawableBitmap(file: File?): ImageBitmap? {
    return remember(file?.absolutePath) {
        if (file == null || !file.isFile) return@remember null
        runCatching {
            BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
        }.getOrNull()
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Short crisp vibration on every gamepad button press. */
internal fun triggerGamepadHaptic(context: Context, durationMs: Long = 18L) {
    runCatching {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator != null && vibrator.hasVibrator()) {
            vibrator.vibrate(
                VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        }
    }
}
