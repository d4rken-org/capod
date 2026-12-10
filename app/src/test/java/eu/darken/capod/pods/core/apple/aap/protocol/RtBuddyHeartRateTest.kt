package eu.darken.capod.pods.core.apple.aap.protocol

import eu.darken.capod.pods.core.apple.PodModel
import eu.darken.capod.pods.core.apple.aap.protocol.RtBuddyHeartRate.Proto
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import testhelpers.BaseTest

class RtBuddyHeartRateTest : BaseTest() {

    private fun hex(bytes: ByteArray) = bytes.joinToString(" ") { "%02X".format(it) }

    /** Payload as CAPod's engine sees it: the AAP message minus its 6-byte header. */
    private fun frame(body: ByteArray): ByteArray =
        byteArrayOf(0x00, 0x00, 0x10, 0x00, (body.size and 0xFF).toByte(), (body.size ushr 8).toByte()) + body

    private fun directoryRecord(serviceId: Int, name: String) =
        Proto.varintField(1, serviceId) + Proto.bytesField(2, "xx${name}yy".encodeToByteArray())

    private val validSample = ByteArray(18).also {
        it[1] = 72
        it[15] = 0x20
    }

    private fun sampleFrame(serviceId: Int, logType: Int = 1, payloadField: ByteArray = validSample, field: Int = 8) =
        frame(
            Proto.varintField(1, 42) +
                    Proto.varintField(2, logType) +
                    Proto.bytesField(field, Proto.varintField(1, serviceId) + Proto.bytesField(3, payloadField))
        )

    @Test
    fun `start frame matches the LibrePods wire format`() {
        hex(RtBuddyHeartRate.encodeStreamControl(serviceId = 19, sequence = 9059, start = true)) shouldBe
                "04 00 04 00 17 00 00 00 10 00 10 00 08 E3 46 42 0B 08 13 10 02 1A 05 01 40 42 0F 00"
    }

    @Test
    fun `stop frame carries a zero interval`() {
        hex(RtBuddyHeartRate.encodeStreamControl(serviceId = 20, sequence = 1, start = false)) shouldBe
                "04 00 04 00 17 00 00 00 10 00 0F 00 08 01 42 0B 08 14 10 02 1A 05 01 00 00 00 00"
    }

    @Test
    fun `service directory names the heart-rate service`() {
        val payload = frame(
            Proto.bytesField(3, directoryRecord(4, "HostLibHID")) +
                    Proto.bytesField(3, directoryRecord(20, "HeartRateService"))
        )
        RtBuddyHeartRate.decode(payload, heartRateServiceId = null) shouldContainExactly listOf(
            RtBuddyHeartRate.Decoded.ServiceDirectory(heartRateServiceId = 20, excludedServiceIds = setOf(4)),
        )
    }

    @Test
    fun `sample for the known service decodes BPM`() {
        val result = RtBuddyHeartRate.decode(sampleFrame(serviceId = 20), heartRateServiceId = 20).single()
        result.shouldBeInstanceOf<RtBuddyHeartRate.Decoded.HeartRate>()
        result.sample.bpm shouldBe 72
        result.sample.sequence shouldBe 42
    }

    @Test
    fun `sample wrapped one level deeper still decodes`() {
        val wrapped = Proto.bytesField(1, validSample)
        val result = RtBuddyHeartRate.decode(sampleFrame(20, payloadField = wrapped), heartRateServiceId = 20).single()
        result.shouldBeInstanceOf<RtBuddyHeartRate.Decoded.HeartRate>().sample.bpm shouldBe 72
    }

    @Test
    fun `sample for another service is ignored`() {
        RtBuddyHeartRate.decode(sampleFrame(serviceId = 19), heartRateServiceId = 20).shouldBeEmpty()
    }

    @Test
    fun `nothing is decoded before the service is known`() {
        RtBuddyHeartRate.decode(sampleFrame(serviceId = 20), heartRateServiceId = null).shouldBeEmpty()
    }

    @Test
    fun `non-live log type is rejected`() {
        RtBuddyHeartRate.decode(sampleFrame(20, logType = 2), heartRateServiceId = 20).single()
            .shouldBeInstanceOf<RtBuddyHeartRate.Decoded.Rejected>()
    }

    @Test
    fun `out of range BPM is rejected`() {
        val bad = validSample.copyOf().also { it[1] = 10 }
        RtBuddyHeartRate.decode(sampleFrame(20, payloadField = bad), heartRateServiceId = 20).single()
            .shouldBeInstanceOf<RtBuddyHeartRate.Decoded.Rejected>()
    }

    @Test
    fun `non-RTBuddy 0x17 payloads are ignored`() {
        val serviceDirectory = byteArrayOf(0xFE.toByte(), 0x00, 0x00, 0x06, 0x41, 0x50, 0x00, 0x00)
        RtBuddyHeartRate.isRtBuddyFrame(serviceDirectory) shouldBe false
        RtBuddyHeartRate.decode(serviceDirectory, heartRateServiceId = 20).shouldBeEmpty()
    }

    @Test
    fun `truncated body is ignored`() {
        val payload = sampleFrame(20)
        RtBuddyHeartRate.decode(payload.copyOf(payload.size - 3), heartRateServiceId = 20).shouldBeEmpty()
    }

    @Test
    fun `control 0x30 encodes as Apple bool`() {
        val profile = DefaultAapDeviceProfile(PodModel.AIRPODS_PRO3)
        hex(profile.encodeCommand(AapCommand.SetHeartRateMonitor(enabled = true))) shouldBe "04 00 04 00 09 00 30 01 00 00 00"
    }

    @Test
    fun `negative length-delimited size is rejected instead of thrown`() {
        // 0xFFFFFFFF_00000005: negative as Long, toInt() == 5
        val negativeLength = byteArrayOf(
            0x85.toByte(), 0x80.toByte(), 0x80.toByte(), 0x80.toByte(), 0xF0.toByte(),
            0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0x01,
        )
        val record = Proto.varintField(1, 20) + byteArrayOf(0x1A) + negativeLength
        val payload = frame(Proto.varintField(1, 1) + Proto.varintField(2, 3) + Proto.bytesField(8, record))
        RtBuddyHeartRate.decode(payload, heartRateServiceId = 20).shouldBeEmpty()
    }

    @Test
    fun `overflowing varint is rejected`() {
        // 10th byte carries more than bit 63
        val overflow = byteArrayOf(
            0x80.toByte(), 0x80.toByte(), 0x80.toByte(), 0x80.toByte(), 0x80.toByte(),
            0x80.toByte(), 0x80.toByte(), 0x80.toByte(), 0x80.toByte(), 0x02,
        )
        Proto.parse(byteArrayOf(0x08) + overflow, 0, 11).shouldBeNull()
    }

    @Test
    fun `service id that would alias 20 when truncated is ignored`() {
        // 2^32 + 20 truncates to 20 as Int
        val aliased = byteArrayOf(0x94.toByte(), 0x80.toByte(), 0x80.toByte(), 0x80.toByte(), 0x10)
        val sampleRecord = byteArrayOf(0x08) + aliased + Proto.bytesField(3, validSample)
        val payload = frame(Proto.varintField(1, 42) + Proto.varintField(2, 1) + Proto.bytesField(8, sampleRecord))
        RtBuddyHeartRate.decode(payload, heartRateServiceId = 20).shouldBeEmpty()
    }

    @Test
    fun `id excluded as HostLibHID in the same frame is not decoded`() {
        val payload = frame(
            Proto.varintField(1, 42) + Proto.varintField(2, 1) +
                    Proto.bytesField(3, directoryRecord(20, "HostLibHID")) +
                    Proto.bytesField(8, Proto.varintField(1, 20) + Proto.bytesField(3, validSample))
        )
        RtBuddyHeartRate.decode(payload, heartRateServiceId = 20) shouldContainExactly listOf(
            RtBuddyHeartRate.Decoded.ServiceDirectory(heartRateServiceId = null, excludedServiceIds = setOf(20)),
        )
    }

    @Test
    fun `stream command rejects invalid arguments`() {
        shouldThrow<IllegalArgumentException> { AapCommand.HeartRateStream(serviceId = 0, sequence = 1, start = true) }
        shouldThrow<IllegalArgumentException> { AapCommand.HeartRateStream(serviceId = 4097, sequence = 1, start = true) }
        shouldThrow<IllegalArgumentException> { AapCommand.HeartRateStream(serviceId = 20, sequence = -1, start = true) }
    }

    /** Frames captured from AirPods Pro 3 (A3064, fw 91.3431046004000000.29), payload after the AAP header. */
    @Nested
    inner class CapturedPro3 {

        private fun hex(text: String): ByteArray =
            text.split(" ").filter { it.isNotBlank() }.map { it.toInt(16).toByte() }.toByteArray()

        private val directory914 = hex(
            "00 00 10 00 8C 03 08 08 10 01 2A DD 03 08 13 12 D8 03 D3 00 00 00 05 00 00 81 0D 00 00 09 4D 61 " +
            "78 52 65 70 6F 72 74 53 69 7A 65 01 00 00 40 00 00 04 46 00 00 00 00 00 00 00 10 00 00 09 41 63 " +
            "63 65 73 73 6F 72 79 53 65 72 76 69 63 65 0A 00 00 09 48 6F 73 74 4C 69 62 48 49 44 02 00 18 00 " +
            "00 09 4D 75 6C 74 69 70 6C 65 49 6E 74 65 72 66 61 63 65 45 6E 61 62 6C 65 64 01 00 00 0B 08 00 " +
            "00 09 56 65 6E 64 6F 72 49 44 40 00 00 04 AC 05 00 00 00 00 00 00 10 00 00 09 52 65 70 6F 72 74 " +
            "44 65 73 63 72 69 70 74 6F 72 39 01 00 8A 06 35 FF 09 01 A1 01 C0 06 00 FF 09 1A A1 01 C0 06 35 " +
            "FF 09 02 A1 01 85 01 05 20 0A 0E 03 14 27 FF FF FF 7F 75 20 95 01 B1 02 06 00 FF 09 23 A1 00 15 " +
            "00 24 85 01 06 35 FF 09 02 95 45 75 08 81 02 85 02 09 03 95 01 75 08 81 02 C0 C0 06 35 FF 09 04 " +
            "A1 01 85 02 05 20 0A 0E 03 15 00 27 FF FF FF 7F 75 20 95 01 B1 02 06 00 FF 09 23 A1 00 15 00 24 " +
            "85 03 06 35 FF 09 04 95 02 75 08 81 02 85 04 09 03 95 01 75 08 81 02 C0 C0 06 35 FF 09 06 A1 01 " +
            "85 03 05 20 0A 0E 03 15 00 27 FF FF FF 7F 75 20 95 01 B1 02 06 00 FF 09 23 A1 00 15 00 24 85 05 " +
            "06 35 FF 09 06 95 02 75 08 81 02 85 06 09 07 95 01 75 08 81 02 C0 C0 06 35 FF 09 08 A1 01 85 04 " +
            "05 20 0A 0E 03 15 00 27 FF FF FF 7F 75 08 95 EF B1 02 06 00 FF 09 23 A1 00 15 00 24 85 07 06 35 " +
            "FF 09 08 95 EF 75 08 81 02 85 08 09 09 95 EF 75 08 81 02 C0 C0 06 35 FF 09 08 A1 01 85 05 06 35 " +
            "FF 09 08 15 00 25 01 75 08 95 01 B1 02 06 00 FF 09 23 A1 00 15 00 25 01 85 09 06 35 FF 09 08 95 " +
            "02 75 08 81 02 C0 C0 01 00 00 2A A5 03 08 14 12 A0 03 D3 00 00 00 07 00 00 81 0D 00 00 09 4D 61 " +
            "78 52 65 70 6F 72 74 53 69 7A 65 01 00 00 40 00 00 04 59 02 00 00 00 00 00 00 0A 00 00 09 4C 6F " +
            "63 61 74 69 6F 6E 49 44 02 00 40 00 00 04 01 00 00 00 00 00 00 00 10 00 00 09 48 65 61 72 74 52 " +
            "61 74 65 53 65 72 76 69 63 65 09 00 00 09 48 65 61 72 74 52 61 74 65 01 00 00 08 00 00 09 56 65 " +
            "6E 64 6F 72 49 44 40 00 00 04 AC 05 00 00 00 00 00 00 1B 00 00 09 48 49 44 53 65 72 76 69 63 65 " +
            "41 63 63 65 73 73 45 6E 74 69 74 6C 65 6D 65 6E 74 03 1E 00 00 09 63 6F 6D 2E 61 70 70 6C 65 2E " +
            "68 69 64 2E 68 65 61 72 74 72 61 74 65 2D 61 63 63 65 73 73 02 00 1A 00 00 09 48 49 44 44 65 76 " +
            "69 63 65 41 63 63 65 73 73 45 6E 74 69 74 6C 65 6D 65 6E 74 02 00 1E 00 00 09 63 6F 6D 2E 61 70 " +
            "70 6C 65 2E 68 69 64 2E 68 65 61 72 74 72 61 74 65 2D 61 63 63 65 73 73 02 00 10 00 00 09 52 65 " +
            "70 6F 72 74 44 65 73 63 72 69 70 74 6F 72 7E 00 00 8A 05 20 09 16 A1 01 85 01 0A 0E 03 14 27 FF " +
            "FF FF 7F 75 20 95 01 B1 02 0A B8 04 26 FF 00 75 08 95 01 81 02 06 15 FF 0A 20 01 95 01 75 08 81 " +
            "02 26 FF 7F 06 15 FF 0A 21 01 95 01 75 10 81 02 75 08 95 01 15 01 25 02 1A 04 01 2A 05 01 81 00 " +
            "06 00 FF 09 23 A1 00 15 00 24 06 15 FF 09 04 95 08 75 08 81 02 06 0A FF 09 12 95 04 75 08 81 02 " +
            "85 02 06 0A FF 09 13 96 58 02 75 08 81 02 C0 C0 02 00",
            )

        private val startEcho = hex("00 00 10 00 08 00 08 06 10 03 4A 02 08 14")
        private val warmUp = hex(
            "00 00 10 00 1C 00 08 07 10 03 3A 16 08 14 1A 12 01 A9 14 00 00 01 C0 1A 4B 10 A3 30 00 00 01 10 82 81"
        )
        private val sample74 = hex(
            "00 00 10 00 1C 00 08 0B 10 03 3A 16 08 14 1A 12 01 4A 9A 04 00 02 30 10 B7 F2 A3 30 00 00 00 10 00 00"
        )

        @Test
        fun `service directory names service 20 and excludes HostLibHID 19`() {
            RtBuddyHeartRate.decode(directory914, heartRateServiceId = null) shouldContainExactly listOf(
                RtBuddyHeartRate.Decoded.ServiceDirectory(heartRateServiceId = 20, excludedServiceIds = setOf(19)),
            )
        }

        @Test
        fun `start echo is decoded as control echo`() {
            RtBuddyHeartRate.decode(startEcho, heartRateServiceId = 20) shouldContainExactly listOf(
                RtBuddyHeartRate.Decoded.ControlEcho(serviceId = 20, sequence = 6),
            )
        }

        @Test
        fun `warm-up frame is rejected`() {
            RtBuddyHeartRate.decode(warmUp, heartRateServiceId = 20).single()
                .shouldBeInstanceOf<RtBuddyHeartRate.Decoded.Rejected>()
        }

        @Test
        fun `live sample decodes to 74 BPM`() {
            val result = RtBuddyHeartRate.decode(sample74, heartRateServiceId = 20).single()
            result.shouldBeInstanceOf<RtBuddyHeartRate.Decoded.HeartRate>()
            result.sample.bpm shouldBe 74
            result.sample.sequence shouldBe 11
            result.sample.logType shouldBe 3
        }
    }
}
