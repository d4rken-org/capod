package eu.darken.capod.pods.core.apple.aap.protocol

/**
 * Heart-rate frames carried on AAP opcode 0x0017 ("RTBuddy") by AirPods Pro 3.
 *
 * Payload layout after the 6-byte AAP header: `00 00 10 00` descriptor, LE16 body length,
 * protobuf body. Frame shapes and field numbers follow LibrePods PR #702 (GPL-3.0,
 * https://github.com/librepods-org/librepods/pull/702), not Apple documentation.
 *
 * Service directory record (top-level LD field):  { 1: serviceId, 2: metadata containing "HeartRateService" }
 * Sample record (top-level LD field 5/7/8/9/12):  { 1: serviceId, 3: 18-byte payload, BPM at byte 1 }
 */
object RtBuddyHeartRate {

    data class Sample(
        val bpm: Int,
        val sequence: Int,
        val logType: Int,
        val payload: ByteArray,
    ) {
        override fun equals(other: Any?): Boolean = other is Sample &&
                bpm == other.bpm && sequence == other.sequence && logType == other.logType &&
                payload.contentEquals(other.payload)

        override fun hashCode(): Int = 31 * (31 * (31 * bpm + sequence) + logType) + payload.contentHashCode()
    }

    sealed interface Decoded {
        /** [excludedServiceIds] are named "HostLibHID" and must never be targeted as heart rate. */
        data class ServiceDirectory(val heartRateServiceId: Int?, val excludedServiceIds: Set<Int>) : Decoded

        data class HeartRate(val sample: Sample) : Decoded

        /** Field-9 record carrying only the service id, sent right after a START or STOP. */
        data class ControlEcho(val serviceId: Int, val sequence: Int) : Decoded

        /** A record addressed to the heart-rate service that did not pass validation. */
        data class Rejected(val reason: String, val candidates: List<ByteArray>) : Decoded
    }

    fun isRtBuddyFrame(payload: ByteArray): Boolean =
        payload.size >= BODY_OFFSET && DESCRIPTOR.indices.all { payload[it] == DESCRIPTOR[it] }

    /**
     * @param heartRateServiceId the id learned from an earlier service directory frame, or null.
     * @return everything recognised in this frame, empty when nothing heart-rate related was found.
     */
    fun decode(payload: ByteArray, heartRateServiceId: Int?): List<Decoded> {
        if (!isRtBuddyFrame(payload)) return emptyList()
        val bodyLength = (payload[4].toInt() and 0xFF) or ((payload[5].toInt() and 0xFF) shl 8)
        val bodyEnd = BODY_OFFSET + bodyLength
        if (bodyEnd > payload.size) return emptyList()

        val top = Proto.parse(payload, BODY_OFFSET, bodyEnd) ?: return emptyList()
        val results = mutableListOf<Decoded>()

        var discovered: Int? = null
        val excluded = mutableSetOf<Int>()
        val directoryRecords = mutableSetOf<Proto.Field>()
        top.fields.filter { it.wireType == Proto.WIRE_LD }.forEach { field ->
            val record = Proto.parse(payload, field.start, field.end) ?: return@forEach
            val serviceId = record.serviceId() ?: return@forEach
            val metadata = record.fields.filter { it.number == 2 && it.wireType == Proto.WIRE_LD }
            if (metadata.isEmpty()) return@forEach
            when {
                metadata.any { payload.containsBytes(HOST_LIB_HID, it.start, it.end) } -> excluded += serviceId
                metadata.any { payload.containsBytes(HEART_RATE_SERVICE, it.start, it.end) } -> discovered = serviceId
                else -> return@forEach
            }
            directoryRecords += field
        }
        val validDiscovered = discovered?.takeUnless { it in excluded }
        if (discovered != null || excluded.isNotEmpty()) {
            results += Decoded.ServiceDirectory(validDiscovered, excluded)
        }

        val targetService = (validDiscovered ?: heartRateServiceId)?.takeUnless { it in excluded } ?: return results
        val sequence = top.varintInt(1) ?: -1
        val logType = top.varintInt(2) ?: -1

        top.fields
            .filter { it.wireType == Proto.WIRE_LD && it.number == ECHO_FIELD }
            .mapNotNull { Proto.parse(payload, it.start, it.end) }
            .filter { record -> record.fields.size == 1 && record.serviceId() == targetService }
            .forEach { results += Decoded.ControlEcho(targetService, sequence) }

        val candidates = mutableListOf<ByteArray>()
        var addressed = false
        top.fields
            .filter { it.wireType == Proto.WIRE_LD && it.number in SAMPLE_FIELDS && it !in directoryRecords }
            .forEach { field ->
                collectServicePayloads(payload, field.start, field.end, targetService, depth = 0) { found ->
                    addressed = true
                    candidates += found
                }
            }
        if (!addressed) return results

        val accepted = candidates.firstOrNull(::isValidSamplePayload)
        results += when {
            logType !in LIVE_LOG_TYPES -> Decoded.Rejected("logType=$logType", candidates)
            accepted == null -> Decoded.Rejected("no valid payload", candidates)
            else -> Decoded.HeartRate(
                Sample(
                    bpm = accepted[BPM_OFFSET].toInt() and 0xFF,
                    sequence = sequence,
                    logType = logType,
                    payload = accepted,
                )
            )
        }
        return results
    }

    /** START (1 s interval) or STOP (interval 0) for the heart-rate service, as a full AAP message. */
    fun encodeStreamControl(serviceId: Int, sequence: Int, start: Boolean): ByteArray {
        require(serviceId in SERVICE_ID_RANGE) { "Invalid service id: $serviceId" }
        require(sequence >= 0) { "Negative sequence: $sequence" }
        val interval = if (start) INTERVAL_MICROS else 0
        val setting = byteArrayOf(
            0x01,
            (interval and 0xFF).toByte(),
            ((interval ushr 8) and 0xFF).toByte(),
            ((interval ushr 16) and 0xFF).toByte(),
            ((interval ushr 24) and 0xFF).toByte(),
        )
        val command = Proto.varintField(1, serviceId) + Proto.varintField(2, 2) + Proto.bytesField(3, setting)
        val body = Proto.varintField(1, sequence) + Proto.bytesField(8, command)
        return HEADER + DESCRIPTOR + byteArrayOf((body.size and 0xFF).toByte(), (body.size ushr 8).toByte()) + body
    }

    private fun collectServicePayloads(
        data: ByteArray,
        start: Int,
        end: Int,
        serviceId: Int,
        depth: Int,
        onFound: (List<ByteArray>) -> Unit,
    ) {
        if (depth > MAX_DEPTH) return
        val message = Proto.parse(data, start, end) ?: return
        val payloadFields = message.fields.filter { it.number == 3 && it.wireType == Proto.WIRE_LD }
        if (message.serviceId() == serviceId && payloadFields.isNotEmpty()) {
            val payloads = mutableListOf<ByteArray>()
            payloadFields.forEach { collectPayloadCandidates(data, it.start, it.end, depth = 0, out = payloads) }
            onFound(payloads)
        }
        message.fields
            .filter { it.wireType == Proto.WIRE_LD }
            .forEach { collectServicePayloads(data, it.start, it.end, serviceId, depth + 1, onFound) }
    }

    private fun collectPayloadCandidates(data: ByteArray, start: Int, end: Int, depth: Int, out: MutableList<ByteArray>) {
        if (out.size >= MAX_CANDIDATES) return
        val direct = data.copyOfRange(start, end)
        if (out.none { it.contentEquals(direct) }) out += direct
        if (depth >= MAX_DEPTH) return
        val wrapper = Proto.parse(data, start, end) ?: return
        wrapper.fields
            .filter { it.wireType == Proto.WIRE_LD }
            .forEach { collectPayloadCandidates(data, it.start, it.end, depth + 1, out) }
    }

    private fun isValidSamplePayload(payload: ByteArray): Boolean {
        if (payload.size != SAMPLE_LENGTH) return false
        if ((payload[BPM_OFFSET].toInt() and 0xFF) !in MIN_BPM..MAX_BPM) return false
        return KNOWN_STATUS_TAILS.any { tail -> tail.indices.all { payload[STATUS_TAIL_OFFSET + it] == tail[it] } }
    }

    private fun ByteArray.containsBytes(needle: ByteArray, start: Int, end: Int): Boolean {
        if (end - start < needle.size) return false
        for (i in start..end - needle.size) {
            if (needle.indices.all { this[i + it] == needle[it] }) return true
        }
        return false
    }

    internal object Proto {
        const val WIRE_VARINT = 0
        const val WIRE_FIXED64 = 1
        const val WIRE_LD = 2
        const val WIRE_FIXED32 = 5

        data class Field(val number: Int, val wireType: Int, val start: Int, val end: Int, val varint: Long? = null)

        data class Message(val fields: List<Field>) {
            fun varint(number: Int): Long? = fields.firstOrNull { it.number == number && it.wireType == WIRE_VARINT }?.varint

            /** Null when the value doesn't fit a non-negative Int, so large ids can't alias small ones. */
            fun varintInt(number: Int): Int? = varint(number)?.takeIf { it in 0..Int.MAX_VALUE }?.toInt()

            fun serviceId(): Int? = varintInt(1)?.takeIf { it in SERVICE_ID_RANGE }
        }

        fun parse(data: ByteArray, start: Int, end: Int): Message? {
            if (start < 0 || end < start || end > data.size) return null
            val fields = mutableListOf<Field>()
            var index = start
            while (index < end) {
                if (fields.size >= MAX_FIELDS) return null
                val (key, afterKey) = readVarint(data, index, end) ?: return null
                val number = key ushr 3
                if (number <= 0 || number > MAX_FIELD_NUMBER) return null
                index = afterKey
                when (val wireType = (key and 0x07).toInt()) {
                    WIRE_VARINT -> {
                        val (value, next) = readVarint(data, index, end) ?: return null
                        fields += Field(number.toInt(), wireType, index, next, value)
                        index = next
                    }

                    WIRE_LD -> {
                        val (length, next) = readVarint(data, index, end) ?: return null
                        if (length < 0 || length > end - next) return null
                        val valueEnd = next + length.toInt()
                        fields += Field(number.toInt(), wireType, next, valueEnd)
                        index = valueEnd
                    }

                    WIRE_FIXED64, WIRE_FIXED32 -> {
                        val size = if (wireType == WIRE_FIXED64) 8 else 4
                        if (end - index < size) return null
                        fields += Field(number.toInt(), wireType, index, index + size)
                        index += size
                    }

                    else -> return null
                }
            }
            return Message(fields)
        }

        private fun readVarint(data: ByteArray, start: Int, end: Int): Pair<Long, Int>? {
            var value = 0L
            var shift = 0
            var index = start
            while (index < end && shift < 64) {
                val byte = data[index++].toInt() and 0xFF
                // The 10th byte may only carry bit 63; anything more overflows a 64-bit value.
                if (shift == 63 && byte and 0x7E != 0) return null
                value = value or ((byte and 0x7F).toLong() shl shift)
                if (byte and 0x80 == 0) return value to index
                shift += 7
            }
            return null
        }

        fun varintField(number: Int, value: Int): ByteArray = encodeVarint((number shl 3).toLong()) + encodeVarint(value.toLong())

        fun bytesField(number: Int, value: ByteArray): ByteArray =
            encodeVarint(((number shl 3) or WIRE_LD).toLong()) + encodeVarint(value.size.toLong()) + value

        private fun encodeVarint(value: Long): ByteArray {
            var remaining = value
            val out = mutableListOf<Byte>()
            do {
                var byte = (remaining and 0x7F).toInt()
                remaining = remaining ushr 7
                if (remaining != 0L) byte = byte or 0x80
                out += byte.toByte()
            } while (remaining != 0L)
            return out.toByteArray()
        }

        private const val MAX_FIELDS = 96
        private const val MAX_FIELD_NUMBER = 4096L
    }

    private val HEADER = byteArrayOf(0x04, 0x00, 0x04, 0x00, 0x17, 0x00)
    private val DESCRIPTOR = byteArrayOf(0x00, 0x00, 0x10, 0x00)
    private const val BODY_OFFSET = 6

    private val HEART_RATE_SERVICE = "HeartRateService".encodeToByteArray()
    private val HOST_LIB_HID = "HostLibHID".encodeToByteArray()

    private const val INTERVAL_MICROS = 1_000_000
    internal val SERVICE_ID_RANGE = 1..4096
    private val SAMPLE_FIELDS = setOf(5, 7, 8, 9, 12)
    private const val ECHO_FIELD = 9
    private val LIVE_LOG_TYPES = setOf(1, 3)
    private const val SAMPLE_LENGTH = 18
    private const val BPM_OFFSET = 1
    private const val STATUS_TAIL_OFFSET = 15
    private const val MIN_BPM = 30
    private const val MAX_BPM = 220
    private const val MAX_DEPTH = 3
    private const val MAX_CANDIDATES = 12

    // Trailers seen by LibrePods for one- and two-bud sessions.
    private val KNOWN_STATUS_TAILS = arrayOf(
        byteArrayOf(0x10, 0x00, 0x00),
        byteArrayOf(0x10, 0x00, 0x80.toByte()),
        byteArrayOf(0x20, 0x00, 0x00),
        byteArrayOf(0x20, 0x80.toByte(), 0x00),
        byteArrayOf(0x20, 0x02, 0x80.toByte()),
        byteArrayOf(0x20, 0x82.toByte(), 0x80.toByte()),
    )
}
