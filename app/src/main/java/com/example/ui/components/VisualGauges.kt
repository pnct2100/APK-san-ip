package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TealAccent
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * FastNet-inspired 240-degree arc speedometer gauge for live download throughput.
 */
@Composable
fun FastNetSpeedGauge(
    speedMbps: Double,
    maxScaleMbps: Double = 200.0,
    isRunning: Boolean = false,
    latencyMs: Long? = null,
    modifier: Modifier = Modifier
) {
    val dynamicMax = when {
        speedMbps > 500.0 -> 1000.0
        speedMbps > 200.0 -> 500.0
        else -> maxScaleMbps
    }
    val rawRatio = (speedMbps / dynamicMax).toFloat().coerceIn(0f, 1f)
    val animatedRatio by animateFloatAsState(
        targetValue = rawRatio,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "speed_gauge_ratio"
    )
    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val primaryColor = MaterialTheme.colorScheme.primary

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(192.dp)
            .testTag("fastnet_speed_gauge")
    ) {
        Canvas(
            modifier = Modifier
                .size(192.dp)
                .padding(6.dp)
        ) {
            val strokePx = 18.dp.toPx()
            val inset = strokePx / 2f + 10.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            val startAngle = 150f
            val sweepTotal = 240f

            // Background arc
            drawArc(
                color = trackColor,
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Tick marks around inner rim
            val center = Offset(size.width / 2f, size.height / 2f)
            val tickOuter = (min(size.width, size.height) / 2f) - inset - strokePx * 0.72f
            val tickInner = tickOuter - 7.dp.toPx()
            val steps = 12
            for (i in 0..steps) {
                val angleRad = (startAngle + sweepTotal * (i.toFloat() / steps)) * (PI / 180.0)
                val p1 = Offset(
                    center.x + (cos(angleRad) * tickInner).toFloat(),
                    center.y + (sin(angleRad) * tickInner).toFloat()
                )
                val p2 = Offset(
                    center.x + (cos(angleRad) * tickOuter).toFloat(),
                    center.y + (sin(angleRad) * tickOuter).toFloat()
                )
                val lit = (i.toFloat() / steps) <= animatedRatio
                drawLine(
                    color = if (lit) primaryColor else tickColor,
                    start = p1,
                    end = p2,
                    strokeWidth = if (i % 3 == 0) 3.dp.toPx() else 1.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Glowing progress sweep
            if (animatedRatio > 0.004f) {
                val activeBrush = Brush.sweepGradient(
                    colors = listOf(ElectricCyan, TealAccent, EmeraldOk, ElectricCyan)
                )
                drawArc(
                    brush = activeBrush,
                    startAngle = startAngle,
                    sweepAngle = sweepTotal * animatedRatio,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }

            // Tip indicator dot
            val tipAngleRad = (startAngle + sweepTotal * animatedRatio) * (PI / 180.0)
            val arcRadius = arcSize.width / 2f
            val tipOffset = Offset(
                center.x + (cos(tipAngleRad) * arcRadius).toFloat(),
                center.y + (sin(tipAngleRad) * arcRadius).toFloat()
            )
            drawCircle(
                color = if (isRunning || speedMbps > 0.0) EmeraldOk else trackColor,
                radius = 7.dp.toPx(),
                center = tipOffset
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 12.dp)
        ) {
            Text(
                text = if (speedMbps > 0.0) String.format(Locale.US, "%.1f", speedMbps) else "0.0",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 38.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Mbps",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            Surface(
                color = if (latencyMs != null) EmeraldOk.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    text = when {
                        latencyMs != null -> "Ping: $latencyMs ms"
                        isRunning -> "Đang đo..."
                        else -> "Thang ${dynamicMax.toInt()} Mbps"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (latencyMs != null) EmeraldOk else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

/**
 * FastNet-style giant circular one-tap hero scan button with live radar pulse and progress arc.
 */
@Composable
fun FastNetScanPulseButton(
    isScanning: Boolean,
    progress: Float,
    deviceCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "lan_pulse")
    val pulseRadius by transition.animateFloat(
        initialValue = 0.68f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_r"
    )
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.52f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_a"
    )

    val accent = if (isScanning) CoralError else ElectricCyan
    val secondaryAccent = if (isScanning) CoralError.copy(alpha = 0.7f) else TealAccent

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(164.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)

            // Outer subtle halo
            drawCircle(
                color = accent.copy(alpha = 0.10f),
                radius = radius * 0.96f,
                center = center
            )

            // Animated expanding pulse ring while scanning
            if (isScanning) {
                drawCircle(
                    color = accent.copy(alpha = pulseAlpha),
                    radius = radius * pulseRadius,
                    center = center,
                    style = Stroke(width = 3.dp.toPx())
                )
            }

            // Progress track ring
            val ringInset = 11.dp.toPx()
            drawArc(
                color = Color.White.copy(alpha = 0.14f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(ringInset, ringInset),
                size = Size(size.width - ringInset * 2f, size.height - ringInset * 2f),
                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
            )
            val sweep = if (isScanning) {
                (progress.coerceIn(0.05f, 1f)) * 360f
            } else if (progress >= 0.99f) {
                360f
            } else {
                0f
            }
            if (sweep > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(listOf(accent, secondaryAccent, accent)),
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(ringInset, ringInset),
                    size = Size(size.width - ringInset * 2f, size.height - ringInset * 2f),
                    style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(116.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.95f),
                            secondaryAccent.copy(alpha = 0.85f)
                        )
                    )
                )
                .border(2.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                .clickable(onClick = onClick)
                .testTag("start_lan_scan_button")
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = if (isScanning) Icons.Rounded.Stop else Icons.Rounded.Radar,
                    contentDescription = if (isScanning) "Dừng quét LAN" else "Bắt đầu quét LAN & ONVIF",
                    tint = Color(0xFF04101D),
                    modifier = Modifier.size(30.dp)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (isScanning) "DỪNG" else "QUÉT",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    color = Color(0xFF04101D),
                    letterSpacing = 1.sp
                )
                Text(
                    text = if (isScanning) {
                        "${(progress * 100).toInt().coerceIn(0, 100)}%"
                    } else if (deviceCount > 0) {
                        "$deviceCount thiết bị"
                    } else {
                        "LAN & ONVIF"
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF04101D).copy(alpha = 0.82f)
                )
            }
        }
    }
}

/**
 * Compact semi-circle RSSI signal arc meter for the dashboard hero.
 */
@Composable
fun FastNetSignalArc(
    rssiDbm: Int,
    isConnected: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    val quality = if (!isConnected || rssiDbm <= -110) {
        0f
    } else {
        ((rssiDbm + 100).toFloat() / 60f).coerceIn(0f, 1f)
    }
    val animQ by animateFloatAsState(
        targetValue = quality,
        animationSpec = tween(400),
        label = "rssi_arc"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(width = 104.dp, height = 66.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 9.dp.toPx()
            val inset = strokePx / 2f + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, (size.height - inset) * 2f)
            drawArc(
                color = Color.White.copy(alpha = 0.16f),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            if (animQ > 0.01f) {
                drawArc(
                    color = color,
                    startAngle = 180f,
                    sweepAngle = 180f * animQ,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 22.dp)
        ) {
            Text(
                text = if (isConnected && rssiDbm > -110) "$rssiDbm" else "--",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = Color.White
            )
            Text(
                text = "dBm",
                fontSize = 10.sp,
                color = Color(0xFFBAE6FD)
            )
        }
    }
}

/**
 * Sleek FastNet-style quick action tile card.
 */
@Composable
fun FastNetQuickTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
