package com.example

import com.example.data.LanScannerEngine
import com.example.data.QrPayloadParser
import com.example.model.CameraBrand
import com.example.model.QrContentType
import com.example.ui.StorageCalcState
import org.junit.Assert.assertEquals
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
}
