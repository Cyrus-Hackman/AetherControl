package com.aethercontrol.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aethercontrol.layout.MloLayout
import com.aethercontrol.layout.MloRepository
import com.aethercontrol.network.NetworkManager
import com.aethercontrol.ui.theme.AetherColors
import kotlinx.coroutines.launch
import kotlin.math.*

/**
 * Gamepad Screen
 *
 * Provides a full virtual gamepad with:
 * - D-Pad (left side)
 * - Analog left stick (tracks finger position from center)
 * - Face buttons A/B/X/Y (right side)
 * - Shoulder buttons LB/RB/LT/RT
 * - Start/Select/Guide
 *
 * Analog sticks use relative touch tracking from the initial press point,
 * not fixed position (feels like a real controller).
 */
@Composable
fun GamepadScreen(networkManager: NetworkManager, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember(context) { MloRepository(context) }

    var savedLayouts by remember { mutableStateOf<List<MloLayout>>(emptyList()) }
    var activeLayout by remember { mutableStateOf<MloLayout?>(null) }
    var showLayoutDialog by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    var isImporting by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val loaded = repository.listLayouts()
        savedLayouts = loaded
        val selectedId = repository.getSelectedLayoutId()
        activeLayout = if (selectedId != null) loaded.firstOrNull { it.id == selectedId } else null
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isImporting = true
            importError = null
            val result = repository.importFromUri(uri)
            result.onSuccess { imported ->
                savedLayouts = repository.listLayouts()
                repository.setSelectedLayoutId(imported.id)
                activeLayout = imported
                showLayoutDialog = false
            }.onFailure { err ->
                importError = err.message ?: "Failed to import .mlo layout file."
            }
            isImporting = false
        }
    }

    if (activeLayout != null) {
        MloLayoutCanvas(
            layout = activeLayout!!,
            networkManager = networkManager,
            onSwitchLayout = { showLayoutDialog = true },
            onBack = onBack,
        )
    } else {
        Box(
            Modifier
                .fillMaxSize()
                .background(AetherColors.Background)
        ) {
            // Top bar
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, null, tint = AetherColors.TextSecondary)
                    }
                    Text("Gamepad", color = AetherColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                TextButton(
                    onClick = { showLayoutDialog = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Icon(
                        Icons.Filled.Layers,
                        contentDescription = null,
                        tint = AetherColors.PrimaryLight,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Layouts", color = AetherColors.PrimaryLight, fontSize = 13.sp)
                }
            }

            // Shoulder buttons row
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 56.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ShoulderBtn("LT", AetherColors.Gamepad) { networkManager.sendGamepadButton(6, it) }
                    ShoulderBtn("LB", AetherColors.Gamepad) { networkManager.sendGamepadButton(4, it) }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SmallBtn("SEL") { networkManager.sendGamepadButton(8, it) }
                    SmallBtn("⊕") { networkManager.sendGamepadButton(10, it) }
                    SmallBtn("STA") { networkManager.sendGamepadButton(9, it) }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ShoulderBtn("RT", AetherColors.Gamepad) { networkManager.sendGamepadButton(7, it) }
                    ShoulderBtn("RB", AetherColors.Gamepad) { networkManager.sendGamepadButton(5, it) }
                }
            }

            // Main control area
            Row(
                Modifier.fillMaxSize().padding(top = 120.dp, bottom = 8.dp, start = 8.dp, end = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left side: D-Pad + Left Stick
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    DPad(networkManager)
                    AnalogStick(
                        label = "L",
                        axisX = 0,
                        axisY = 1,
                        buttonId = 11,
                        networkManager = networkManager,
                    )
                }

                // Right side: Face buttons + Right Stick
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    FaceButtons(networkManager)
                    AnalogStick(
                        label = "R",
                        axisX = 2,
                        axisY = 3,
                        buttonId = 12,
                        networkManager = networkManager,
                    )
                }
            }
        }
    }

    if (showLayoutDialog) {
        MloLayoutManagerDialog(
            layouts = savedLayouts,
            activeLayoutId = activeLayout?.id,
            isImporting = isImporting,
            importError = importError,
            onImportClick = { filePicker.launch(arrayOf("*/*")) },
            onSelectBuiltIn = {
                repository.setSelectedLayoutId(null)
                activeLayout = null
                showLayoutDialog = false
            },
            onSelectLayout = { layout ->
                repository.setSelectedLayoutId(layout.id)
                activeLayout = layout
                showLayoutDialog = false
            },
            onDeleteLayout = { layout ->
                scope.launch {
                    repository.deleteLayout(layout.id)
                    val updated = repository.listLayouts()
                    savedLayouts = updated
                    if (activeLayout?.id == layout.id) {
                        activeLayout = null
                    }
                }
            },
            onDismiss = {
                importError = null
                showLayoutDialog = false
            },
        )
    }
}

@Composable
private fun MloLayoutManagerDialog(
    layouts: List<MloLayout>,
    activeLayoutId: String?,
    isImporting: Boolean,
    importError: String?,
    onImportClick: () -> Unit,
    onSelectBuiltIn: () -> Unit,
    onSelectLayout: (MloLayout) -> Unit,
    onDeleteLayout: (MloLayout) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AetherColors.Surface,
        title = {
            Text(
                text = "Controller Layouts (.mlo)",
                color = AetherColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onImportClick,
                    enabled = !isImporting,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = AetherColors.Primary),
                ) {
                    if (isImporting) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Importing...")
                    } else {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Import .mlo Layout")
                    }
                }

                if (importError != null) {
                    Text(
                        text = importError,
                        color = AetherColors.Error,
                        fontSize = 12.sp,
                    )
                }

                // Built-in default option
                LayoutOptionRow(
                    title = "Built-in Gamepad",
                    subtitle = "Default AetherControl layout",
                    selected = activeLayoutId == null,
                    onClick = onSelectBuiltIn,
                    onDelete = null,
                )

                if (layouts.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(layouts, key = { it.id }) { layout ->
                            val controlCount = layout.pages.sumOf { it.controls.size }
                            val sub = buildString {
                                append("$controlCount controls")
                                if (layout.pages.size > 1) append(" · ${layout.pages.size} pages")
                                if (layout.author.isNotBlank()) append(" · ${layout.author}")
                            }
                            LayoutOptionRow(
                                title = layout.name,
                                subtitle = sub,
                                selected = activeLayoutId == layout.id,
                                onClick = { onSelectLayout(layout) },
                                onDelete = { onDeleteLayout(layout) },
                            )
                        }
                    }
                } else {
                    Text(
                        text = "No .mlo layouts imported yet. Tap \"Import .mlo Layout\" to add xbox-360-v1.mlo or any Monect layout.",
                        color = AetherColors.TextSecondary,
                        fontSize = 12.sp,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = AetherColors.PrimaryLight)
            }
        },
    )
}

@Composable
private fun LayoutOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (selected) AetherColors.Primary.copy(alpha = 0.18f) else AetherColors.SurfaceVariant,
                RoundedCornerShape(10.dp),
            )
            .border(
                1.dp,
                if (selected) AetherColors.PrimaryLight else AetherColors.Border,
                RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = AetherColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = AetherColors.TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onDelete != null) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "Delete layout",
                    tint = AetherColors.TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else if (selected) {
            Icon(
                Icons.Filled.CheckCircle,
                contentDescription = "Active",
                tint = AetherColors.PrimaryLight,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
fun AnalogStick(label: String, axisX: Int, axisY: Int, buttonId: Int, networkManager: NetworkManager) {
    val stickRadius = 60.dp
    var thumbOffset by remember { mutableStateOf(Offset.Zero) }
    val maxRadius = 50f
    val context = LocalContext.current

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(stickRadius * 2),
    ) {
        // Background circle
        Box(
            Modifier
                .size(stickRadius * 2)
                .background(AetherColors.SurfaceVariant, CircleShape)
                .border(2.dp, AetherColors.Border, CircleShape)
        )

        // Thumb
        Box(
            Modifier
                .offset(
                    x = (thumbOffset.x / maxRadius * 50).dp,
                    y = (thumbOffset.y / maxRadius * 50).dp,
                )
                .size(48.dp)
                .background(AetherColors.Gamepad, CircleShape)
                .border(2.dp, AetherColors.Gamepad.copy(0.6f), CircleShape)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        triggerGamepadHaptic(context)
                        networkManager.sendGamepadButton(buttonId, true)
                        var origin = down.position
                        do {
                            val event = awaitPointerEvent()
                            val pointer = event.changes.firstOrNull() ?: break
                            val delta = pointer.position - origin
                            val clamped = Offset(
                                delta.x.coerceIn(-maxRadius, maxRadius),
                                delta.y.coerceIn(-maxRadius, maxRadius),
                            )
                            thumbOffset = clamped
                            networkManager.sendGamepadAxis(axisX, clamped.x / maxRadius)
                            networkManager.sendGamepadAxis(axisY, clamped.y / maxRadius)
                            pointer.consume()
                        } while (event.changes.any { it.pressed })
                        // Release
                        thumbOffset = Offset.Zero
                        networkManager.sendGamepadAxis(axisX, 0f)
                        networkManager.sendGamepadAxis(axisY, 0f)
                        networkManager.sendGamepadButton(buttonId, false)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun DPad(networkManager: NetworkManager) {
    val dSize = 36.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        DPadBtn("▲", dSize) {
            networkManager.sendGamepadButton(13, it)
        }
        Row {
            DPadBtn("◀", dSize) {
                networkManager.sendGamepadButton(15, it)
            }
            Spacer(Modifier.size(dSize))
            DPadBtn("▶", dSize) {
                networkManager.sendGamepadButton(16, it)
            }
        }
        DPadBtn("▼", dSize) {
            networkManager.sendGamepadButton(14, it)
        }
    }
}

@Composable
fun DPadBtn(label: String, size: androidx.compose.ui.unit.Dp, onPress: (Boolean) -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Box(
        Modifier
            .size(size)
            .background(
                if (pressed) AetherColors.SurfaceVariant else AetherColors.Surface,
                RoundedCornerShape(4.dp),
            )
            .border(1.dp, AetherColors.Border, RoundedCornerShape(4.dp))
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    pressed = true
                    triggerGamepadHaptic(context)
                    onPress(true)
                    tryAwaitRelease()
                    pressed = false
                    onPress(false)
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = AetherColors.TextPrimary, fontSize = 16.sp)
    }
}

@Composable
fun FaceButtons(networkManager: NetworkManager) {
    val faceSize = 52.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FaceBtn("Y", AetherColors.Warning, faceSize) { networkManager.sendGamepadButton(3, it) }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            FaceBtn("X", Color(0xFF4FC3F7), faceSize) { networkManager.sendGamepadButton(2, it) }
            Spacer(Modifier.size(faceSize))
            FaceBtn("B", AetherColors.Error, faceSize) { networkManager.sendGamepadButton(1, it) }
        }
        FaceBtn("A", AetherColors.Success, faceSize) { networkManager.sendGamepadButton(0, it) }
    }
}

@Composable
fun FaceBtn(label: String, color: Color, size: androidx.compose.ui.unit.Dp, onPress: (Boolean) -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Box(
        Modifier
            .size(size)
            .background(
                if (pressed) color.copy(0.6f) else color.copy(0.2f),
                CircleShape,
            )
            .border(2.dp, color.copy(0.7f), CircleShape)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    pressed = true
                    triggerGamepadHaptic(context)
                    onPress(true)
                    tryAwaitRelease()
                    pressed = false
                    onPress(false)
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = color, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun ShoulderBtn(label: String, color: Color, onPress: (Boolean) -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Box(
        Modifier
            .width(72.dp)
            .height(32.dp)
            .background(
                if (pressed) color.copy(0.5f) else color.copy(0.15f),
                RoundedCornerShape(8.dp),
            )
            .border(1.dp, color.copy(0.4f), RoundedCornerShape(8.dp))
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    pressed = true
                    triggerGamepadHaptic(context)
                    onPress(true)
                    tryAwaitRelease()
                    pressed = false
                    onPress(false)
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SmallBtn(label: String, onPress: (Boolean) -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Box(
        Modifier
            .size(40.dp)
            .background(
                if (pressed) AetherColors.SurfaceVariant else AetherColors.Surface,
                CircleShape,
            )
            .border(1.dp, AetherColors.Border, CircleShape)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    pressed = true
                    triggerGamepadHaptic(context)
                    onPress(true)
                    tryAwaitRelease()
                    pressed = false
                    onPress(false)
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = AetherColors.TextSecondary, fontSize = 10.sp)
    }
}
