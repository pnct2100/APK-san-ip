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
import androidx.test.core.app.ApplicationProvider
import com.example.data.NetworkMonitorEngine
import com.example.data.SpeedTestState
import com.example.data.WakeOnLan
import com.example.ui.TechNetViewModel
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
    composeTestRule.onNodeWithTag("run_speed_test_button").assertIsDisplayed()
    composeTestRule.onNode(verticalList).performScrollToNode(hasTestTag("run_traceroute_button"))
    composeTestRule.onNodeWithTag("run_traceroute_button").assertIsDisplayed()
    composeTestRule.onNode(verticalList).performScrollToNode(hasTestTag("send_wol_button"))
    composeTestRule.onNodeWithTag("send_wol_button").assertIsDisplayed()
  }
}
