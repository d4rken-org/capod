package eu.darken.capod.pods.core.apple.aap.protocol

import eu.darken.capod.pods.core.apple.aap.protocol.RtBuddy.Proto
import eu.darken.capod.pods.core.apple.aap.protocol.RtBuddy.containsBytes

/**
 * Heart-rate frames carried on AAP opcode 0x0017 ("RTBuddy", see [RtBuddy]) by AirPods Pro 3.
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

    /**
     * @param heartRateServiceId the id learned from an earlier service directory frame, or null.
     * @return everything recognised in this frame, empty when nothing heart-rate related was found.
     */
    fun decode(payload: ByteArray, heartRateServiceId: Int?): List<Decoded> {
        val top = RtBuddy.parseBody(payload) ?: return emptyList()
        val results = mutableListOf<Decoded>()

        var discovered: Int? = null
        val excluded = mutableSetOf<Int>()
        val directoryRecords = mutableSetOf<Proto.Field>()
        RtBuddy.directoryRecords(payload, top).forEach { record ->
            when {
                record.metadata.any { payload.containsBytes(HOST_LIB_HID, it.start, it.end) } -> excluded += record.serviceId
                record.metadata.any { payload.containsBytes(HEART_RATE_SERVICE, it.start, it.end) } -> discovered = record.serviceId
                else -> return@forEach
            }
            directoryRecords += record.field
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
    fun encodeStreamControl(serviceId: Int, sequence: Int, start: Boolean): ByteArray =
        RtBuddy.encodeStreamControl(serviceId, sequence, if (start) INTERVAL_MICROS else 0)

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

    private val HEART_RATE_SERVICE = "HeartRateService".encodeToByteArray()
    private val HOST_LIB_HID = "HostLibHID".encodeToByteArray()

    private const val INTERVAL_MICROS = 1_000_000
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
