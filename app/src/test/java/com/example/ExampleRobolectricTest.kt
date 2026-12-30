package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.test.core.app.ApplicationProvider
import com.example.data.HikActivationState
import com.example.data.HikvisionActivationEngine
import com.example.data.NetworkMonitorEngine
import com.example.data.OnvifQuickConfigEngine
import com.example.data.QuickConfigState
import com.example.data.SpeedTestState
import com.example.data.WakeOnLan
import com.example.model.ActiveNetworkInfo
import com.example.ui.TechNetViewModel
import com.example.ui.screens.HikvisionActivationTab
import com.example.ui.screens.QuickConfigTab
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SpeedAndTracerouteTab
import com.example.ui.screens.SubnetAndCableTab
import com.example.ui.theme.TechNetTheme
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `app name matches LTP TechNet`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("LTP TechNet", appName)
  }

  @Test
  fun `viewModel validates rtsp channel bounds and subnet prefix`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val vm = TechNetViewModel(app)

    vm.updateRtspFields(channel = 0)
    assertEquals(1, vm.cctvConfig.value.channel)

    vm.updateRtspFields(channel = 99)
    assertEquals(64, vm.cctvConfig.value.channel)

    vm.updateSubnetPrefix("bad.ip")
    vm.startLanScan()
    assertTrue(vm.scanStatus.value.startsWith("Dải IP không hợp lệ"))

    vm.updateWolBroadcast("10.10.10.255")
    assertEquals("10.10.10.255", vm.wolBroadcastInput.value)

    val lanReport = vm.buildLanDevicesReportText()
    assertTrue(lanReport.contains("DANH SÁCH THIẾT BỊ LAN"))

    val handoverReport = vm.buildHandoverReportText()
    assertTrue(handoverReport.contains("BIÊN BẢN KIỂM TRA & BÀN GIAO"))
  }

  @Test
  fun `network engines reject invalid rtsp ports and invalid wol mac or broadcast`() = runTest {
    val monitor = NetworkMonitorEngine()
    val badPortLow = monitor.probeRtsp("192.168.1.64", 0, "rtsp://192.168.1.64:0/stream")
    assertFalse(badPortLow.isReachable)
    assertTrue(badPortLow.messageVi.contains("65535"))

    val badPortHigh = monitor.probeRtsp("192.168.1.64", 70000, "rtsp://192.168.1.64:70000/stream")
    assertFalse(badPortHigh.isReachable)

    val badMac = WakeOnLan.send("invalid-mac", "192.168.1.255")
    assertFalse(badMac.success)
    assertTrue(badMac.message.contains("MAC"))

    val badBcast = WakeOnLan.send("AA:BB:CC:DD:EE:FF", "999.1.1.1")
    assertFalse(badBcast.success)
    assertTrue(badBcast.message.contains("Broadcast"))
  }

  @Test
  fun `subnetAndCableTab updates cidr preset and switches rj45 standard`() {
    composeTestRule.setContent {
      TechNetTheme(darkTheme = true) {
        SubnetAndCableTab(defaultIp = "192.168.1.1")
      }
    }

    composeTestRule.onNodeWithTag("subnet_preset_28").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Prefix CIDR: /28 (14 thiết bị khả dụng)").assertIsDisplayed()

    val verticalList = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
    composeTestRule.onNode(verticalList).performScrollToNode(hasTestTag("rj45_chip_a"))
    composeTestRule.onNodeWithTag("rj45_chip_a").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("rj45_chip_a").assertIsDisplayed()
  }

  @Test
  fun `speedAndTracerouteTab renders primary controls`() {
    composeTestRule.setContent {
      TechNetTheme(darkTheme = true) {
        SpeedAndTracerouteTab(
          speedTestState = SpeedTestState(),
          tracerouteTarget = "8.8.8.8",
          tracerouteHops = emptyList(),
          isTracingRoute = false,
          wolMacInput = "",
          wolBroadcastInput = "192.168.1.255",
          wolResult = null,
          onToggleSpeedTest = {},
          onTracerouteTargetChange = {},
          onToggleTraceroute = {},
          onWolMacChange = {},
          onWolBroadcastChange = {},
          onSendWol = {}
        )
      }
    }

    val verticalList = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
    composeTestRule.onNodeWithTag("fastnet_speed_gauge").assertIsDisplayed()
    composeTestRule.onNode(verticalList).performScrollToNode(hasTestTag("speed_test_upload_tile"))
    composeTestRule.onNodeWithTag("speed_test_upload_tile").assertIsDisplayed()
    composeTestRule.onNode(verticalList).performScrollToNode(hasTestTag("run_speed_test_button"))
    composeTestRule.onNodeWithTag("run_speed_test_button").assertIsDisplayed()
    composeTestRule.onNode(verticalList).performScrollToNode(hasTestTag("run_traceroute_button"))
    composeTestRule.onNodeWithTag("run_traceroute_button").assertIsDisplayed()
    composeTestRule.onNode(verticalList).performScrollToNode(hasTestTag("send_wol_button"))
    composeTestRule.onNodeWithTag("send_wol_button").assertIsDisplayed()
  }

  @Test
  fun `settingsScreen renders ltp brand card github updater and dark mode switch`() {
    composeTestRule.setContent {
      TechNetTheme(darkTheme = true) {
        SettingsScreen(
          isDarkTheme = true,
          githubRepo = "pnct2100/APK-san-ip",
          onToggleTheme = {}
        )
      }
    }

    val verticalList = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
    composeTestRule.onNodeWithTag("ltp_brand_banner_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("github_update_card").assertIsDisplayed()
    composeTestRule.onNode(verticalList).performScrollToNode(hasTestTag("installed_cert_fingerprint_chip"))
    composeTestRule.onNodeWithTag("installed_cert_fingerprint_chip").assertIsDisplayed()
    composeTestRule.onNode(verticalList).performScrollToNode(hasTestTag("auto_download_update_switch"))
    composeTestRule.onNodeWithTag("auto_download_update_switch").assertIsDisplayed()
    composeTestRule.onNode(verticalList).performScrollToNode(hasTestTag("settings_dark_mode_switch"))
    composeTestRule.onNodeWithTag("settings_dark_mode_switch").assertIsDisplayed()
  }

  @Test
  fun `onvifQuickConfigEngine rejects invalid ip port and subnet mask`() = runTest {
    val engine = OnvifQuickConfigEngine()
    val badIp = engine.fetchDeviceSnapshot("999.1.1.1", 80, "", "admin", "")
    assertFalse(badIp.success)
    assertTrue(badIp.message.contains("IP"))

    val badPort = engine.syncSystemTime("192.168.1.64", 70000, "", "admin", "", false, "")
    assertFalse(badPort.success)
    assertTrue(badPort.message.contains("65535"))

    val badMask = engine.applyNetworkConfig(
      ip = "192.168.1.64",
      port = 80,
      overrideUrl = "",
      username = "admin",
      password = "",
      interfaceToken = "eth0",
      useDhcp = false,
      staticIp = "192.168.1.108",
      subnetMask = "255.0.255.0",
      gatewayIp = "192.168.1.1",
      dnsIp = "8.8.8.8"
    )
    assertFalse(badMask.success)
    assertTrue(badMask.message.contains("Subnet Mask"))
  }

  @Test
  fun `quickConfigTab switches between manual and ntp time modes and renders ip button`() {
    composeTestRule.setContent {
      TechNetTheme(darkTheme = true) {
        var state by remember { mutableStateOf(QuickConfigState()) }
        QuickConfigTab(
          state = state,
          networkInfo = ActiveNetworkInfo(subnetPrefix = "192.168.1", gatewayIp = "192.168.1.1"),
          discoveredDevices = emptyList(),
          onUpdateState = { transform -> state = transform(state) },
          onSelectDevice = {},
          onFetchInfo = {},
          onSyncTime = {},
          onApplyNetworkConfig = {},
          onFillCurrentNetwork = {},
          onSuggestFreeIp = {},
          onRebootDevice = {}
        )
      }
    }

    val verticalList = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
    composeTestRule.onNode(verticalList).performScrollToNode(hasTestTag("quick_fetch_info_button"))
    composeTestRule.onNodeWithTag("quick_fetch_info_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNode(verticalList).performScrollToNode(hasTestTag("time_mode_ntp_chip"))
    composeTestRule.onNodeWithTag("time_mode_ntp_chip").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNode(verticalList).performScrollToNode(hasTestTag("quick_ntp_input"))
    composeTestRule.onNodeWithTag("quick_ntp_input").performScrollTo().assertIsDisplayed()
    composeTestRule.onNode(verticalList).performScrollToNode(hasTestTag("quick_apply_ip_button"))
    composeTestRule.onNodeWithTag("quick_apply_ip_button").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `hikvisionActivationTab generates strong password and enables activate button`() {
    composeTestRule.setContent {
      TechNetTheme(darkTheme = true) {
        var state by remember { mutableStateOf(HikActivationState()) }
        HikvisionActivationTab(
          state = state,
          onUpdateState = { transform -> state = transform(state) },
          onScanSadp = {},
          onSelectSadpDevice = {},
          onCheckStatus = {},
          onGenerateStrongPassword = {
            val pw = HikvisionActivationEngine.generateStrongPassword()
            state = state.copy(newPassword = pw, confirmPassword = pw)
          },
          onActivateDevice = {},
          onOpenQuickConfig = {}
        )
      }
    }

    val verticalList = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
    composeTestRule.onNodeWithTag("hik_scan_sadp_button").assertIsDisplayed()
    composeTestRule.onNode(verticalList).performScrollToNode(hasTestTag("hik_check_status_button"))
    composeTestRule.onNodeWithTag("hik_check_status_button").assertIsDisplayed()
    composeTestRule.onNode(verticalList).performScrollToNode(hasTestTag("hik_generate_password_button"))
    composeTestRule.onNodeWithTag("hik_generate_password_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNode(verticalList).performScrollToNode(hasTestTag("hik_activate_button"))
    composeTestRule.onNodeWithTag("hik_activate_button").assertIsDisplayed()
  }

  @Test
  fun `hikvisionActivationEngine rejects invalid ip port and weak password`() = runTest {
    val engine = HikvisionActivationEngine()
    val badIp = engine.checkActivationStatus("999.1.1.1", 80)
    assertFalse(badIp.success)
    assertTrue(badIp.message.contains("IP"))

    val badPort = engine.checkActivationStatus("192.168.1.64", 70000)
    assertFalse(badPort.success)
    assertTrue(badPort.message.contains("65535"))

    val weakPw = engine.activateDevice("192.168.1.64", 80, "admin123")
    assertFalse(weakPw.success)
    assertTrue(weakPw.message.contains("Hikvision"))
  }
}
