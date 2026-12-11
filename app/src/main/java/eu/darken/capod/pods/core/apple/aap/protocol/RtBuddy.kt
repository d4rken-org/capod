package eu.darken.capod.pods.core.apple.aap.protocol

/**
 * Framing shared by the services carried on AAP opcode 0x0017 ("RTBuddy"), see [RtBuddyHeartRate]
 * and [RtBuddyMotion].
 *
 * Payload layout after the 6-byte AAP header: `00 00 10 00` descriptor, LE16 body length,
 * protobuf body. Frame shapes and field numbers follow LibrePods PR #702 (GPL-3.0,
 * https://github.com/librepods-org/librepods/pull/702), not Apple documentation.
 *
 * Service directory record (top-level LD field): { 1: serviceId, 2: metadata with ASCII names }
 * Stream control (top-level field 8):             { 1: serviceId, 2: 2, 3: [0x01, LE32 interval µs] }
 */
object RtBuddy {

    fun isFrame(payload: ByteArray): Boolean =
        payload.size >= BODY_OFFSET && DESCRIPTOR.indices.all { payload[it] == DESCRIPTOR[it] }

    /** The top-level protobuf message of an RTBuddy frame, or null when the frame is malformed. */
    internal fun parseBody(payload: ByteArray): Proto.Message? {
        if (!isFrame(payload)) return null
        val bodyLength = (payload[4].toInt() and 0xFF) or ((payload[5].toInt() and 0xFF) shl 8)
        val bodyEnd = BODY_OFFSET + bodyLength
        if (bodyEnd > payload.size) return null
        return Proto.parse(payload, BODY_OFFSET, bodyEnd)
    }

    /** A top-level record that names a service: its id and the field-2 metadata ranges inside the payload. */
    internal data class DirectoryRecord(val field: Proto.Field, val serviceId: Int, val metadata: List<Proto.Field>)

    internal fun directoryRecords(payload: ByteArray, top: Proto.Message): List<DirectoryRecord> =
        top.fields.filter { it.wireType == Proto.WIRE_LD }.mapNotNull { field ->
            val record = Proto.parse(payload, field.start, field.end) ?: return@mapNotNull null
            val serviceId = record.serviceId() ?: return@mapNotNull null
            val metadata = record.fields.filter { it.number == 2 && it.wireType == Proto.WIRE_LD }
            if (metadata.isEmpty()) null else DirectoryRecord(field, serviceId, metadata)
        }

    internal fun ByteArray.containsBytes(needle: ByteArray, start: Int, end: Int): Boolean {
        if (end - start < needle.size) return false
        for (i in start..end - needle.size) {
            if (needle.indices.all { this[i + it] == needle[it] }) return true
        }
        return false
    }

    /** START (interval > 0) or STOP (interval 0) for one service, as a full AAP message. */
    fun encodeStreamControl(serviceId: Int, sequence: Int, intervalMicros: Int): ByteArray {
        require(serviceId in SERVICE_ID_RANGE) { "Invalid service id: $serviceId" }
        require(sequence >= 0) { "Negative sequence: $sequence" }
        require(intervalMicros >= 0) { "Negative interval: $intervalMicros" }
        val setting = byteArrayOf(
            0x01,
            (intervalMicros and 0xFF).toByte(),
            ((intervalMicros ushr 8) and 0xFF).toByte(),
            ((intervalMicros ushr 16) and 0xFF).toByte(),
            ((intervalMicros ushr 24) and 0xFF).toByte(),
        )
        val command = Proto.varintField(1, serviceId) + Proto.varintField(2, 2) + Proto.bytesField(3, setting)
        val body = Proto.varintField(1, sequence) + Proto.bytesField(8, command)
        return HEADER + DESCRIPTOR + byteArrayOf((body.size and 0xFF).toByte(), (body.size ushr 8).toByte()) + body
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
    const val BODY_OFFSET = 6
    val SERVICE_ID_RANGE = 1..4096
}
