package eu.darken.capod.pods.core.apple.aap.protocol

import eu.darken.capod.pods.core.apple.aap.protocol.RtBuddy.Proto
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import testhelpers.BaseTest

class RtBuddyMotionTest : BaseTest() {

    private fun hex(text: String): ByteArray = text.trim().split(" ").map { it.toInt(16).toByte() }.toByteArray()

    private fun hex(bytes: ByteArray): String = bytes.joinToString(" ") { "%02X".format(it) }

    private fun frame(body: ByteArray): ByteArray =
        byteArrayOf(0x00, 0x00, 0x10, 0x00, (body.size and 0xFF).toByte(), (body.size ushr 8).toByte()) + body

    /** A metadata entry: `[length] 00 00 09 [ASCII]`. */
    private fun entry(text: String): ByteArray =
        byteArrayOf(text.length.toByte(), 0x00, 0x00, 0x09) + text.encodeToByteArray()

    private fun directoryRecord(serviceId: Int, vararg entries: String) = Proto.bytesField(
        5,
        Proto.varintField(1, serviceId) + Proto.bytesField(2, entries.fold(ByteArray(0)) { acc, e -> acc + entry(e) }),
    )

    // Directory frame captured on AirPods Pro 2 USB-C (2026-12-10), serial number replaced with X.
    private val motionDirectory = hex(
        "00 00 10 00 D4 01 08 01 10 03 2A CD 03 08 10 12 C8 03 D3 00 00 00 0C 00 00 81 08 00 00 09 56 65 " +
            "6E 64 6F 72 49 44 40 00 00 04 AC 05 00 00 00 00 00 00 02 00 00 09 42 52 02 00 40 00 00 04 01 00 " +
            "00 00 00 00 00 00 0A 00 00 09 4C 6F 63 61 74 69 6F 6E 49 44 02 00 40 00 00 04 02 00 00 00 00 00 " +
            "00 00 10 00 00 09 41 63 63 65 73 73 6F 72 79 53 65 72 76 69 63 65 0A 00 00 09 64 65 76 6D 6F 74 " +
            "69 6F 6E 36 02 00 0D 00 00 09 4D 61 78 52 65 70 6F 72 74 53 69 7A 65 01 00 00 40 00 00 04 BF 00 " +
            "00 00 00 00 00 00 0A 00 00 09 50 72 6F 74 55 70 64 61 74 65 02 00 40 00 00 04 01 00 00 00 00 00 " +
            "00 00 0C 00 00 09 53 65 72 69 61 6C 4E 75 6D 62 65 72 0C 00 00 09 58 58 58 58 58 58 58 58 58 58 " +
            "58 58 04 00 00 09 43 46 47 23 13 00 00 09 58 32 32 39 30 2F 52 52 4D 50 2F 52 4D 30 32 2F 2A 2F " +
            "2A 03 0F 00 00 09 50 72 6F 74 65 63 74 65 64 41 63 63 65 73 73 03 01 00 00 0B 13 00 00 09 50 72 " +
            "69 6D 61 72 79 56 65 6E 64 6F 72 55 73 61 67 65 73 03 40 00 00 04 0D 00 0C FF 00 00 00 00 11 00 " +
            "00 09 48 32 48 54 72 61 6E 73 66 6F 72 6D 61 74 69 6F 6E 01 00 00 08 00 00 0A 10 48 EA 14 52 5D " +
            "33 2D 10 00 00 09 52 65 70 6F 72 74 44 65 73 63 72 69 70 74 6F 72 60 00 00 8A 06 0C FF 09 11 A1 " +
            "01 06 00 FF 09 23 A1 00 85 01 06 15 FF 09 04 95 01 75 40 81 02 06 0C FF 09 0D 76 B0 05 81 02 85 " +
            "02 09 0E 81 02 C0 85 01 05 20 0A 0E 03 75 20 B1 02 85 02 0A 1B 03 B1 02 06 15 FF 0A 01 00 85 03 " +
            "B1 02 85 04 05 20 0A 1A 03 B1 02 85 FF 06 15 FF 0A 20 00 75 08 95 E0 B1 02 C0"
    )

    // Captured samples: sequence 6 (zero-filled warm-up), 8 (one byte sequence), 128 (two byte sequence).
    private val warmUpSample = hex(
        "00 00 10 00 44 00 08 06 10 03 3A 3E 08 10 1A 3A 01 88 48 AC 45 BA 1E 00 00 03 00 00 CE BA B3 01 " +
            "00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 62 10 03 00 00 00 3D FD A4 02 22 05 3C FD A4 02 " +
            "21 01 00 00 80 BF 01 00 00 00"
    )
    private val sample8 = hex(
        "00 00 10 00 44 00 08 08 10 03 3A 3E 08 10 1A 3A 01 60 09 69 4A BA 1E 00 00 03 00 02 45 F1 B4 01 " +
            "00 00 00 00 00 00 00 00 00 00 03 00 05 00 FE FF 12 83 03 0A 2D FB 36 FD AE 02 22 05 3C FD A4 02 " +
            "22 01 00 00 80 BF 11 00 00 00"
    )
    private val sample128 = hex(
        "00 00 10 00 45 00 08 80 01 10 03 3A 3E 08 10 1A 3A 01 A0 C8 A6 66 BB 1E 00 00 03 04 43 4D B5 FD " +
            "01 00 00 00 00 19 9D 23 E5 2C D8 FC FF 05 00 09 00 1C 83 03 0A 2D FB FF FF 01 00 00 00 38 FD A5 " +
            "02 21 01 EE C2 B8 35 D1 03 00 00"
    )
    private val startEcho = hex("00 00 10 00 08 00 08 05 10 03 4A 02 08 10")

    @Test
    fun `captured directory names the motion service`() {
        RtBuddyMotion.decodeDirectory(motionDirectory) shouldBe RtBuddyMotion.Directory(16, emptySet())
    }

    @Test
    fun `directory without a motion service lists the others`() {
        val payload = frame(
            Proto.varintField(1, 2) + Proto.varintField(2, 3) +
                directoryRecord(17, "AccessoryService", "SPL0") +
                directoryRecord(18, "AccessoryService", "HostLibHID")
        )
        RtBuddyMotion.decodeDirectory(payload) shouldBe RtBuddyMotion.Directory(null, setOf(17, 18))
    }

    @Test
    fun `devmotion outside the AccessoryService value is not the motion service`() {
        val payload = frame(
            Proto.varintField(1, 2) + Proto.varintField(2, 3) +
                directoryRecord(17, "AccessoryService", "SPL0", "Description", "devmotion6") +
                directoryRecord(18, "devmotion6")
        )
        // 18 has no readable AccessoryService, so it's neither motion nor known to be something else.
        RtBuddyMotion.decodeDirectory(payload) shouldBe RtBuddyMotion.Directory(null, setOf(17))
    }

    @Test
    fun `frames without directory records are not a directory`() {
        RtBuddyMotion.decodeDirectory(sample8).shouldBeNull()
        RtBuddyMotion.decodeDirectory(startEcho).shouldBeNull()
    }

    @Test
    fun `samples decode with one and two byte sequence numbers`() {
        RtBuddyMotion.decode(sample8, motionServiceId = 16) shouldBe RtBuddyMotion.Frame.Sample(
            sequence = 8,
            orientation1 = 0, orientation2 = 0, orientation3 = 0,
            rate1 = 3, rate2 = 5, rate3 = -2,
        )
        RtBuddyMotion.decode(sample128, motionServiceId = 16) shouldBe RtBuddyMotion.Frame.Sample(
            sequence = 128,
            orientation1 = -25319, orientation2 = -6877, orientation3 = -10196,
            rate1 = -4, rate2 = 5, rate3 = 9,
        )
    }

    @Test
    fun `zero-filled frames are warm-up`() {
        RtBuddyMotion.decode(warmUpSample, motionServiceId = 16) shouldBe RtBuddyMotion.Frame.WarmUp
    }

    @Test
    fun `other services, unknown ids and other frames are not motion`() {
        RtBuddyMotion.decode(sample8, motionServiceId = 14).shouldBeNull()
        RtBuddyMotion.decode(sample8, motionServiceId = null).shouldBeNull()
        RtBuddyMotion.decode(startEcho, motionServiceId = 16).shouldBeNull()
        RtBuddyMotion.decode(motionDirectory, motionServiceId = 16).shouldBeNull()
    }

    @Test
    fun `truncated frames and duplicate sample records are rejected`() {
        RtBuddyMotion.decode(sample8.copyOf(sample8.size - 10), motionServiceId = 16).shouldBeNull()
        val record = sample8.copyOfRange(10, sample8.size) // the field-7 record including its tag
        val doubled = frame(Proto.varintField(1, 8) + Proto.varintField(2, 3) + record + record)
        RtBuddyMotion.decode(doubled, motionServiceId = 16).shouldBeNull()
    }

    @Test
    fun `the device profile encodes MotionStream with the motion interval`() {
        val profile = DefaultAapDeviceProfile(eu.darken.capod.pods.core.apple.PodModel.AIRPODS_PRO2_USBC)
        hex(profile.encodeCommand(AapCommand.MotionStream(serviceId = 14, sequence = 289, start = true))) shouldBe
            "04 00 04 00 17 00 00 00 10 00 10 00 08 A1 02 42 0B 08 0E 10 02 1A 05 01 40 9C 00 00"
    }

    @Test
    fun `payloads of the wrong size or marker are rejected`() {
        val short = ByteArray(57).also { it[0] = 0x01; it[28] = 0x05 }
        val unmarked = ByteArray(58).also { it[28] = 0x05 }
        listOf(short, unmarked).forEach { payload ->
            val record = Proto.varintField(1, 16) + Proto.bytesField(3, payload)
            val message = frame(Proto.varintField(1, 9) + Proto.varintField(2, 3) + Proto.bytesField(7, record))
            RtBuddyMotion.decode(message, motionServiceId = 16).shouldBeNull()
        }
    }

    @Test
    fun `START matches LibrePods' head tracking packet`() {
        hex(RtBuddyMotion.encodeStreamControl(serviceId = 14, sequence = 289, start = true)) shouldBe
            "04 00 04 00 17 00 00 00 10 00 10 00 08 A1 02 42 0B 08 0E 10 02 1A 05 01 40 9C 00 00"
    }

    @Test
    fun `STOP sends interval zero`() {
        hex(RtBuddyMotion.encodeStreamControl(serviceId = 16, sequence = 2, start = false)) shouldBe
            "04 00 04 00 17 00 00 00 10 00 0F 00 08 02 42 0B 08 10 10 02 1A 05 01 00 00 00 00"
    }
}
