package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CanvasSurface
import com.example.model.DrawingTool
import com.example.model.EraserMode
import com.example.model.GridPattern
import com.example.model.ShapeType
import com.example.ui.theme.HighlighterPresetColors
import com.example.ui.theme.LaserPresetColors
import com.example.ui.theme.LocalChromeColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun PopoverCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val chrome = LocalChromeColors.current
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = modifier
            .widthIn(min = 270.dp, max = 380.dp)
            .shadow(18.dp, shape, ambientColor = Color.Black.copy(alpha = 0.36f))
            .clip(shape)
            .background(chrome.dockBackground)
            .border(1.dp, chrome.dockBorder, shape)
            .padding(16.dp)
    ) {
        content()
    }
}

@Composable
fun PenSettingsPopover(
    activePen: DrawingTool,
    strokeWidth: Float,
    alpha: Float,
    colorArgb: Long,
    onSelectPenSubtype: (DrawingTool) -> Unit,
    onChangeWidth: (Float) -> Unit,
    onChangeAlpha: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val presets = listOf(2.5f, 4.5f, 7f, 11f, 18f)
    PopoverCard(modifier = modifier.testTag("pen_settings_popover")) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Pen subtype switcher: Smooth (Fountain) / Fine (Ballpoint) / Chalk
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                PenTypeChip(
                    label = "Smooth",
                    icon = Icons.Rounded.Draw,
                    selected = activePen == DrawingTool.FOUNTAIN_PEN,
                    onClick = { onSelectPenSubtype(DrawingTool.FOUNTAIN_PEN) },
                    modifier = Modifier.weight(1f)
                )
                PenTypeChip(
                    label = "Fine",
                    icon = Icons.Rounded.Edit,
                    selected = activePen == DrawingTool.BALLPOINT_PEN,
                    onClick = { onSelectPenSubtype(DrawingTool.BALLPOINT_PEN) },
                    modifier = Modifier.weight(1f)
                )
                PenTypeChip(
                    label = "Chalk",
                    icon = Icons.Rounded.Brush,
                    selected = activePen == DrawingTool.CHALK_PEN,
                    onClick = { onSelectPenSubtype(DrawingTool.CHALK_PEN) },
                    modifier = Modifier.weight(1f)
                )
            }

            // Live wavy stroke preview strip
            LiveStrokePreview(
                color = Color(colorArgb).copy(alpha = alpha),
                strokeWidth = strokeWidth,
                isChalk = activePen == DrawingTool.CHALK_PEN,
                isHighlighter = false
            )

            // 5 Quick round thickness presets
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                presets.forEach { sizeVal ->
                    val selected = kotlin.math.abs(strokeWidth - sizeVal) < 0.9f
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                else Color.Transparent
                            )
                            .border(
                                width = if (selected) 1.5.dp else 0.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = CircleShape
                            )
                            .clickable { onChangeWidth(sizeVal) }
                    ) {
                        Box(
                            modifier = Modifier
                                .size((sizeVal * 1.05f + 3f).coerceIn(5f, 22f).dp)
                                .clip(CircleShape)
                                .background(Color(colorArgb))
                        )
                    }
                }
            }

            // Fine Thickness slider
            LabeledSlider(
                label = "Thickness",
                valueLabel = "${strokeWidth.roundToInt()} px",
                value = strokeWidth,
                range = 1.5f..32f,
                onValueChange = onChangeWidth
            )

            // Opacity slider
            LabeledSlider(
                label = stringResource(R.string.color_opacity),
                valueLabel = "${(alpha * 100).roundToInt()}%",
                value = alpha,
                range = 0.2f..1f,
                onValueChange = onChangeAlpha
            )
        }
    }
}

@Composable
fun HighlighterSettingsPopover(
    width: Float,
    colorArgb: Long,
    alpha: Float,
    onSelectColor: (Long) -> Unit,
    onChangeWidth: (Float) -> Unit,
    onChangeAlpha: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    PopoverCard(modifier = modifier.testTag("highlighter_settings_popover")) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.tool_highlighter),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            LiveStrokePreview(
                color = Color(colorArgb).copy(alpha = (alpha * 0.42f).coerceIn(0.12f, 0.55f)),
                strokeWidth = (width * 0.55f).coerceIn(10f, 28f),
                isChalk = false,
                isHighlighter = true
            )
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                HighlighterPresetColors.forEach { c ->
                    ColorDotSwatch(
                        colorArgb = c,
                        selected = colorArgb == c,
                        sizeDp = 30,
                        onClick = { onSelectColor(c) }
                    )
                }
            }
            LabeledSlider(
                label = "Marker Width",
                valueLabel = "${width.roundToInt()} px",
                value = width,
                range = 14f..72f,
                onValueChange = onChangeWidth
            )
            LabeledSlider(
                label = "Tint Strength",
                valueLabel = "${(alpha * 100).roundToInt()}%",
                value = alpha,
                range = 0.25f..1f,
                onValueChange = onChangeAlpha
            )
        }
    }
}

@Composable
fun EraserSettingsPopover(
    mode: EraserMode,
    radius: Float,
    onSelectMode: (EraserMode) -> Unit,
    onChangeRadius: (Float) -> Unit,
    onClearSlideInk: () -> Unit,
    modifier: Modifier = Modifier
) {
    PopoverCard(modifier = modifier.testTag("eraser_settings_popover")) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.tool_eraser),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                SegmentPill(
                    label = stringResource(R.string.eraser_stroke),
                    selected = mode == EraserMode.STROKE,
                    onClick = { onSelectMode(EraserMode.STROKE) },
                    modifier = Modifier.weight(1f)
                )
                SegmentPill(
                    label = stringResource(R.string.eraser_precision),
                    selected = mode == EraserMode.PRECISION,
                    onClick = { onSelectMode(EraserMode.PRECISION) },
                    modifier = Modifier.weight(1f)
                )
            }
            LabeledSlider(
                label = "Eraser Size",
                valueLabel = "${radius.roundToInt()} px",
                value = radius,
                range = 12f..76f,
                onValueChange = onChangeRadius
            )
            FilledTonalButton(
                onClick = onClearSlideInk,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                    contentColor = MaterialTheme.colorScheme.error
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .testTag("clear_slide_ink_button")
            ) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_clear_ink), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun ShapeSettingsPopover(
    activeShape: ShapeType,
    filled: Boolean,
    strokeWidth: Float,
    colorArgb: Long,
    onSelectShape: (ShapeType) -> Unit,
    onToggleFilled: () -> Unit,
    onChangeWidth: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val shapes = listOf(
        ShapeType.LINE to stringResource(R.string.shape_line),
        ShapeType.DASHED_LINE to stringResource(R.string.shape_dashed),
        ShapeType.ARROW to stringResource(R.string.shape_arrow),
        ShapeType.DOUBLE_ARROW to stringResource(R.string.shape_double_arrow),
        ShapeType.AXES to stringResource(R.string.shape_axes),
        ShapeType.RECTANGLE to stringResource(R.string.shape_rect),
        ShapeType.ROUNDED_RECT to stringResource(R.string.shape_round_rect),
        ShapeType.ELLIPSE to stringResource(R.string.shape_ellipse),
        ShapeType.TRIANGLE to stringResource(R.string.shape_triangle),
        ShapeType.RIGHT_TRIANGLE to stringResource(R.string.shape_right_triangle),
    )

    PopoverCard(modifier = modifier.testTag("shape_settings_popover")) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.tool_shape),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.shape_fill_toggle),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(6.dp))
                    Switch(checked = filled, onCheckedChange = { onToggleFilled() })
                }
            }

            // 2 clean rows of 5 shapes with custom vector previews
            shapes.chunked(5).forEach { rowItems ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    rowItems.forEach { (type, label) ->
                        val selected = activeShape == type
                        val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
                                )
                                .border(
                                    width = if (selected) 1.5.dp else 0.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { onSelectShape(type) }
                                .padding(4.dp)
                        ) {
                            ShapeGlyph(type = type, color = tint, filled = filled)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                color = tint.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Clip
                            )
                        }
                    }
                }
            }

            LabeledSlider(
                label = "Line Weight",
                valueLabel = "${strokeWidth.roundToInt()} px",
                value = strokeWidth,
                range = 2f..18f,
                onValueChange = onChangeWidth
            )
        }
    }
}

@Composable
fun LaserSettingsPopover(
    colorArgb: Long,
    size: Float,
    onSelectColor: (Long) -> Unit,
    onChangeSize: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    PopoverCard(modifier = modifier.testTag("laser_settings_popover")) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Live Laser Beam",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Fades automatically after 1.1s so your slide stays spotless.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                LaserPresetColors.forEach { c ->
                    ColorDotSwatch(
                        colorArgb = c,
                        selected = colorArgb == c,
                        sizeDp = 32,
                        onClick = { onSelectColor(c) }
                    )
                }
            }
            LabeledSlider(
                label = "Beam Glow",
                valueLabel = "${size.roundToInt()} px",
                value = size,
                range = 8f..28f,
                onValueChange = onChangeSize
            )
        }
    }
}

@Composable
fun SurfaceAndGridPopover(
    currentSurface: CanvasSurface,
    currentGrid: GridPattern,
    onSelectSurface: (CanvasSurface, Boolean) -> Unit,
    onSelectGrid: (GridPattern, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val surfaces = listOf(
        CanvasSurface.PURE_PAPER to stringResource(R.string.surface_paper),
        CanvasSurface.WARM_IVORY to stringResource(R.string.surface_ivory),
        CanvasSurface.STUDIO_CHALK to stringResource(R.string.surface_chalk),
        CanvasSurface.OBSIDIAN to stringResource(R.string.surface_obsidian),
        CanvasSurface.BLUEPRINT to stringResource(R.string.surface_blueprint),
    )
    val grids = listOf(
        GridPattern.BLANK to stringResource(R.string.grid_blank),
        GridPattern.DOTS to stringResource(R.string.grid_dots),
        GridPattern.GRAPH to stringResource(R.string.grid_graph),
        GridPattern.RULED to stringResource(R.string.grid_ruled),
        GridPattern.ISOMETRIC to stringResource(R.string.grid_isometric),
        GridPattern.AXES to stringResource(R.string.grid_axes),
    )

    PopoverCard(modifier = modifier.testTag("surface_grid_popover")) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Canvas Surface",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(
                    onClick = {
                        onSelectSurface(currentSurface, true)
                        onSelectGrid(currentGrid, true)
                    }
                ) {
                    Text("Apply to All", style = MaterialTheme.typography.labelMedium)
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                surfaces.forEach { (surf, label) ->
                    val selected = surf == currentSurface
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectSurface(surf, false) }
                            .padding(vertical = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(surf.colorArgb))
                                .border(
                                    width = if (selected) 2.6.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                    shape = CircleShape
                                )
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = label.substringBefore(' '),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            Text(
                text = "Pattern Overlay",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            grids.chunked(3).forEach { chunk ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    chunk.forEach { (pattern, label) ->
                        SegmentPill(
                            label = label,
                            selected = pattern == currentGrid,
                            onClick = { onSelectGrid(pattern, false) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PenTypeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(
                width = if (selected) 1.4.dp else 0.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = fg)
    }
}

@Composable
private fun SegmentPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(
                width = if (selected) 1.4.dp else 0.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1)
    }
}

@Composable
private fun LiveStrokePreview(
    color: Color,
    strokeWidth: Float,
    isChalk: Boolean,
    isHighlighter: Boolean
) {
    val chrome = LocalChromeColors.current
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (chrome.isDarkChrome) Color(0xFF0E131B) else Color(0xFFF3F4F6)
            )
    ) {
        val path = Path()
        val pad = 26f
        val span = (size.width - pad * 2).coerceAtLeast(10f)
        val cy = size.height * 0.5f
        val amp = size.height * 0.24f
        for (i in 0..48) {
            val t = i / 48f
            val x = pad + t * span
            val y = cy + sin(t * PI * 2.0).toFloat() * amp
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val cap = if (isHighlighter) StrokeCap.Square else StrokeCap.Round
        if (isChalk) {
            drawPath(path, color.copy(alpha = color.alpha * 0.3f), style = Stroke(width = strokeWidth * 1.45f, cap = cap))
            drawPath(path, color.copy(alpha = color.alpha * 0.78f), style = Stroke(width = strokeWidth * 0.9f, cap = cap))
        } else {
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = strokeWidth.coerceIn(2f, 28f), cap = cap, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
fun LabeledSlider(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(valueLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.height(28.dp)
        )
    }
}

@Composable
private fun ShapeGlyph(type: ShapeType, color: Color, filled: Boolean) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val fillCol = color.copy(alpha = 0.22f)
        val pad = 3.dp.toPx()
        val w = size.width - pad * 2
        val h = size.height - pad * 2

        when (type) {
            ShapeType.LINE -> drawLine(color, Offset(pad, size.height - pad), Offset(size.width - pad, pad), stroke.width, StrokeCap.Round)
            ShapeType.DASHED_LINE -> drawLine(
                color, Offset(pad, size.height - pad), Offset(size.width - pad, pad),
                stroke.width, StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))
            )

            ShapeType.ARROW -> {
                val start = Offset(pad, size.height - pad)
                val end = Offset(size.width - pad, pad)
                drawLine(color, start, end, stroke.width, StrokeCap.Round)
                drawLine(color, end, Offset(end.x - 10f, end.y + 1f), stroke.width, StrokeCap.Round)
                drawLine(color, end, Offset(end.x - 1f, end.y + 10f), stroke.width, StrokeCap.Round)
            }

            ShapeType.DOUBLE_ARROW -> {
                val start = Offset(pad, size.height - pad)
                val end = Offset(size.width - pad, pad)
                drawLine(color, start, end, stroke.width, StrokeCap.Round)
                drawLine(color, end, Offset(end.x - 8f, end.y + 1f), stroke.width, StrokeCap.Round)
                drawLine(color, end, Offset(end.x - 1f, end.y + 8f), stroke.width, StrokeCap.Round)
                drawLine(color, start, Offset(start.x + 8f, start.y - 1f), stroke.width, StrokeCap.Round)
                drawLine(color, start, Offset(start.x + 1f, start.y - 8f), stroke.width, StrokeCap.Round)
            }

            ShapeType.RECTANGLE -> {
                if (filled) drawRect(fillCol, Offset(pad, pad), Size(w, h))
                drawRect(color, Offset(pad, pad), Size(w, h), style = stroke)
            }

            ShapeType.ROUNDED_RECT -> {
                val r = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                if (filled) drawRoundRect(fillCol, Offset(pad, pad), Size(w, h), r)
                drawRoundRect(color, Offset(pad, pad), Size(w, h), r, style = stroke)
            }

            ShapeType.ELLIPSE -> {
                if (filled) drawOval(fillCol, Offset(pad, pad), Size(w, h))
                drawOval(color, Offset(pad, pad), Size(w, h), style = stroke)
            }

            ShapeType.TRIANGLE -> {
                val p = Path().apply {
                    moveTo(size.width * 0.5f, pad)
                    lineTo(size.width - pad, size.height - pad)
                    lineTo(pad, size.height - pad)
                    close()
                }
                if (filled) drawPath(p, fillCol)
                drawPath(p, color, style = stroke)
            }

            ShapeType.RIGHT_TRIANGLE -> {
                val p = Path().apply {
                    moveTo(pad, pad)
                    lineTo(pad, size.height - pad)
                    lineTo(size.width - pad, size.height - pad)
                    close()
                }
                if (filled) drawPath(p, fillCol)
                drawPath(p, color, style = stroke)
            }

            ShapeType.AXES -> {
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                drawLine(color, Offset(pad, cy), Offset(size.width - pad, cy), stroke.width, StrokeCap.Round)
                drawLine(color, Offset(cx, pad), Offset(cx, size.height - pad), stroke.width, StrokeCap.Round)
                val a = 5f
                drawLine(color, Offset(cx, pad), Offset(cx - a, pad + a), stroke.width, StrokeCap.Round)
                drawLine(color, Offset(cx, pad), Offset(cx + a, pad + a), stroke.width, StrokeCap.Round)
                drawLine(color, Offset(size.width - pad, cy), Offset(size.width - pad - a, cy - a), stroke.width, StrokeCap.Round)
                drawLine(color, Offset(size.width - pad, cy), Offset(size.width - pad - a, cy + a), stroke.width, StrokeCap.Round)
            }
        }
    }
}
