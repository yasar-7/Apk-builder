package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.UiThemeEntity
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SonicTopBar
import com.example.ui.viewmodel.DesignStudioViewModel
import com.example.ui.viewmodel.PreviewDevice
import com.example.util.Formatters
import kotlin.math.roundToInt

private val STUDIO_COLORS = listOf(
    0xFF162033, 0xFF0C3444, 0xFF22D3EE, 0xFF3B82F6,
    0xFF10B981, 0xFFA78BFA, 0xFFF59E0B, 0xFFEF4444
)

@Composable
fun DesignStudioScreen(
    studioVm: DesignStudioViewModel,
    activeProjectId: String,
    savedThemes: List<UiThemeEntity>,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val state by studioVm.state.collectAsStateWithLifecycle()
    val canUndo by studioVm.canUndo.collectAsStateWithLifecycle()
    val canRedo by studioVm.canRedo.collectAsStateWithLifecycle()
    val selected = state.elements.firstOrNull { it.id == state.selectedId }
    var panelTab by remember { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        SonicTopBar(
            title = "UI Design Studio",
            subtitle = "${state.device.label} • ${state.elements.size} layers",
            actions = {
                IconButton(onClick = studioVm::undo, enabled = canUndo, modifier = Modifier.testTag("studio_undo")) {
                    Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo")
                }
                IconButton(onClick = studioVm::redo, enabled = canRedo, modifier = Modifier.testTag("studio_redo")) {
                    Icon(Icons.AutoMirrored.Outlined.Redo, contentDescription = "Redo")
                }
                IconButton(onClick = studioVm::toggleGrid, modifier = Modifier.testTag("studio_grid")) {
                    Icon(
                        Icons.Outlined.GridOn,
                        contentDescription = "Toggle grid",
                        tint = if (state.showGrid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Device Switcher
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PreviewDevice.entries.forEach { dev ->
                        FilterChip(
                            selected = state.device == dev,
                            onClick = { studioVm.setDevice(dev) },
                            label = { Text(dev.label) }
                        )
                    }
                }
            }

            // Interactive Drag-and-Drop Canvas
            item {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val maxW = maxWidth
                    val canvasW = maxW * state.device.widthRatio
                    val canvasH = when (state.device) {
                        PreviewDevice.PHONE -> 340.dp
                        PreviewDevice.TABLET -> 280.dp
                        PreviewDevice.TV -> 200.dp
                    }
                    Box(
                        modifier = Modifier
                            .width(canvasW)
                            .height(canvasH)
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(state.bgStartHex), Color(state.bgEndHex))
                                )
                            )
                            .border(2.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
                            .drawBehind {
                                if (state.showGrid) {
                                    val stepX = size.width / 8f
                                    val stepY = size.height / 8f
                                    val lineColor = Color.White.copy(alpha = 0.06f)
                                    for (i in 1..7) {
                                        drawLine(lineColor, Offset(stepX * i, 0f), Offset(stepX * i, size.height), 1f)
                                        drawLine(lineColor, Offset(0f, stepY * i), Offset(size.width, stepY * i), 1f)
                                    }
                                }
                            }
                    ) {
                        val cwPx = with(androidx.compose.ui.platform.LocalDensity.current) { canvasW.toPx() }
                        val chPx = with(androidx.compose.ui.platform.LocalDensity.current) { canvasH.toPx() }

                        state.elements.sortedBy { it.zIndex }.forEach { el ->
                            val isSel = el.id == state.selectedId
                            val bgBrush = if (el.gradientEnabled) {
                                Brush.linearGradient(listOf(Color(el.bgHex), Color(el.accentHex).copy(alpha = 0.65f)))
                            } else {
                                Brush.linearGradient(listOf(Color(el.bgHex), Color(el.bgHex)))
                            }
                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset((el.x * cwPx).roundToInt(), (el.y * chPx).roundToInt())
                                    }
                                    .size(width = canvasW * el.width, height = canvasH * el.height)
                                    .graphicsLayer { rotationZ = el.rotationDeg }
                                    .shadow(el.shadowDp.dp, RoundedCornerShape(el.cornerRadiusDp.dp))
                                    .alpha(el.alpha)
                                    .clip(RoundedCornerShape(el.cornerRadiusDp.dp))
                                    .background(bgBrush)
                                    .border(
                                        width = if (isSel) 2.dp else el.borderWidthDp.dp,
                                        color = if (isSel) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = if (el.glassEffect) 0.25f else 0.1f),
                                        shape = RoundedCornerShape(el.cornerRadiusDp.dp)
                                    )
                                    .clickable { studioVm.selectElement(el.id) }
                                    .pointerInput(el.id, state.snapToGrid) {
                                        detectDragGestures(
                                            onDragStart = { studioVm.selectElement(el.id) },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                studioVm.moveSelectedBy(
                                                    dragAmount.x / cwPx,
                                                    dragAmount.y / chPx
                                                )
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = el.text,
                                    fontSize = el.fontSizeSp.sp,
                                    fontWeight = FontWeight(el.fontWeight.coerceIn(300, 800)),
                                    color = if (el.type == "BUTTON") Color(0xFF06151C) else Color.White,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }
            }

            // Quick Add Element Row
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("CARD", "BUTTON", "TEXT", "BADGE").forEach { type ->
                        FilledTonalButton(onClick = { studioVm.addElement(type) }) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(type)
                        }
                    }
                }
            }

            // Inspector tabs
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Style", "Layout", "Layers", "Themes").forEachIndexed { idx, label ->
                        FilterChip(
                            selected = panelTab == idx,
                            onClick = { panelTab = idx },
                            label = { Text(label) }
                        )
                    }
                }
            }

            when (panelTab) {
                0 -> if (selected != null) {
                    item {
                        GlassCard {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Text("Editing: ${selected.name}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                IconButton(onClick = studioVm::deleteSelected) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete layer", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                            OutlinedTextField(
                                value = selected.text,
                                onValueChange = { v -> studioVm.updateSelected({ it.copy(text = v) }, recordUndo = false) },
                                label = { Text("Layer Label") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Fill Colour", style = MaterialTheme.typography.labelMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                                STUDIO_COLORS.forEach { hex ->
                                    Surface(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clickable { studioVm.updateSelected({ it.copy(bgHex = hex) }) },
                                        shape = CircleShape,
                                        color = Color(hex),
                                        border = BorderStroke(
                                            if (selected.bgHex == hex) 2.dp else 1.dp,
                                            if (selected.bgHex == hex) Color.White else Color.Gray.copy(0.4f)
                                        )
                                    ) {}
                                }
                            }
                            SliderLabeled("Corner Radius (${selected.cornerRadiusDp.roundToInt()}dp)", selected.cornerRadiusDp, 0f..32f) { v ->
                                studioVm.updateSelected({ it.copy(cornerRadiusDp = v) }, recordUndo = false)
                            }
                            SliderLabeled("Transparency (${(selected.alpha * 100).roundToInt()}%)", selected.alpha, 0.25f..1f) { v ->
                                studioVm.updateSelected({ it.copy(alpha = v) }, recordUndo = false)
                            }
                            SliderLabeled("Shadow (${selected.shadowDp.roundToInt()}dp)", selected.shadowDp, 0f..20f) { v ->
                                studioVm.updateSelected({ it.copy(shadowDp = v) }, recordUndo = false)
                            }
                            SliderLabeled("Border (${selected.borderWidthDp.roundToInt()}dp)", selected.borderWidthDp, 0f..4f) { v ->
                                studioVm.updateSelected({ it.copy(borderWidthDp = v) }, recordUndo = false)
                            }
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Text("Liquid Glass Effect", style = MaterialTheme.typography.bodySmall)
                                Switch(selected.glassEffect, { v -> studioVm.updateSelected({ it.copy(glassEffect = v) }) })
                            }
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Text("Gradient Fill", style = MaterialTheme.typography.bodySmall)
                                Switch(selected.gradientEnabled, { v -> studioVm.updateSelected({ it.copy(gradientEnabled = v) }) })
                            }
                        }
                    }
                }

                1 -> if (selected != null) {
                    item {
                        GlassCard {
                            SliderLabeled("Width (${(selected.width * 100).roundToInt()}%)", selected.width, 0.18f..0.96f) { v ->
                                studioVm.updateSelected({ it.copy(width = v) }, recordUndo = false)
                            }
                            SliderLabeled("Height (${(selected.height * 100).roundToInt()}%)", selected.height, 0.06f..0.55f) { v ->
                                studioVm.updateSelected({ it.copy(height = v) }, recordUndo = false)
                            }
                            SliderLabeled("Rotate (${selected.rotationDeg.roundToInt()}°)", selected.rotationDeg, -45f..45f) { v ->
                                studioVm.updateSelected({ it.copy(rotationDeg = v) }, recordUndo = false)
                            }
                            SliderLabeled("Font Size (${selected.fontSizeSp.roundToInt()}sp)", selected.fontSizeSp, 9f..24f) { v ->
                                studioVm.updateSelected({ it.copy(fontSizeSp = v) }, recordUndo = false)
                            }
                            SliderLabeled("Font Weight (${selected.fontWeight})", selected.fontWeight.toFloat(), 300f..800f) { v ->
                                val rounded = (v / 100f).roundToInt() * 100
                                studioVm.updateSelected({ it.copy(fontWeight = rounded) }, recordUndo = false)
                            }
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Text("Snap to Grid", style = MaterialTheme.typography.bodySmall)
                                Switch(state.snapToGrid, { studioVm.toggleSnap() })
                            }
                        }
                    }
                }

                2 -> {
                    items(state.elements.sortedByDescending { it.zIndex }, key = { it.id }) { el ->
                        GlassCard(
                            onClick = { studioVm.selectElement(el.id) },
                            borderColor = if (el.id == state.selectedId) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(0.5f)
                        ) {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Column {
                                    Text(el.name, style = MaterialTheme.typography.titleSmall)
                                    Text("${el.type} • Z:${el.zIndex} • ${el.text}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                3 -> {
                    item {
                        GlassCard {
                            OutlinedTextField(
                                value = state.themeName,
                                onValueChange = studioVm::setThemeName,
                                label = { Text("Theme Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        studioVm.saveThemeToDb(activeProjectId) {
                                            onNotify("Saved theme '${state.themeName}'.")
                                        }
                                    },
                                    modifier = Modifier.weight(1f).testTag("studio_save_theme_btn")
                                ) {
                                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Save")
                                }
                                OutlinedButton(
                                    onClick = {
                                        Formatters.shareText(context, studioVm.exportCurrentThemeJson(), "Export Theme JSON")
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Export")
                                }
                            }
                        }
                    }
                    item { SectionHeader("Saved Themes (${savedThemes.size})") }
                    items(savedThemes, key = { it.id }) { theme ->
                        GlassCard(onClick = { studioVm.loadTheme(theme); onNotify("Loaded '${theme.name}'.") }) {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(theme.name, style = MaterialTheme.typography.titleSmall)
                                    Text(Formatters.shortDate(theme.updatedAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { studioVm.duplicateTheme(theme) }) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate theme")
                                }
                                IconButton(onClick = { studioVm.deleteTheme(theme) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete theme", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SliderLabeled(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}
