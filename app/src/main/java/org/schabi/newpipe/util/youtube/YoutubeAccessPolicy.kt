package org.schabi.newpipe.util.youtube

import java.util.concurrent.CancellationException
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException

enum class YoutubeAccessWay(val id: String, val label: String) {
    NATIVE("visionos-native-standard-v1", "VISIONOS 1.04 / NewPipe"),
    WEBKIT("visionos-webkit-standard-v1", "VISIONOS 1.02 / WebKit");

    companion object {
        fun fromId(id: String?): YoutubeAccessWay? = entries.firstOrNull { it.id == id }
    }
}

data class YoutubeAccessSelection(
    val schema: Int = 1,
    val wayId: String,
    val deliveryPolicy: String = "standard",
    val lastDelivery: String = "HTTP"
) {
    fun way(): YoutubeAccessWay? = if (schema == 1 && deliveryPolicy == "standard") YoutubeAccessWay.fromId(wayId) else null
}

interface YoutubeAccessStore {
    fun load(): YoutubeAccessSelection?
    fun save(selection: YoutubeAccessSelection)
    fun clear()
}

class YoutubeAccessUnavailableException(cause: Exception?, val attempted: Int) : ExtractionException(
    "All compatible YouTube methods are unavailable or temporarily excluded; attempts=$attempted",
    cause
)

class YoutubeSabrOnlyException : java.io.IOException("This extractor cannot play a SABR-only response")

object YoutubeAccessFailure {
    fun allowsFallback(error: Throwable): Boolean {
        // Only typed extraction verdicts are accepted. Network, cancellation, private/removed,
        // rate limiting and arbitrary error-message strings do not authorize a profile switch.
        val causes = generateSequence(error) { it.cause }.take(16).toList()
        if (causes.any { it is CancellationException || it is InterruptedException || it is java.io.InterruptedIOException || it is java.net.UnknownHostException || it is java.net.SocketException }) return false
        return causes.any { it is SignInConfirmNotBotException || it is YoutubeSabrOnlyException }
    }
}

class YoutubeAccessPolicy(private val store: YoutubeAccessStore, private val clock: () -> Long) {
    private val excludedUntil = mutableMapOf<YoutubeAccessWay, Long>()

    @Volatile var epoch: Long = 0
        private set

    data class Acquired<T>(val value: T, val way: YoutubeAccessWay, val epoch: Long)

    @Synchronized
    fun candidates(): List<YoutubeAccessWay> {
        val preferred = store.load()?.way() ?: YoutubeAccessWay.NATIVE
        return (listOf(preferred) + YoutubeAccessWay.entries.filter { it != preferred })
            .filter { (excludedUntil[it] ?: 0) <= clock() }
    }

    @Synchronized
    fun reject(way: YoutubeAccessWay, ticketEpoch: Long) {
        if (ticketEpoch == epoch) excludedUntil[way] = clock() + COOLDOWN_MILLIS
    }

    @Synchronized
    fun confirm(way: YoutubeAccessWay, ticketEpoch: Long, delivery: String): Boolean {
        if (ticketEpoch != epoch || (excludedUntil[way] ?: 0) > clock() || delivery !in setOf("HTTP", "DASH", "HLS")) return false
        val selection = YoutubeAccessSelection(wayId = way.id, lastDelivery = delivery)
        if (store.load() != selection) store.save(selection)
        return true
    }

    @Synchronized
    fun reset() {
        epoch++
        excludedUntil.clear()
        store.clear()
    }

    fun <T> acquire(operation: (YoutubeAccessWay) -> T): Acquired<T> {
        val ticketEpoch = synchronized(this) { epoch }
        val ways = candidates()
        var lastFailure: Exception? = null
        var attempted = 0
        for (way in ways) {
            if (Thread.currentThread().isInterrupted) throw InterruptedException()
            if (synchronized(this) { epoch != ticketEpoch }) throw CancellationException("YouTube selection reset")
            if (way !in candidates()) continue
            try {
                attempted++
                return Acquired(operation(way), way, ticketEpoch)
            } catch (error: Exception) {
                if (!YoutubeAccessFailure.allowsFallback(error)) throw error
                reject(way, ticketEpoch)
                lastFailure = error
            }
        }
        throw YoutubeAccessUnavailableException(lastFailure, attempted)
    }

    companion object {
        const val COOLDOWN_MILLIS = 10 * 60 * 1000L
    }
}

/** Preparation, buffering, pause, seeks and position changes alone are not playback proof. */
class YoutubePlaybackProof {
    private var identity: Any? = null
    private var lastTime = 0L
    private var lastPosition = 0L
    private var continuousMillis = 0L
    private var confirmed = false

    fun sample(key: Any, now: Long, position: Long, playing: Boolean, rendered: Boolean, speed: Float): Boolean {
        if (identity !== key) {
            identity = key
            continuousMillis = 0
            lastTime = now
            lastPosition = position
            confirmed = false
            return false
        }
        if (confirmed) return false
        val elapsed = now - lastTime
        val advanced = position - lastPosition
        lastTime = now
        lastPosition = position
        if (!playing || !rendered || elapsed !in 1..1500 || advanced <= 0 || advanced > elapsed * speed.coerceIn(0.1f, 16f) + 750) {
            continuousMillis = 0
            return false
        }
        continuousMillis += elapsed
        if (continuousMillis < 5000) return false
        confirmed = true
        return true
    }
}
