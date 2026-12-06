package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalChromeColors
import com.example.ui.theme.StudioColorPalettes
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Full-spectrum Color Studio giving educators access to every color imaginable:
 * - Tab 1: Curated Swatch Palettes (Broadcast Brights, Chalk Pastels, Ink Classics, Neon Stream, Warm Earth)
 * - Tab 2: Interactive 2D HSV Saturation x Value Spectrum Field + Rainbow Hue Bar + Hex Input
 * - Pinned Saved Swatches bar + live Opacity slider
 */
@Composable
fun ColorStudioPopover(
    currentColorArgb: Long,
    currentAlpha: Float,
    savedColors: List<Long>,
    onSelectColor: (Long) -> Unit,
    onChangeAlpha: (Float) -> Unit,
    onPinColor: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val chrome = LocalChromeColors.current
    val shape = RoundedCornerShape(26.dp)
    var modeTab by remember { mutableIntStateOf(0) } // 0 = Palettes, 1 = Spectrum
    var selectedPaletteIndex by remember { mutableIntStateOf(0) }

    // Synchronize HSV state from currentColorArgb
    val initialHsv = remember { FloatArray(3) }
    var hue by remember {
        AndroidColor.colorToHSV(currentColorArgb.toInt(), initialHsv)
        mutableFloatStateOf(initialHsv[0])
    }
    var sat by remember { mutableFloatStateOf(initialHsv[1]) }
    var value by remember { mutableFloatStateOf(initialHsv[2]) }
    var hexText by remember { mutableStateOf(formatHex(currentColorArgb)) }

    LaunchedEffect(currentColorArgb) {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(currentColorArgb.toInt(), hsv)
        if (hsv[1] > 0.01f && hsv[2] > 0.01f) hue = hsv[0]
        sat = hsv[1]
        value = hsv[2]
        hexText = formatHex(currentColorArgb)
    }

    fun emitHsv(h: Float, s: Float, v: Float) {
        hue = h.coerceIn(0f, 360f)
        sat = s.coerceIn(0f, 1f)
        value = v.coerceIn(0f, 1f)
        val argb = AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)).toLong() and 0xFFFFFFFFL
        hexText = formatHex(argb)
        onSelectColor(argb)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .widthIn(min = 295.dp, max = 385.dp)
            .shadow(20.dp, shape, ambientColor = Color.Black.copy(alpha = 0.4f))
            .clip(shape)
            .background(chrome.dockBackground)
            .border(1.dp, chrome.dockBorder, shape)
            .padding(16.dp)
            .testTag("color_studio_popover")
    ) {
        // Header with current preview circle, Pin action, and Palettes/Spectrum switcher
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(currentColorArgb).copy(alpha = currentAlpha))
                        .border(1.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), CircleShape)
                )
                Text(
                    text = stringResource(R.string.color_studio_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                    .padding(2.dp)
            ) {
                ModeChip("Palettes", modeTab == 0) { modeTab = 0 }
                ModeChip("Spectrum", modeTab == 1) { modeTab = 1 }
            }
        }

        if (modeTab == 0) {
            // Palette category horizontal chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                StudioColorPalettes.forEachIndexed { idx, group ->
                    val selected = idx == selectedPaletteIndex
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                            )
                            .clickable { selectedPaletteIndex = idx }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = group.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 6 x 2 circular swatch grid
            val group = StudioColorPalettes[selectedPaletteIndex]
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                group.colors.chunked(6).forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        row.forEach { argb ->
                            ColorDotSwatch(
                                colorArgb = argb,
                                selected = argb == currentColorArgb,
                                sizeDp = 34,
                                onClick = { onSelectColor(argb) }
                            )
                        }
                    }
                }
            }
        } else {
            // Interactive 2D Saturation x Value gradient field
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, chrome.dockBorder, RoundedCornerShape(16.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val s = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            val v = 1f - (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                            emitHsv(hue, s, v)
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            val s = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            val v = 1f - (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                            emitHsv(hue, s, v)
                            change.consume()
                        }
                    }
                    .testTag("hsv_color_field")
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val hueColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                    drawRect(brush = Brush.horizontalGradient(listOf(Color.White, hueColor)))
                    drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val cx = sat * size.width
                    val cy = (1f - value) * size.height
                    drawCircle(Color.Black.copy(alpha = 0.55f), radius = 11.dp.toPx(), center = Offset(cx, cy), style = Stroke(3.dp.toPx()))
                    drawCircle(Color.White, radius = 9.dp.toPx(), center = Offset(cx, cy), style = Stroke(2.4.dp.toPx()))
                }
            }

            // Rainbow Hue Strip
            val hueStops = remember {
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
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .clip(CircleShape)
                    .border(1.dp, chrome.dockBorder, CircleShape)
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val h = (offset.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f
                            emitHsv(h, sat, value)
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            val h = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f
                            emitHsv(h, sat, value)
                            change.consume()
                        }
                    }
                    .testTag("hsv_hue_slider")
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawRect(brush = Brush.horizontalGradient(hueStops))
                    val x = (hue / 360f) * size.width
                    val cy = size.height * 0.5f
                    drawCircle(Color.White, radius = cy - 2f, center = Offset(x.coerceIn(cy, size.width - cy), cy), style = Stroke(3.dp.toPx()))
                }
            }

            // Hex input + Pin button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = hexText,
                    onValueChange = { raw ->
                        val cleaned = raw.uppercase(Locale.US).filter { it in "0123456789ABCDEF#" }.take(7)
                        hexText = cleaned
                        val stripped = cleaned.removePrefix("#")
                        if (stripped.length == 6) {
                            stripped.toLongOrNull(16)?.let { rgb ->
                                onSelectColor(0xFF000000L or rgb)
                            }
                        }
                    },
                    singleLine = true,
                    label = { Text(stringResource(R.string.color_hex_label)) },
                    textStyle = MaterialTheme.typography.labelSmall,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                        .clickable { onPinColor(currentColorArgb) }
                        .padding(horizontal = 12.dp)
                        .testTag("pin_color_button")
                ) {
                    Icon(
                        Icons.Rounded.PushPin,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(R.string.color_custom_add),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Opacity slider
        LabeledSlider(
            label = stringResource(R.string.color_opacity),
            valueLabel = "${(currentAlpha * 100).roundToInt()}%",
            value = currentAlpha,
            range = 0.15f..1f,
            onValueChange = onChangeAlpha
        )

        // Saved / Pinned Swatches bar
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.color_recent),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (modeTab == 0) {
                    Text(
                        text = "+ Pin Current",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onPinColor(currentColorArgb) }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                savedColors.forEach { argb ->
                    ColorDotSwatch(
                        colorArgb = argb,
                        selected = argb == currentColorArgb,
                        sizeDp = 24,
                        onClick = { onSelectColor(argb) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatHex(argb: Long): String {
    val rgb = argb and 0xFFFFFFL
    return String.format(Locale.US, "#%06X", rgb)
}
