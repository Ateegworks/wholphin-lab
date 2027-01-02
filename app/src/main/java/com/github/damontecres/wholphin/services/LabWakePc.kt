package com.github.damontecres.wholphin.services

import android.content.Context
import com.github.damontecres.wholphin.util.WholphinDispatchers
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * Sahra: wakes the PC that runs the server with a Wake-on-LAN magic packet.
 *
 * [wake] is the only place in the app that sends the packet, and it must only be
 * called from a button press: never on app start, on a failed connection or from
 * background work.
 */
@Singleton
class LabWakePc
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
        enum class Result { ALREADY_ON, AWAKE, NO_ANSWER, NEEDS_ADDRESS }

        private val prefs by lazy { context.getSharedPreferences("lab_wake", Context.MODE_PRIVATE) }

        fun savedMac(serverUrl: String): String? = labHostPort(serverUrl)?.let { prefs.getString(it.first, null) }

        /** @return false if the text is not a hardware address */
        fun saveMac(
            serverUrl: String,
            text: String,
        ): Boolean {
            val host = labHostPort(serverUrl)?.first ?: return false
            val mac = labParseMac(text) ?: return false
            prefs.edit().putString(host, mac.joinToString(":") { "%02x".format(it) }).apply()
            return true
        }

        /**
         * Remembers the PC's hardware address from the TV's own neighbour table, so
         * nobody has to type it. Only reads a local file: sends nothing to the PC.
         */
        suspend fun learnMac(serverUrl: String) =
            withContext(WholphinDispatchers.IO) {
                try {
                    val host = labHostPort(serverUrl)?.first ?: return@withContext
                    // Numeric addresses only, a name would need a DNS lookup
                    if (!host.matches(Regex("[0-9.]+"))) return@withContext
                    val mac = labMacFromArp(File("/proc/net/arp").readText(), host) ?: return@withContext
                    if (mac != savedMac(serverUrl)) saveMac(serverUrl, mac)
                } catch (ex: Exception) {
                    // Newer Android versions do not allow reading it: the button asks instead
                    Timber.i("Could not read the neighbour table: %s", ex.message)
                }
            }

        /**
         * Is the server reachable? An ordinary connection test, never a wake packet.
         * Keeps trying for a few seconds because the TV's own Wi-Fi can be late after standby.
         */
        suspend fun isServerUp(
            serverUrl: String,
            patience: Duration = 7.seconds,
        ): Boolean =
            withContext(WholphinDispatchers.IO) {
                val (host, port) = labHostPort(serverUrl) ?: return@withContext true
                val start = TimeSource.Monotonic.markNow()
                while (true) {
                    if (answers(host, port)) return@withContext true
                    if (start.elapsedNow() >= patience) return@withContext false
                    delay(700.milliseconds)
                }
                @Suppress("UNREACHABLE_CODE")
                false
            }

        /** Sends the wake packet, then waits until the server answers. */
        suspend fun wake(serverUrl: String): Result =
            withContext(WholphinDispatchers.IO) {
                val (host, port) = labHostPort(serverUrl) ?: return@withContext Result.NO_ANSWER
                if (answers(host, port)) return@withContext Result.ALREADY_ON
                val mac = savedMac(serverUrl)?.let(::labParseMac) ?: return@withContext Result.NEEDS_ADDRESS
                val packet = labMagicPacket(mac)
                val awake =
                    withTimeoutOrNull(WAIT) {
                        var attempt = 0
                        while (true) {
                            // Wi-Fi can lose a broadcast, so repeat it during the first seconds
                            if (attempt++ < SENDS) send(packet, host)
                            if (answers(host, port)) break
                            delay(2.seconds)
                        }
                        true
                    }
                if (awake == true) Result.AWAKE else Result.NO_ANSWER
            }

        private fun send(
            packet: ByteArray,
            host: String,
        ) {
            val targets = broadcastAddresses() + listOfNotNull(runCatching { InetAddress.getByName(host) }.getOrNull())
            DatagramSocket().use { socket ->
                socket.broadcast = true
                targets.forEach { target ->
                    try {
                        socket.send(DatagramPacket(packet, packet.size, target, WOL_PORT))
                    } catch (ex: Exception) {
                        Timber.w(ex, "Wake packet not sent to %s", target)
                    }
                }
            }
        }

        private fun broadcastAddresses(): List<InetAddress> =
            NetworkInterface
                .getNetworkInterfaces()
                .toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.interfaceAddresses }
                .filter { it.address is Inet4Address }
                .mapNotNull { it.broadcast }
                .plus(InetAddress.getByName("255.255.255.255"))
                .distinct()

        private fun answers(
            host: String,
            port: Int,
        ): Boolean =
            try {
                Socket().use { it.connect(InetSocketAddress(host, port), 2_000) }
                true
            } catch (_: Exception) {
                false
            }

        companion object {
            private const val WOL_PORT = 9
            private const val SENDS = 5
            private val WAIT = 60.seconds
        }
    }

fun labHostPort(serverUrl: String): Pair<String, Int>? =
    runCatching {
        val uri = URI(serverUrl.trim())
        val port = if (uri.port > 0) uri.port else if (uri.scheme == "https") 443 else 80
        uri.host?.let { it to port }
    }.getOrNull()

/** Accepts AA:BB:CC:DD:EE:FF, AA-BB-... or the 12 digits alone. */
fun labParseMac(text: String): ByteArray? {
    val hex = text.filterNot { it == ':' || it == '-' || it.isWhitespace() }
    if (hex.length != 12 || hex.any { it.digitToIntOrNull(16) == null }) return null
    val mac = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    return mac.takeUnless { m -> m.all { it == 0.toByte() } || m.all { it == 0xFF.toByte() } }
}

/** Six FF bytes, then the hardware address 16 times. */
fun labMagicPacket(mac: ByteArray): ByteArray = ByteArray(6) { 0xFF.toByte() } + ByteArray(16 * 6) { mac[it % 6] }

/** Finds [host] in the text of /proc/net/arp, ignoring entries that never resolved. */
fun labMacFromArp(
    table: String,
    host: String,
): String? =
    table
        .lineSequence()
        .map { it.trim().split(Regex("\\s+")) }
        .firstOrNull { it.size >= 4 && it[0] == host && it[2] != "0x0" }
        ?.get(3)
        ?.takeIf { labParseMac(it) != null }
