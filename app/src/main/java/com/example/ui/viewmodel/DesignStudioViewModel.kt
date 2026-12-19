package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SonicDatabase
import com.example.data.local.UiThemeEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class PreviewDevice(val label: String, val widthRatio: Float, val aspect: Float) {
    PHONE("Phone", 0.62f, 0.48f),
    TABLET("Tablet", 0.92f, 0.72f),
    TV("Android TV", 0.96f, 1.77f)
}

data class StudioElement(
    val id: String,
    val name: String,
    val type: String, // CARD, BUTTON, TEXT, BADGE, HERO
    val text: String,
    val x: Float, // normalized 0..1
    val y: Float, // normalized 0..1
    val width: Float,
    val height: Float,
    val rotationDeg: Float = 0f,
    val cornerRadiusDp: Float = 16f,
    val bgHex: Long = 0xFF162033,
    val accentHex: Long = 0xFF22D3EE,
    val alpha: Float = 0.88f,
    val borderWidthDp: Float = 1f,
    val shadowDp: Float = 6f,
    val glassEffect: Boolean = true,
    val gradientEnabled: Boolean = true,
    val fontWeight: Int = 600,
    val fontSizeSp: Float = 14f,
    val zIndex: Int = 0
)

data class StudioCanvasState(
    val themeName: String = "Sonic Glass Dark",
    val device: PreviewDevice = PreviewDevice.PHONE,
    val showGrid: Boolean = true,
    val snapToGrid: Boolean = true,
    val bgStartHex: Long = 0xFF0B0F19,
    val bgEndHex: Long = 0xFF111D33,
    val elements: List<StudioElement> = defaultStudioElements(),
    val selectedId: String? = "hero_card"
)

fun defaultStudioElements(): List<StudioElement> = listOf(
    StudioElement(
        id = "hero_card",
        name = "Hero Glass Card",
        type = "HERO",
        text = "SONIC WORKSPACE",
        x = 0.08f, y = 0.08f, width = 0.84f, height = 0.24f,
        cornerRadiusDp = 22f, bgHex = 0xFF132238, accentHex = 0xFF22D3EE,
        alpha = 0.82f, glassEffect = true, gradientEnabled = true, fontWeight = 700, fontSizeSp = 17f, zIndex = 0
    ),
    StudioElement(
        id = "status_badge",
        name = "Health Badge",
        type = "BADGE",
        text = "READY • CI v4",
        x = 0.12f, y = 0.37f, width = 0.44f, height = 0.09f,
        cornerRadiusDp = 24f, bgHex = 0xFF0C3444, accentHex = 0xFF10B981,
        alpha = 0.92f, glassEffect = false, gradientEnabled = false, fontWeight = 600, fontSizeSp = 11f, zIndex = 1
    ),
    StudioElement(
        id = "info_card",
        name = "Feature Card",
        type = "CARD",
        text = "Adaptive Layout Card",
        x = 0.08f, y = 0.50f, width = 0.84f, height = 0.20f,
        cornerRadiusDp = 18f, bgHex = 0xFF162033, accentHex = 0xFF3B82F6,
        alpha = 0.90f, glassEffect = true, gradientEnabled = false, fontWeight = 500, fontSizeSp = 13f, zIndex = 2
    ),
    StudioElement(
        id = "cta_button",
        name = "Primary Action",
        type = "BUTTON",
        text = "BUILD APK",
        x = 0.14f, y = 0.78f, width = 0.72f, height = 0.12f,
        cornerRadiusDp = 16f, bgHex = 0xFF22D3EE, accentHex = 0xFF3B82F6,
        alpha = 1f, glassEffect = false, gradientEnabled = true, fontWeight = 700, fontSizeSp = 14f, zIndex = 3
    )
)

class DesignStudioViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = SonicDatabase.getInstance(application.applicationContext).dao()

    private val _state = MutableStateFlow(StudioCanvasState())
    val state: StateFlow<StudioCanvasState> = _state.asStateFlow()

    private val undoStack = ArrayDeque<StudioCanvasState>()
    private val redoStack = ArrayDeque<StudioCanvasState>()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private fun pushUndo() {
        if (undoStack.size >= 25) undoStack.removeFirst()
        undoStack.addLast(_state.value)
        redoStack.clear()
        syncHistoryFlags()
    }

    private fun syncHistoryFlags() {
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.addLast(_state.value)
        _state.value = undoStack.removeLast()
        syncHistoryFlags()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.addLast(_state.value)
        _state.value = redoStack.removeLast()
        syncHistoryFlags()
    }

    fun setDevice(device: PreviewDevice) {
        _state.value = _state.value.copy(device = device)
    }

    fun toggleGrid() {
        _state.value = _state.value.copy(showGrid = !_state.value.showGrid)
    }

    fun toggleSnap() {
        _state.value = _state.value.copy(snapToGrid = !_state.value.snapToGrid)
    }

    fun setThemeName(name: String) {
        _state.value = _state.value.copy(themeName = name)
    }

    fun setBackground(startHex: Long, endHex: Long) {
        pushUndo()
        _state.value = _state.value.copy(bgStartHex = startHex, bgEndHex = endHex)
    }

    fun selectElement(id: String?) {
        _state.value = _state.value.copy(selectedId = id)
    }

    fun addElement(type: String) {
        pushUndo()
        val id = "${type.lowercase()}_${UUID.randomUUID().toString().take(5)}"
        val maxZ = (_state.value.elements.maxOfOrNull { it.zIndex } ?: 0) + 1
        val item = StudioElement(
            id = id,
            name = "$type Layer $maxZ",
            type = type,
            text = when (type) {
                "BUTTON" -> "ACTION"
                "TEXT" -> "Display Headline"
                "BADGE" -> "NEW TAG"
                else -> "Glass Surface"
            },
            x = 0.16f, y = 0.25f,
            width = if (type == "BADGE") 0.36f else 0.68f,
            height = if (type == "CARD") 0.18f else 0.10f,
            cornerRadiusDp = if (type == "BADGE") 24f else 16f,
            bgHex = if (type == "BUTTON") 0xFF22D3EE else 0xFF162033,
            zIndex = maxZ
        )
        _state.value = _state.value.copy(
            elements = _state.value.elements + item,
            selectedId = id
        )
    }

    fun moveSelectedBy(dxNorm: Float, dyNorm: Float) {
        val sel = _state.value.selectedId ?: return
        val snap = _state.value.snapToGrid
        _state.value = _state.value.copy(
            elements = _state.value.elements.map { el ->
                if (el.id != sel) el else {
                    var nx = (el.x + dxNorm).coerceIn(0f, (1f - el.width).coerceAtLeast(0f))
                    var ny = (el.y + dyNorm).coerceIn(0f, (1f - el.height).coerceAtLeast(0f))
                    if (snap) {
                        nx = (Math.round(nx * 20f) / 20f)
                        ny = (Math.round(ny * 20f) / 20f)
                    }
                    el.copy(x = nx, y = ny)
                }
            }
        )
    }

    fun updateSelected(transform: (StudioElement) -> StudioElement, recordUndo: Boolean = true) {
        val sel = _state.value.selectedId ?: return
        if (recordUndo) pushUndo()
        _state.value = _state.value.copy(
            elements = _state.value.elements.map { if (it.id == sel) transform(it) else it }
        )
    }

    fun deleteSelected() {
        val sel = _state.value.selectedId ?: return
        pushUndo()
        val remaining = _state.value.elements.filterNot { it.id == sel }
        _state.value = _state.value.copy(elements = remaining, selectedId = remaining.lastOrNull()?.id)
    }

    fun resetCanvas() {
        pushUndo()
        _state.value = StudioCanvasState()
    }

    fun saveThemeToDb(projectId: String, onSaved: () -> Unit = {}) {
        val snapshot = _state.value
        val json = serializeState(snapshot)
        viewModelScope.launch {
            dao.upsertUiTheme(
                UiThemeEntity(
                    id = UUID.randomUUID().toString(),
                    projectId = projectId,
                    name = snapshot.themeName.ifBlank { "Untitled Theme" },
                    configJson = json,
                    isDefault = false,
                    updatedAt = System.currentTimeMillis()
                )
            )
            onSaved()
        }
    }

    fun loadTheme(theme: UiThemeEntity) {
        pushUndo()
        _state.value = deserializeState(theme.name, theme.configJson)
    }

    fun duplicateTheme(theme: UiThemeEntity) {
        viewModelScope.launch {
            dao.upsertUiTheme(
                theme.copy(
                    id = UUID.randomUUID().toString(),
                    name = "${theme.name} (Copy)",
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun deleteTheme(theme: UiThemeEntity) {
        viewModelScope.launch { dao.deleteUiTheme(theme.id) }
    }

    fun exportCurrentThemeJson(): String = serializeState(_state.value)

    private fun serializeState(s: StudioCanvasState): String = JSONObject().apply {
        put("themeName", s.themeName)
        put("bgStartHex", s.bgStartHex)
        put("bgEndHex", s.bgEndHex)
        put("elements", JSONArray().apply {
            s.elements.forEach { el ->
                put(JSONObject().apply {
                    put("id", el.id)
                    put("name", el.name)
                    put("type", el.type)
                    put("text", el.text)
                    put("x", el.x.toDouble())
                    put("y", el.y.toDouble())
                    put("width", el.width.toDouble())
                    put("height", el.height.toDouble())
                    put("rotationDeg", el.rotationDeg.toDouble())
                    put("cornerRadiusDp", el.cornerRadiusDp.toDouble())
                    put("bgHex", el.bgHex)
                    put("accentHex", el.accentHex)
                    put("alpha", el.alpha.toDouble())
                    put("borderWidthDp", el.borderWidthDp.toDouble())
                    put("shadowDp", el.shadowDp.toDouble())
                    put("glassEffect", el.glassEffect)
                    put("gradientEnabled", el.gradientEnabled)
                    put("fontWeight", el.fontWeight)
                    put("fontSizeSp", el.fontSizeSp.toDouble())
                    put("zIndex", el.zIndex)
                })
            }
        })
    }.toString(2)

    private fun deserializeState(name: String, jsonText: String): StudioCanvasState = try {
        val o = JSONObject(jsonText)
        val arr = o.optJSONArray("elements") ?: JSONArray()
        val els = (0 until arr.length()).map { i ->
            val e = arr.getJSONObject(i)
            StudioElement(
                id = e.optString("id", "el_$i"),
                name = e.optString("name", "Layer $i"),
                type = e.optString("type", "CARD"),
                text = e.optString("text", "Layer"),
                x = e.optDouble("x", 0.1).toFloat(),
                y = e.optDouble("y", 0.1).toFloat(),
                width = e.optDouble("width", 0.8).toFloat(),
                height = e.optDouble("height", 0.15).toFloat(),
                rotationDeg = e.optDouble("rotationDeg", 0.0).toFloat(),
                cornerRadiusDp = e.optDouble("cornerRadiusDp", 16.0).toFloat(),
                bgHex = e.optLong("bgHex", 0xFF162033),
                accentHex = e.optLong("accentHex", 0xFF22D3EE),
                alpha = e.optDouble("alpha", 0.9).toFloat(),
                borderWidthDp = e.optDouble("borderWidthDp", 1.0).toFloat(),
                shadowDp = e.optDouble("shadowDp", 6.0).toFloat(),
                glassEffect = e.optBoolean("glassEffect", true),
                gradientEnabled = e.optBoolean("gradientEnabled", false),
                fontWeight = e.optInt("fontWeight", 600),
                fontSizeSp = e.optDouble("fontSizeSp", 14.0).toFloat(),
                zIndex = e.optInt("zIndex", i)
            )
        }
        StudioCanvasState(
            themeName = name,
            bgStartHex = o.optLong("bgStartHex", 0xFF0B0F19),
            bgEndHex = o.optLong("bgEndHex", 0xFF111D33),
            elements = els.ifEmpty { defaultStudioElements() },
            selectedId = els.firstOrNull()?.id
        )
    } catch (_: Exception) {
        StudioCanvasState(themeName = name)
    }
}
