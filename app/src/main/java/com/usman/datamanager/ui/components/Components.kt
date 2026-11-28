package com.usman.datamanager.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.usman.datamanager.ui.theme.DM
import com.usman.datamanager.util.formatBytes
import com.usman.datamanager.util.formatMbps
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

/** Slowly drifting aurora blobs behind every screen. */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "aurora")
    val a by t.animateFloat(0f, 1f, infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse), label = "a")
    val b by t.animateFloat(0f, 1f, infiniteRepeatable(tween(19000, easing = LinearEasing), RepeatMode.Reverse), label = "b")
    Canvas(modifier.fillMaxSize()) {
        drawRect(DM.Bg)
        val w = size.width
        val h = size.height
        val blobs = listOf(
            Triple(Offset(w * (0.1f + 0.55f * a), h * (0.08f + 0.12f * b)), w * 0.8f, DM.Violet.copy(alpha = 0.20f)),
            Triple(Offset(w * (0.95f - 0.45f * b), h * (0.42f + 0.15f * a)), w * 0.7f, DM.Cyan.copy(alpha = 0.12f)),
            Triple(Offset(w * (0.25f + 0.35f * b), h * (0.98f - 0.12f * a)), w * 0.85f, DM.Pink.copy(alpha = 0.09f)),
        )
        blobs.forEach { (c, r, color) ->
            drawCircle(Brush.radialGradient(listOf(color, Color.Transparent), center = c, radius = r), radius = r, center = c)
        }
    }
}

/** Glass card with a soft gradient border and a springy press effect when clickable. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    padding: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.975f else 1f, spring(stiffness = Spring.StiffnessMediumLow), label = "press")
    Column(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(Brush.verticalGradient(listOf(DM.Card2.copy(alpha = 0.78f), DM.Card.copy(alpha = 0.70f))))
            .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.03f))), shape)
            .then(if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** Fade + rise entrance, staggered by index. */
@Composable
fun Reveal(index: Int, content: @Composable () -> Unit) {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(index * 60L)
        p.animateTo(1f, tween(560, easing = FastOutSlowInEasing))
    }
    Box(
        Modifier.graphicsLayer {
            alpha = p.value
            translationY = (1f - p.value) * 70f
        }
    ) { content() }
}

@Composable
fun PulseDot(color: Color, active: Boolean, size: Dp = 10.dp) {
    val t = rememberInfiniteTransition(label = "pulse")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing)), label = "p")
    Box(Modifier.size(size * 2.6f), contentAlignment = Alignment.Center) {
        if (active) {
            Box(
                Modifier
                    .size(size * (1f + 1.6f * p))
                    .alpha(1f - p)
                    .background(color.copy(alpha = 0.55f), CircleShape)
            )
        }
        Box(Modifier.size(size).background(if (active) color else DM.TextLo, CircleShape))
    }
}

/** 240° speed gauge with an animated gradient arc, ticks and a glowing knob. */
@Composable
fun SpeedGauge(value: Double, max: Double, caption: String, modifier: Modifier = Modifier) {
    val frac by animateFloatAsState(
        (value / max.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f),
        spring(dampingRatio = 0.75f, stiffness = 60f), label = "gauge",
    )
    val shown by animateFloatAsState(value.toFloat(), tween(650), label = "num")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.065f
            val inset = stroke / 2 + size.minDimension * 0.05f
            val arcSize = Size(size.minDimension - inset * 2, size.minDimension - inset * 2)
            val tl = Offset((size.width - arcSize.width) / 2, (size.height - arcSize.height) / 2)
            val c = Offset(size.width / 2, size.height / 2)
            val r = arcSize.width / 2
            drawArc(
                color = Color.White.copy(alpha = 0.07f), startAngle = 150f, sweepAngle = 240f, useCenter = false,
                topLeft = tl, size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round),
            )
            drawArc(
                brush = Brush.sweepGradient(listOf(DM.Pink, DM.Cyan, DM.Blue, DM.Violet, DM.Pink), center = c),
                startAngle = 150f, sweepAngle = 240f * frac, useCenter = false,
                topLeft = tl, size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round),
            )
            for (i in 0..30) {
                val ang = Math.toRadians(150 + 240.0 * i / 30)
                val outer = r - stroke * 1.1f
                val inner = outer - if (i % 5 == 0) stroke * 0.75f else stroke * 0.35f
                val lit = i / 30f <= frac
                drawLine(
                    color = if (lit) Color.White.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.13f),
                    start = Offset(c.x + inner * cos(ang).toFloat(), c.y + inner * sin(ang).toFloat()),
                    end = Offset(c.x + outer * cos(ang).toFloat(), c.y + outer * sin(ang).toFloat()),
                    strokeWidth = if (i % 5 == 0) 2.2.dp.toPx() else 1.4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            val k = Math.toRadians(150 + 240.0 * frac)
            val kp = Offset(c.x + r * cos(k).toFloat(), c.y + r * sin(k).toFloat())
            drawCircle(Brush.radialGradient(listOf(DM.Cyan.copy(alpha = 0.55f), Color.Transparent), center = kp, radius = stroke * 1.6f), radius = stroke * 1.6f, center = kp)
            drawCircle(Color.White, radius = stroke * 0.42f, center = kp)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(formatMbps(shown.toDouble()), style = MaterialTheme.typography.displayLarge, color = DM.TextHi)
            Text("Mbps", style = MaterialTheme.typography.labelLarge, color = DM.Cyan)
            Spacer(Modifier.height(6.dp))
            Text(caption, style = MaterialTheme.typography.labelMedium, color = DM.TextMid, textAlign = TextAlign.Center)
        }
    }
}

/** Smooth live line graph with a glowing gradient fill; the newest point pulses. */
@Composable
fun Sparkline(down: List<Double>, up: List<Double>, modifier: Modifier = Modifier) {
    val maxV = maxOf(down.maxOrNull() ?: 0.0, up.maxOrNull() ?: 0.0, 1.0)
    val scale by animateFloatAsState(maxV.toFloat(), tween(600), label = "sparkMax")
    val t = rememberInfiniteTransition(label = "spark")
    val pulse by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing)), label = "sp")
    Canvas(modifier) {
        val slots = 59f
        fun line(values: List<Double>): androidx.compose.ui.graphics.Path {
            val p = androidx.compose.ui.graphics.Path()
            if (values.isEmpty()) return p
            val start = 60 - values.size
            values.forEachIndexed { i, v ->
                val x = (start + i) / slots * size.width
                val y = size.height - (v.toFloat() / scale).coerceIn(0f, 1f) * size.height * 0.92f
                if (i == 0) p.moveTo(x, y) else {
                    val px = (start + i - 1) / slots * size.width
                    val py = size.height - (values[i - 1].toFloat() / scale).coerceIn(0f, 1f) * size.height * 0.92f
                    val mx = (px + x) / 2
                    p.cubicTo(mx, py, mx, y, x, y)
                }
            }
            return p
        }
        for (g in 1..3) {
            val y = size.height * g / 4f
            drawLine(Color.White.copy(alpha = 0.05f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        }
        if (down.size >= 2) {
            val start = 60 - down.size
            val fill = line(down).apply {
                lineTo(size.width, size.height)
                lineTo(start / slots * size.width, size.height)
                close()
            }
            drawPath(fill, Brush.verticalGradient(listOf(DM.Cyan.copy(alpha = 0.35f), Color.Transparent)))
        }
        if (up.size >= 2) drawPath(line(up), DM.Violet, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        if (down.size >= 2) drawPath(line(down), Brush.horizontalGradient(listOf(DM.Blue, DM.Cyan)), style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round))
        down.lastOrNull()?.let { v ->
            val c = Offset(size.width, size.height - (v.toFloat() / scale).coerceIn(0f, 1f) * size.height * 0.92f)
            drawCircle(DM.Cyan.copy(alpha = 0.4f * (1f - pulse)), radius = (4f + 10f * pulse).dp.toPx(), center = c)
            drawCircle(Color.White, radius = 3.5.dp.toPx(), center = c)
        }
    }
}

/** Rounded gradient bars that grow in, staggered. */
@Composable
fun UsageBars(data: List<Pair<String, Long>>, modifier: Modifier = Modifier) {
    val maxV = (data.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1L)
    val anim = remember(data.size) { Animatable(0f) }
    LaunchedEffect(data.size) { anim.animateTo(1f, tween(1000, easing = FastOutSlowInEasing)) }
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(130.dp)) {
            val n = data.size
            if (n == 0) return@Canvas
            val slot = size.width / n
            val bw = slot * if (n <= 7) 0.5f else 0.62f
            data.forEachIndexed { i, (_, v) ->
                val stagger = ((anim.value * (n + 6) - i) / 6f).coerceIn(0f, 1f)
                val h = (v.toFloat() / maxV) * size.height * stagger
                val x = i * slot + (slot - bw) / 2
                drawRoundRect(color = Color.White.copy(alpha = 0.05f), topLeft = Offset(x, 0f), size = Size(bw, size.height), cornerRadius = CornerRadius(bw / 2))
                if (h > 1f) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(DM.Cyan, DM.Violet), startY = size.height - h, endY = size.height),
                        topLeft = Offset(x, size.height - h), size = Size(bw, h), cornerRadius = CornerRadius(bw / 2),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            data.forEachIndexed { i, (label, _) ->
                val show = data.size <= 7 || i % 5 == 0 || i == data.size - 1
                Text(
                    if (show) label else "",
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (i == data.size - 1) DM.TextHi else DM.TextLo,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun GradientButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, spring(dampingRatio = 0.5f), label = "btn")
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.45f
            }
            .shadow(14.dp, RoundedCornerShape(16.dp), ambientColor = DM.Violet, spotColor = DM.Violet)
            .clip(RoundedCornerShape(16.dp))
            .background(DM.Brand)
            .clickable(interaction, null, enabled = enabled && !loading, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (loading) {
                CircularProgressIndicator(Modifier.size(18.dp), color = DM.OnBrand, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
            } else if (icon != null) {
                Icon(icon, null, tint = DM.OnBrand, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, color = DM.OnBrand, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun GhostButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    color: Color = DM.TextHi,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, spring(dampingRatio = 0.5f), label = "ghost")
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.4f
            }
            .clip(shape)
            .background(Color.White.copy(alpha = if (pressed) 0.10f else 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .clickable(interaction, null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, color = color, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
fun IconBadge(icon: ImageVector, accent: Color, size: Dp = 38.dp) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.32f))
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.28f), accent.copy(alpha = 0.10f)))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = accent, modifier = Modifier.size(size * 0.52f))
    }
}

@Composable
fun AnimatedBytes(bytes: Long, style: TextStyle, color: Color = DM.TextHi) {
    val v by animateFloatAsState(bytes.toFloat(), tween(900, easing = FastOutSlowInEasing), label = "bytes")
    Text(formatBytes(v.toLong()), style = style, color = color, maxLines = 1)
}

@Composable
fun StatTile(label: String, bytes: Long, icon: ImageVector, accent: Color, modifier: Modifier = Modifier) {
    GlassCard(modifier, padding = 16.dp) {
        IconBadge(icon, accent, 34.dp)
        Spacer(Modifier.height(14.dp))
        AnimatedBytes(bytes, MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = DM.TextMid)
    }
}

@Composable
fun SegmentedPill(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(4.dp)
    ) {
        val w = maxWidth / options.size
        val x by animateDpAsState(w * selected, spring(dampingRatio = 0.75f, stiffness = 420f), label = "seg")
        Box(
            Modifier
                .offset(x = x)
                .width(w)
                .height(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(DM.Brand)
        )
        Row(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, s ->
                val c by animateColorAsState(if (i == selected) DM.OnBrand else DM.TextMid, label = "segc")
                Box(
                    Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(remember { MutableInteractionSource() }, null) { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(s, color = c, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun DMSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = DM.Violet,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = DM.TextMid,
            uncheckedTrackColor = Color.White.copy(alpha = 0.08f),
            uncheckedBorderColor = Color.White.copy(alpha = 0.12f),
        ),
    )
}

@Composable
fun Chip(label: String, color: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(label, color = color, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier = modifier.padding(start = 4.dp, top = 10.dp),
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = DM.TextLo,
    )
}

@Composable
fun Stepper(value: Int, onChange: (Int) -> Unit, range: IntRange, step: Int, label: (Int) -> String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        RoundIcon(Icons.Rounded.Remove, enabled = value - step >= range.first) { onChange((value - step).coerceIn(range)) }
        Text(label(value), modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        RoundIcon(Icons.Rounded.Add, enabled = value + step <= range.last) { onChange((value + step).coerceIn(range)) }
    }
}

@Composable
fun RoundIcon(icon: ImageVector, enabled: Boolean = true, tint: Color = DM.TextHi, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, spring(dampingRatio = 0.45f), label = "ri")
    Box(
        Modifier
            .size(40.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.35f
            }
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.07f))
            .clickable(interaction, null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String) {
    val t = rememberInfiniteTransition(label = "float")
    val y by t.animateFloat(-6f, 6f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "y")
    Column(Modifier.fillMaxWidth().padding(vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.graphicsLayer { translationY = y }) { IconBadge(icon, DM.Cyan, 64.dp) }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = DM.TextMid, textAlign = TextAlign.Center)
    }
}

@Composable
fun InfoNote(text: String, icon: ImageVector = Icons.Rounded.Info, color: Color = DM.TextMid) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .padding(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = DM.TextMid)
    }
}

@Composable
fun HelperBanner(error: String?, onClick: () -> Unit) {
    val needsRestart = error?.contains("Unauthorized", ignoreCase = true) == true
    GlassCard(onClick = onClick, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Usb, DM.Amber)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (needsRestart) "Restart the helper" else "Helper isn't running", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (needsRestart) "Run the start command again from your PC." else "Connect to your PC once to unlock devices, Sleep mode and hotspot controls.",
                    style = MaterialTheme.typography.bodySmall, color = DM.TextMid,
                )
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = DM.TextMid)
        }
    }
}

/** Expandable rule card: a switch reveals its settings with a spring. */
@Composable
fun RuleCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassCard(padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon, if (checked) accent else DM.TextLo)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = DM.TextMid)
            }
            DMSwitch(checked, onChecked)
        }
        AnimatedVisibility(
            visible = checked,
            enter = expandVertically(spring(dampingRatio = 0.8f, stiffness = 300f)) + fadeIn(),
            exit = shrinkVertically(tween(220)) + fadeOut(tween(160)),
        ) {
            Column(Modifier.padding(top = 14.dp), content = content)
        }
    }
}

data class NavItem(val label: String, val icon: ImageVector)

/** Floating bottom bar with a sliding gradient pill. */
@Composable
fun FloatingNavBar(items: List<NavItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(26.dp)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(70.dp)
            .shadow(30.dp, shape, ambientColor = DM.Violet.copy(alpha = 0.6f), spotColor = DM.Violet.copy(alpha = 0.6f))
            .clip(shape)
            .background(DM.Nav)
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
            .padding(6.dp)
    ) {
        val itemW = maxWidth / items.size
        val x by animateDpAsState(itemW * selected, spring(dampingRatio = 0.72f, stiffness = 380f), label = "navX")
        Box(
            Modifier
                .offset(x = x)
                .width(itemW)
                .fillMaxHeight()
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(listOf(DM.Cyan.copy(alpha = 0.22f), DM.Violet.copy(alpha = 0.30f))))
        )
        Row(Modifier.fillMaxSize()) {
            items.forEachIndexed { i, item ->
                val sel = i == selected
                val tint by animateColorAsState(if (sel) DM.TextHi else DM.TextLo, label = "tint")
                val scale by animateFloatAsState(if (sel) 1.14f else 1f, spring(dampingRatio = 0.45f, stiffness = 500f), label = "scale")
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(remember { MutableInteractionSource() }, null) { onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        item.icon, item.label, tint = tint,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            },
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(item.label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
                }
            }
        }
    }
}
