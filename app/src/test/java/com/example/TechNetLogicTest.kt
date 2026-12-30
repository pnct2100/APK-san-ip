package com.example

import com.example.data.BatteryChemistry
import com.example.data.CableGaugeType
import com.example.data.DeviceBrandKey
import com.example.data.DeviceBrandRegistry
import com.example.data.DoriResolution
import com.example.data.DoriTier
import com.example.data.GitHubUpdateChecker
import com.example.data.HikActivationStatus
import com.example.data.HikvisionActivationEngine
import com.example.data.LanAnomalyDetector
import com.example.data.LanScannerEngine
import com.example.data.LensDoriCalculator
import com.example.data.OnvifQuickConfigEngine
import com.example.data.PingQualityEvaluator
import com.example.data.PingQualityLevel
import com.example.data.PowerSupplyType
import com.example.data.QrPayloadParser
import com.example.data.Rj45PinoutReference
import com.example.data.SensorFormat
import com.example.data.SpeedTestEngine
import com.example.data.SubnetCalculator
import com.example.data.TracerouteEngine
import com.example.data.UpsBatteryCalculator
import com.example.data.VoltageDropCalculator
import com.example.data.VoltageDropStatus
import com.example.data.WakeOnLan
import com.example.data.WebSecurityChecker
import com.example.model.CameraBrand
import com.example.model.DeviceCategory
import com.example.model.DiscoveredDevice
import com.example.model.QrContentType
import com.example.ui.StorageCalcState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
        assertTrue(GitHubUpdateChecker.isRemoteVersionNewer("v1.03", "1.02"))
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

    @Test
    fun subnetCalculator_computesCommonCidrsAndEdgeCases() {
        val c24 = SubnetCalculator.calculate("192.168.1.42", 24)
        assertNull(c24.error)
        assertEquals("192.168.1.0", c24.networkAddress)
        assertEquals("192.168.1.255", c24.broadcastAddress)
        assertEquals("255.255.255.0", c24.subnetMask)
        assertEquals("0.0.0.255", c24.wildcardMask)
        assertEquals("192.168.1.1", c24.firstUsableIp)
        assertEquals("192.168.1.254", c24.lastUsableIp)
        assertEquals(254L, c24.usableHosts)
        assertTrue(c24.ipScopeLabel.contains("Class C"))

        val c28 = SubnetCalculator.calculate("10.0.5.19", 28)
        assertNull(c28.error)
        assertEquals("10.0.5.16", c28.networkAddress)
        assertEquals("10.0.5.31", c28.broadcastAddress)
        assertEquals("255.255.255.240", c28.subnetMask)
        assertEquals("10.0.5.17", c28.firstUsableIp)
        assertEquals("10.0.5.30", c28.lastUsableIp)
        assertEquals(14L, c28.usableHosts)
        assertTrue(c28.ipScopeLabel.contains("Class A"))

        val c30 = SubnetCalculator.calculate("172.16.10.2", 30)
        assertEquals("172.16.10.0", c30.networkAddress)
        assertEquals("172.16.10.3", c30.broadcastAddress)
        assertEquals(2L, c30.usableHosts)
        assertTrue(c30.ipScopeLabel.contains("Class B"))

        val c31 = SubnetCalculator.calculate("10.1.1.0", 31)
        assertEquals(2L, c31.usableHosts)
        assertEquals("10.1.1.0", c31.firstUsableIp)
        assertEquals("10.1.1.1", c31.lastUsableIp)

        val c32 = SubnetCalculator.calculate("8.8.8.8", 32)
        assertEquals(1L, c32.usableHosts)
        assertEquals("8.8.8.8", c32.firstUsableIp)
        assertEquals("8.8.8.8", c32.lastUsableIp)
        assertTrue(c32.ipScopeLabel.contains("WAN"))

        val c0 = SubnetCalculator.calculate("192.0.2.1", 0)
        assertEquals("0.0.0.0", c0.subnetMask)
        assertEquals("255.255.255.255", c0.wildcardMask)
        assertEquals(4294967296L, c0.totalAddresses)

        assertTrue(SubnetCalculator.calculate("127.0.0.1", 8).ipScopeLabel.contains("Loopback"))
        assertTrue(SubnetCalculator.calculate("169.254.10.2", 16).ipScopeLabel.contains("APIPA"))
        assertTrue(SubnetCalculator.calculate("239.255.255.250", 32).ipScopeLabel.contains("Multicast"))

        assertNotNull(SubnetCalculator.calculate("999.168.1.1", 24).error)
        assertNotNull(SubnetCalculator.calculate("192.168.1", 24).error)
        assertNotNull(SubnetCalculator.calculate("", 24).error)
        assertNotNull(SubnetCalculator.calculate("192.168.1.abc", 24).error)
    }

    @Test
    fun wakeOnLan_parsesMacFormatsAndBuildsValid102ByteMagicPacket() {
        val expectedMac = byteArrayOf(0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(), 0x11, 0x22, 0x33)
        assertArrayEquals(expectedMac, WakeOnLan.parseMacBytes("aa:bb:cc:11:22:33"))
        assertArrayEquals(expectedMac, WakeOnLan.parseMacBytes("AA-BB-CC-11-22-33"))
        assertArrayEquals(expectedMac, WakeOnLan.parseMacBytes(" aabb.cc11.2233 "))

        assertNull(WakeOnLan.parseMacBytes("AA:BB:CC:11:22"))
        assertNull(WakeOnLan.parseMacBytes("GG:BB:CC:11:22:33"))
        assertNull(WakeOnLan.parseMacBytes(""))

        val packet = WakeOnLan.buildMagicPacket(expectedMac)
        assertEquals(102, packet.size)
        for (i in 0 until 6) {
            assertEquals(0xFF.toByte(), packet[i])
        }
        for (rep in 0 until 16) {
            val slice = packet.copyOfRange(6 + rep * 6, 12 + rep * 6)
            assertArrayEquals(expectedMac, slice)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun wakeOnLan_buildMagicPacketRejectsWrongMacLength() {
        WakeOnLan.buildMagicPacket(byteArrayOf(0x01, 0x02, 0x03))
    }

    @Test
    fun speedTestEngine_evaluatesAllCctvBandwidthTiers() {
        assertTrue(SpeedTestEngine.evaluateCctvBandwidth(80.0).startsWith("Rất tốt"))
        assertTrue(SpeedTestEngine.evaluateCctvBandwidth(25.0).startsWith("Tốt"))
        assertTrue(SpeedTestEngine.evaluateCctvBandwidth(10.0).startsWith("Khá"))
        assertTrue(SpeedTestEngine.evaluateCctvBandwidth(3.0).startsWith("Yếu"))
    }

    @Test
    fun tracerouteEngine_parsesHopReplyTargetAndTimeout() {
        val intermediate = TracerouteEngine.parsePingTtlOutput(
            output = "From 192.168.1.1 icmp_seq=1 Time to live exceeded",
            ttl = 1,
            targetIp = "8.8.8.8"
        )
        assertEquals(1, intermediate.ttl)
        assertEquals("192.168.1.1", intermediate.ip)
        assertFalse(intermediate.reachedTarget)

        val matchedFrom = TracerouteEngine.parsePingTtlOutput(
            output = "From 8.8.8.8 icmp_seq=1 Time to live exceeded",
            ttl = 9,
            targetIp = "8.8.8.8"
        )
        assertTrue(matchedFrom.reachedTarget)

        val reply = TracerouteEngine.parsePingTtlOutput(
            output = "64 bytes from dns.google (8.8.8.8): icmp_seq=1 ttl=118 time=18.4 ms",
            ttl = 10,
            targetIp = "8.8.8.8"
        )
        assertEquals("8.8.8.8", reply.ip)
        assertEquals(18L, reply.rttMs)
        assertTrue(reply.reachedTarget)

        val subMsReply = TracerouteEngine.parsePingTtlOutput(
            output = "64 bytes from 1.1.1.1: icmp_seq=1 ttl=57 time<1 ms",
            ttl = 5,
            targetIp = "1.1.1.1"
        )
        assertEquals("1.1.1.1", subMsReply.ip)
        assertEquals(1L, subMsReply.rttMs)
        assertTrue(subMsReply.reachedTarget)

        val timeout = TracerouteEngine.parsePingTtlOutput(
            output = "1 packets transmitted, 0 received, 100% packet loss",
            ttl = 3,
            targetIp = "8.8.8.8"
        )
        assertNull(timeout.ip)
        assertNull(timeout.rttMs)
        assertFalse(timeout.reachedTarget)
    }

    @Test
    fun rj45PinoutReference_definesEightPinsAndSwapsOrangeGreenBetweenAAndB() {
        assertEquals((1..8).toList(), Rj45PinoutReference.t568B.map { it.pin })
        assertEquals((1..8).toList(), Rj45PinoutReference.t568A.map { it.pin })

        assertEquals(Rj45PinoutReference.t568B[0].colorNameVi, Rj45PinoutReference.t568A[2].colorNameVi)
        assertEquals(Rj45PinoutReference.t568B[1].colorNameVi, Rj45PinoutReference.t568A[5].colorNameVi)
        assertEquals(Rj45PinoutReference.t568B[2].colorNameVi, Rj45PinoutReference.t568A[0].colorNameVi)
        assertEquals(Rj45PinoutReference.t568B[5].colorNameVi, Rj45PinoutReference.t568A[1].colorNameVi)

        // PoE Mode B pins (4, 5, 7, 8) stay identical across T-568A and T-568B
        for (idx in listOf(3, 4, 6, 7)) {
            assertEquals(Rj45PinoutReference.t568B[idx].colorNameVi, Rj45PinoutReference.t568A[idx].colorNameVi)
            assertTrue(Rj45PinoutReference.t568B[idx].poeNote.contains("PoE"))
        }
    }

    @Test
    fun githubUpdateChecker_validatesHttpsGithubUrlsTagSanitizationAndApkMagicBytes() {
        assertTrue(GitHubUpdateChecker.isAllowedApkDownloadUrl("https://github.com/pnct2100/APK-san-ip/releases/download/v1.04/LTP-TechNet-v1.04.apk"))
        assertTrue(GitHubUpdateChecker.isAllowedApkDownloadUrl("https://api.github.com/repos/pnct2100/APK-san-ip/releases/assets/123456"))
        assertTrue(GitHubUpdateChecker.isAllowedApkDownloadUrl("https://objects.githubusercontent.com/github-production-release-asset/12345"))
        assertTrue(GitHubUpdateChecker.isAllowedApkDownloadUrl("https://release-assets.githubusercontent.com/asset.apk"))

        assertFalse(GitHubUpdateChecker.isAllowedApkDownloadUrl("http://github.com/pnct2100/APK-san-ip/releases/download/v1.04/app.apk"))
        assertFalse(GitHubUpdateChecker.isAllowedApkDownloadUrl("https://github.com.evil.com/app.apk"))
        assertFalse(GitHubUpdateChecker.isAllowedApkDownloadUrl("https://evil.com/LTP-TechNet.apk"))
        assertFalse(GitHubUpdateChecker.isAllowedApkDownloadUrl("not-a-url"))

        assertEquals("v1.04", GitHubUpdateChecker.sanitizeVersionTag("v1.04"))
        assertEquals("v1.04_.._evil", GitHubUpdateChecker.sanitizeVersionTag("v1.04/../evil"))
        assertEquals("latest", GitHubUpdateChecker.sanitizeVersionTag("   "))

        assertTrue(GitHubUpdateChecker.isApkHeaderBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14)))
        assertFalse(GitHubUpdateChecker.isApkHeaderBytes("<!DOCTYPE html>".toByteArray()))
        assertFalse(GitHubUpdateChecker.isApkHeaderBytes(byteArrayOf(0x50, 0x4B)))

        assertEquals(
            "75:3A:EA:7C",
            GitHubUpdateChecker.shortFingerprint("75:3A:EA:7C:4F:79:AD:69")
        )
        assertEquals("Không rõ", GitHubUpdateChecker.shortFingerprint(null))
        val digestHex = GitHubUpdateChecker.sha256Hex("ltp-technet".toByteArray())
        assertTrue(digestHex.contains(":"))
        assertEquals(32, digestHex.split(':').size)
    }

    @Test
    fun onvifQuickConfig_handlesPosixTzSubnetMaskFreeIpAndSoapXml() {
        assertEquals("UTC-7", OnvifQuickConfigEngine.buildPosixTimeZone(420))
        assertEquals("UTC+5", OnvifQuickConfigEngine.buildPosixTimeZone(-300))
        assertEquals("UTC-5:30", OnvifQuickConfigEngine.buildPosixTimeZone(330))
        assertEquals("UTC0", OnvifQuickConfigEngine.buildPosixTimeZone(0))

        assertEquals(24, OnvifQuickConfigEngine.subnetMaskToPrefixLength("255.255.255.0"))
        assertEquals(28, OnvifQuickConfigEngine.subnetMaskToPrefixLength("255.255.255.240"))
        assertEquals(16, OnvifQuickConfigEngine.subnetMaskToPrefixLength("255.255.0.0"))
        assertEquals(32, OnvifQuickConfigEngine.subnetMaskToPrefixLength("255.255.255.255"))
        assertNull(OnvifQuickConfigEngine.subnetMaskToPrefixLength("255.0.255.0"))
        assertNull(OnvifQuickConfigEngine.subnetMaskToPrefixLength("invalid"))

        assertEquals(
            "192.168.1.103",
            OnvifQuickConfigEngine.suggestFreeIp("192.168.1", setOf("192.168.1.101", "192.168.1.102"))
        )

        assertEquals("a&amp;b&lt;c&gt;&quot;d&quot;&apos;", OnvifQuickConfigEngine.xmlEscape("a&b<c>\"d\"'"))

        val manualSoap = OnvifQuickConfigEngine.buildSetSystemTimeManualSoap(2026, 12, 27, 2, 21, 5, "UTC-7", false)
        assertTrue(manualSoap.contains("<tds:DateTimeType>Manual</tds:DateTimeType>"))
        assertTrue(manualSoap.contains("<tt:TZ>UTC-7</tt:TZ>"))
        assertTrue(manualSoap.contains("<tt:Year>2026</tt:Year>"))

        val ntpDnsSoap = OnvifQuickConfigEngine.buildSetNtpSoap("vn.pool.ntp.org")
        assertTrue(ntpDnsSoap.contains("<tt:DNSname>vn.pool.ntp.org</tt:DNSname>"))
        val ntpIpSoap = OnvifQuickConfigEngine.buildSetNtpSoap("129.6.15.28")
        assertTrue(ntpIpSoap.contains("<tt:IPv4Address>129.6.15.28</tt:IPv4Address>"))

        val staticSoap = OnvifQuickConfigEngine.buildSetIpv4Soap("eth0", false, "192.168.1.108", 24)
        assertTrue(staticSoap.contains("<tds:InterfaceToken>eth0</tds:InterfaceToken>"))
        assertTrue(staticSoap.contains("<tt:Address>192.168.1.108</tt:Address>"))
        assertTrue(staticSoap.contains("<tt:PrefixLength>24</tt:PrefixLength>"))
        assertTrue(staticSoap.contains("<tt:DHCP>false</tt:DHCP>"))

        val dhcpSoap = OnvifQuickConfigEngine.buildSetIpv4Soap("eth0", true, "192.168.1.108", 24)
        assertFalse(dhcpSoap.contains("<tt:Manual>"))
        assertTrue(dhcpSoap.contains("<tt:DHCP>true</tt:DHCP>"))

        val sampleNetXml = """
            <tds:GetNetworkInterfacesResponse>
              <tds:NetworkInterfaces token="eth0">
                <tt:Info><tt:HwAddress>aa:bb:cc:dd:ee:ff</tt:HwAddress></tt:Info>
                <tt:IPv4><tt:Config><tt:Manual><tt:Address>192.168.1.64</tt:Address><tt:PrefixLength>24</tt:PrefixLength></tt:Manual><tt:DHCP>false</tt:DHCP></tt:Config></tt:IPv4>
              </tds:NetworkInterfaces>
            </tds:GetNetworkInterfacesResponse>
        """.trimIndent()
        assertEquals("eth0", OnvifQuickConfigEngine.parseNetworkInterfaceToken(sampleNetXml))
        val ipv4Block = OnvifQuickConfigEngine.extractXmlBlock(sampleNetXml, "IPv4").orEmpty()
        assertEquals("192.168.1.64", OnvifQuickConfigEngine.parseXmlTagValue(ipv4Block, "Address"))
        assertEquals("24", OnvifQuickConfigEngine.parseXmlTagValue(ipv4Block, "PrefixLength"))
        assertEquals("false", OnvifQuickConfigEngine.parseXmlTagValue(ipv4Block, "DHCP"))

        val faultXml = "<s:Fault><s:Reason><s:Text xml:lang=\"en\">Not Authorized</s:Text></s:Reason></s:Fault>"
        assertEquals("Not Authorized", OnvifQuickConfigEngine.parseSoapFaultReason(faultXml))
    }

    @Test
    fun voltageDropCalculator_distinguishesStable12VFromLongRunDropAndPoeAdvantage() {
        val shortCopper = VoltageDropCalculator.calculate(
            supply = PowerSupplyType.DC_12V,
            cable = CableGaugeType.POWER_150,
            distanceMeters = 10.0,
            loadWatts = 10.0
        )
        assertEquals(VoltageDropStatus.GOOD, shortCopper.status)
        assertTrue(shortCopper.endVoltage > 11.5)

        val longCca12V = VoltageDropCalculator.calculate(
            supply = PowerSupplyType.DC_12V,
            cable = CableGaugeType.CAT5E_CCA,
            distanceMeters = 80.0,
            loadWatts = 12.0
        )
        assertEquals(VoltageDropStatus.CRITICAL, longCca12V.status)
        assertTrue(longCca12V.adviceVi.contains("CCA"))

        val longPoe48V = VoltageDropCalculator.calculate(
            supply = PowerSupplyType.POE_48V,
            cable = CableGaugeType.CAT6_CU,
            distanceMeters = 90.0,
            loadWatts = 12.0
        )
        assertEquals(VoltageDropStatus.GOOD, longPoe48V.status)
        assertTrue(longPoe48V.endVoltage > 44.0)
    }

    @Test
    fun upsBatteryCalculator_sizesDcAndAcBackupCorrectly() {
        val firePanelDc = UpsBatteryCalculator.calculate(
            totalWatts = 24.0,
            backupHours = 4.0,
            systemVoltage = 24,
            chemistry = BatteryChemistry.LEAD_ACID,
            useAcInverter = false
        )
        assertEquals(2, firePanelDc.batteryCount12V)
        assertEquals(7, firePanelDc.recommendedAh)

        val nvrAc = UpsBatteryCalculator.calculate(
            totalWatts = 80.0,
            backupHours = 6.0,
            systemVoltage = 12,
            chemistry = BatteryChemistry.LEAD_ACID,
            useAcInverter = true
        )
        assertEquals(1, nvrAc.batteryCount12V)
        assertTrue(nvrAc.recommendedAh >= 75)
        assertTrue(nvrAc.recommendedUpsVa >= 150)
    }

    @Test
    fun lensDoriCalculator_computesFovAndDoriTierDistances() {
        val result = LensDoriCalculator.calculate(
            sensor = SensorFormat.INCH_1_28,
            focalLengthMm = 2.8,
            resolution = DoriResolution.MP4,
            distanceMeters = 4.0
        )
        assertTrue(result.horizontalFovDeg in 80.0..95.0)
        assertEquals(DoriTier.IDENTIFY, result.tier)
        assertTrue(result.maxIdentifyM < result.maxRecognizeM)
        assertTrue(result.maxRecognizeM < result.maxObserveM)
        assertTrue(result.maxObserveM < result.maxDetectM)

        val farResult = LensDoriCalculator.calculate(
            sensor = SensorFormat.INCH_1_28,
            focalLengthMm = 2.8,
            resolution = DoriResolution.MP2,
            distanceMeters = 60.0
        )
        assertEquals(DoriTier.BELOW, farResult.tier)
    }

    @Test
    fun lanAnomalyDetector_flagsDuplicateMacApipaAndOutOfSubnet() {
        val devices = listOf(
            DiscoveredDevice(ip = "192.168.1.10", macAddress = "AA:BB:CC:11:22:33", category = DeviceCategory.CAMERA),
            DiscoveredDevice(ip = "192.168.1.11", macAddress = "aa:bb:cc:11:22:33", category = DeviceCategory.CAMERA),
            DiscoveredDevice(ip = "169.254.12.34", macAddress = "11:22:33:44:55:66", category = DeviceCategory.CAMERA),
            DiscoveredDevice(ip = "192.168.0.64", macAddress = "22:33:44:55:66:77", category = DeviceCategory.CAMERA)
        )
        val report = LanAnomalyDetector.analyze(devices, "192.168.1.50")
        assertTrue(report.hasIssues)
        assertEquals(listOf("192.168.1.10", "192.168.1.11"), report.duplicateMacGroups["AA:BB:CC:11:22:33"])
        assertEquals(listOf("169.254.12.34"), report.apipaIps)
        assertEquals(listOf("192.168.0.64"), report.outOfSubnetIps)
    }

    @Test
    fun pingQualityEvaluator_gradesIdleExcellentGoodAndPoorLinks() {
        assertEquals(
            PingQualityLevel.IDLE,
            PingQualityEvaluator.evaluate(null, null, 0, 0).level
        )
        assertEquals(
            PingQualityLevel.EXCELLENT,
            PingQualityEvaluator.evaluate(18L, 4L, 0, 10).level
        )
        assertEquals(
            PingQualityLevel.GOOD,
            PingQualityEvaluator.evaluate(60L, 20L, 2, 10).level
        )
        assertEquals(
            PingQualityLevel.POOR,
            PingQualityEvaluator.evaluate(120L, 45L, 8, 10).level
        )
    }

    @Test
    fun speedTestEngine_includesUploadGuidanceWhenProvided() {
        val goodBoth = SpeedTestEngine.evaluateCctvBandwidth(60.0, 20.0)
        assertTrue(goodBoth.contains("Rất tốt"))
        assertTrue(goodBoth.contains("Upload 20.0 Mbps"))

        val lowUpload = SpeedTestEngine.evaluateCctvBandwidth(25.0, 2.5)
        assertTrue(lowUpload.contains("hơi thấp"))
    }

    @Test
    fun webSecurityChecker_normalizesUrlsExtractsCnComputesDaysAndScoresHeaders() {
        assertEquals("https://google.com", WebSecurityChecker.normalizeHttpsUrl("google.com"))
        assertEquals("https://cam.example.vn/login", WebSecurityChecker.normalizeHttpsUrl("http://cam.example.vn/login"))
        assertNull(WebSecurityChecker.normalizeHttpsUrl("not a domain"))
        assertNull(WebSecurityChecker.normalizeHttpsUrl("localhost"))

        assertEquals(
            "*.google.com",
            WebSecurityChecker.extractCommonName("O=Google Trust Services,CN=*.google.com,C=US")
        )

        val now = 1_700_000_000_000L
        assertEquals(10L, WebSecurityChecker.computeDaysRemaining(now + 10L * 86_400_000L + 1000L, now))
        assertEquals(-5L, WebSecurityChecker.computeDaysRemaining(now - 5L * 86_400_000L, now))

        val headers = WebSecurityChecker.inspectSecurityHeaders { name ->
            when (name) {
                "Strict-Transport-Security" -> "max-age=31536000"
                "X-Content-Type-Options" -> "nosniff"
                else -> null
            }
        }
        assertEquals(4, headers.size)
        assertEquals(2, headers.count { it.isPresent })
    }

    @Test
    fun hikvisionActivation_validatesPasswordPolicyAndGeneratesStrongPasswords() {
        assertFalse(HikvisionActivationEngine.validateHikPassword("1234567").isValid)
        assertFalse(HikvisionActivationEngine.validateHikPassword("Abc12345678901234").isValid)
        assertFalse(HikvisionActivationEngine.validateHikPassword("admin12345").isValid)
        assertFalse(HikvisionActivationEngine.validateHikPassword("12345678").isValid)
        assertFalse(HikvisionActivationEngine.validateHikPassword("Abc 1234").isValid)

        val valid2Class = HikvisionActivationEngine.validateHikPassword("Abcdef12")
        assertTrue(valid2Class.isValid)
        assertFalse(valid2Class.isStrong)

        val strong = HikvisionActivationEngine.validateHikPassword("Ltp@2026Ab")
        assertTrue(strong.isValid)
        assertTrue(strong.isStrong)

        repeat(5) {
            val generated = HikvisionActivationEngine.generateStrongPassword()
            assertTrue("Generated password failed validation: $generated", HikvisionActivationEngine.validateHikPassword(generated).isValid)
            assertTrue(generated.length in 8..16)
        }
    }

    @Test
    fun hikvisionActivation_parsesSadpXmlActivateStatusIsapiAndCryptoHelpers() {
        assertEquals(
            HikActivationStatus.INACTIVE,
            HikvisionActivationEngine.parseActivateStatusXml("<ActivateStatus><Activated>false</Activated></ActivateStatus>")
        )
        assertEquals(
            HikActivationStatus.ACTIVE,
            HikvisionActivationEngine.parseActivateStatusXml("<ActivateStatus><Activated>true</Activated></ActivateStatus>")
        )
        assertEquals(
            HikActivationStatus.UNKNOWN,
            HikvisionActivationEngine.parseActivateStatusXml("<Invalid/>")
        )

        val sadpXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <ProbeMatch>
              <DeviceDescription>DS-2CD1023G0E-I</DeviceDescription>
              <DeviceSN>DS-2CD1023G0E-I20260101AAWR123456789</DeviceSN>
              <MAC>44-19-b6-11-22-33</MAC>
              <IPv4Address>192.168.1.64</IPv4Address>
              <IPv4SubnetMask>255.255.255.0</IPv4SubnetMask>
              <IPv4Gateway>192.168.1.1</IPv4Gateway>
              <HttpPort>80</HttpPort>
              <DHCP>false</DHCP>
              <SoftwareVersion>V5.7.12</SoftwareVersion>
              <Activated>false</Activated>
            </ProbeMatch>
        """.trimIndent()
        val dev = HikvisionActivationEngine.parseSadpProbeMatchXml(sadpXml)
        assertNotNull(dev)
        assertEquals("192.168.1.64", dev!!.ip)
        assertEquals(80, dev.port)
        assertEquals("44-19-B6-11-22-33", dev.mac)
        assertEquals("DS-2CD1023G0E-I", dev.deviceDescription)
        assertFalse(dev.isActivated)
        assertEquals("V5.7.12", dev.softwareVersion)

        assertTrue(HikvisionActivationEngine.parseIsapiResponseStatus("<ResponseStatus><statusCode>1</statusCode><statusString>OK</statusString></ResponseStatus>"))
        assertTrue(HikvisionActivationEngine.parseIsapiResponseStatus("<ResponseStatus><statusValue>0</statusValue></ResponseStatus>"))
        assertFalse(HikvisionActivationEngine.parseIsapiResponseStatus("<ResponseStatus><statusCode>4</statusCode><statusString>Invalid Operation</statusString></ResponseStatus>"))

        val sample = byteArrayOf(0x00, 0x01, 0x02, 0x03)
        assertArrayEquals(byteArrayOf(0x01, 0x02, 0x03), HikvisionActivationEngine.stripToExactLength(sample, 3))
        assertArrayEquals(byteArrayOf(0x00, 0x00, 0x01, 0x02, 0x03), HikvisionActivationEngine.stripToExactLength(byteArrayOf(0x01, 0x02, 0x03), 5))
        assertEquals(16, HikvisionActivationEngine.zeroPad16("hello".toByteArray()).size)
        assertArrayEquals(sample, HikvisionActivationEngine.decodeHex(HikvisionActivationEngine.encodeHex(sample)))

        val rawBytes = "LTP-Hikvision-Activate-Test-2026".toByteArray(Charsets.UTF_8)
        assertArrayEquals(rawBytes, HikvisionActivationEngine.base64Decode(HikvisionActivationEngine.base64Encode(rawBytes)))
    }
}
