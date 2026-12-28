package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.BatteryChemistry
import com.example.data.CableGaugeType
import com.example.data.DoriResolution
import com.example.data.DoriTier
import com.example.data.LensDoriCalculator
import com.example.data.PowerSupplyType
import com.example.data.SensorFormat
import com.example.data.UpsBatteryCalculator
import com.example.data.VoltageDropCalculator
import com.example.data.VoltageDropStatus
import com.example.ui.components.MonospaceMetricTile
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun FieldCalculatorsTab(
    modifier: Modifier = Modifier
) {
    // 1. Voltage Drop State
    var supply by rememberSaveable { mutableStateOf(PowerSupplyType.DC_12V) }
    var cable by rememberSaveable { mutableStateOf(CableGaugeType.POWER_075) }
    var wireLengthM by rememberSaveable { mutableDoubleStateOf(30.0) }
    var camWatts by rememberSaveable { mutableDoubleStateOf(10.0) }

    val voltageResult = remember(supply, cable, wireLengthM, camWatts) {
        VoltageDropCalculator.calculate(supply, cable, wireLengthM, camWatts)
    }

    // 2. Lens FOV & DORI State
    var sensor by rememberSaveable { mutableStateOf(SensorFormat.INCH_1_28) }
    var focalMm by rememberSaveable { mutableDoubleStateOf(2.8) }
    var doriRes by rememberSaveable { mutableStateOf(DoriResolution.MP4) }
    var targetDistM by rememberSaveable { mutableDoubleStateOf(10.0) }

    val doriResult = remember(sensor, focalMm, doriRes, targetDistM) {
        LensDoriCalculator.calculate(sensor, focalMm, doriRes, targetDistM)
    }

    // 3. UPS & Backup Battery State
    var upsLoadW by rememberSaveable { mutableDoubleStateOf(65.0) }
    var backupHours by rememberSaveable { mutableDoubleStateOf(4.0) }
    var systemVoltage by rememberSaveable { mutableIntStateOf(12) }
    var chemistry by rememberSaveable { mutableStateOf(BatteryChemistry.LEAD_ACID) }
    var useAcInverter by rememberSaveable { mutableStateOf(true) }

    val upsResult = remember(upsLoadW, backupHours, systemVoltage, chemistry, useAcInverter) {
        UpsBatteryCalculator.calculate(upsLoadW, backupHours, systemVoltage, chemistry, useAcInverter)
    }

    val vColor = when (voltageResult.status) {
        VoltageDropStatus.GOOD -> EmeraldOk
        VoltageDropStatus.WARN -> AmberWarn
        VoltageDropStatus.CRITICAL -> CoralError
    }

    val doriColor = when (doriResult.tier) {
        DoriTier.IDENTIFY -> EmeraldOk
        DoriTier.RECOGNIZE -> Color(0xFF0EA5E9)
        DoriTier.OBSERVE -> AmberWarn
        DoriTier.DETECT -> Color(0xFFF97316)
        DoriTier.BELOW -> CoralError
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("field_calculators_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Card 1: Voltage Drop Calculator
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, vColor.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                    .testTag("voltage_drop_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = vColor,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Tính sụt áp dây dài (12V / 24V / PoE)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = voltageResult.status.labelVi,
                                style = MaterialTheme.typography.labelMedium,
                                color = vColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MonospaceMetricTile(
                            label = "Áp cuối dây",
                            value = "${String.format(Locale.US, "%.2f", voltageResult.endVoltage)} V",
                            accent = vColor,
                            modifier = Modifier.weight(1f)
                        )
                        MonospaceMetricTile(
                            label = "Độ sụt áp",
                            value = "-${String.format(Locale.US, "%.2f", voltageResult.voltageDrop)} V (${String.format(Locale.US, "%.1f", voltageResult.dropPercent)}%)",
                            accent = vColor,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MonospaceMetricTile(
                            label = "Dòng tải (I)",
                            value = "${String.format(Locale.US, "%.2f", voltageResult.currentAmps)} A",
                            modifier = Modifier.weight(1f)
                        )
                        MonospaceMetricTile(
                            label = "Tổn hao dây",
                            value = "${String.format(Locale.US, "%.2f", voltageResult.powerLossWatts)} W",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Surface(
                        color = vColor.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = voltageResult.adviceVi,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    Text("Nguồn cấp", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PowerSupplyType.entries.forEach { item ->
                            FilterChip(
                                selected = supply == item,
                                onClick = { supply = item },
                                label = { Text(item.label) }
                            )
                        }
                    }

                    Text("Loại cáp", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CableGaugeType.entries.forEach { item ->
                            FilterChip(
                                selected = cable == item,
                                onClick = { cable = item },
                                label = { Text(item.label) }
                            )
                        }
                    }

                    Text("Chiều dài dây: ${wireLengthM.roundToInt()} m", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = wireLengthM.toFloat(),
                        onValueChange = { wireLengthM = it.toDouble() },
                        valueRange = 5f..200f
                    )

                    Text("Công suất camera (khi bật IR): ${camWatts.roundToInt()} W", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = camWatts.toFloat(),
                        onValueChange = { camWatts = it.toDouble() },
                        valueRange = 3f..30f
                    )
                }
            }
        }

        // Card 2: Lens FOV & DORI Planner (EN 62676-4)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, doriColor.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                    .testTag("lens_dori_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CenterFocusStrong,
                            contentDescription = null,
                            tint = doriColor,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Ống kính, Góc nhìn (FOV) & DORI", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Chuẩn EN 62676-4 • ${doriResult.tier.labelVi}",
                                style = MaterialTheme.typography.labelMedium,
                                color = doriColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MonospaceMetricTile(
                            label = "Góc mở ngang",
                            value = "${String.format(Locale.US, "%.1f", doriResult.horizontalFovDeg)}°",
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        MonospaceMetricTile(
                            label = "Bề rộng cảnh @ ${targetDistM.roundToInt()}m",
                            value = "${String.format(Locale.US, "%.1f", doriResult.sceneWidthM)} m",
                            modifier = Modifier.weight(1f)
                        )
                        MonospaceMetricTile(
                            label = "Mật độ điểm",
                            value = "${doriResult.pixelsPerMeter.roundToInt()} PPM",
                            accent = doriColor,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // DORI Tier Distance Bars
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DoriDistanceRow("Identify (≥250 PPM)", doriResult.maxIdentifyM, EmeraldOk)
                            DoriDistanceRow("Recognize (≥125 PPM)", doriResult.maxRecognizeM, Color(0xFF0EA5E9))
                            DoriDistanceRow("Observe (≥62 PPM)", doriResult.maxObserveM, AmberWarn)
                            DoriDistanceRow("Detect (≥25 PPM)", doriResult.maxDetectM, Color(0xFFF97316))
                        }
                    }

                    Text("Tiêu cự ống kính (mm)", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(2.8, 3.6, 4.0, 6.0, 8.0, 12.0).forEach { f ->
                            FilterChip(
                                selected = focalMm == f,
                                onClick = { focalMm = f },
                                label = { Text("${if (f % 1.0 == 0.0) f.toInt() else f}mm") }
                            )
                        }
                    }

                    Text("Độ phân giải & Cảm biến", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DoriResolution.entries.forEach { res ->
                            FilterChip(
                                selected = doriRes == res,
                                onClick = { doriRes = res },
                                label = { Text(res.label) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SensorFormat.entries.forEach { sf ->
                            FilterChip(
                                selected = sensor == sf,
                                onClick = { sensor = sf },
                                label = { Text(sf.label) }
                            )
                        }
                    }

                    Text("Khoảng cách tới mục tiêu: ${targetDistM.roundToInt()} m", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = targetDistM.toFloat(),
                        onValueChange = { targetDistM = it.toDouble() },
                        valueRange = 2f..60f
                    )
                }
            }
        }

        // Card 3: UPS & Backup Battery Sizing (Camera / NVR / Báo cháy)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                    .testTag("ups_battery_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryChargingFull,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Tính Ắc quy dự phòng & UPS (NVR / Báo cháy)", style = MaterialTheme.typography.titleMedium)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MonospaceMetricTile(
                            label = "Dung lượng cần",
                            value = "${String.format(Locale.US, "%.1f", upsResult.requiredAh)} Ah",
                            modifier = Modifier.weight(1f)
                        )
                        MonospaceMetricTile(
                            label = "Khuyên dùng bình",
                            value = "${upsResult.batteryCount12V}× ${upsResult.recommendedAh} Ah",
                            accent = EmeraldOk,
                            modifier = Modifier.weight(1f)
                        )
                        if (useAcInverter) {
                            MonospaceMetricTile(
                                label = "UPS AC tối thiểu",
                                value = "${upsResult.recommendedUpsVa} VA",
                                accent = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = upsResult.noteVi,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dùng UPS 220V AC (NVR / Switch / Router)", style = MaterialTheme.typography.labelLarge)
                            Text(
                                text = "Tắt nếu đấu trực tiếp bình 12V/24V DC (tủ báo cháy, nguồn tổng).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = useAcInverter,
                            onCheckedChange = { useAcInverter = it },
                            modifier = Modifier.testTag("ups_ac_mode_switch")
                        )
                    }

                    Text("Điện áp hệ bình", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(12, 24, 48).forEach { v ->
                            FilterChip(
                                selected = systemVoltage == v,
                                onClick = { systemVoltage = v },
                                label = { Text("${v}V") }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BatteryChemistry.entries.forEach { chem ->
                            FilterChip(
                                selected = chemistry == chem,
                                onClick = { chemistry = chem },
                                label = { Text(chem.label) }
                            )
                        }
                    }

                    Text("Tổng công suất tải: ${upsLoadW.roundToInt()} W", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = upsLoadW.toFloat(),
                        onValueChange = { upsLoadW = it.toDouble() },
                        valueRange = 10f..400f
                    )

                    Text("Thời gian lưu điện: ${String.format(Locale.US, "%.1f", backupHours)} giờ", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = backupHours.toFloat(),
                        onValueChange = { backupHours = it.toDouble() },
                        valueRange = 1f..24f
                    )
                }
            }
        }
    }
}

@Composable
private fun DoriDistanceRow(
    label: String,
    maxDistanceM: Double,
    color: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(color)
            )
            Spacer(Modifier.width(8.dp))
            Text(text = label, style = MaterialTheme.typography.bodySmall)
        }
        Text(
            text = "≤ ${String.format(Locale.US, "%.1f", maxDistanceM)} m",
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = color
        )
    }
}
