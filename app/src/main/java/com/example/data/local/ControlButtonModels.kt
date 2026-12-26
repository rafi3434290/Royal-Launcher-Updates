package com.example.data.local

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class ControlWidgetType(val label: String) {
    BUTTON("Button"),
    JOYSTICK("Joystick"),
    DRAWER("Drawer"),
    HOTBAR("Hotbar"),
    MOUSE_PAD("Mouse"),
}

data class ControlButtonSpec(
    val id: String = UUID.randomUUID().toString().take(8),
    val label: String,
    val keyCode: String, // Primary keycode (kept for backwards compatibility)
    val extraKeyCodes: List<String> = emptyList(), // Multi-key combos (up to 4 total keys like PojavLauncher)
    val widgetType: ControlWidgetType = ControlWidgetType.BUTTON,
    val xFrac: Float, // 0..1 relative to landscape arena width
    val yFrac: Float, // 0..1 relative to landscape arena height
    val widthDp: Float = 56f,
    val heightDp: Float = 56f,
    val opacity: Float = 0.82f,
    val cornerRadiusDp: Float = 99f, // 0 = square, 12 = rounded, 99 = circle
    val bgColorHex: Long = 0xFF1A1829,
    val strokeColorHex: Long = 0xFF9372FF,
    val strokeWidthDp: Float = 1.5f,
    val isToggle: Boolean = false,
    val isSwipeable: Boolean = false,
    val passThru: Boolean = false,
    val displayInGame: Boolean = true,
    val displayInMenu: Boolean = true,
    val isLocked: Boolean = false,
    val drawerItems: List<String> = emptyList(), // Labels/keys inside collapsible DRAWER widget
) {
    val sizeDp: Float get() = maxOf(widthDp, heightDp)
    val isCircle: Boolean get() = cornerRadiusDp >= 40f
    val allKeys: List<String> get() = (listOf(keyCode) + extraKeyCodes).filter { it.isNotBlank() }.distinct().take(4)
}

object ControlLayoutSerializer {
    fun encode(buttons: List<ControlButtonSpec>): String {
        val arr = JSONArray()
        buttons.forEach { b ->
            arr.put(
                JSONObject().apply {
                    put("id", b.id)
                    put("label", b.label)
                    put("keyCode", b.keyCode)
                    put("extraKeyCodes", JSONArray(b.extraKeyCodes))
                    put("widgetType", b.widgetType.name)
                    put("xFrac", b.xFrac.toDouble())
                    put("yFrac", b.yFrac.toDouble())
                    put("widthDp", b.widthDp.toDouble())
                    put("heightDp", b.heightDp.toDouble())
                    put("opacity", b.opacity.toDouble())
                    put("cornerRadiusDp", b.cornerRadiusDp.toDouble())
                    put("bgColorHex", b.bgColorHex)
                    put("strokeColorHex", b.strokeColorHex)
                    put("strokeWidthDp", b.strokeWidthDp.toDouble())
                    put("isToggle", b.isToggle)
                    put("isSwipeable", b.isSwipeable)
                    put("passThru", b.passThru)
                    put("displayInGame", b.displayInGame)
                    put("displayInMenu", b.displayInMenu)
                    put("isLocked", b.isLocked)
                    put("drawerItems", JSONArray(b.drawerItems))
                }
            )
        }
        return arr.toString()
    }

    fun decode(json: String): List<ControlButtonSpec> {
        return runCatching {
            val rootTrim = json.trim()
            if (rootTrim.startsWith("{") && rootTrim.contains("mControlDataList")) {
                return@runCatching importFromPojavJson(rootTrim)
            }
            val arr = JSONArray(rootTrim)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val legacySize = o.optDouble("sizeDp", 56.0).toFloat()
                    val legacyCircle = o.optBoolean("isCircle", true)
                    val extraArr = o.optJSONArray("extraKeyCodes")
                    val extras = buildList {
                        if (extraArr != null) {
                            for (j in 0 until extraArr.length()) add(extraArr.getString(j))
                        }
                    }
                    val drawerArr = o.optJSONArray("drawerItems")
                    val dItems = buildList {
                        if (drawerArr != null) {
                            for (j in 0 until drawerArr.length()) add(drawerArr.getString(j))
                        }
                    }
                    val wType = runCatching {
                        ControlWidgetType.valueOf(o.optString("widgetType", ControlWidgetType.BUTTON.name))
                    }.getOrDefault(ControlWidgetType.BUTTON)

                    add(
                        ControlButtonSpec(
                            id = o.optString("id", "btn_$i"),
                            label = o.optString("label", "KEY"),
                            keyCode = o.optString("keyCode", "KEY_SPACE"),
                            extraKeyCodes = extras,
                            widgetType = wType,
                            xFrac = o.optDouble("xFrac", 0.5).toFloat().coerceIn(0.05f, 0.95f),
                            yFrac = o.optDouble("yFrac", 0.5).toFloat().coerceIn(0.08f, 0.94f),
                            widthDp = o.optDouble("widthDp", legacySize.toDouble()).toFloat().coerceIn(36f, 260f),
                            heightDp = o.optDouble("heightDp", legacySize.toDouble()).toFloat().coerceIn(36f, 160f),
                            opacity = o.optDouble("opacity", 0.82).toFloat().coerceIn(0.15f, 1.0f),
                            cornerRadiusDp = o.optDouble("cornerRadiusDp", if (legacyCircle) 99.0 else 12.0).toFloat().coerceIn(0f, 99f),
                            bgColorHex = o.optLong("bgColorHex", 0xFF1A1829),
                            strokeColorHex = o.optLong("strokeColorHex", 0xFF9372FF),
                            strokeWidthDp = o.optDouble("strokeWidthDp", 1.5).toFloat().coerceIn(0f, 5f),
                            isToggle = o.optBoolean("isToggle", false),
                            isSwipeable = o.optBoolean("isSwipeable", false),
                            passThru = o.optBoolean("passThru", false),
                            displayInGame = o.optBoolean("displayInGame", true),
                            displayInMenu = o.optBoolean("displayInMenu", true),
                            isLocked = o.optBoolean("isLocked", false),
                            drawerItems = dItems,
                        )
                    )
                }
            }
        }.getOrDefault(defaultButtons())
    }

    /**
     * Exports the layout using PojavLauncher's real `controlmap` JSON schema
     * (`mControlDataList`, `mControlDrawerDataList`, `scaledAt`, `keycodes`, `dynamicX/Y`).
     */
    fun exportToPojavJson(buttons: List<ControlButtonSpec>): String {
        val controlData = JSONArray()
        val drawerData = JSONArray()

        buttons.forEach { b ->
            if (b.widgetType == ControlWidgetType.DRAWER) {
                val subButtons = JSONArray()
                b.drawerItems.forEachIndexed { idx, key ->
                    subButtons.put(JSONObject().apply {
                        put("name", key.removePrefix("KEY_").removePrefix("MOUSE_").take(5))
                        put("keycodes", JSONArray().put(keyToLwjglCode(key)))
                        put("width", 52.0)
                        put("height", 44.0)
                        put("opacity", b.opacity.toDouble())
                        put("bgColor", b.bgColorHex.toInt())
                        put("strokeColor", b.strokeColorHex.toInt())
                        put("strokeWidth", b.strokeWidthDp.toInt())
                        put("cornerRadius", 20f)
                        put("isToggle", false)
                        put("passThruEnabled", false)
                        put("displayInGame", b.displayInGame)
                        put("displayInMenu", b.displayInMenu)
                        put("dynamicX", "${b.xFrac}")
                        put("dynamicY", "${(b.yFrac + (idx + 1) * 0.08f).coerceAtMost(0.95f)}")
                    })
                }
                drawerData.put(JSONObject().apply {
                    put("orientation", "FREE")
                    put("properties", JSONObject().apply {
                        put("name", b.label)
                        put("width", b.widthDp.toDouble())
                        put("height", b.heightDp.toDouble())
                        put("opacity", b.opacity.toDouble())
                        put("bgColor", b.bgColorHex.toInt())
                        put("strokeColor", b.strokeColorHex.toInt())
                        put("strokeWidth", b.strokeWidthDp.toInt())
                        put("cornerRadius", b.cornerRadiusDp.toDouble())
                        put("dynamicX", "${b.xFrac} * \${screen_width}")
                        put("dynamicY", "${b.yFrac} * \${screen_height}")
                        put("displayInGame", b.displayInGame)
                        put("displayInMenu", b.displayInMenu)
                    })
                    put("buttonProperties", subButtons)
                })
            } else {
                val codes = JSONArray()
                b.allKeys.forEach { codes.put(keyToLwjglCode(it)) }
                controlData.put(JSONObject().apply {
                    put("name", b.label)
                    put("widgetType", b.widgetType.name)
                    put("keycodes", codes)
                    put("width", b.widthDp.toDouble())
                    put("height", b.heightDp.toDouble())
                    put("opacity", b.opacity.toDouble())
                    put("cornerRadius", b.cornerRadiusDp.toDouble())
                    put("bgColor", b.bgColorHex.toInt())
                    put("strokeColor", b.strokeColorHex.toInt())
                    put("strokeWidth", b.strokeWidthDp.toInt())
                    put("isToggle", b.isToggle)
                    put("isSwipeable", b.isSwipeable)
                    put("passThruEnabled", b.passThru)
                    put("displayInGame", b.displayInGame)
                    put("displayInMenu", b.displayInMenu)
                    put("dynamicX", "${b.xFrac} * \${screen_width}")
                    put("dynamicY", "${b.yFrac} * \${screen_height}")
                })
            }
        }

        return JSONObject().apply {
            put("version", 8)
            put("scaledAt", 100)
            put("defaultCtrl", true)
            put("mControlDataList", controlData)
            put("mControlDrawerDataList", drawerData)
        }.toString(2)
    }

    /** Imports real PojavLauncher `controlmap` JSON files into Royal Launcher controls. */
    fun importFromPojavJson(rawJson: String): List<ControlButtonSpec> {
        val root = JSONObject(rawJson)
        val result = mutableListOf<ControlButtonSpec>()

        val list = root.optJSONArray("mControlDataList") ?: JSONArray()
        for (i in 0 until list.length()) {
            val o = list.getJSONObject(i)
            val codes = o.optJSONArray("keycodes")
            val mappedKeys = buildList {
                if (codes != null) {
                    for (j in 0 until codes.length()) add(lwjglCodeToKey(codes.optInt(j, 32)))
                }
            }.ifEmpty { listOf("KEY_SPACE") }
            val wType = runCatching {
                ControlWidgetType.valueOf(o.optString("widgetType", ControlWidgetType.BUTTON.name))
            }.getOrDefault(ControlWidgetType.BUTTON)

            result.add(
                ControlButtonSpec(
                    id = "pojav_$i",
                    label = o.optString("name", "BTN").take(10),
                    keyCode = mappedKeys.first(),
                    extraKeyCodes = mappedKeys.drop(1).take(3),
                    widgetType = wType,
                    xFrac = parseDynamicFraction(o.optString("dynamicX"), 0.5f),
                    yFrac = parseDynamicFraction(o.optString("dynamicY"), 0.5f),
                    widthDp = o.optDouble("width", 54.0).toFloat().coerceIn(36f, 260f),
                    heightDp = o.optDouble("height", 54.0).toFloat().coerceIn(36f, 160f),
                    opacity = o.optDouble("opacity", 0.8).toFloat().coerceIn(0.15f, 1.0f),
                    cornerRadiusDp = o.optDouble("cornerRadius", 16.0).toFloat().coerceIn(0f, 99f),
                    bgColorHex = o.optInt("bgColor", 0xFF1A1829.toInt()).toLong() and 0xFFFFFFFFL,
                    strokeColorHex = o.optInt("strokeColor", 0xFF9372FF.toInt()).toLong() and 0xFFFFFFFFL,
                    strokeWidthDp = o.optDouble("strokeWidth", 1.5).toFloat().coerceIn(0f, 5f),
                    isToggle = o.optBoolean("isToggle", false),
                    isSwipeable = o.optBoolean("isSwipeable", false),
                    passThru = o.optBoolean("passThruEnabled", false),
                    displayInGame = o.optBoolean("displayInGame", true),
                    displayInMenu = o.optBoolean("displayInMenu", true),
                )
            )
        }

        val drawers = root.optJSONArray("mControlDrawerDataList") ?: JSONArray()
        for (i in 0 until drawers.length()) {
            val d = drawers.getJSONObject(i)
            val props = d.optJSONObject("properties") ?: continue
            val subArr = d.optJSONArray("buttonProperties") ?: JSONArray()
            val subKeys = buildList {
                for (j in 0 until subArr.length()) {
                    val kc = subArr.getJSONObject(j).optJSONArray("keycodes")
                    if (kc != null && kc.length() > 0) add(lwjglCodeToKey(kc.optInt(0, 69)))
                }
            }.ifEmpty { listOf("KEY_F5", "KEY_F3", "KEY_TAB") }
            result.add(
                ControlButtonSpec(
                    id = "drawer_$i",
                    label = props.optString("name", "MENU").take(8),
                    keyCode = "DRAWER_TOGGLE",
                    widgetType = ControlWidgetType.DRAWER,
                    xFrac = parseDynamicFraction(props.optString("dynamicX"), 0.90f),
                    yFrac = parseDynamicFraction(props.optString("dynamicY"), 0.22f),
                    widthDp = props.optDouble("width", 54.0).toFloat().coerceIn(40f, 96f),
                    heightDp = props.optDouble("height", 44.0).toFloat().coerceIn(36f, 80f),
                    opacity = props.optDouble("opacity", 0.85).toFloat().coerceIn(0.2f, 1f),
                    cornerRadiusDp = 12f,
                    drawerItems = subKeys,
                )
            )
        }
        return result.ifEmpty { defaultButtons() }
    }

    private fun parseDynamicFraction(expr: String, fallback: Float): Float {
        if (expr.isBlank()) return fallback
        val numMatch = Regex("([0-9]*\\.?[0-9]+)").find(expr)?.groupValues?.getOrNull(1)?.toFloatOrNull()
        return if (numMatch != null && numMatch in 0f..1f) numMatch.coerceIn(0.05f, 0.95f) else fallback
    }

    // --- Built-in Presets ---

    fun defaultButtons(): List<ControlButtonSpec> = listOf(
        ControlButtonSpec("joy", "MOVE", "JOY_WASD", widgetType = ControlWidgetType.JOYSTICK, xFrac = 0.14f, yFrac = 0.68f, widthDp = 128f, heightDp = 128f, opacity = 0.82f, cornerRadiusDp = 99f),
        ControlButtonSpec("sprint", "RUN", "KEY_LCTRL", xFrac = 0.14f, yFrac = 0.34f, widthDp = 50f, heightDp = 50f, isToggle = true, cornerRadiusDp = 99f),
        ControlButtonSpec("jump", "JMP", "KEY_SPACE", xFrac = 0.89f, yFrac = 0.74f, widthDp = 68f, heightDp = 68f, opacity = 0.88f, isSwipeable = true, cornerRadiusDp = 99f),
        ControlButtonSpec("sneak", "SNK", "KEY_LSHIFT", xFrac = 0.75f, yFrac = 0.82f, widthDp = 52f, heightDp = 52f, isToggle = true, cornerRadiusDp = 99f),
        ControlButtonSpec("atk", "PRI", "MOUSE_LEFT", xFrac = 0.89f, yFrac = 0.48f, widthDp = 60f, heightDp = 60f, bgColorHex = 0xFF332663, strokeColorHex = 0xFFCFC2FF, cornerRadiusDp = 99f),
        ControlButtonSpec("use", "SEC", "MOUSE_RIGHT", xFrac = 0.76f, yFrac = 0.56f, widthDp = 56f, heightDp = 56f, cornerRadiusDp = 99f),
        ControlButtonSpec("hotbar", "HOTBAR", "HOTBAR_1_9", widgetType = ControlWidgetType.HOTBAR, xFrac = 0.50f, yFrac = 0.90f, widthDp = 250f, heightDp = 38f, cornerRadiusDp = 10f, opacity = 0.78f),
        ControlButtonSpec("inv", "INV", "KEY_E", xFrac = 0.82f, yFrac = 0.22f, widthDp = 50f, heightDp = 42f, cornerRadiusDp = 12f),
        ControlButtonSpec("esc", "ESC", "KEY_ESCAPE", xFrac = 0.08f, yFrac = 0.16f, widthDp = 48f, heightDp = 40f, cornerRadiusDp = 12f),
        ControlButtonSpec(
            id = "drawer_main", label = "EXTRA", keyCode = "DRAWER_TOGGLE",
            widgetType = ControlWidgetType.DRAWER, xFrac = 0.92f, yFrac = 0.22f, widthDp = 56f, heightDp = 42f, cornerRadiusDp = 12f,
            drawerItems = listOf("KEY_F5", "KEY_F3", "KEY_T", "KEY_TAB", "KEY_Q", "KEY_F"),
        ),
    )

    fun pojavClassicButtons(): List<ControlButtonSpec> = listOf(
        ControlButtonSpec("w", "W", "KEY_W", xFrac = 0.15f, yFrac = 0.52f, widthDp = 52f, heightDp = 52f, cornerRadiusDp = 8f),
        ControlButtonSpec("a", "A", "KEY_A", xFrac = 0.08f, yFrac = 0.68f, widthDp = 52f, heightDp = 52f, cornerRadiusDp = 8f),
        ControlButtonSpec("s", "S", "KEY_S", xFrac = 0.15f, yFrac = 0.83f, widthDp = 52f, heightDp = 52f, cornerRadiusDp = 8f),
        ControlButtonSpec("d", "D", "KEY_D", xFrac = 0.22f, yFrac = 0.68f, widthDp = 52f, heightDp = 52f, cornerRadiusDp = 8f),
        ControlButtonSpec("shift", "◈", "KEY_LSHIFT", xFrac = 0.15f, yFrac = 0.68f, widthDp = 46f, heightDp = 46f, isToggle = true, cornerRadiusDp = 99f, bgColorHex = 0xFF28243E),
        ControlButtonSpec("pri", "PRI", "MOUSE_LEFT", xFrac = 0.88f, yFrac = 0.44f, widthDp = 58f, heightDp = 54f, cornerRadiusDp = 10f),
        ControlButtonSpec("sec", "SEC", "MOUSE_RIGHT", xFrac = 0.78f, yFrac = 0.54f, widthDp = 56f, heightDp = 52f, cornerRadiusDp = 10f),
        ControlButtonSpec("jmp", "JMP", "KEY_SPACE", xFrac = 0.88f, yFrac = 0.74f, widthDp = 64f, heightDp = 64f, cornerRadiusDp = 99f),
        ControlButtonSpec("gui", "GUI", "KEY_F1", xFrac = 0.07f, yFrac = 0.14f, widthDp = 48f, heightDp = 38f, cornerRadiusDp = 8f),
        ControlButtonSpec("debug", "DBG", "KEY_F3", xFrac = 0.16f, yFrac = 0.14f, widthDp = 48f, heightDp = 38f, cornerRadiusDp = 8f),
        ControlButtonSpec("chat", "CHAT", "KEY_T", xFrac = 0.80f, yFrac = 0.14f, widthDp = 52f, heightDp = 38f, cornerRadiusDp = 8f),
        ControlButtonSpec("tab", "TAB", "KEY_TAB", xFrac = 0.89f, yFrac = 0.14f, widthDp = 48f, heightDp = 38f, cornerRadiusDp = 8f),
        ControlButtonSpec("inv", "INV", "KEY_E", xFrac = 0.78f, yFrac = 0.86f, widthDp = 50f, heightDp = 40f, cornerRadiusDp = 8f),
        ControlButtonSpec("mouse", "MOUSE", "MOUSE_TOGGLE", widgetType = ControlWidgetType.MOUSE_PAD, xFrac = 0.25f, yFrac = 0.14f, widthDp = 64f, heightDp = 38f, cornerRadiusDp = 10f, isToggle = true),
    )

    fun pvpCompactButtons(): List<ControlButtonSpec> = listOf(
        ControlButtonSpec("w", "W", "KEY_W", xFrac = 0.15f, yFrac = 0.50f, widthDp = 58f, heightDp = 56f, cornerRadiusDp = 10f),
        ControlButtonSpec("a", "A", "KEY_A", xFrac = 0.07f, yFrac = 0.67f, widthDp = 56f, heightDp = 56f, cornerRadiusDp = 10f),
        ControlButtonSpec("s", "S", "KEY_S", xFrac = 0.15f, yFrac = 0.83f, widthDp = 54f, heightDp = 50f, cornerRadiusDp = 10f),
        ControlButtonSpec("d", "D", "KEY_D", xFrac = 0.23f, yFrac = 0.67f, widthDp = 56f, heightDp = 56f, cornerRadiusDp = 10f),
        ControlButtonSpec("atk", "HIT", "MOUSE_LEFT", xFrac = 0.85f, yFrac = 0.48f, widthDp = 72f, heightDp = 72f, bgColorHex = 0xFF421825, strokeColorHex = 0xFFFB7185, cornerRadiusDp = 99f, isSwipeable = true),
        ControlButtonSpec("use", "BLK", "MOUSE_RIGHT", xFrac = 0.72f, yFrac = 0.60f, widthDp = 60f, heightDp = 60f, strokeColorHex = 0xFF38BDF8, cornerRadiusDp = 99f),
        ControlButtonSpec("jump", "JMP", "KEY_SPACE", xFrac = 0.89f, yFrac = 0.76f, widthDp = 66f, heightDp = 66f, cornerRadiusDp = 99f),
        ControlButtonSpec("sprint", "SPR", "KEY_LCTRL", xFrac = 0.15f, yFrac = 0.30f, widthDp = 52f, heightDp = 46f, isToggle = true, strokeColorHex = 0xFF34D399, cornerRadiusDp = 12f),
        ControlButtonSpec("drop", "Q", "KEY_Q", xFrac = 0.25f, yFrac = 0.34f, widthDp = 44f, heightDp = 44f, cornerRadiusDp = 99f),
        ControlButtonSpec("offhand", "F", "KEY_F", xFrac = 0.72f, yFrac = 0.34f, widthDp = 46f, heightDp = 46f, cornerRadiusDp = 99f),
        ControlButtonSpec("hotbar", "HOTBAR", "HOTBAR_1_9", widgetType = ControlWidgetType.HOTBAR, xFrac = 0.50f, yFrac = 0.90f, widthDp = 250f, heightDp = 38f, cornerRadiusDp = 10f),
    )

    fun survivalBuilderButtons(): List<ControlButtonSpec> = listOf(
        ControlButtonSpec("joy", "MOVE", "JOY_WASD", widgetType = ControlWidgetType.JOYSTICK, xFrac = 0.14f, yFrac = 0.68f, widthDp = 134f, heightDp = 134f, cornerRadiusDp = 99f, strokeColorHex = 0xFF34D399),
        ControlButtonSpec("sneak", "SNK", "KEY_LSHIFT", xFrac = 0.74f, yFrac = 0.82f, widthDp = 54f, heightDp = 54f, isToggle = true, cornerRadiusDp = 99f, strokeColorHex = 0xFFF59E0B),
        ControlButtonSpec("jump", "JMP", "KEY_SPACE", xFrac = 0.89f, yFrac = 0.72f, widthDp = 66f, heightDp = 66f, cornerRadiusDp = 99f, strokeColorHex = 0xFF34D399),
        ControlButtonSpec("place", "USE", "MOUSE_RIGHT", xFrac = 0.88f, yFrac = 0.45f, widthDp = 62f, heightDp = 62f, cornerRadiusDp = 99f, strokeColorHex = 0xFF34D399),
        ControlButtonSpec("mine", "BRK", "MOUSE_LEFT", xFrac = 0.75f, yFrac = 0.52f, widthDp = 56f, heightDp = 56f, cornerRadiusDp = 99f),
        ControlButtonSpec("pick", "PICK", "MOUSE_MIDDLE", xFrac = 0.88f, yFrac = 0.22f, widthDp = 54f, heightDp = 42f, cornerRadiusDp = 12f),
        ControlButtonSpec("mouse", "MOUSE", "MOUSE_TOGGLE", widgetType = ControlWidgetType.MOUSE_PAD, xFrac = 0.12f, yFrac = 0.18f, widthDp = 64f, heightDp = 40f, isToggle = true, cornerRadiusDp = 12f),
        ControlButtonSpec("hotbar", "HOTBAR", "HOTBAR_1_9", widgetType = ControlWidgetType.HOTBAR, xFrac = 0.50f, yFrac = 0.90f, widthDp = 250f, heightDp = 38f, cornerRadiusDp = 10f),
        ControlButtonSpec(
            id = "drawer_build", label = "TOOLS", keyCode = "DRAWER_TOGGLE",
            widgetType = ControlWidgetType.DRAWER, xFrac = 0.76f, yFrac = 0.22f, widthDp = 60f, heightDp = 42f, cornerRadiusDp = 12f,
            drawerItems = listOf("KEY_F5", "KEY_E", "KEY_T", "KEY_F3", "KEY_ESCAPE"),
        ),
    )

    val availableKeys = listOf(
        "KEY_SPACE" to "Space (Jump)",
        "MOUSE_LEFT" to "Left Click (Attack)",
        "MOUSE_RIGHT" to "Right Click (Use)",
        "MOUSE_MIDDLE" to "Middle Click (Pick)",
        "KEY_LSHIFT" to "Shift (Sneak)",
        "KEY_LCTRL" to "Ctrl (Sprint)",
        "KEY_W" to "W (Forward)",
        "KEY_A" to "A (Left)",
        "KEY_S" to "S (Back)",
        "KEY_D" to "D (Right)",
        "KEY_E" to "E (Inventory)",
        "KEY_Q" to "Q (Drop Item)",
        "KEY_F" to "F (Offhand)",
        "KEY_T" to "T (Chat)",
        "KEY_TAB" to "Tab (Players)",
        "KEY_F1" to "F1 (Hide HUD)",
        "KEY_F3" to "F3 (Debug)",
        "KEY_F5" to "F5 (Camera)",
        "KEY_ESCAPE" to "Esc (Menu)",
        "KEY_1" to "Hotbar 1",
        "KEY_2" to "Hotbar 2",
        "KEY_3" to "Hotbar 3",
        "KEY_4" to "Hotbar 4",
        "KEY_5" to "Hotbar 5",
    )

    val buttonSwatches = listOf(
        0xFF1A1829L to "Obsidian",
        0xFF332663L to "Royal",
        0xFF144232L to "Emerald",
        0xFF421825L to "Crimson",
        0xFF11384DL to "Frost",
        0xFF47300EL to "Sunset",
    )

    val strokeSwatches = listOf(
        0xFF9372FFL to "Violet",
        0xFFCFC2FFL to "Lavender",
        0xFF34D399L to "Emerald",
        0xFF38BDF8L to "Cyan",
        0xFFFB7185L to "Rose",
        0xFFF59E0BL to "Amber",
    )

    private fun keyToLwjglCode(key: String): Int = when (key) {
        "KEY_SPACE" -> 32
        "KEY_W" -> 87
        "KEY_A" -> 65
        "KEY_S" -> 83
        "KEY_D" -> 68
        "KEY_E" -> 69
        "KEY_Q" -> 81
        "KEY_F" -> 70
        "KEY_T" -> 84
        "KEY_LSHIFT" -> 340
        "KEY_LCTRL" -> 341
        "KEY_TAB" -> 258
        "KEY_ESCAPE" -> 256
        "KEY_F1" -> 290
        "KEY_F3" -> 292
        "KEY_F5" -> 294
        "MOUSE_LEFT" -> -1
        "MOUSE_RIGHT" -> -2
        "MOUSE_MIDDLE" -> -3
        "KEY_1" -> 49; "KEY_2" -> 50; "KEY_3" -> 51; "KEY_4" -> 52; "KEY_5" -> 53
        else -> 32
    }

    private fun lwjglCodeToKey(code: Int): String = when (code) {
        32 -> "KEY_SPACE"
        87 -> "KEY_W"; 65 -> "KEY_A"; 83 -> "KEY_S"; 68 -> "KEY_D"
        69 -> "KEY_E"; 81 -> "KEY_Q"; 70 -> "KEY_F"; 84 -> "KEY_T"
        340 -> "KEY_LSHIFT"; 341 -> "KEY_LCTRL"
        258 -> "KEY_TAB"; 256 -> "KEY_ESCAPE"
        290 -> "KEY_F1"; 292 -> "KEY_F3"; 294 -> "KEY_F5"
        -1 -> "MOUSE_LEFT"; -2 -> "MOUSE_RIGHT"; -3 -> "MOUSE_MIDDLE"
        49 -> "KEY_1"; 50 -> "KEY_2"; 51 -> "KEY_3"; 52 -> "KEY_4"; 53 -> "KEY_5"
        else -> "KEY_SPACE"
    }
}
