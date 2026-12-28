package com.example.data

import com.example.model.DiscoveredDevice
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.sqrt

enum class PowerSupplyType(
    val label: String,
    val sourceVoltage: Double,
    val warnVoltage: Double,
    val minSafeVoltage: Double,
    val parallelPairs: Int
) {
    DC_12V("12V DC", 12.0, 11.4, 10.8, 1),
    DC_24V("24V DC", 24.0, 22.8, 21.6, 1),
    POE_48V("PoE 48V (802.3af/at)", 48.0, 42.5, 37.0, 2)
}

enum class CableGaugeType(
    val label: String,
    val singleConductorOhmPerMeter: Double,
    val isCcaWarning: Boolean = false
) {
    CAT5E_CU("CAT5e Đồng (24AWG)", 0.0842),
    CAT6_CU("CAT6 Đồng (23AWG)", 0.0668),
    CAT5E_CCA("CAT5e CCA (Nhôm mạ đồng)", 0.145, isCcaWarning = true),
    POWER_075("Dây nguồn 2×0.75mm²", 0.0245),
    POWER_150("Dây nguồn 2×1.5mm²", 0.0122)
}

enum class VoltageDropStatus(val labelVi: String) {
    GOOD("Nguồn ổn định"),
    WARN("Cảnh báo sụt áp"),
    CRITICAL("Nguy hiểm — sụt áp quá mức")
}

data class VoltageDropResult(
    val loopResistanceOhm: Double,
    val endVoltage: Double,
    val voltageDrop: Double,
    val dropPercent: Double,
    val currentAmps: Double,
    val powerLossWatts: Double,
    val status: VoltageDropStatus,
    val adviceVi: String
)

object VoltageDropCalculator {
    fun calculate(
        supply: PowerSupplyType,
        cable: CableGaugeType,
        distanceMeters: Double,
        loadWatts: Double
    ): VoltageDropResult {
        val dist = distanceMeters.coerceAtLeast(1.0)
        val load = loadWatts.coerceAtLeast(0.5)
        // Only PoE splits current across 2 twisted pairs when using CAT5e/CAT6
        val effectivePairs = if (supply == PowerSupplyType.POE_48V && cable.name.startsWith("CAT")) {
            supply.parallelPairs
        } else {
            1
        }
        val loopResistance = (2.0 * dist * cable.singleConductorOhmPerMeter) / effectivePairs
        val vSrc = supply.sourceVoltage
        val discriminant = vSrc * vSrc - 4.0 * loopResistance * load

        if (discriminant < 0.0) {
            return VoltageDropResult(
                loopResistanceOhm = loopResistance,
                endVoltage = 0.0,
                voltageDrop = vSrc,
                dropPercent = 100.0,
                currentAmps = vSrc / (2.0 * loopResistance),
                powerLossWatts = load,
                status = VoltageDropStatus.CRITICAL,
                adviceVi = buildString {
                    append("Quá tải đường dây: điện áp sụp hoàn toàn trước khi tới camera. Cần tăng tiết diện dây, rút ngắn khoảng cách hoặc đặt nguồn gần thiết bị.")
                    if (cable.isCcaWarning) {
                        append(" (Lưu ý: cáp CCA suy hao cao và dễ oxy hóa ngoài trời.)")
                    }
                }
            )
        }

        val vEnd = (vSrc + sqrt(discriminant)) / 2.0
        val current = load / vEnd
        val vDrop = vSrc - vEnd
        val dropPct = (vDrop / vSrc) * 100.0
        val lossW = current * current * loopResistance

        val status = when {
            vEnd < supply.minSafeVoltage -> VoltageDropStatus.CRITICAL
            vEnd < supply.warnVoltage -> VoltageDropStatus.WARN
            else -> VoltageDropStatus.GOOD
        }

        val advice = buildString {
            when (status) {
                VoltageDropStatus.GOOD -> append("Điện áp cuối dây đạt chuẩn, camera chạy ổn định cả khi bật hồng ngoại ban đêm.")
                VoltageDropStatus.WARN -> append("Đạt ngưỡng tối thiểu nhưng dễ sụt thêm khi hồng ngoại (IR) hoặc loa báo bật tối đa. Nên dùng nguồn bù áp hoặc dây đồng tốt hơn.")
                VoltageDropStatus.CRITICAL -> append("Dưới ngưỡng hoạt động an toàn! Dễ gây treo/reset camera liên tục, mất IR. Hãy đổi sang dây 2×1.5mm², kéo nguồn 24V/PoE hoặc đặt nguồn tại chỗ.")
            }
            if (cable.isCcaWarning) {
                append(" (Lưu ý: cáp CCA suy hao cao và dễ oxy hóa ngoài trời.)")
            }
        }

        return VoltageDropResult(
            loopResistanceOhm = loopResistance,
            endVoltage = vEnd,
            voltageDrop = vDrop,
            dropPercent = dropPct,
            currentAmps = current,
            powerLossWatts = lossW,
            status = status,
            adviceVi = advice
        )
    }
}

enum class BatteryChemistry(
    val label: String,
    val usableDod: Double
) {
    LEAD_ACID("Ắc quy Chì AGM / Gel", 0.60),
    LIFEPO4("Pin Lithium LiFePO4", 0.85)
}

data class UpsCalcResult(
    val requiredWh: Double,
    val requiredAh: Double,
    val recommendedAh: Int,
    val recommendedUpsVa: Int,
    val batteryCount12V: Int,
    val noteVi: String
)

object UpsBatteryCalculator {
    private val standardAhSizes = listOf(7, 9, 12, 20, 35, 50, 75, 100, 150, 200)

    fun calculate(
        totalWatts: Double,
        backupHours: Double,
        systemVoltage: Int,
        chemistry: BatteryChemistry,
        useAcInverter: Boolean
    ): UpsCalcResult {
        val watts = totalWatts.coerceAtLeast(1.0)
        val hours = backupHours.coerceAtLeast(0.5)
        val voltage = systemVoltage.coerceAtLeast(12)
        val inverterEfficiency = if (useAcInverter) 0.85 else 0.96
        val requiredWh = (watts * hours) / (chemistry.usableDod * inverterEfficiency)
        val requiredAh = requiredWh / voltage
        val recommendedAh = standardAhSizes.firstOrNull { it >= requiredAh }
            ?: (ceil(requiredAh / 50.0).toInt() * 50)
        val upsVa = ceil((watts * 1.25) / 0.65 / 50.0).toInt() * 50
        val batteryCount12V = (voltage / 12).coerceAtLeast(1)
        val note = if (useAcInverter) {
            "Cấu hình UPS 220V (hiệu suất 85%): cần $batteryCount12V bình ${recommendedAh}Ah nối tiếp (${voltage}V) • UPS tối thiểu ~${upsVa} VA."
        } else {
            "Cấu hình nguồn DC/Báo cháy (hiệu suất 96%): cần $batteryCount12V bình ${recommendedAh}Ah (${voltage}V) cho khoảng ${String.format(java.util.Locale.US, "%.1f", hours)} giờ dự phòng."
        }
        return UpsCalcResult(
            requiredWh = requiredWh,
            requiredAh = requiredAh,
            recommendedAh = recommendedAh,
            recommendedUpsVa = upsVa,
            batteryCount12V = batteryCount12V,
            noteVi = note
        )
    }
}

enum class SensorFormat(val label: String, val widthMm: Double) {
    INCH_1_3("1/3\"", 4.80),
    INCH_1_28("1/2.8\"", 5.18),
    INCH_1_27("1/2.7\"", 5.37),
    INCH_1_18("1/1.8\"", 7.18)
}

enum class DoriResolution(val label: String, val horizontalPixels: Int) {
    MP2("2MP (1080p)", 1920),
    MP4("4MP (2K)", 2560),
    MP5("5MP", 2880),
    MP8("8MP (4K)", 3840)
}

enum class DoriTier(
    val code: String,
    val labelVi: String,
    val minPpm: Double
) {
    IDENTIFY("I", "Identify — Nhận diện rõ mặt / biển số", 250.0),
    RECOGNIZE("R", "Recognize — Nhận ra người quen", 125.0),
    OBSERVE("O", "Observe — Quan sát hành động", 62.0),
    DETECT("D", "Detect — Phát hiện chuyển động", 25.0),
    BELOW("—", "Ngoài chuẩn DORI (quá xa)", 0.0)
}

data class LensDoriResult(
    val horizontalFovDeg: Double,
    val sceneWidthM: Double,
    val pixelsPerMeter: Double,
    val tier: DoriTier,
    val maxDetectM: Double,
    val maxObserveM: Double,
    val maxRecognizeM: Double,
    val maxIdentifyM: Double
)

object LensDoriCalculator {
    fun calculate(
        sensor: SensorFormat,
        focalLengthMm: Double,
        resolution: DoriResolution,
        distanceMeters: Double
    ): LensDoriResult {
        val f = focalLengthMm.coerceAtLeast(1.5)
        val d = distanceMeters.coerceAtLeast(0.5)
        val hfovRad = 2.0 * atan(sensor.widthMm / (2.0 * f))
        val hfovDeg = hfovRad * (180.0 / PI)
        val sceneWidthM = (sensor.widthMm * d) / f
        val ppm = resolution.horizontalPixels / sceneWidthM

        val tier = when {
            ppm >= 250.0 -> DoriTier.IDENTIFY
            ppm >= 125.0 -> DoriTier.RECOGNIZE
            ppm >= 62.0 -> DoriTier.OBSERVE
            ppm >= 25.0 -> DoriTier.DETECT
            else -> DoriTier.BELOW
        }

        val factor = (resolution.horizontalPixels * f) / sensor.widthMm
        return LensDoriResult(
            horizontalFovDeg = hfovDeg,
            sceneWidthM = sceneWidthM,
            pixelsPerMeter = ppm,
            tier = tier,
            maxDetectM = factor / 25.0,
            maxObserveM = factor / 62.0,
            maxRecognizeM = factor / 125.0,
            maxIdentifyM = factor / 250.0
        )
    }
}

data class LanAnomalyReport(
    val duplicateMacGroups: Map<String, List<String>> = emptyMap(),
    val apipaIps: List<String> = emptyList(),
    val outOfSubnetIps: List<String> = emptyList()
) {
    val hasIssues: Boolean
        get() = duplicateMacGroups.isNotEmpty() || apipaIps.isNotEmpty() || outOfSubnetIps.isNotEmpty()
}

object LanAnomalyDetector {
    fun analyze(devices: List<DiscoveredDevice>, activeLocalIp: String?): LanAnomalyReport {
        val macToIps = devices
            .filter { !it.macAddress.isNullOrBlank() && it.macAddress != "00:00:00:00:00:00" && it.macAddress.length >= 12 }
            .groupBy { it.macAddress!!.trim().uppercase() }
            .mapValues { (_, list) -> list.map { it.ip }.distinct() }
            .filter { it.value.size > 1 }

        val apipa = devices
            .filter { it.ip.startsWith("169.254.") }
            .map { it.ip }

        val activePrefix = activeLocalIp?.takeIf { it.count { c -> c == '.' } == 3 }
            ?.substringBeforeLast('.')
        val outOfSubnet = if (!activePrefix.isNullOrBlank()) {
            devices
                .filter {
                    it.ip.count { c -> c == '.' } == 3 &&
                        !it.ip.startsWith("169.254.") &&
                        !it.ip.startsWith("$activePrefix.")
                }
                .map { it.ip }
        } else {
            emptyList()
        }

        return LanAnomalyReport(
            duplicateMacGroups = macToIps,
            apipaIps = apipa,
            outOfSubnetIps = outOfSubnet
        )
    }
}
