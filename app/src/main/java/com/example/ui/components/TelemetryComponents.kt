package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ChannelCongestion
import com.example.model.PingSample
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.JetBrainsMonoFontFamily

fun copyToClipboard(context: Context, label: String, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
    Toast.makeText(context, "Đã sao chép: $value", Toast.LENGTH_SHORT).show()
}

fun openUrlInBrowser(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "Không tìm thấy trình duyệt để mở $url", Toast.LENGTH_SHORT).show()
    }
}

fun signalQualityLabel(rssiDbm: Int): Pair<String, Color> {
    return when {
        rssiDbm <= -110 -> "Chưa kết nối" to CoralError
        rssiDbm >= -55 -> "Tuyệt vời (Rất mạnh)" to EmeraldOk
        rssiDbm >= -67 -> "Tốt (Đạt chuẩn Camera/VoIP)" to EmeraldOk
        rssiDbm >= -75 -> "Trung bình (Nên đặt gần AP hơn)" to AmberWarn
        else -> "Yếu (Cần thêm Mesh/Repeater)" to CoralError
    }
}

@Composable
fun RssiSignalGauge(
    rssiDbm: Int,
    modifier: Modifier = Modifier
) {
    val normalized = if (rssiDbm <= -110) 0f else ((rssiDbm + 100f) / 60f).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = normalized,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 260f),
        label = "rssi_gauge"
    )
    val (qualityText, qualityColor) = signalQualityLabel(rssiDbm)
    val trackColor = MaterialTheme.colorScheme.outlineVariant

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(164.dp)
        ) {
            Canvas(modifier = Modifier.size(152.dp)) {
                val strokeWidth = 14.dp.toPx()
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)

                drawArc(
                    color = trackColor,
                    startAngle = 140f,
                    sweepAngle = 260f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )

                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(CoralError, AmberWarn, EmeraldOk, qualityColor)
                    ),
                    startAngle = 140f,
                    sweepAngle = 260f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (rssiDbm <= -110) "--" else "$rssiDbm",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = qualityColor
                )
                Text(
                    text = "dBm",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Surface(
            color = qualityColor.copy(alpha = 0.14f),
            shape = RoundedCornerShape(50),
            modifier = Modifier.border(1.dp, qualityColor.copy(alpha = 0.4f), RoundedCornerShape(50))
        ) {
            Text(
                text = qualityText,
                style = MaterialTheme.typography.labelLarge,
                color = qualityColor,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
fun PingLatencyChart(
    samples: List<PingSample>,
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(12.dp)
    ) {
        if (samples.isEmpty()) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = labelColor,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Nhấn Bắt đầu Ping để theo dõi độ trễ theo thời gian thực",
                    style = MaterialTheme.typography.bodySmall,
                    color = labelColor
                )
            }
        } else {
            val maxRtt = (samples.mapNotNull { it.rttMs }.maxOrNull() ?: 50L).coerceAtLeast(25L)
            Canvas(modifier = Modifier.matchParentSize()) {
                val h = size.height
                val w = size.width

                // Horizontal grid lines
                repeat(3) { idx ->
                    val y = h * (idx + 1) / 4f
                    drawLine(
                        color = gridColor.copy(alpha = 0.55f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                val count = samples.size
                val stepX = if (count <= 1) w else w / (count - 1).toFloat()
                val path = Path()
                var started = false

                samples.forEachIndexed { index, sample ->
                    val x = index * stepX
                    if (sample.success && sample.rttMs != null) {
                        val norm = (sample.rttMs.toFloat() / maxRtt.toFloat()).coerceIn(0f, 1f)
                        val y = h - (norm * (h * 0.85f)) - (h * 0.08f)
                        if (!started) {
                            path.moveTo(x, y)
                            started = true
                        } else {
                            path.lineTo(x, y)
                        }
                        drawCircle(
                            color = lineColor,
                            radius = 3.2.dp.toPx(),
                            center = Offset(x, y)
                        )
                    } else {
                        // Timeout marker at top in red
                        drawCircle(
                            color = CoralError,
                            radius = 4.dp.toPx(),
                            center = Offset(x, h * 0.12f)
                        )
                        started = false
                    }
                }

                drawPath(
                    path = path,
                    color = lineColor,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            Text(
                text = "Max ${maxRtt}ms",
                style = MaterialTheme.typography.labelSmall,
                color = labelColor,
                modifier = Modifier.align(Alignment.TopEnd)
            )
        }
    }
}

@Composable
fun ChannelCongestionChart(
    congestion: List<ChannelCongestion>,
    recommendedChannel: Int,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.outlineVariant

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Mức độ nhiễu kênh 2.4 GHz (Ch 1–13)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                color = EmeraldOk.copy(alpha = 0.16f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "Khuyên dùng: Kênh $recommendedChannel",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldOk,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        val maxScore = (congestion.maxOfOrNull { it.congestionScore } ?: 1f).coerceAtLeast(1f)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
        ) {
            val barCount = congestion.size.coerceAtLeast(13)
            val slotW = size.width / barCount
            val barW = slotW * 0.56f

            congestion.forEachIndexed { idx, item ->
                val x = idx * slotW + (slotW - barW) / 2f
                val ratio = (item.congestionScore / maxScore).coerceIn(0.06f, 1f)
                val barH = size.height * ratio
                val barColor = when {
                    item.channel == recommendedChannel -> EmeraldOk
                    item.congestionScore > maxScore * 0.65f -> CoralError
                    item.congestionScore > maxScore * 0.35f -> AmberWarn
                    else -> primaryColor
                }

                // Background rail
                drawRoundRect(
                    color = trackColor.copy(alpha = 0.3f),
                    topLeft = Offset(x, 0f),
                    size = Size(barW, size.height),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )

                // Bar
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, size.height - barH),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            congestion.forEach { item ->
                val isBest = item.channel == recommendedChannel
                Text(
                    text = "${item.channel}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isBest) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = if (isBest) EmeraldOk else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun PermissionBannerCard(
    title: String,
    description: String,
    buttonLabel: String,
    testTag: String,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                RoundedCornerShape(16.dp)
            )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onRequestPermission,
                modifier = Modifier.testTag(testTag)
            ) {
                Text(buttonLabel)
            }
        }
    }
}

@Composable
fun MonospaceMetricTile(
    label: String,
    value: String,
    accent: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = JetBrainsMonoFontFamily
            ),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
