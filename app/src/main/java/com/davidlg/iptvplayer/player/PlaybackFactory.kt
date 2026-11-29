@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.davidlg.iptvplayer.player

import android.content.Context
import android.util.Base64
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import com.davidlg.iptvplayer.data.JsonKv
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.davidlg.iptvplayer.data.Channel
import com.davidlg.iptvplayer.data.IptvRepository
import org.json.JSONObject
import java.net.URLDecoder

/** Crea el reproductor y prepara cada canal (HLS, DASH/MPD, TS, ClearKey y Widevine). */
object PlaybackFactory {

    /** User-Agent personalizado (Ajustes > Red). Vacío = el de la lista / por defecto. */
    @Volatile var userAgentOverride: String = ""

    /** Fábrica de renderizadores con decodificador (HW / HW+ / SW) y passthrough HDMI según los ajustes. */
    private class DlRenderers(ctx: Context, private val passthrough: Boolean) : DefaultRenderersFactory(ctx) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink? {
            val b = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            // Sin passthrough: solo PCM (el reproductor decodifica el audio). Con passthrough: bitstream si el HDMI lo admite.
            if (!passthrough) b.setAudioCapabilities(AudioCapabilities.DEFAULT_AUDIO_CAPABILITIES)
            return b.build()
        }
    }

    /**
     * Crea el reproductor aplicando los ajustes reales del perfil (playbackPrefs):
     * decoder (hw | hwplus | sw), passthrough (on | off), matchFps (on | off), bufferMs, ua.
     */
    fun newPlayer(ctx: Context, pp: JsonKv = JsonKv(), effects: Boolean = true): ExoPlayer {
        val bufMs = pp.int("bufferMs", 3000).coerceIn(500, 30_000)
        val load = DefaultLoadControl.Builder()
            .setBufferDurationsMs(maxOf(15_000, bufMs * 2), maxOf(50_000, bufMs * 4), maxOf(1_500, bufMs / 2), bufMs)
            .build()
        userAgentOverride = pp.str("ua", "")
        val rf = DlRenderers(ctx, pp.str("passthrough", "off") == "on").setEnableDecoderFallback(true)
        when (pp.str("decoder", "hw")) {
            "hwplus" -> rf.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            "sw" -> rf.setMediaCodecSelector { mime, secure, tunneling ->
                MediaCodecSelector.DEFAULT.getDecoderInfos(mime, secure, tunneling).sortedBy { if (it.softwareOnly) 0 else 1 }
            }
        }
        val p = ExoPlayer.Builder(ctx, rf).setLoadControl(load).build().apply { playWhenReady = true }
        // Igualar velocidad de fotogramas: el TV cambia a 24/25/30/50/60 Hz según el stream (Surface.setFrameRate).
        p.videoChangeFrameRateStrategy =
            if (pp.str("matchFps", "on") == "on") C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS else C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
        // Nitidez GPU (Ajustes > Reproductor > Vídeo): suave / media / fuerte.
        val amount = when (pp.str("sharp", "off")) { "low" -> 0.3f; "mid" -> 0.6f; "high" -> 1.0f; else -> 0f }
        if (effects && amount > 0f) {
            try { p.setVideoEffects(listOf(SharpenEffect(amount))) } catch (_: Exception) {}
        }
        return p
    }

    // ---------- Utilidades DRM (equivalentes a player.js de la versión web) ----------
    private fun normHex(s: String): String =
        s.trim().removePrefix("0x").removePrefix("0X").filter { it in "0123456789abcdefABCDEF" }.lowercase()

    private fun b64uToHex(s: String): String = try {
        val bytes = Base64.decode(s.trim(), Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        bytes.joinToString("") { "%02x".format(it) }
    } catch (_: Exception) { "" }

    private fun keyToHex(s: String): String {
        val h = normHex(s)
        return if (h.length == 32) h else b64uToHex(s).ifEmpty { h }
    }

    private fun hexToB64u(hex: String): String {
        val b = ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        return Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun licenseType(c: Channel): String =
        (c.props["inputstream.adaptive.license_type"] ?: c.props["license_type"] ?: "").lowercase()

    private fun licenseValue(c: Channel): String =
        (c.props["inputstream.adaptive.license_key"] ?: c.props["license_key"]
            ?: c.props["clearkey"] ?: c.props["clear_key"] ?: "").trim()

    /** Pares kid:key en hexadecimal (admite varios separados por coma). */
    private fun clearKeys(c: Channel): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        val v = licenseValue(c)
        if (v.isNotEmpty() && !v.startsWith("http", ignoreCase = true)) {
            for (part in v.split(',')) {
                val i = part.indexOf(':')
                if (i <= 0) continue
                val kid = keyToHex(part.substring(0, i))
                val key = keyToHex(part.substring(i + 1))
                if (kid.length == 32 && key.length == 32) out.add(kid to key)
            }
        }
        if (out.isEmpty()) {
            val kid = c.props["kid"]
            val key = c.props["key"]
            if (kid != null && key != null) {
                val a = keyToHex(kid)
                val b = keyToHex(key)
                if (a.length == 32 && b.length == 32) out.add(a to b)
            }
        }
        return out
    }

    private fun parseHeaderString(s: String): Map<String, String> {
        val m = LinkedHashMap<String, String>()
        for (part in s.split('&')) {
            val z = part.indexOf('=')
            if (z <= 0) continue
            val k = part.substring(0, z).trim()
            val v = try { URLDecoder.decode(part.substring(z + 1), "UTF-8") } catch (_: Exception) { part.substring(z + 1) }
            m[k] = v
        }
        return m
    }

    private fun requestHeaders(c: Channel): Map<String, String> {
        val h = LinkedHashMap<String, String>()
        c.props["inputstream.adaptive.stream_headers"]?.let { h.putAll(parseHeaderString(it)) }
        c.props["referer"]?.takeIf { it.isNotBlank() }?.let { h["Referer"] = it }
        c.props["origin"]?.takeIf { it.isNotBlank() }?.let { h["Origin"] = it }
        h.remove("User-Agent")
        return h
    }

    private fun isMpd(c: Channel): Boolean =
        Regex("""\.mpd(?:[?#]|$)""", RegexOption.IGNORE_CASE).containsMatchIn(c.url) ||
            (c.props["inputstream.adaptive.manifest_type"] ?: "").contains("mpd", ignoreCase = true) ||
            c.props.containsKey("inputstream.adaptive.license_type")

    private fun isHls(c: Channel): Boolean =
        Regex("""\.m3u8(?:[?#]|$)""", RegexOption.IGNORE_CASE).containsMatchIn(c.url) ||
            (c.props["inputstream.adaptive.manifest_type"] ?: "").contains("hls", ignoreCase = true)

    /** true si el canal usa ClearKey o Widevine. */
    fun isDrm(c: Channel): Boolean = licenseType(c).isNotEmpty() || clearKeys(c).isNotEmpty()

    /** Configuración equivalente a configureShaka() de player.js, en JSON para el WebView con Shaka. */
    fun shakaJson(c: Channel): String {
        val o = JSONObject().put("url", c.url).put("vod", c.isVod)
        val keys = clearKeys(c)
        if (keys.isNotEmpty()) {
            val ck = JSONObject(); keys.forEach { (k, v) -> ck.put(k, v) }; o.put("clearKeys", ck)
        }
        val type = licenseType(c); val value = licenseValue(c)
        if (type.contains("widevine")) {
            val parts = value.split('|')
            if (parts.firstOrNull().orEmpty().startsWith("http", ignoreCase = true)) {
                o.put("server", parts[0])
                val h = JSONObject()
                (if (parts.size > 1) parseHeaderString(parts[1]) else emptyMap()).forEach { (k, v) -> h.put(k, v) }
                o.put("headers", h)
            }
        } else if (type.contains("clearkey") && value.startsWith("http", ignoreCase = true)) {
            o.put("clearServer", value)
        }
        return o.toString()
    }

    /** Prepara y reproduce el canal en el reproductor dado. */
    fun play(ctx: Context, player: ExoPlayer, c: Channel, startMs: Long = 0L) {
        val ua = userAgentOverride.ifBlank { c.props["user_agent"]?.takeIf { it.isNotBlank() } ?: IptvRepository.UA }
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(ua)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
            .setDefaultRequestProperties(requestHeaders(c))
        val factory = DefaultMediaSourceFactory(ctx).setDataSourceFactory(DefaultDataSource.Factory(ctx, http))

        val item = MediaItem.Builder().setUri(c.url)
        if (isMpd(c)) item.setMimeType(MimeTypes.APPLICATION_MPD)
        else if (isHls(c)) item.setMimeType(MimeTypes.APPLICATION_M3U8)

        val type = licenseType(c)
        val value = licenseValue(c)
        val keys = clearKeys(c)

        if (type.contains("widevine") || type == "com.widevine.alpha") {
            // Formato Kodi: URL|Cabeceras|Cuerpo|Respuesta
            val parts = value.split('|')
            val server = parts.firstOrNull().orEmpty()
            if (server.startsWith("http", ignoreCase = true)) {
                val hdr = if (parts.size > 1) parseHeaderString(parts[1]) else emptyMap()
                item.setDrmConfiguration(
                    MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID)
                        .setLicenseUri(server)
                        .setLicenseRequestHeaders(hdr + requestHeaders(c))
                        .setMultiSession(true)
                        .build()
                )
            }
        } else if (keys.isNotEmpty()) {
            // ClearKey con claves fijas: se responde localmente con un JWK.
            val jwk = keys.joinToString(",") { (kid, key) ->
                """{"kty":"oct","k":"${hexToB64u(key)}","kid":"${hexToB64u(kid)}"}"""
            }
            val json = """{"keys":[$jwk],"type":"temporary"}"""
            item.setDrmConfiguration(MediaItem.DrmConfiguration.Builder(C.CLEARKEY_UUID).build())
            val mgr = DefaultDrmSessionManager.Builder()
                .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                .build(LocalMediaDrmCallback(json.toByteArray()))
            factory.setDrmSessionManagerProvider(DrmSessionManagerProvider { _ -> mgr })
        } else if (type.contains("clearkey") && value.startsWith("http", ignoreCase = true)) {
            item.setDrmConfiguration(
                MediaItem.DrmConfiguration.Builder(C.CLEARKEY_UUID).setLicenseUri(value).build()
            )
        }

        player.stop()
        val source = factory.createMediaSource(item.build())
        if (startMs > 0) player.setMediaSource(source, startMs) else player.setMediaSource(source)
        player.prepare()
        player.playWhenReady = true
    }
}
