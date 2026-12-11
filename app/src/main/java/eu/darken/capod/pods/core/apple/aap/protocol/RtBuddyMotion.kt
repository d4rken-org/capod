package eu.darken.capod.pods.core.apple.aap.protocol

import eu.darken.capod.pods.core.apple.aap.protocol.RtBuddy.Proto

/**
 * Head-motion frames carried on AAP opcode 0x0017 ("RTBuddy", see [RtBuddy]).
 *
 * Captured on AirPods Pro 2 USB-C (2026-12-10): the directory names the service `devmotion6`
 * (id 16 there; ids differ per device), START at a 40 ms interval streams ~25 Hz until STOP.
 *
 * Directory metadata is a list of `[length] 00 00 09 [ASCII]` entries, keys followed by values:
 * `10 00 00 09 "AccessoryService" 0A 00 00 09 "devmotion6"`.
 *
 * Sample (top-level field 7): { 1: serviceId, 3: 58-byte payload }
 * Payload, int16 LE: 0x01 at 0, timestamp at 1..8, orientation at 20/22/24, rotation rate at 26/28/30.
 * The first frames after START are zero-filled.
 */
object RtBuddyMotion {

    sealed interface Frame {
        data class Sample(
            val sequence: Int,
            val orientation1: Int,
            val orientation2: Int,
            val orientation3: Int,
            val rate1: Int,
            val rate2: Int,
            val rate3: Int,
        ) : Frame

        /** A zero-filled frame of the motion service, sent right after START. */
        data object WarmUp : Frame
    }

    /**
     * @param motionServiceId the service whose AccessoryService is `devmotion*` in this frame, or null.
     * @param otherServiceIds services this frame names as something else, so an earlier motion id
     *  that shows up here was reassigned. Records without a readable AccessoryService are in neither.
     */
    data class Directory(val motionServiceId: Int?, val otherServiceIds: Set<Int>)

    /** Null when the frame carries no directory records. */
    fun decodeDirectory(payload: ByteArray): Directory? {
        val top = RtBuddy.parseBody(payload) ?: return null
        val records = RtBuddy.directoryRecords(payload, top)
        if (records.isEmpty()) return null
        var motion: Int? = null
        val others = mutableSetOf<Int>()
        records.forEach { record ->
            val name = record.metadata.firstNotNullOfOrNull { payload.accessoryService(it.start, it.end) }
                ?: return@forEach
            if (name.startsWith(MOTION_SERVICE_PREFIX)) motion = record.serviceId else others += record.serviceId
        }
        return Directory(motion?.takeUnless { it in others }, others)
    }

    /** Null unless this is a well-formed frame of [motionServiceId]'s stream. */
    fun decode(payload: ByteArray, motionServiceId: Int?): Frame? {
        if (motionServiceId == null) return null
        val top = RtBuddy.parseBody(payload) ?: return null
        val field = top.fields.singleOrNull { it.number == SAMPLE_FIELD && it.wireType == Proto.WIRE_LD } ?: return null
        val record = Proto.parse(payload, field.start, field.end) ?: return null
        if (record.serviceId() != motionServiceId) return null
        val data = record.fields.singleOrNull { it.number == 3 && it.wireType == Proto.WIRE_LD } ?: return null
        if (data.end - data.start != PAYLOAD_LENGTH) return null
        if (payload[data.start] != PAYLOAD_MARKER) return null

        fun s16(offset: Int): Int {
            val i = data.start + offset
            return ((payload[i].toInt() and 0xFF) or (payload[i + 1].toInt() shl 8)).toShort().toInt()
        }

        val sample = Frame.Sample(
            sequence = top.varintInt(1) ?: -1,
            orientation1 = s16(20),
            orientation2 = s16(22),
            orientation3 = s16(24),
            rate1 = s16(26),
            rate2 = s16(28),
            rate3 = s16(30),
        )
        val zeroFilled = with(sample) {
            orientation1 == 0 && orientation2 == 0 && orientation3 == 0 && rate1 == 0 && rate2 == 0 && rate3 == 0
        }
        return if (zeroFilled) Frame.WarmUp else sample
    }

    /** START (40 ms interval) or STOP (interval 0) for the motion service, as a full AAP message. */
    fun encodeStreamControl(serviceId: Int, sequence: Int, start: Boolean): ByteArray =
        RtBuddy.encodeStreamControl(serviceId, sequence, if (start) INTERVAL_MICROS else 0)

    /** The value entry right after an `AccessoryService` key entry inside [start, end). */
    private fun ByteArray.accessoryService(start: Int, end: Int): String? {
        var i = start
        while (i + ENTRY_HEADER + ACCESSORY_SERVICE.size <= end) {
            val keyStart = i + ENTRY_HEADER
            val isKey = this[i].toInt() and 0xFF == ACCESSORY_SERVICE.size &&
                isStringEntry(i) &&
                ACCESSORY_SERVICE.indices.all { this[keyStart + it] == ACCESSORY_SERVICE[it] }
            if (isKey) {
                val valueAt = keyStart + ACCESSORY_SERVICE.size
                if (valueAt + ENTRY_HEADER > end || !isStringEntry(valueAt)) return null
                val length = this[valueAt].toInt() and 0xFF
                val valueStart = valueAt + ENTRY_HEADER
                if (valueStart + length > end) return null
                return copyOfRange(valueStart, valueStart + length).toString(Charsets.US_ASCII)
            }
            i++
        }
        return null
    }

    private fun ByteArray.isStringEntry(at: Int): Boolean =
        this[at + 1] == 0.toByte() && this[at + 2] == 0.toByte() && this[at + 3] == STRING_TYPE

    private val ACCESSORY_SERVICE = "AccessoryService".encodeToByteArray()
    private const val MOTION_SERVICE_PREFIX = "devmotion"
    private const val ENTRY_HEADER = 4
    private const val STRING_TYPE: Byte = 0x09
    private const val SAMPLE_FIELD = 7
    private const val PAYLOAD_LENGTH = 58
    private const val PAYLOAD_MARKER: Byte = 0x01
    private const val INTERVAL_MICROS = 40_000
}
