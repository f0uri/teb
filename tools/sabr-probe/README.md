# SABR probe (protocol-level)

Standalone Python probe that drives YouTube's SABR/UMP streaming endpoint the same way
`org.schabi.newpipe.extractor.services.youtube.sabr.YoutubeSabrSession.requestOnce` does.
It is a measurement harness, not app code. Nothing in the app depends on it.

It exists to answer one question before we commit to the PipePipeExtractor migration:

> does the SABR path actually return media for a video, from a plain HTTP client,
> without a browser and without a PO token?

## What it does

1. Fetches a player response from `youtubei/v1/player` for the given client.
2. Reads `streamingData.serverAbrStreamingUrl`, `playerConfig...videoPlaybackUstreamerConfig`
   and the adaptive formats.
3. Builds the SABR request body with the same field numbers as
   `YoutubeSabrRequestHelper.buildMediaRequest` (`clientAbrState` = 1, selected format ids = 2,
   player time = 4, ustreamer config = 5, preferred audio = 16, preferred video = 17,
   `streamerContext` = 19 with client info in 1 and PO token in 2).
4. POSTs it with `Content-Type: application/x-protobuf`, `Accept: application/vnd.yt-ump`,
   `alr=yes&cpn=<cpn>&rn=<n>`.
5. Parses the UMP envelope (own compact int format, not protobuf varints) and counts
   MEDIA_HEADER (20), MEDIA (21) and MEDIA_END (22) parts.

`MEDIA_END` count is the equivalent of `RequestResult.getSegmentCount()`.

## Usage

```bash
python3 probe.py <videoId> [CLIENT] [STREAMER_CLIENT_ID]      # first request
FOLLOW=1 PT=5000 python3 probe.py <videoId> ANDROID_VR 28     # follow-up / seek request
```

`STREAMER_CLIENT_ID` is the client id sent in `streamerContext.clientInfo` field 16
(ANDROID_VR = 28, MWEB = 2, WEB = 1).

## Measured results (2026-12-20, datacenter IP, no cookies, no PO token)

| case | result |
| --- | --- |
| ANDROID_VR player response, video `dQw4w9WgXcQ` | playable, 27 formats with `url`, `serverAbrStreamingUrl` present |
| SABR request, streamer client id 28 | HTTP 200 `application/vnd.yt-ump`, **5 segments**, 402,991 bytes, 402,346 media bytes |
| follow-up request `rn=1`, player time 5000 ms, both format ids selected | HTTP 200, **5 segments**, 815,985 bytes |
| first MEDIA payload | starts `00000018 66747970 64617368` = `ftyp`/`dash`/`iso6`/`mp41`, a real fMP4 init segment |
| SABR request, streamer client id 2 (MWEB) against the same ANDROID_VR URL | HTTP 200, **0 segments**, SABR_ERROR part: `sabr.no_audio_selected` |
| 12 popular videos, ANDROID_VR player response from this IP | 1 playable, 11 `LOGIN_REQUIRED` with no `streamingData` at all |
| MWEB / WEB / TVHTML5 player response, anonymous, same IP | `UNPLAYABLE`, no `streamingData` |

## What this establishes

* SABR delivers real media to a plain HTTP client. No browser, no cookies, no PO token
  needed when the player response itself was obtained anonymously.
* The streamer client id must match the client that produced the player response.
  The library hardcodes MWEB (`MWEB_CLIENT_ID = 2`), so feeding it an ANDROID_VR player
  response returns `sabr.no_audio_selected` and zero segments. This is an integration
  constraint for the bridge, not a protocol failure.
* SABR does **not** fix videos that the player endpoint refuses outright
  (`LOGIN_REQUIRED` / bot check). Those return no `streamingData`, hence no
  `serverAbrStreamingUrl`, hence nothing to stream. That failure is upstream of SABR and
  is a PO token / client identity problem.
