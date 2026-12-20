package com.youssef.teb.data

import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSource
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Random
import kotlin.math.max

/**
 * SABR (server ABR streaming) client.
 *
 * YouTube now answers many player requests with no plain `url` on any format: the only
 * delivery path left is `streamingData.serverAbrStreamingUrl`, a protobuf-in / UMP-out
 * endpoint. This is a small client for that endpoint. The request layout follows the one
 * PipePipeExtractor's SABR package builds (field numbers are documented in
 * tools/sabr-probe/README.md, which also records the measurements this was ported from).
 *
 * One session serves both tracks: the server multiplexes video and audio segments in the
 * same response, keyed by a media header id that carries the itag. Each track gets a byte
 * queue, and a [SabrDataSource] turns a queue into something ExoPlayer can read.
 */
data class SabrFormat(
    val itag: Int,
    val lastModified: Long,
    val xtags: String?,
    val mime: String,
    val bitrate: Int,
    val width: Int,
    val height: Int,
    val audioTrackId: String?,
) {
    val isAudio: Boolean get() = mime.startsWith("audio/")
    val isVideo: Boolean get() = mime.startsWith("video/")
}

/** Everything needed to open a SABR session for one video. */
class SabrPlan(
    val videoId: String,
    val clientName: String,
    val clientId: Int,
    val clientVersion: String,
    val url: String,
    val ustreamerConfig: ByteArray,
    val formats: List<SabrFormat>,
    val video: SabrFormat,
    val audio: SabrFormat?,
    val visitorData: String?,
    val userAgent: String,
    val poToken: ByteArray?,
)

/** Thrown when the SABR endpoint refuses or returns nothing; the text goes on screen. */
class SabrException(message: String) : Exception(message)

private object Proto {
    fun varint(value: Long): ByteArray {
        var v = value
        val out = ByteArrayOutputStream()
        while (true) {
            val b = (v and 0x7f).toInt()
            v = v ushr 7
            if (v == 0L) {
                out.write(b)
                return out.toByteArray()
            }
            out.write(b or 0x80)
        }
    }

    fun tag(field: Int, wire: Int) = varint(((field shl 3) or wire).toLong())

    fun fieldVarint(field: Int, value: Long) = tag(field, 0) + varint(value)

    fun fieldBytes(field: Int, value: ByteArray) = tag(field, 2) + varint(value.size.toLong()) + value

    fun fieldString(field: Int, value: String) = fieldBytes(field, value.toByteArray(Charsets.UTF_8))

    fun fieldFloat(field: Int, value: Float): ByteArray {
        val bits = java.lang.Float.floatToIntBits(value).toLong()
        val le = byteArrayOf(
            (bits and 0xff).toByte(),
            ((bits shr 8) and 0xff).toByte(),
            ((bits shr 16) and 0xff).toByte(),
            ((bits shr 24) and 0xff).toByte()
        )
        return tag(field, 5) + le
    }

    fun formatId(format: SabrFormat): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(fieldVarint(1, format.itag.toLong()))
        if (format.lastModified > 0) out.write(fieldVarint(2, format.lastModified))
        if (!format.xtags.isNullOrEmpty()) out.write(fieldString(3, format.xtags))
        return out.toByteArray()
    }

    /** Minimal protobuf field walker: returns (number, wire, varint, bytes) per field. */
    class Field(val number: Int, val wire: Int, val varint: Long, val bytes: ByteArray?)

    fun readFields(data: ByteArray): List<Field> {
        val out = ArrayList<Field>()
        var i = 0
        while (i < data.size) {
            val tagStart = readVarint(data, i) ?: break
            i = tagStart.second
            val tagValue = tagStart.first
            val number = (tagValue ushr 3).toInt()
            val wire = (tagValue and 0x07).toInt()
            when (wire) {
                0 -> {
                    val v = readVarint(data, i) ?: break
                    i = v.second
                    out.add(Field(number, wire, v.first, null))
                }
                1 -> {
                    if (i + 8 > data.size) break
                    out.add(Field(number, wire, 0, data.copyOfRange(i, i + 8)))
                    i += 8
                }
                2 -> {
                    val len = readVarint(data, i) ?: break
                    i = len.second
                    val size = len.first.toInt()
                    if (size < 0 || i + size > data.size) break
                    out.add(Field(number, wire, 0, data.copyOfRange(i, i + size)))
                    i += size
                }
                5 -> {
                    if (i + 4 > data.size) break
                    out.add(Field(number, wire, 0, data.copyOfRange(i, i + 4)))
                    i += 4
                }
                else -> break
            }
        }
        return out
    }

    private fun readVarint(data: ByteArray, start: Int): Pair<Long, Int>? {
        var result = 0L
        var shift = 0
        var i = start
        while (i < data.size && shift < 64) {
            val b = data[i].toInt() and 0xff
            result = result or ((b and 0x7f).toLong() shl shift)
            i++
            if (b and 0x80 == 0) return result to i
            shift += 7
        }
        return null
    }
}

/** Byte queue with a blocking read, so ExoPlayer can pull while the network pushes. */
class ByteQueue {
    private val chunks = ArrayDeque<ByteArray>()
    private var headOffset = 0
    private var buffered = 0L
    private var closed = false
    private var failure: String? = null
    private val lock = Object()

    val available: Long get() = synchronized(lock) { buffered }

    fun append(data: ByteArray, offset: Int, length: Int) {
        if (length <= 0) return
        synchronized(lock) {
            chunks.addLast(data.copyOfRange(offset, offset + length))
            buffered += length
            lock.notifyAll()
        }
    }

    fun close(reason: String? = null) {
        synchronized(lock) {
            closed = true
            failure = reason
            lock.notifyAll()
        }
    }

    /** Returns bytes read, or -1 at end of stream. Blocks up to [timeoutMs] for data. */
    fun read(out: ByteArray, offset: Int, length: Int, timeoutMs: Long = 20_000L): Int {
        synchronized(lock) {
            val deadline = System.currentTimeMillis() + timeoutMs
            while (buffered == 0L) {
                if (closed) {
                    val reason = failure
                    if (reason != null) throw IOException(reason)
                    return -1
                }
                val left = deadline - System.currentTimeMillis()
                if (left <= 0) throw IOException("SABR: انتهت مهلة انتظار البيانات")
                lock.wait(left)
            }
            var written = 0
            while (written < length && chunks.isNotEmpty()) {
                val chunk = chunks.first()
                val take = minOf(length - written, chunk.size - headOffset)
                System.arraycopy(chunk, headOffset, out, offset + written, take)
                written += take
                headOffset += take
                if (headOffset >= chunk.size) {
                    chunks.removeFirst()
                    headOffset = 0
                }
            }
            buffered -= written
            return written
        }
    }
}

class SabrSession(private val plan: SabrPlan) {

    val videoQueue = ByteQueue()
    val audioQueue = ByteQueue()

    private val cpn: String = buildString {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        val random = Random()
        repeat(16) { append(alphabet[random.nextInt(alphabet.length)]) }
    }

    @Volatile private var stopped = false
    private var worker: Thread? = null
    private val headerItag = HashMap<Int, Int>()
    private val trackEndMs = HashMap<Int, Long>()
    private val protoType = "application/x-protobuf".toMediaType()

    @Volatile var segmentCount: Int = 0
        private set
    @Volatile var mediaBytes: Long = 0L
        private set
    @Volatile var lastError: String? = null
        private set
    @Volatile var requestsMade: Int = 0
        private set
    /** UMP part 58: 1 = clear, 2 = serves ~60s then loops. */
    @Volatile var streamProtection: Int = -1
        private set
    @Volatile var initHeaders: Int = 0
        private set
    @Volatile var backoffMs: Int = -1
        private set

    fun start() {
        if (worker != null) return
        val thread = Thread({ pump() }, "sabr-${plan.videoId}")
        thread.isDaemon = true
        worker = thread
        thread.start()
    }

    fun stop() {
        stopped = true
        videoQueue.close()
        audioQueue.close()
    }

    private fun fail(message: String) {
        lastError = message
        videoQueue.close(message)
        audioQueue.close(message)
    }

    private fun pump() {
        var requestNumber = 0
        var playerTimeMs = 0L
        try {
            while (!stopped) {
                if (videoQueue.available + audioQueue.available > 24L * 1024 * 1024) {
                    Thread.sleep(250)
                    continue
                }
                // selected_format_ids (field 2) and the playback state stay EMPTY on the
                // session's first request: claiming the formats are already initialised makes
                // GVS skip the init segments, and the session then returns 0 segments.
                val followUp = requestNumber > 0
                val body = buildRequest(followUp, playerTimeMs)
                val url = withParameters(plan.url, requestNumber)
                val request = Request.Builder()
                    .url(url)
                    .post(body.toRequestBody(protoType))
                    .header("Content-Type", "application/x-protobuf")
                    .header("Accept", "application/vnd.yt-ump")
                    .header("Accept-Encoding", "identity")
                    .header("User-Agent", plan.userAgent)
                    .apply { if (!plan.visitorData.isNullOrEmpty()) header("X-Goog-Visitor-Id", plan.visitorData) }
                    .build()

                var mediaInResponse = 0L
                YouTubeHttp.client.newCall(request).execute().use { response ->
                    requestsMade++
                    if (!response.isSuccessful) {
                        fail("SABR: HTTP ${response.code}")
                        return
                    }
                    val contentType = response.header("Content-Type").orEmpty()
                    if (!contentType.contains("vnd.yt-ump")) {
                        val text = runCatching { response.body?.string() }.getOrNull().orEmpty()
                        fail("SABR: استجابة غير متوقعة (${contentType.ifBlank { "بلا نوع" }}) ${text.take(160)}")
                        return
                    }
                    val source = response.body?.source() ?: run {
                        fail("SABR: استجابة فارغة")
                        return
                    }
                    while (!stopped) {
                        val type = readUmpInt(source) ?: break
                        val size = readUmpInt(source) ?: break
                        when (type) {
                            20 -> onHeader(source.readByteArray(size.toLong()))
                            21 -> {
                                if (size <= 0) continue
                                val headerId = source.readByte().toInt() and 0xff
                                val payload = source.readByteArray((size - 1).toLong())
                                onMedia(headerId, payload)
                                mediaInResponse += payload.size
                            }
                            22 -> source.skip(size.toLong())
                            35 -> {
                                val payload = source.readByteArray(size.toLong())
                                runCatching {
                                    Proto.readFields(payload).firstOrNull { it.number == 1 }
                                        ?.varint?.let { if (it in 1..60_000) backoffMs = it.toInt() }
                                }
                            }
                            58 -> {
                                val payload = source.readByteArray(size.toLong())
                                runCatching {
                                    Proto.readFields(payload).firstOrNull { it.number == 1 }
                                        ?.varint?.let { streamProtection = it.toInt() }
                                }
                            }
                            44 -> {
                                val payload = source.readByteArray(size.toLong())
                                fail("SABR_ERROR ${printable(payload)}")
                                return
                            }
                            else -> source.skip(size.toLong())
                        }
                    }
                }

                if (mediaInResponse == 0L) {
                    // Nothing more to read: either the video ended or the server declined.
                    if (segmentCount == 0) {
                        fail(
                            "SABR: 0 segments (${plan.clientName}, clientId=${plan.clientId}" +
                                ", init=$initHeaders, part58=$streamProtection" +
                                (if (backoffMs > 0) ", backoff=${backoffMs}ms" else "") + ")"
                        )
                    } else {
                        videoQueue.close()
                        audioQueue.close()
                    }
                    return
                }
                val furthest = trackEndMs.values.maxOrNull() ?: 0L
                playerTimeMs = if (furthest > playerTimeMs) furthest else playerTimeMs + 5_000L
                requestNumber++
            }
        } catch (t: Throwable) {
            if (!stopped) fail("SABR: ${t.javaClass.simpleName} ${t.message.orEmpty()}".trim())
        }
    }

    private fun onHeader(payload: ByteArray) {
        var headerId = -1
        var itag = -1
        var startMs = -1L
        var durationMs = -1L
        var init = false
        for (field in Proto.readFields(payload)) {
            when (field.number) {
                1 -> headerId = field.varint.toInt()
                3 -> itag = field.varint.toInt()
                8 -> init = field.varint != 0L
                11 -> startMs = field.varint
                12 -> durationMs = field.varint
                13 -> if (itag < 0 && field.bytes != null) {
                    itag = Proto.readFields(field.bytes).firstOrNull { it.number == 1 }?.varint?.toInt() ?: -1
                }
            }
        }
        if (headerId < 0 || itag < 0) return
        headerItag[headerId] = itag
        if (init) initHeaders++
        if (!init && startMs >= 0 && durationMs > 0) {
            trackEndMs[itag] = max(trackEndMs[itag] ?: 0L, startMs + durationMs)
        }
    }

    private fun onMedia(headerId: Int, payload: ByteArray) {
        if (payload.isEmpty()) return
        val itag = headerItag[headerId] ?: return
        val queue = when {
            plan.audio != null && itag == plan.audio.itag -> audioQueue
            itag == plan.video.itag -> videoQueue
            // The server can also send a default format we did not select; dropping it keeps
            // the byte stream handed to the extractor consistent.
            else -> return
        }
        queue.append(payload, 0, payload.size)
        mediaBytes += payload.size
        segmentCount++
    }

    private fun buildRequest(followUp: Boolean, playerTimeMs: Long): ByteArray {
        val audio = plan.audio
        val video = plan.video
        val trackMode = when {
            audio != null && video.isVideo -> 0
            audio == null -> 2
            else -> 1
        }
        val state = ByteArrayOutputStream()
        if (followUp) {
            state.write(Proto.fieldVarint(18, max(video.width, 640).toLong()))
            state.write(Proto.fieldVarint(19, max(video.height, 360).toLong()))
        }
        state.write(Proto.fieldVarint(21, max(video.height, 360).toLong()))
        if (followUp) {
            val bitrate = (video.bitrate + (audio?.bitrate ?: 0)).toLong()
            if (bitrate > 0) state.write(Proto.fieldVarint(23, bitrate * 2))
        }
        state.write(Proto.fieldVarint(34, 1))
        state.write(Proto.fieldFloat(35, 1.0f))
        if (trackMode != 0) state.write(Proto.fieldVarint(40, trackMode.toLong()))
        state.write(Proto.fieldVarint(28, playerTimeMs))
        if (audio?.audioTrackId != null) state.write(Proto.fieldString(69, audio.audioTrackId))

        val context = ByteArrayOutputStream()
        val client = ByteArrayOutputStream()
        client.write(Proto.fieldVarint(16, plan.clientId.toLong()))
        client.write(Proto.fieldString(17, plan.clientVersion))
        client.write(Proto.fieldString(21, "ar-MA"))
        client.write(Proto.fieldString(22, "MA"))
        context.write(Proto.fieldBytes(1, client.toByteArray()))
        if (plan.poToken != null && plan.poToken.isNotEmpty()) {
            context.write(Proto.fieldBytes(2, plan.poToken))
        }

        val body = ByteArrayOutputStream()
        body.write(Proto.fieldBytes(1, state.toByteArray()))
        if (followUp) {
            body.write(Proto.fieldBytes(2, Proto.formatId(video)))
            if (audio != null) body.write(Proto.fieldBytes(2, Proto.formatId(audio)))
            body.write(Proto.fieldVarint(4, playerTimeMs))
        }
        body.write(Proto.fieldBytes(5, plan.ustreamerConfig))
        if (audio != null) body.write(Proto.fieldBytes(16, Proto.formatId(audio)))
        body.write(Proto.fieldBytes(17, Proto.formatId(video)))
        body.write(Proto.fieldBytes(19, context.toByteArray()))
        return body.toByteArray()
    }

    private fun withParameters(base: String, requestNumber: Int): String {
        var url = base
        if (!url.contains("alr=")) url += if (url.contains('?')) "&alr=yes" else "?alr=yes"
        if (!url.contains("cpn=")) url += "&cpn=$cpn"
        url += "&rn=$requestNumber"
        return url
    }

    private fun readUmpInt(source: BufferedSource): Int? {
        if (!source.request(1)) return null
        val first = source.readByte().toInt() and 0xff
        return when {
            first < 128 -> first
            first < 192 -> (first and 0x3f) + 64 * (source.readByte().toInt() and 0xff)
            first < 224 -> (first and 0x1f) + 32 * ((source.readByte().toInt() and 0xff) +
                256 * (source.readByte().toInt() and 0xff))
            first < 240 -> (first and 0x0f) + 16 * ((source.readByte().toInt() and 0xff) +
                256 * ((source.readByte().toInt() and 0xff) + 256 * (source.readByte().toInt() and 0xff)))
            else -> (source.readByte().toInt() and 0xff) + 256 * ((source.readByte().toInt() and 0xff) +
                256 * ((source.readByte().toInt() and 0xff) + 256 * (source.readByte().toInt() and 0xff)))
        }
    }

    private fun printable(data: ByteArray): String {
        val text = String(data, Charsets.ISO_8859_1)
        val cleaned = text.filter { it.code in 32..126 }
        return cleaned.ifBlank { "0x" + data.joinToString("") { "%02x".format(it) } }
    }
}

/** Turns one SABR track queue into an ExoPlayer [DataSource]. */
class SabrDataSource(private val session: SabrSession, private val audio: Boolean) : DataSource {

    private val queue: ByteQueue = if (audio) session.audioQueue else session.videoQueue
    private var position = 0L
    private var opened = false
    private var listener: TransferListener? = null
    private var listenerSpec: DataSpec? = null

    override fun addTransferListener(transferListener: TransferListener) {
        listener = transferListener
    }

    override fun open(dataSpec: DataSpec): Long {
        session.start()
        if (dataSpec.position != position) {
            throw IOException("SABR: القفز غير مدعوم بعد (طلب الموضع ${dataSpec.position})")
        }
        opened = true
        listenerSpec = dataSpec
        return C.LENGTH_UNSET.toLong()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (!opened) throw IOException("SABR: قراءة قبل الفتح")
        val read = queue.read(buffer, offset, length)
        if (read > 0) {
            position += read
            val spec = listenerSpec
            if (spec != null) listener?.onBytesTransferred(this, spec, true, read)
        }
        return read
    }

    override fun getUri(): android.net.Uri = android.net.Uri.parse("sabr://${session.hashCode()}")

    override fun close() {
        opened = false
    }
}
