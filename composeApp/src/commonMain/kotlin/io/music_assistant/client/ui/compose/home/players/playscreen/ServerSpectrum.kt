package io.music_assistant.client.ui.compose.home.players.playscreen

import co.touchlab.kermit.Logger
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.http.encodeURLParameter
import io.ktor.websocket.Frame
import io.ktor.websocket.readBytes
import io.ktor.websocket.readText
import io.music_assistant.client.api.ServiceClient
import io.music_assistant.client.utils.SessionState
import io.music_assistant.client.utils.authenticatedToken
import io.music_assistant.client.utils.myJson
import io.music_assistant.sendspin.api.MonotonicClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The sound of a player that is not this device, from the "MilkDrop Visualizer" plugin of the server
 * (`/milkdrop_visualizer`, server 2.11). The plugin sends the samples up to 5 s early, with the server time
 * at which they are heard. Without the plugin, [read] gives nothing and the loudness moves the picture.
 * Not thread safe: call [follow] and [read] on the UI thread.
 */
class ServerSpectrum(
    private val apiClient: ServiceClient,
    private val httpClient: HttpClient,
    private val clock: MonotonicClock,
) : SpectrumSource {
    private val log = Logger.withTag("ServerSpectrum")
    private val waves = WaveTimeline()

    /** Receives the sound of [playerId] until the caller cancels it. */
    suspend fun follow(playerId: String) {
        try {
            apiClient.sessionState.map(::address).distinctUntilChanged().collectLatest { address ->
                while (address != null) {
                    try {
                        receive(address, playerId)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        log.i { "No sound from the server: ${e.message}" }
                    }
                    waves.clear()
                    delay(RETRY_MS)
                }
            }
        } finally {
            waves.clear()
        }
    }

    override fun read(bands: FloatArray): Boolean = waves.read(clock.nowMicros(), bands)

    private data class Address(val url: String, val token: String)

    private fun address(state: SessionState): Address? = (state as? SessionState.Connected.Direct)?.let { direct ->
        direct.authenticatedToken()?.let { Address("${direct.connectionInfo.wsUrl}/milkdrop_visualizer", it) }
    }

    private suspend fun receive(address: Address, playerId: String) = coroutineScope {
        httpClient.webSocket("${address.url}?player=${playerId.encodeURLParameter()}") {
            send(text("auth") { put("token", JsonPrimitive(address.token)) })
            val probes = launch {
                var sent = 0
                while (true) {
                    // The server closes a connection whose first message is not the sign-in.
                    delay(if (sent++ < FIRST_PROBES) FIRST_PROBE_MS else PROBE_MS)
                    val payload = buildJsonObject { put("client_transmitted", JsonPrimitive(clock.nowMicros())) }
                    send(text("client/time") { put("payload", payload) })
                }
            }
            for (frame in incoming) {
                when (frame) {
                    is Frame.Binary -> waves.add(frame.readBytes())
                    is Frame.Text -> onText(frame.readText())
                    else -> Unit
                }
            }
            probes.cancel()
        }
    }

    private fun onText(text: String) {
        val message = myJson.parseToJsonElement(text).jsonObject
        when (message["type"]?.jsonPrimitive?.content) {
            "server/time" -> (message["payload"] as? JsonObject)?.let { payload ->
                fun micros(key: String) = payload[key]?.jsonPrimitive?.long
                val sent = micros("client_transmitted") ?: return
                val server = micros("server_received") ?: return
                waves.setClock(sentMicros = sent, serverMicros = server, receivedMicros = clock.nowMicros())
            }

            "stream/clear", "stream/end" -> waves.clearSound()
        }
    }

    private fun text(type: String, content: JsonObjectBuilder.() -> Unit) = Frame.Text(
        buildJsonObject {
            put("type", JsonPrimitive(type))
            content()
        }.toString(),
    )

    private companion object {
        const val RETRY_MS = 30_000L
        const val FIRST_PROBES = 5
        const val FIRST_PROBE_MS = 300L
        const val PROBE_MS = 10_000L
    }
}

/** The samples that the server sent, on the time line of the server. */
internal class WaveTimeline {
    /** [endMicros] is the server time at which the last sample is heard. */
    private class Wave(val endMicros: Long, val frame: ByteArray)

    private val waves = ArrayDeque<Wave>()
    private val analyzers = mutableMapOf<Int, Pair<SpectrumAnalyzer, FloatArray>>()

    /** Server time minus the time of this device, from the fastest answer so far. */
    private var offsetMicros: Long? = null
    private var bestTripMicros = Long.MAX_VALUE

    fun setClock(sentMicros: Long, serverMicros: Long, receivedMicros: Long) {
        val trip = receivedMicros - sentMicros
        // The two clocks drift, so an old answer loses its value.
        bestTripMicros = if (bestTripMicros == Long.MAX_VALUE) bestTripMicros else bestTripMicros + TRIP_AGING_MICROS
        if (trip > bestTripMicros) return
        bestTripMicros = trip
        offsetMicros = serverMicros - (sentMicros + receivedMicros) / 2
    }

    fun add(frame: ByteArray) {
        if (frame.size != HEADER + SAMPLES || frame[0] != WAVE_TAG) return
        var end = 0L
        for (i in 1 until HEADER) end = (end shl Byte.SIZE_BITS) or frame[i].toUByte().toLong()
        // The server repeats the last seconds to a new connection.
        if (waves.lastOrNull()?.let { it.endMicros >= end } == true) return
        waves.addLast(Wave(end, frame))
        if (waves.size > MAX_WAVES) waves.removeFirst()
    }

    fun clearSound() = waves.clear()

    fun clear() {
        waves.clear()
        offsetMicros = null
        bestTripMicros = Long.MAX_VALUE
    }

    /** Fills [bands] with the sound at [nowMicros] of this device. False if it is not there. */
    fun read(nowMicros: Long, bands: FloatArray): Boolean {
        val heard = nowMicros + (offsetMicros ?: return false)
        // Keeps what the next window can still need.
        while (waves.size > MAX_WINDOW && waves[MAX_WINDOW].endMicros < heard) waves.removeFirst()
        val current = waves.indexOfFirst { it.endMicros >= heard }
        if (current < 1 || waves[current].endMicros - heard > MAX_GAP_MICROS) return false
        val spacing = waves[current].endMicros - waves[current - 1].endMicros
        if (spacing > MAX_GAP_MICROS) return false
        val sampleRate = (SAMPLES * 1_000_000f / spacing).roundToInt()
        // The same time span at every rate, so the bass keeps its resolution.
        var count = 2
        while (count < MAX_WINDOW && count * SAMPLES * BASE_RATE < BASE_WINDOW * (sampleRate - RATE_SLACK)) count *= 2
        val (analyzer, window) = analyzers.getOrPut(count) {
            SpectrumAnalyzer(count * SAMPLES) to FloatArray(count * SAMPLES)
        }
        for (part in 0 until count) {
            val index = current - count + 1 + part
            val wave = waves.getOrNull(index)
                ?.takeIf { abs(waves[current].endMicros - it.endMicros - (count - 1 - part) * spacing) < spacing / 2 }
            for (i in 0 until SAMPLES) {
                window[part * SAMPLES + i] = wave?.let { (it.frame[HEADER + i].toUByte().toInt() - ZERO) / SCALE } ?: 0f
            }
        }
        analyzer.analyze(window, sampleRate, bands)
        return true
    }

    private companion object {
        const val WAVE_TAG: Byte = 22
        const val HEADER = 9
        const val SAMPLES = 1024
        const val ZERO = 128
        const val SCALE = 127f
        const val BASE_WINDOW = 2048L
        const val BASE_RATE = 48_000L
        const val RATE_SLACK = 1_000

        /** Eight parts are 43 ms at 192 kHz. */
        const val MAX_WINDOW = 8

        /** 5 s at 192 kHz. */
        const val MAX_WAVES = 1_200
        const val MAX_GAP_MICROS = 100_000L
        const val TRIP_AGING_MICROS = 200L
    }
}
