package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DeviceBrandKey
import com.example.data.DeviceBrandRegistry
import com.example.model.DeviceCategory
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.JetBrainsMonoFontFamily

private data class BrandVisualStyle(
    val primaryColor: Color,
    val secondaryColor: Color,
    val monogram: String
)

private fun brandVisualStyle(brand: DeviceBrandKey): BrandVisualStyle {
    return when (brand) {
        DeviceBrandKey.HIKVISION -> BrandVisualStyle(Color(0xFFE11D48), Color(0xFF9F1239), "HIK")
        DeviceBrandKey.DAHUA -> BrandVisualStyle(Color(0xFFDC2626), Color(0xFFEA580C), "DH")
        DeviceBrandKey.KBVISION -> BrandVisualStyle(Color(0xFF1D4ED8), Color(0xFF1E3A8A), "KB")
        DeviceBrandKey.IMOU -> BrandVisualStyle(Color(0xFFF97316), Color(0xFFC2410C), "IMOU")
        DeviceBrandKey.EZVIZ -> BrandVisualStyle(Color(0xFF0EA5E9), Color(0xFF0369A1), "EZ")
        DeviceBrandKey.UNIVIEW -> BrandVisualStyle(Color(0xFF4F46E5), Color(0xFF3730A3), "UNV")
        DeviceBrandKey.XMEYE -> BrandVisualStyle(Color(0xFFD97706), Color(0xFF92400E), "XM")
        DeviceBrandKey.YOOSEE -> BrandVisualStyle(Color(0xFF10B981), Color(0xFF047857), "YS")
        DeviceBrandKey.TPLINK -> BrandVisualStyle(Color(0xFF0D9488), Color(0xFF115E59), "TP")
        DeviceBrandKey.RUIJIE -> BrandVisualStyle(Color(0xFF2563EB), Color(0xFF1D4ED8), "RJ")
        DeviceBrandKey.MIKROTIK -> BrandVisualStyle(Color(0xFF334155), Color(0xFF0F172A), "MT")
        DeviceBrandKey.TENDA -> BrandVisualStyle(Color(0xFFEA580C), Color(0xFF9A3412), "TD")
        DeviceBrandKey.TOTOLINK -> BrandVisualStyle(Color(0xFF0284C7), Color(0xFF075985), "TT")
        DeviceBrandKey.DRAYTEK -> BrandVisualStyle(Color(0xFF059669), Color(0xFF065F46), "DT")
        DeviceBrandKey.UBIQUITI -> BrandVisualStyle(Color(0xFF006FFF), Color(0xFF0047B3), "UF")
        DeviceBrandKey.MERCUSYS -> BrandVisualStyle(Color(0xFFE11D48), Color(0xFF881337), "MC")
        DeviceBrandKey.VIETTEL -> BrandVisualStyle(Color(0xFFEE0033), Color(0xFF990021), "VT")
        DeviceBrandKey.VNPT -> BrandVisualStyle(Color(0xFF0066B3), Color(0xFF004073), "VNPT")
        DeviceBrandKey.FPT -> BrandVisualStyle(Color(0xFFF36F21), Color(0xFF0072BC), "FPT")
        DeviceBrandKey.ASUS -> BrandVisualStyle(Color(0xFF0284C7), Color(0xFF1E293B), "ASUS")
        DeviceBrandKey.HUAWEI -> BrandVisualStyle(Color(0xFFCF0A2C), Color(0xFF7F1D1D), "HW")
        DeviceBrandKey.ZTE -> BrandVisualStyle(Color(0xFF0EA5E9), Color(0xFF1E40AF), "ZTE")
        DeviceBrandKey.XIAOMI -> BrandVisualStyle(Color(0xFFFF6900), Color(0xFFC2410C), "MI")
        DeviceBrandKey.SYNOLOGY -> BrandVisualStyle(Color(0xFF475569), Color(0xFF1E293B), "SYN")
        DeviceBrandKey.APPLE -> BrandVisualStyle(Color(0xFF4B5563), Color(0xFF1F2937), "iOS")
        DeviceBrandKey.ESPRESSIF -> BrandVisualStyle(Color(0xFF7C3AED), Color(0xFF4C1D95), "IoT")
    }
}

@Composable
fun DeviceBrandBadge(
    vendorHint: String?,
    macAddress: String?,
    category: DeviceCategory,
    isThisPhone: Boolean = false,
    size: Dp = 44.dp
) {
    val brandKey = if (isThisPhone) null else DeviceBrandRegistry.resolveBrand(
        textHint = vendorHint,
        macAddress = macAddress
    )
    val categoryIcon: ImageVector = when {
        isThisPhone -> Icons.Rounded.Smartphone
        category == DeviceCategory.ROUTER -> Icons.Rounded.Router
        category == DeviceCategory.CAMERA -> Icons.Rounded.Videocam
        category == DeviceCategory.NVR_DVR -> Icons.Rounded.Dns
        category == DeviceCategory.NETWORK_DEVICE -> Icons.Rounded.Wifi
        else -> Icons.Rounded.Devices
    }

    if (brandKey != null) {
        val style = brandVisualStyle(brandKey)
        BrandLogoEmblem(
            style = style,
            overlayIcon = categoryIcon,
            contentDescription = brandKey.displayName,
            size = size
        )
    } else {
        val fallbackColor = when {
            isThisPhone -> MaterialTheme.colorScheme.primary
            category == DeviceCategory.ROUTER -> EmeraldOk
            category == DeviceCategory.CAMERA -> MaterialTheme.colorScheme.primary
            category == DeviceCategory.NVR_DVR -> AmberWarn
            category == DeviceCategory.NETWORK_DEVICE -> MaterialTheme.colorScheme.secondary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
                .background(fallbackColor.copy(alpha = 0.16f))
        ) {
            Icon(
                imageVector = categoryIcon,
                contentDescription = category.labelVi,
                tint = fallbackColor,
                modifier = Modifier.size(size * 0.54f)
            )
        }
    }
}

@Composable
fun WifiBrandBadge(
    ssid: String,
    bssid: String,
    vendorHint: String?,
    signalColor: Color,
    size: Dp = 42.dp
) {
    val brandKey = DeviceBrandRegistry.resolveBrand(
        textHint = vendorHint,
        macAddress = bssid,
        ssid = ssid
    )
    if (brandKey != null) {
        val style = brandVisualStyle(brandKey)
        BrandLogoEmblem(
            style = style,
            overlayIcon = Icons.Rounded.Wifi,
            contentDescription = brandKey.displayName,
            size = size
        )
    } else {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(11.dp))
                .background(signalColor.copy(alpha = 0.16f))
        ) {
            Icon(
                imageVector = Icons.Rounded.Wifi,
                contentDescription = ssid,
                tint = signalColor,
                modifier = Modifier.size(size * 0.54f)
            )
        }
    }
}

@Composable
private fun BrandLogoEmblem(
    style: BrandVisualStyle,
    overlayIcon: ImageVector,
    contentDescription: String,
    size: Dp
) {
    Box(modifier = Modifier.size(size)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(style.primaryColor, style.secondaryColor)
                    )
                )
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(12.dp)
                )
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val fontSize = when {
                    style.monogram.length >= 4 -> 10.sp
                    style.monogram.length == 3 -> 11.5.sp
                    else -> 13.5.sp
                }
                Text(
                    text = style.monogram,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = fontSize,
                    color = Color.White,
                    letterSpacing = (-0.3).sp
                )
            }
        }

        // Small corner category emblem so technician knows both brand AND device type at a glance
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 2.dp, y = 2.dp)
                .size(17.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, style.primaryColor.copy(alpha = 0.7f), CircleShape)
                .padding(2.dp)
        ) {
            Icon(
                imageVector = overlayIcon,
                contentDescription = contentDescription,
                tint = style.primaryColor,
                modifier = Modifier.size(11.dp)
            )
        }
    }
}
