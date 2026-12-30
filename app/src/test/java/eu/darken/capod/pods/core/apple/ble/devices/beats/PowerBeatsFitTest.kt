package eu.darken.capod.pods.core.apple.ble.devices.beats

import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.ble.devices.DualApplePods
import eu.darken.capod.pods.core.apple.ble.devices.BaseBlePodsTest
import eu.darken.capod.pods.core.apple.ble.devices.HasAppleColor
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class PowerBeatsFitTest : BaseBlePodsTest() {

    @Test
    fun `test basics`() = runTest {
        create<PowerBeatsFit>("07 19 01 2F 20 2B 9A 8F 01 DD A4 9B 9B 23 52 60 5A 8C 32 1C A5 C2 81 51 82 AF C8") {
            pubPrefix shouldBe 0x01.toUByte()
            pubDeviceModel shouldBe 0x2F20.toUShort()
            pubStatus shouldBe 0x2B.toUByte()
            pubPodsBattery shouldBe 0x9A.toUByte()
            pubFlags shouldBe 0x8.toUShort()
            pubCaseBattery shouldBe 0xF.toUShort()
            pubCaseLidState shouldBe 0x01.toUByte()
            pubDeviceColor shouldBe 0xDD.toUByte()
            pubSuffix shouldBe 0xA4.toUByte()

            isLeftPodMicrophone shouldBe true
            isRightPodMicrophone shouldBe false

            isLeftPodInEar shouldBe true
            isRightPodInEar shouldBe true

            batteryLeftPodPercent shouldBe 1.0f
            batteryRightPodPercent shouldBe 0.9f

            isCaseCharging shouldBe false
            isRightPodCharging shouldBe false
            isLeftPodCharging shouldBe false
            batteryCasePercent shouldBe null
            caseLidState shouldBe DualApplePods.LidState.NOT_IN_CASE
            podStyle.identifier shouldBe HasAppleColor.DeviceColor.UNKNOWN.name

            model shouldBe PodModel.POWERBEATS_FIT
        }
    }
}
