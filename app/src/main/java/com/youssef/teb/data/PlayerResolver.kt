package com.youssef.teb.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Resolves direct (non-ciphered) stream URLs for a video.
 *
 * YouTube gates playback per client identity. We ask one client at a time and take the
 * first answer that comes back playable: ANDROID_VR, then IOS, then TVHTML5. All three
 * return plain `url` fields (no signatureCipher), which ExoPlayer can read as-is.
 *
 * Adaptive video + adaptive audio are preferred (1080p down), muxed formats are the
 * last resort.
 */
object PlayerResolver {

    private const val KEY = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"
    private const val ENDPOINT = "https://www.youtube.com/youtubei/v1/player"
    private val JSON = "application/json".toMediaType()

    /** The user's network is being asked to prove it is not a bot. Carries the raw report. */
    class BlockedException(message: String, val report: String = "") : Exception(message)

    class UnavailableException(message: String, val report: String = "") : Exception(message)

    data class Attempt(val client: String, val status: String, val reason: String)

    data class Resolved(
        val client: String,
        val title: String,
        val channel: String,
        val durationSeconds: Long,
        val thumbnail: String?,
        val options: List<StreamOption>
    )

    private class Client(
        val name: String,
        val version: String,
        val headerId: String,
        val userAgent: String,
        val context: JSONObject
    )

    private fun client(
        name: String,
        version: String,
        headerId: String,
        userAgent: String,
        configure: JSONObject.() -> Unit
    ): Client {
        val client = JSONObject()
            .put("clientName", name)
            .put("clientVersion", version)
            .put("hl", "ar")
            .put("gl", "MA")
        client.configure()
        return Client(name, version, headerId, userAgent, client)
    }

    private val clients: List<Client> by lazy {
        listOf(
            client(
                name = "ANDROID_VR",
                version = "1.65.10",
                headerId = "28",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12; GB) gzip"
            ) {
                put("androidSdkVersion", 32)
                put("deviceMake", "Oculus")
                put("deviceModel", "Quest 3")
                put("osName", "Android")
                put("osVersion", "12")
            },
            client(
                name = "IOS",
                version = "20.10.4",
                headerId = "5",
                userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
            ) {
                put("deviceMake", "Apple")
                put("deviceModel", "iPhone16,2")
                put("osName", "iPhone")
                put("osVersion", "18.3.2.22D82")
            },
            client(
                name = "TVHTML5",
                version = "7.20241201.18.00",
                headerId = "7",
                userAgent = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/25.lts.1 (unlike Gecko) v8/8.8.278.8-jit gles Starboard/17"
            ) {
                put("platform", "TV")
            }
        )
    }

    private fun request(client: Client, videoId: String, poToken: String? = null): JSONObject? {
        val body = JSONObject()
            .put("context", JSONObject().put("client", client.context))
            .put("videoId", videoId)
            .put("contentCheckOk", true)
            .put("racyCheckOk", true)
        if (!poToken.isNullOrBlank()) {
            body.put("serviceIntegrityDimensions", JSONObject().put("poToken", poToken))
        }

        val request = okhttp3.Request.Builder()
            .url("$ENDPOINT?key=$KEY&prettyPrint=false")
            .post(body.toString().toRequestBody(JSON))
            .header("Content-Type", "application/json")
            .header("X-YouTube-Client-Name", client.headerId)
            .header("X-YouTube-Client-Version", client.version)
            .header("User-Agent", client.userAgent)
            .header("Accept-Language", "ar,en;q=0.8")
            .header("Origin", "https://www.youtube.com")
            .build()

        return YouTubeHttp.client.newCall(request).execute().use { response ->
            val text = response.body?.string() ?: return@use null
            if (text.isBlank()) return@use null
            runCatching { JSONObject(text) }.getOrNull()
        }
    }

    private fun optionsOf(
        json: JSONObject,
        client: Client,
        poToken: String?
    ): List<StreamOption> {
        val userAgent = client.userAgent
        val streaming = json.optJSONObject("streamingData") ?: return emptyList()

        // Live streams (and some premieres) only ship an HLS manifest.
        val hls = streaming.optString("hlsManifestUrl").takeIf { it.isNotBlank() }
        if (hls != null) {
            return listOf(StreamOption("مباشر", null, null, hls, 0, userAgent))
        }
        val adaptive = streaming.optJSONArray("adaptiveFormats")
        val muxed = streaming.optJSONArray("formats")

        var bestAudio: String? = null
        var bestAudioBitrate = -1
        val byHeight = LinkedHashMap<Int, Pair<String, Int>>()

        if (adaptive != null) {
            for (index in 0 until adaptive.length()) {
                val format = adaptive.optJSONObject(index) ?: continue
                val url = format.optString("url").takeIf { it.isNotBlank() } ?: continue
                val mime = format.optString("mimeType")
                val bitrate = format.optInt("bitrate", 0)
                when {
                    mime.startsWith("audio/") -> {
                        if (bitrate > bestAudioBitrate) {
                            bestAudioBitrate = bitrate
                            bestAudio = url
                        }
                    }
                    mime.startsWith("video/") -> {
                        val height = format.optInt("height", 0)
                        if (height <= 0 || height > 1080) continue
                        val previous = byHeight[height]
                        if (previous == null || bitrate > previous.second) {
                            byHeight[height] = url to bitrate
                        }
                    }
                }
            }
        }

        val out = ArrayList<StreamOption>()
        if (bestAudio != null) {
            for ((height, entry) in byHeight) {
                out.add(StreamOption("${height}p", entry.first, bestAudio, null, height, userAgent))
            }
        }
        if (muxed != null) {
            for (index in 0 until muxed.length()) {
                val format = muxed.optJSONObject(index) ?: continue
                val url = format.optString("url").takeIf { it.isNotBlank() } ?: continue
                val height = format.optInt("height", 0)
                if (height <= 0 || height > 1080) continue
                if (out.any { it.height == height }) continue
                out.add(StreamOption("${height}p", null, null, url, height, userAgent))
            }
        }
        val direct = out.sortedByDescending { it.height }
        // SABR stays available as the last resort even when plain urls exist: a googlevideo
        // url can still be refused (403) on the device, and the streamer endpoint is then the
        // only path left. PlayerHolder walks the list, so SABR is tried after every quality.
        val sabr = sabrOption(json, client, poToken)
        return if (sabr != null) direct + sabr else direct
    }

    /**
     * Builds the SABR plan for a player response that ships `serverAbrStreamingUrl` instead
     * of per-format urls. The streamer client id is the id of the client that produced this
     * very response: the endpoint rejects a mismatched identity with `sabr.no_audio_selected`
     * and zero segments (measured, see tools/sabr-probe/README.md).
     */
    private fun sabrOption(json: JSONObject, client: Client, poToken: String?): StreamOption? {
        val streaming = json.optJSONObject("streamingData") ?: return null
        val sabrUrl = streaming.optString("serverAbrStreamingUrl").takeIf { it.isNotBlank() } ?: return null
        val ustreamer = json.optJSONObject("playerConfig")
            ?.optJSONObject("mediaCommonConfig")
            ?.optJSONObject("mediaUstreamerRequestConfig")
            ?.optString("videoPlaybackUstreamerConfig")
            ?.takeIf { it.isNotBlank() } ?: return null

        val adaptive = streaming.optJSONArray("adaptiveFormats") ?: return null
        val formats = ArrayList<SabrFormat>(adaptive.length())
        for (index in 0 until adaptive.length()) {
            val format = adaptive.optJSONObject(index) ?: continue
            val itag = format.optInt("itag", 0)
            if (itag <= 0) continue
            formats.add(
                SabrFormat(
                    itag = itag,
                    lastModified = format.optString("lastModified").toLongOrNull() ?: 0L,
                    xtags = format.optString("xtags").takeIf { it.isNotBlank() },
                    mime = format.optString("mimeType"),
                    bitrate = format.optInt("bitrate", 0),
                    width = format.optInt("width", 0),
                    height = format.optInt("height", 0),
                    audioTrackId = format.optJSONObject("audioTrack")?.optString("id")
                        ?.takeIf { it.isNotBlank() }
                )
            )
        }
        if (formats.isEmpty()) return null

        // Prefer H.264 video (widest device support) under 1080p, and AAC audio.
        val video = formats
            .filter { it.isVideo && it.height in 1..1080 }
            .sortedWith(compareByDescending<SabrFormat> { it.mime.contains("avc1") }.thenByDescending { it.height })
            .firstOrNull() ?: return null
        val audio = formats
            .filter { it.isAudio }
            .sortedWith(compareByDescending<SabrFormat> { it.mime.contains("mp4a") }.thenByDescending { it.bitrate })
            .firstOrNull()

        val decodedConfig = runCatching {
            val normalized = ustreamer.replace('-', '+').replace('_', '/')
            val padded = normalized + "=".repeat((4 - normalized.length % 4) % 4)
            android.util.Base64.decode(padded, android.util.Base64.DEFAULT)
        }.getOrNull() ?: return null

        return StreamOption(
            label = "SABR " + video.height + "p",
            videoUrl = null,
            audioUrl = null,
            muxedUrl = null,
            height = video.height,
            userAgent = client.userAgent,
            sabr = SabrPlan(
                videoId = json.optJSONObject("videoDetails")?.optString("videoId").orEmpty(),
                clientName = client.name,
                clientId = client.headerId.toIntOrNull() ?: 28,
                clientVersion = client.version,
                url = sabrUrl,
                ustreamerConfig = decodedConfig,
                formats = formats,
                video = video,
                audio = audio,
                visitorData = json.optJSONObject("responseContext")?.optString("visitorData")
                    ?.takeIf { it.isNotBlank() } ?: InnerTube.visitorId(),
                userAgent = client.userAgent,
                poToken = null
            )
        )
    }

    /**
     * Asks the clients in order. Throws [BlockedException] when every client answered
     * with a bot check, [UnavailableException] when the video itself is not playable.
     *
     * When the first round is blocked we mint a new visitorData and try the chain once
     * more, because the gate is often tied to the visitor id rather than to the video.
     */
    fun resolve(videoId: String, poToken: String? = null): Resolved {
        val attempts = ArrayList<Attempt>()

        round(videoId, attempts, poToken = poToken)?.let { return it.withSabr(videoId, poToken) }

        val blocked = attempts.any {
            it.status.equals("LOGIN_REQUIRED", true) || it.reason.contains("bot", true)
        }
        if (blocked) {
            runCatching { InnerTube.freshVisitor() }
            round(videoId, attempts, round = 2, poToken = poToken)
                ?.let { return it.withSabr(videoId, poToken) }
        }

        val report = buildString {
            append("videoId=").append(videoId).append('\n')
            append("visitor=").append(InnerTube.visitorId()?.take(12).orEmpty()).append('…').append('\n')
            for (attempt in attempts) {
                append(attempt.client).append(" → ").append(attempt.status)
                if (attempt.reason.isNotBlank()) append(" | ").append(attempt.reason)
                append('\n')
            }
        }.trim()

        if (blocked) throw BlockedException("blocked", report)
        throw UnavailableException("unavailable", report)
    }

    /**
     * SABR always runs on the ANDROID_VR identity.
     *
     * The streamer endpoint only answers a client id that matches the response that produced
     * the streaming url, and 28 is the identity that measured non-zero segments in
     * tools/sabr-probe/README.md. Inheriting whichever client happened to answer first is what
     * produced "0 segments (IOS, clientId=5)" on the device, so the plan is rebuilt here with
     * ANDROID_VR unless ANDROID_VR is already the client that resolved the video.
     */
    private fun Resolved.withSabr(videoId: String, poToken: String?): Resolved {
        val direct = options.filter { it.sabr == null }
        val existing = options.firstOrNull { it.sabr != null }
        val sabr = if (client == "ANDROID_VR" && existing != null) {
            listOf(existing)
        } else {
            sabrOnAndroidVr(videoId, poToken).ifEmpty { listOfNotNull(existing) }
        }
        return copy(options = direct + sabr)
    }

    private fun sabrOnAndroidVr(videoId: String, poToken: String?): List<StreamOption> {
        val client = clients.first { it.name == "ANDROID_VR" }
        val json = runCatching { request(client, videoId, poToken) }.getOrNull() ?: return emptyList()
        val status = json.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
        if (status != "OK") return emptyList()
        return sabrOption(json, client, poToken)?.let { listOf(it) } ?: emptyList()
    }

    private fun round(
        videoId: String,
        attempts: MutableList<Attempt>,
        round: Int = 1,
        poToken: String? = null
    ): Resolved? {
        for ((index, client) in clients.withIndex()) {
            if (index > 0) {
                // Small backoff between clients so a rejected identity is not hammered.
                runCatching { Thread.sleep(350L * index) }
            }

            val json = runCatching { request(client, videoId, poToken) }.getOrNull()
            if (json == null) {
                attempts.add(Attempt(client.name + "#" + round, "NO_RESPONSE", ""))
                continue
            }

            val playability = json.optJSONObject("playabilityStatus")
            val status = playability?.optString("status").orEmpty().ifBlank { "UNKNOWN" }
            val reason = playability?.optString("reason").orEmpty()
            if (status != "OK") {
                attempts.add(Attempt(client.name + "#" + round, status, reason))
                continue
            }

            val options = optionsOf(json, client, poToken)
            if (options.isEmpty()) {
                val streaming = json.optJSONObject("streamingData")
                val why = when {
                    streaming == null -> "بلا streamingData إطلاقاً (الفيديو محجوب قبل البث)"
                    streaming.optString("serverAbrStreamingUrl").isNotBlank() ->
                        "SABR متاح لكن إعداد ustreamer ناقص"
                    else -> "streamingData بلا روابط وبلا SABR"
                }
                attempts.add(Attempt(client.name + "#" + round, "NO_STREAMS", why))
                continue
            }

            val details = json.optJSONObject("videoDetails")
            val thumbnails = details?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            val thumbnail = if (thumbnails != null && thumbnails.length() > 0) {
                thumbnails.optJSONObject(thumbnails.length() - 1)?.optString("url")
            } else {
                null
            }
            attempts.add(Attempt(client.name + "#" + round, status, ""))
            return Resolved(
                client = client.name,
                title = details?.optString("title").orEmpty(),
                channel = details?.optString("author").orEmpty(),
                durationSeconds = details?.optString("lengthSeconds")?.toLongOrNull() ?: 0L,
                thumbnail = thumbnail,
                options = options
            )
        }
        return null
    }
}
