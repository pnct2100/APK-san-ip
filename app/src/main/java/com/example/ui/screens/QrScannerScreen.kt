package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.ParsedQrResult
import com.example.model.QrContentType
import com.example.ui.components.PermissionBannerCard
import com.example.ui.components.copyToClipboard
import com.example.ui.components.openUrlInBrowser
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

@Composable
fun QrScannerScreen(
    lastQrResult: ParsedQrResult?,
    onQrDetected: (String) -> Unit,
    onClearResult: () -> Unit,
    onUseIpInRtsp: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    BackHandler(onBack = onBack)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var torchEnabled by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var hasActiveResult by remember { mutableStateOf(lastQrResult != null) }
    hasActiveResult = lastQrResult != null

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Top Header Bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("qr_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Quay lại",
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column {
                    Text("Quét QR WiFi & Thiết bị", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Quét tem Serial/UID camera, đầu ghi hoặc QR WiFi",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (hasCameraPermission) {
                IconButton(
                    onClick = {
                        val next = !torchEnabled
                        runCatching {
                            cameraRef?.cameraControl?.enableTorch(next)
                            torchEnabled = next
                        }
                    },
                    modifier = Modifier.testTag("qr_torch_button")
                ) {
                    Icon(
                        imageVector = if (torchEnabled) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                        contentDescription = "Bật tắt đèn flash",
                        tint = if (torchEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        if (!hasCameraPermission) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                PermissionBannerCard(
                    title = "Cần quyền Camera để quét mã",
                    description = "Dùng camera sau để quét mã QR mật khẩu WiFi hoặc mã Serial/UID dán dưới đáy camera và đầu ghi.",
                    buttonLabel = "Cấp quyền",
                    testTag = "grant_camera_permission_button",
                    onRequestPermission = {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
                val barcodeScanner = remember { BarcodeScanning.getClient() }
                var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }

                DisposableEffect(Unit) {
                    onDispose {
                        runCatching { cameraProviderRef?.unbindAll() }
                        runCatching { analysisExecutor.shutdownNow() }
                        runCatching { barcodeScanner.close() }
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx)
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                        cameraProviderFuture.addListener({
                            val cameraProvider = runCatching { cameraProviderFuture.get() }.getOrNull()
                                ?: return@addListener
                            cameraProviderRef = cameraProvider
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }

                            @Suppress("DEPRECATION")
                            val analysis = ImageAnalysis.Builder()
                                .setTargetResolution(Size(1280, 720))
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()

                            analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                                val mediaImage = imageProxy.image
                                if (mediaImage != null && !hasActiveResult) {
                                    val inputImage = InputImage.fromMediaImage(
                                        mediaImage,
                                        imageProxy.imageInfo.rotationDegrees
                                    )
                                    barcodeScanner.process(inputImage)
                                        .addOnSuccessListener { barcodes ->
                                            val firstRaw = barcodes.firstOrNull()?.rawValue
                                            if (!firstRaw.isNullOrBlank() && !hasActiveResult) {
                                                onQrDetected(firstRaw)
                                            }
                                        }
                                        .addOnCompleteListener {
                                            imageProxy.close()
                                        }
                                } else {
                                    imageProxy.close()
                                }
                            }

                            runCatching {
                                cameraProvider.unbindAll()
                                cameraRef = cameraProvider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    analysis
                                )
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                        previewView
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Viewfinder Reticle Overlay
                val reticleColor = MaterialTheme.colorScheme.primary
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val boxSize = size.minDimension * 0.62f
                    val left = (size.width - boxSize) / 2f
                    val top = (size.height - boxSize) / 2f
                    val corner = 28.dp.toPx()
                    val stroke = 4.dp.toPx()

                    // Dim surround
                    drawRect(Color(0x55000000))
                    // Corner brackets
                    // Top-left
                    drawLine(reticleColor, Offset(left, top), Offset(left + corner, top), stroke)
                    drawLine(reticleColor, Offset(left, top), Offset(left, top + corner), stroke)
                    // Top-right
                    drawLine(reticleColor, Offset(left + boxSize - corner, top), Offset(left + boxSize, top), stroke)
                    drawLine(reticleColor, Offset(left + boxSize, top), Offset(left + boxSize, top + corner), stroke)
                    // Bottom-left
                    drawLine(reticleColor, Offset(left, top + boxSize), Offset(left + corner, top + boxSize), stroke)
                    drawLine(reticleColor, Offset(left, top + boxSize - corner), Offset(left, top + boxSize), stroke)
                    // Bottom-right
                    drawLine(reticleColor, Offset(left + boxSize - corner, top + boxSize), Offset(left + boxSize, top + boxSize), stroke)
                    drawLine(reticleColor, Offset(left + boxSize, top + boxSize - corner), Offset(left + boxSize, top + boxSize), stroke)
                }

                if (lastQrResult == null) {
                    Surface(
                        color = Color(0xCC07111E),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 24.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCodeScanner,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Đưa mã QR / Barcode vào khung ngắm",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Parsed Result Panel
            lastQrResult?.let { res ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = EmeraldOk.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = res.type.labelVi,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldOk,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            OutlinedButton(onClick = onClearResult) {
                                Text("Quét lại")
                            }
                        }

                        if (res.type == QrContentType.WIFI) {
                            Text("SSID: ${res.wifiSsid ?: "--"}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Mật khẩu: ${res.wifiPassword ?: "(Không có)"} • Bảo mật: ${res.wifiEncryption ?: "WPA"}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.primary
                            )
                            res.wifiPassword?.let { pass ->
                                Button(
                                    onClick = { copyToClipboard(context, "Mật khẩu WiFi", pass) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sao chép mật khẩu WiFi")
                                }
                            }
                        } else {
                            res.extractedSerial?.let { sn ->
                                Text(
                                    "Serial / UID: $sn",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            res.extractedVerificationCode?.let { vc ->
                                Text(
                                    "Mã xác thực: $vc",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily)
                                )
                            }
                            Text(
                                text = res.rawValue,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        copyToClipboard(
                                            context,
                                            "QR",
                                            res.extractedSerial ?: res.rawValue
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sao chép")
                                }

                                res.extractedIp?.let { ip ->
                                    Button(
                                        onClick = { onUseIpInRtsp(ip) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Dùng IP $ip")
                                    }
                                }

                                if (res.type == QrContentType.URL && res.rawValue.startsWith("http", true)) {
                                    Button(
                                        onClick = { openUrlInBrowser(context, res.rawValue) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Mở link")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
