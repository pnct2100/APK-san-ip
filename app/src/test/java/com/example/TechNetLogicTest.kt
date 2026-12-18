package com.example

import com.example.data.DeviceBrandKey
import com.example.data.DeviceBrandRegistry
import com.example.data.GitHubUpdateChecker
import com.example.data.LanScannerEngine
import com.example.data.QrPayloadParser
import com.example.model.CameraBrand
import com.example.model.QrContentType
import com.example.ui.StorageCalcState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TechNetLogicTest {

    @Test
    fun parseWifiQrCode_extractsSsidPasswordAndType() {
        val parsed = QrPayloadParser.parse("WIFI:S:KhachHang_5G;T:WPA;P:matkhau123;;")
        assertEquals(QrContentType.WIFI, parsed.type)
        assertEquals("KhachHang_5G", parsed.wifiSsid)
        assertEquals("matkhau123", parsed.wifiPassword)
        assertEquals("WPA", parsed.wifiEncryption)
    }

    @Test
    fun parseCameraSticker_extractsSerialAndVerificationCode() {
        val parsed = QrPayloadParser.parse("Hikvision SN:DS2CD1023G0E123456 VC:ABCDEF")
        assertEquals(QrContentType.CAMERA_DEVICE, parsed.type)
        assertEquals("DS2CD1023G0E123456", parsed.extractedSerial)
        assertEquals("ABCDEF", parsed.extractedVerificationCode)
    }

    @Test
    fun buildRtspUrl_generatesExpectedHikvisionAndDahuaPaths() {
        val hik = CameraBrand.HIKVISION.buildRtspUrl("192.168.1.64", 554, "admin", "12345", 2, false)
        assertEquals("rtsp://admin:12345@192.168.1.64:554/Streaming/Channels/201", hik)

        val dahua = CameraBrand.DAHUA.buildRtspUrl("192.168.1.108", 554, "admin", "abc", 1, true)
        assertEquals("rtsp://admin:abc@192.168.1.108:554/cam/realmonitor?channel=1&subtype=1", dahua)
    }

    @Test
    fun frequencyToChannel_maps24And5GhzCorrectly() {
        assertEquals(1, LanScannerEngine.frequencyToChannel(2412))
        assertEquals(6, LanScannerEngine.frequencyToChannel(2437))
        assertEquals(11, LanScannerEngine.frequencyToChannel(2462))
        assertEquals(36, LanScannerEngine.frequencyToChannel(5180))
        assertEquals(149, LanScannerEngine.frequencyToChannel(5745))
    }

    @Test
    fun storageCalculator_recommendsValidHddAndPsu() {
        val state = StorageCalcState(cameraCount = 4, recordingDays = 15)
        assertTrue(state.totalTerabytes > 0.0)
        assertTrue(state.recommendedHddTb >= 1)
        assertTrue(state.recommendedPsuWatts >= 32)
    }

    @Test
    fun normalizeSubnetPrefix_handlesTrailingDotsCidrAndInvalidInput() {
        assertEquals("192.168.1", LanScannerEngine.normalizeSubnetPrefix("192.168.1"))
        assertEquals("192.168.1", LanScannerEngine.normalizeSubnetPrefix("192.168.1."))
        assertEquals("192.168.100", LanScannerEngine.normalizeSubnetPrefix("192.168.100.0/24"))
        assertEquals("10.0.5", LanScannerEngine.normalizeSubnetPrefix(" 10.0.5.42 "))
        assertNull(LanScannerEngine.normalizeSubnetPrefix("192.168"))
        assertNull(LanScannerEngine.normalizeSubnetPrefix("192.168.999"))
        assertNull(LanScannerEngine.normalizeSubnetPrefix("abc.def.ghi"))
    }

    @Test
    fun githubUpdateChecker_normalizesSlugAndComparesVersions() {
        assertEquals("user/TechNet", GitHubUpdateChecker.normalizeRepoSlug("user/TechNet"))
        assertEquals("user/TechNet", GitHubUpdateChecker.normalizeRepoSlug("https://github.com/user/TechNet.git"))
        assertEquals("user/TechNet", GitHubUpdateChecker.normalizeRepoSlug("https://github.com/user/TechNet/releases"))
        assertNull(GitHubUpdateChecker.normalizeRepoSlug("only-owner"))

        assertTrue(GitHubUpdateChecker.isRemoteVersionNewer("v3.1", "3.0"))
        assertTrue(GitHubUpdateChecker.isRemoteVersionNewer("4.0.0", "3.0"))
        assertFalse(GitHubUpdateChecker.isRemoteVersionNewer("v3.0", "3.0"))
        assertFalse(GitHubUpdateChecker.isRemoteVersionNewer("v2.5", "3.0"))
    }

    @Test
    fun deviceBrandRegistry_identifiesCameraAndWifiVendorsByTextAndMac() {
        assertEquals(DeviceBrandKey.DAHUA, DeviceBrandRegistry.resolveBrand(textHint = "<title>WEB SERVICE</title>"))
        assertEquals(DeviceBrandKey.HIKVISION, DeviceBrandRegistry.resolveBrand(macAddress = "44:19:b6:11:22:33"))
        assertEquals(DeviceBrandKey.TPLINK, DeviceBrandRegistry.resolveBrand(macAddress = "50:c7:bf:aa:bb:cc"))
        assertEquals(DeviceBrandKey.VIETTEL, DeviceBrandRegistry.resolveBrand(ssid = "Viettel_5G_PhongKhach"))
        assertEquals(DeviceBrandKey.RUIJIE, DeviceBrandRegistry.resolveBrand(macAddress = "58:69:6c:01:02:03"))
    }
}
