package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ControlButtonSpec
import com.example.data.local.ControlWidgetType
import com.example.ui.theme.JetBrainsMonoFamily
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Renders a single PojavLauncher-style interactive control widget (Button, Dynamic Joystick,
 * Collapsible Drawer, Hotbar 1-9, or Virtual Mouse toggle) in either Edit Mode or Live Play/Test Mode.
 */
@Composable
fun ControlWidgetVisual(
    spec: ControlButtonSpec,
    isSelected: Boolean,
    isPlayMode: Boolean,
    isToggledOn: Boolean = false,
    drawerExpanded: Boolean = false,
    selectedHotbarSlot: Int = 1,
    lowLatency: Boolean = true,
    onSelectHotbar: (Int) -> Unit = {},
    onToggleDrawer: () -> Unit = {},
    onKeyPress: (String, Boolean) -> Unit = { _, _ -> },
    onJoystickVector: (Float, Float) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val bgColor = Color(spec.bgColorHex)
    val strokeColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else if (isToggledOn) {
        Color(0xFF34D399)
    } else {
        Color(spec.strokeColorHex)
    }
    val corner = if (spec.cornerRadiusDp >= 40f) CircleShape else RoundedCornerShape(spec.cornerRadiusDp.dp)
    val borderWidth = if (isSelected) (spec.strokeWidthDp + 1.2f).dp else spec.strokeWidthDp.dp

    when (spec.widgetType) {
        ControlWidgetType.JOYSTICK -> {
            var knobOffset by remember { mutableStateOf(Offset.Zero) }
            val radiusPx = with(LocalDensity.current) { (spec.widthDp / 2f - 18f).dp.toPx().coerceAtLeast(16f) }

            Box(
                modifier = modifier
                    .size(spec.widthDp.dp, spec.heightDp.dp)
                    .alpha(spec.opacity)
                    .clip(CircleShape)
                    .background(bgColor.copy(alpha = 0.65f))
                    .border(borderWidth, strokeColor.copy(alpha = 0.85f), CircleShape)
                    .then(
                        if (isPlayMode) {
                            Modifier.pointerInput(spec.id, lowLatency) {
                                detectDragGestures(
                                    onDragEnd = {
                                        knobOffset = Offset.Zero
                                        onJoystickVector(0f, 0f)
                                    },
                                    onDragCancel = {
                                        knobOffset = Offset.Zero
                                        onJoystickVector(0f, 0f)
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        val next = knobOffset + dragAmount
                                        val dist = hypot(next.x, next.y)
                                        val clamped = if (dist > radiusPx) next * (radiusPx / dist) else next
                                        knobOffset = clamped
                                        onJoystickVector(clamped.x / radiusPx, clamped.y / radiusPx)
                                    },
                                )
                            }
                        } else Modifier
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text("W", fontSize = 9.sp, color = Color.White.copy(alpha = 0.55f), modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp))
                Text("S", fontSize = 9.sp, color = Color.White.copy(alpha = 0.55f), modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp))
                Text("A", fontSize = 9.sp, color = Color.White.copy(alpha = 0.55f), modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp))
                Text("D", fontSize = 9.sp, color = Color.White.copy(alpha = 0.55f), modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp))

                Box(
                    modifier = Modifier
                        .offset { IntOffset(knobOffset.x.roundToInt(), knobOffset.y.roundToInt()) }
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(strokeColor.copy(alpha = 0.72f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.8f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (spec.isLocked && !isPlayMode) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        ControlWidgetType.HOTBAR -> {
            Surface(
                modifier = modifier
                    .size(spec.widthDp.dp, spec.heightDp.dp)
                    .alpha(spec.opacity),
                shape = corner,
                color = bgColor.copy(alpha = 0.82f),
                border = BorderStroke(borderWidth, strokeColor.copy(alpha = 0.75f)),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 3.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    for (slot in 1..9) {
                        val active = slot == selectedHotbarSlot
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) strokeColor.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.06f))
                                .border(
                                    width = if (active) 1.5.dp else 0.5.dp,
                                    color = if (active) Color.White else Color.White.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(6.dp),
                                )
                                .then(
                                    if (isPlayMode) Modifier.clickable { onSelectHotbar(slot) } else Modifier
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = slot.toString(),
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }

        ControlWidgetType.DRAWER -> {
            Column(
                modifier = modifier.alpha(spec.opacity),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Surface(
                    shape = corner,
                    color = bgColor.copy(alpha = 0.88f),
                    border = BorderStroke(borderWidth, strokeColor),
                    modifier = Modifier
                        .size(spec.widthDp.dp, spec.heightDp.dp)
                        .then(if (isPlayMode) Modifier.clickable { onToggleDrawer() } else Modifier),
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = spec.label,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                        )
                        Icon(
                            imageVector = if (drawerExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = strokeColor,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                if (drawerExpanded && spec.drawerItems.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        spec.drawerItems.forEach { itemKey ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = bgColor.copy(alpha = 0.92f),
                                border = BorderStroke(1.dp, strokeColor.copy(alpha = 0.8f)),
                                modifier = Modifier
                                    .size(52.dp, 34.dp)
                                    .clickable(enabled = isPlayMode) {
                                        onKeyPress(itemKey, true)
                                        onKeyPress(itemKey, false)
                                    },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = itemKey.removePrefix("KEY_").removePrefix("MOUSE_").take(5),
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        ControlWidgetType.MOUSE_PAD -> {
            Surface(
                modifier = modifier
                    .size(spec.widthDp.dp, spec.heightDp.dp)
                    .alpha(spec.opacity)
                    .then(
                        if (isPlayMode) {
                            Modifier.pointerInput(spec.id) {
                                detectTapGestures { onKeyPress("MOUSE_TOGGLE", !isToggledOn) }
                            }
                        } else Modifier
                    ),
                shape = corner,
                color = if (isToggledOn) strokeColor.copy(alpha = 0.35f) else bgColor.copy(alpha = 0.85f),
                border = BorderStroke(borderWidth, strokeColor),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Rounded.Mouse, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                    Text(
                        text = if (isToggledOn) " ON" else " ${spec.label}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                    )
                }
            }
        }

        ControlWidgetType.BUTTON -> {
            var isPressed by remember { mutableStateOf(false) }
            Surface(
                modifier = modifier
                    .size(spec.widthDp.dp, spec.heightDp.dp)
                    .alpha(if (isPressed) 1f else spec.opacity)
                    .then(
                        if (isPlayMode) {
                            Modifier.pointerInput(spec.id, spec.isToggle) {
                                detectTapGestures(
                                    onPress = {
                                        if (spec.isToggle) {
                                            onKeyPress(spec.keyCode, !isToggledOn)
                                        } else {
                                            isPressed = true
                                            onKeyPress(spec.keyCode, true)
                                            tryAwaitRelease()
                                            isPressed = false
                                            onKeyPress(spec.keyCode, false)
                                        }
                                    },
                                )
                            }
                        } else Modifier
                    ),
                shape = corner,
                color = when {
                    isPressed || isToggledOn -> strokeColor.copy(alpha = 0.45f)
                    else -> bgColor.copy(alpha = 0.84f)
                },
                border = BorderStroke(borderWidth, if (isPressed) Color.White else strokeColor),
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = spec.label,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = if (spec.widthDp >= 60f) 11.sp else 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                        )
                        if (spec.extraKeyCodes.isNotEmpty()) {
                            Text(
                                text = "+${spec.extraKeyCodes.size}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 7.5.sp,
                                color = strokeColor,
                            )
                        } else if (spec.isToggle) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(if (isToggledOn) Color(0xFF34D399) else Color.White.copy(alpha = 0.35f))
                            )
                        }
                    }
                    if (spec.isLocked && !isPlayMode) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(11.dp),
                        )
                    }
                }
            }
        }
    }
}
