package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoFixOff
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flare
import androidx.compose.material.icons.rounded.PanToolAlt
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.DrawingTool
import com.example.ui.theme.LocalChromeColors

/**
 * Signature minimalist bottom floating dock with crisp circular tactile tool icons,
 * quick color dots, rainbow Color Studio wheel, stroke thickness dot, PPT/PNG import trigger,
 * and discreet slide pager capsule. Adapts effortlessly across phones and large tablets.
 */
@Composable
fun FloatingBottomDock(
    activeTool: DrawingTool,
    lastPenTool: DrawingTool,
    activeColorArgb: Long,
    activeStrokeWidth: Float,
    quickColors: List<Long>,
    slideIndex: Int,
    slideCount: Int,
    isCompact: Boolean,
    isExpanded: Boolean,
    onSelectTool: (DrawingTool) -> Unit,
    onSelectColor: (Long) -> Unit,
    onOpenColorStudio: () -> Unit,
    onOpenStrokeSettings: () -> Unit,
    onOpenImport: () -> Unit,
    onPrevSlide: () -> Unit,
    onNextSlide: () -> Unit,
    onOpenSlideTray: () -> Unit,
    onAddSlide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chrome = LocalChromeColors.current
    val dockShape = RoundedCornerShape(36.dp)
    val pillShape = RoundedCornerShape(28.dp)

    if (isExpanded) {
        // Large tablet landscape layout: centered main round-icon dock + crisp bottom-right slide pager
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            // Left quick Slide Pager capsule
            SlidePagerCapsule(
                slideIndex = slideIndex,
                slideCount = slideCount,
                compact = false,
                onPrev = onPrevSlide,
                onNext = onNextSlide,
                onOpenTray = onOpenSlideTray,
                onAddSlide = onAddSlide,
                modifier = Modifier.align(Alignment.CenterStart)
            )

            // Center hero floating dock
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .height(62.dp)
                    .shadow(14.dp, dockShape, ambientColor = Color.Black.copy(alpha = 0.32f))
                    .clip(dockShape)
                    .background(chrome.dockBackground)
                    .border(1.dp, chrome.dockBorder, dockShape)
                    .padding(horizontal = 9.dp)
                    .testTag("bottom_tool_dock")
            ) {
                ToolCircleButtons(
                    activeTool = activeTool,
                    lastPenTool = lastPenTool,
                    activeColorArgb = activeColorArgb,
                    onSelectTool = onSelectTool
                )

                DockDivider()

                // Quick stroke size dot button
                StrokeSizeDotButton(
                    width = activeStrokeWidth,
                    color = Color(activeColorArgb),
                    isEraser = activeTool == DrawingTool.ERASER,
                    onClick = onOpenStrokeSettings
                )

                DockDivider()

                // Inline round color swatches (5 colors on expanded + full rainbow color wheel)
                quickColors.take(5).forEach { colorLong ->
                    ColorDotSwatch(
                        colorArgb = colorLong,
                        selected = activeColorArgb == colorLong &&
                            activeTool != DrawingTool.ERASER &&
                            activeTool != DrawingTool.SELECT,
                        onClick = { onSelectColor(colorLong) }
                    )
                }
                RainbowWheelButton(onClick = onOpenColorStudio)
            }

            // Right quick Import PPT/PNG round button
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(52.dp)
                    .shadow(12.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.3f))
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(onClick = onOpenImport)
                    .testTag("dock_import_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.FileUpload,
                    contentDescription = stringResource(R.string.cd_import_media),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(23.dp)
                )
            }
        }
    } else {
        // Medium tablet portrait & Mobile phones: single sleek scrollable dock + compact pager
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = if (isCompact) 8.dp else 14.dp, vertical = 10.dp)
        ) {
            // Scrollable round-icon tool + color dock
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(58.dp)
                    .shadow(14.dp, dockShape, ambientColor = Color.Black.copy(alpha = 0.32f))
                    .clip(dockShape)
                    .background(chrome.dockBackground)
                    .border(1.dp, chrome.dockBorder, dockShape)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp)
                    .testTag("bottom_tool_dock")
            ) {
                ToolCircleButtons(
                    activeTool = activeTool,
                    lastPenTool = lastPenTool,
                    activeColorArgb = activeColorArgb,
                    onSelectTool = onSelectTool
                )

                DockDivider()

                StrokeSizeDotButton(
                    width = activeStrokeWidth,
                    color = Color(activeColorArgb),
                    isEraser = activeTool == DrawingTool.ERASER,
                    onClick = onOpenStrokeSettings
                )

                DockDivider()

                quickColors.take(if (isCompact) 3 else 4).forEach { colorLong ->
                    ColorDotSwatch(
                        colorArgb = colorLong,
                        selected = activeColorArgb == colorLong &&
                            activeTool != DrawingTool.ERASER &&
                            activeTool != DrawingTool.SELECT,
                        onClick = { onSelectColor(colorLong) }
                    )
                }
                RainbowWheelButton(onClick = onOpenColorStudio)

                DockDivider()

                // Round Import PPT/PNG icon right inside dock
                RoundToolButton(
                    icon = Icons.Outlined.FileUpload,
                    contentDescription = stringResource(R.string.cd_import_media),
                    selected = false,
                    accentColor = MaterialTheme.colorScheme.primary,
                    alwaysTinted = true,
                    tag = "dock_import_button",
                    onClick = onOpenImport
                )
            }

            // Compact Slide Pager capsule on right
            SlidePagerCapsule(
                slideIndex = slideIndex,
                slideCount = slideCount,
                compact = isCompact,
                onPrev = onPrevSlide,
                onNext = onNextSlide,
                onOpenTray = onOpenSlideTray,
                onAddSlide = onAddSlide,
                shape = pillShape
            )
        }
    }
}

@Composable
private fun ToolCircleButtons(
    activeTool: DrawingTool,
    lastPenTool: DrawingTool,
    activeColorArgb: Long,
    onSelectTool: (DrawingTool) -> Unit
) {
    val activeColor = Color(activeColorArgb)
    val penIcon = when (lastPenTool) {
        DrawingTool.BALLPOINT_PEN -> Icons.Rounded.Edit
        DrawingTool.CHALK_PEN -> Icons.Rounded.Brush
        else -> Icons.Rounded.Draw
    }

    RoundToolButton(
        icon = penIcon,
        contentDescription = stringResource(R.string.tool_fountain),
        selected = activeTool.isPenFamily(),
        indicatorColor = if (activeTool.isPenFamily()) activeColor else null,
        tag = "tool_pen",
        onClick = { onSelectTool(lastPenTool) }
    )
    RoundToolButton(
        icon = Icons.Rounded.BorderColor,
        contentDescription = stringResource(R.string.tool_highlighter),
        selected = activeTool == DrawingTool.HIGHLIGHTER,
        indicatorColor = if (activeTool == DrawingTool.HIGHLIGHTER) activeColor else null,
        tag = "tool_highlighter",
        onClick = { onSelectTool(DrawingTool.HIGHLIGHTER) }
    )
    RoundToolButton(
        icon = Icons.Outlined.AutoFixOff,
        contentDescription = stringResource(R.string.tool_eraser),
        selected = activeTool == DrawingTool.ERASER,
        tag = "tool_eraser",
        onClick = { onSelectTool(DrawingTool.ERASER) }
    )
    RoundToolButton(
        icon = Icons.Outlined.Category,
        contentDescription = stringResource(R.string.tool_shape),
        selected = activeTool == DrawingTool.SHAPE,
        indicatorColor = if (activeTool == DrawingTool.SHAPE) activeColor else null,
        tag = "tool_shape",
        onClick = { onSelectTool(DrawingTool.SHAPE) }
    )
    RoundToolButton(
        icon = Icons.Rounded.Title,
        contentDescription = stringResource(R.string.tool_text),
        selected = activeTool == DrawingTool.TEXT,
        tag = "tool_text",
        onClick = { onSelectTool(DrawingTool.TEXT) }
    )
    RoundToolButton(
        icon = Icons.Rounded.Flare,
        contentDescription = stringResource(R.string.tool_laser),
        selected = activeTool == DrawingTool.LASER,
        accentColor = Color(0xFFFF4D4F),
        indicatorColor = if (activeTool == DrawingTool.LASER) activeColor else null,
        tag = "tool_laser",
        onClick = { onSelectTool(DrawingTool.LASER) }
    )
    RoundToolButton(
        icon = Icons.Rounded.PanToolAlt,
        contentDescription = stringResource(R.string.tool_select),
        selected = activeTool == DrawingTool.SELECT,
        tag = "tool_select",
        onClick = { onSelectTool(DrawingTool.SELECT) }
    )
}

@Composable
private fun RoundToolButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    indicatorColor: Color? = null,
    alwaysTinted: Boolean = false,
    tag: String,
    onClick: () -> Unit
) {
    val chrome = LocalChromeColors.current
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.07f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.7f),
        label = "tool_scale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            selected -> accentColor
            alwaysTinted -> accentColor.copy(alpha = 0.14f)
            else -> Color.Transparent
        },
        label = "tool_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            selected -> if (chrome.isDarkChrome && accentColor == MaterialTheme.colorScheme.primary) {
                chrome.pillSelectedContent
            } else {
                Color.White
            }
            alwaysTinted -> accentColor
            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f)
        },
        label = "tool_tint"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(46.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(bgColor)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        if (indicatorColor != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(indicatorColor)
                    .border(0.8.dp, Color.Black.copy(alpha = 0.4f), CircleShape)
            )
        }
    }
}

@Composable
private fun StrokeSizeDotButton(
    width: Float,
    color: Color,
    isEraser: Boolean,
    onClick: () -> Unit
) {
    val dotDp by animateDpAsState(
        targetValue = when {
            isEraser -> ((width / 80f) * 18f + 6f).coerceIn(7.dp.value, 22.dp.value).dp
            else -> ((width / 44f) * 16f + 5f).coerceIn(5.dp.value, 21.dp.value).dp
        },
        label = "size_dot"
    )
    val onSurface = MaterialTheme.colorScheme.onSurface

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(onSurface.copy(alpha = 0.07f))
            .clickable(onClick = onClick)
            .testTag("stroke_size_button")
    ) {
        if (isEraser) {
            Box(
                modifier = Modifier
                    .size(dotDp)
                    .clip(CircleShape)
                    .border(1.8.dp, onSurface.copy(alpha = 0.85f), CircleShape)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(dotDp)
                    .clip(CircleShape)
                    .background(color)
                    .border(1.dp, onSurface.copy(alpha = 0.25f), CircleShape)
            )
        }
    }
}

@Composable
fun ColorDotSwatch(
    colorArgb: Long,
    selected: Boolean,
    sizeDp: Int = 27,
    onClick: () -> Unit
) {
    val chrome = LocalChromeColors.current
    val ringColor = if (selected) MaterialTheme.colorScheme.primary else chrome.dockBorder
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.14f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.65f),
        label = "swatch_scale"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size((sizeDp + 9).dp)
            .scale(scale)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("color_swatch_${colorArgb.toString(16)}")
    ) {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .border(if (selected) 2.5.dp else 1.2.dp, ringColor, CircleShape)
                .padding(if (selected) 3.dp else 0.dp)
                .clip(CircleShape)
                .background(Color(colorArgb))
        )
    }
}

@Composable
private fun RainbowWheelButton(onClick: () -> Unit) {
    val sweepColors = listOf(
        Color(0xFFFF3B30),
        Color(0xFFFF9500),
        Color(0xFFFFCC00),
        Color(0xFF34C759),
        Color(0xFF00C7BE),
        Color(0xFF007AFF),
        Color(0xFFAF52DE),
        Color(0xFFFF2D55),
        Color(0xFFFF3B30),
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("color_studio_wheel_button")
    ) {
        Canvas(modifier = Modifier.size(26.dp)) {
            drawCircle(
                brush = Brush.sweepGradient(sweepColors),
                style = Stroke(width = size.minDimension * 0.34f)
            )
        }
    }
}

@Composable
private fun SlidePagerCapsule(
    slideIndex: Int,
    slideCount: Int,
    compact: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onOpenTray: () -> Unit,
    onAddSlide: () -> Unit,
    shape: RoundedCornerShape = RoundedCornerShape(28.dp),
    modifier: Modifier = Modifier
) {
    val chrome = LocalChromeColors.current
    val hasPrev = slideIndex > 0
    val hasNext = slideIndex < slideCount - 1

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(if (compact) 52.dp else 50.dp)
            .shadow(10.dp, shape, ambientColor = Color.Black.copy(alpha = 0.28f))
            .clip(shape)
            .background(chrome.dockBackground)
            .border(1.dp, chrome.dockBorder, shape)
            .padding(horizontal = if (compact) 4.dp else 6.dp)
            .testTag("slide_pager_capsule")
    ) {
        if (!compact) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .alpha(if (hasPrev) 1f else 0.3f)
                    .clickable(enabled = hasPrev, onClick = onPrev)
                    .testTag("prev_slide_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.cd_prev_slide),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .height(38.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onOpenTray)
                .padding(horizontal = if (compact) 10.dp else 8.dp)
                .testTag("open_slide_tray_button")
        ) {
            Text(
                text = "${slideIndex + 1}/$slideCount",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        if (!compact) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .alpha(if (hasNext) 1f else 0.3f)
                    .clickable(enabled = hasNext, onClick = onNext)
                    .testTag("next_slide_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.cd_next_slide),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(20.dp)
                    .background(chrome.divider)
            )
            Spacer(Modifier.width(2.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                    .clickable(onClick = onAddSlide)
                    .testTag("quick_add_slide_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.cd_add_slide),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun DockDivider() {
    val chrome = LocalChromeColors.current
    Box(
        modifier = Modifier
            .padding(horizontal = 3.dp)
            .width(1.dp)
            .height(26.dp)
            .background(chrome.divider)
    )
}
