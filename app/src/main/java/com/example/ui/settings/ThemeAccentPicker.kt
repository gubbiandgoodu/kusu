package com.example.ui.settings

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DEFAULT_THEME_ACCENT_ARGB
import com.example.ui.theme.THEME_ACCENT_PRESETS

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccentColorPickerSheet(
    initialAccentArgb: Long?,
    onDismiss: () -> Unit,
    onApply: (Long?) -> Unit
) {
    val startArgb = initialAccentArgb ?: DEFAULT_THEME_ACCENT_ARGB
    val initialHsv = remember(startArgb) {
        FloatArray(3).also { AndroidColor.colorToHSV(startArgb.toInt(), it) }
    }

    var hue by remember(startArgb) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember(startArgb) { mutableFloatStateOf(initialHsv[1]) }
    var brightness by remember(startArgb) { mutableFloatStateOf(initialHsv[2]) }

    val selectedInt = remember(hue, saturation, brightness) {
        AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness))
    }
    val selectedColor = remember(selectedInt) { Color(selectedInt) }
    val selectedArgbLong = remember(selectedInt) { selectedInt.toLong() and 0xFFFFFFFFL }
    val hexText = remember(selectedInt) {
        String.format("#%06X", 0xFFFFFF and selectedInt)
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Theme Accent Color", style = MaterialTheme.typography.headlineMedium)
                TextButton(
                    onClick = {
                        val defHsv = FloatArray(3)
                        AndroidColor.colorToHSV(DEFAULT_THEME_ACCENT_ARGB.toInt(), defHsv)
                        hue = defHsv[0]
                        saturation = defHsv[1]
                        brightness = defHsv[2]
                    },
                    modifier = Modifier.testTag("reset_accent_default_button")
                ) {
                    Text("Default")
                }
            }

            // Live Accent Preview Strip
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(selectedColor)
                                .border(1.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), CircleShape)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Selected Accent",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = hexText,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    val pillOnColor = if (selectedColor.luminance() > 0.45f) Color(0xFF1A1917) else Color.White
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = selectedColor
                    ) {
                        Text(
                            text = "Preview",
                            style = MaterialTheme.typography.labelMedium,
                            color = pillOnColor,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // Interactive 2D Saturation x Brightness Picker Panel
            SaturationBrightnessPanel(
                hue = hue,
                saturation = saturation,
                brightness = brightness,
                onChange = { s, v ->
                    saturation = s
                    brightness = v
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .testTag("accent_sv_panel")
            )

            // Interactive Rainbow Hue Bar
            HueSliderBar(
                hue = hue,
                onHueChange = { hue = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .testTag("accent_hue_bar")
            )

            // Quick Presets Row inside Picker
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                THEME_ACCENT_PRESETS.forEach { (name, argb) ->
                    val swatchColor = Color(argb.toInt())
                    val isSelected = selectedArgbLong == argb
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                shape = CircleShape
                            )
                            .clickable {
                                val h = FloatArray(3)
                                AndroidColor.colorToHSV(argb.toInt(), h)
                                hue = h[0]
                                saturation = h[1]
                                brightness = h[2]
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = name,
                                tint = if (swatchColor.luminance() > 0.45f) Color(0xFF1A1917) else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val finalValue = if (selectedArgbLong == DEFAULT_THEME_ACCENT_ARGB) null else selectedArgbLong
                    onApply(finalValue)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("apply_accent_color_button")
            ) {
                Text("Apply Accent Color")
            }
        }
    }
}

@Composable
private fun SaturationBrightnessPanel(
    hue: Float,
    saturation: Float,
    brightness: Float,
    onChange: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val pureHueColor = remember(hue) {
        Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .pointerInput(hue) {
                detectTapGestures { offset ->
                    val s = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    val v = (1f - offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                    onChange(s, v)
                }
            }
            .pointerInput(hue) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val pos = change.position
                    val s = (pos.x / size.width.toFloat()).coerceIn(0f, 1f)
                    val v = (1f - pos.y / size.height.toFloat()).coerceIn(0f, 1f)
                    onChange(s, v)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Horizontal white -> pure hue
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.White, pureHueColor)
                )
            )
            // Vertical transparent -> black
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black)
                )
            )

            // Selector reticle
            val cx = (saturation * size.width).coerceIn(0f, size.width)
            val cy = ((1f - brightness) * size.height).coerceIn(0f, size.height)
            val thumbColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness)))
            drawCircle(
                color = Color.Black.copy(alpha = 0.35f),
                radius = 13.dp.toPx(),
                center = Offset(cx, cy)
            )
            drawCircle(
                color = Color.White,
                radius = 11.dp.toPx(),
                center = Offset(cx, cy),
                style = Stroke(width = 2.5.dp.toPx())
            )
            drawCircle(
                color = thumbColor,
                radius = 8.5.dp.toPx(),
                center = Offset(cx, cy)
            )
        }
    }
}

@Composable
private fun HueSliderBar(
    hue: Float,
    onHueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val rainbowColors = remember {
        listOf(
            Color(0xFFFF0000),
            Color(0xFFFFFF00),
            Color(0xFF00FF00),
            Color(0xFF00FFFF),
            Color(0xFF0000FF),
            Color(0xFFFF00FF),
            Color(0xFFFF0000)
        )
    }

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val h = ((offset.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f).coerceIn(0f, 359.9f)
                    onHueChange(h)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val h = ((change.position.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f).coerceIn(0f, 359.9f)
                    onHueChange(h)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val barHeight = 16.dp.toPx()
            val top = (size.height - barHeight) / 2f
            drawRoundRect(
                brush = Brush.horizontalGradient(rainbowColors),
                topLeft = Offset(0f, top),
                size = androidx.compose.ui.geometry.Size(size.width, barHeight),
                cornerRadius = CornerRadius(barHeight / 2f, barHeight / 2f)
            )

            val cx = ((hue / 360f) * size.width).coerceIn(12.dp.toPx(), size.width - 12.dp.toPx())
            val cy = size.height / 2f
            val hueColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
            drawCircle(
                color = Color.Black.copy(alpha = 0.25f),
                radius = 13.dp.toPx(),
                center = Offset(cx, cy)
            )
            drawCircle(
                color = Color.White,
                radius = 11.5.dp.toPx(),
                center = Offset(cx, cy)
            )
            drawCircle(
                color = hueColor,
                radius = 8.5.dp.toPx(),
                center = Offset(cx, cy)
            )
        }
    }
}

@Composable
fun CustomAccentSwatchButton(
    isCustomSelected: Boolean,
    customColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rainbowBrush = remember {
        Brush.sweepGradient(
            listOf(
                Color(0xFFE57373),
                Color(0xFFFFB74D),
                Color(0xFF81C784),
                Color(0xFF4FC3F7),
                Color(0xFF9575CD),
                Color(0xFFE57373)
            )
        )
    }
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (isCustomSelected) customColor else Color.Transparent)
                .border(
                    width = if (isCustomSelected) 2.5.dp else 2.dp,
                    brush = if (isCustomSelected) Brush.linearGradient(
                        listOf(MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.onSurface)
                    ) else rainbowBrush,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Colorize,
                contentDescription = "Pick custom accent color",
                tint = if (isCustomSelected) {
                    if (customColor.luminance() > 0.45f) Color(0xFF1A1917) else Color.White
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
