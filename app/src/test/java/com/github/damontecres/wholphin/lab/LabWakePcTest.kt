package com.github.damontecres.wholphin.lab

import com.github.damontecres.wholphin.services.LabSleepPc
import com.github.damontecres.wholphin.services.LabWakePc
import com.github.damontecres.wholphin.services.labHostPort
import com.github.damontecres.wholphin.services.labMacFromArp
import com.github.damontecres.wholphin.services.labMagicPacket
import com.github.damontecres.wholphin.services.labParseMac
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.time.Duration

class LabWakePcTest {
    private val mac = byteArrayOf(0x02, 0x11, 0x22, 0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte())

    @Test
    fun `reads the usual ways to write an address`() {
        listOf("02:11:22:aa:bb:cc", "02-11-22-AA-BB-CC", " 021122aabbcc ").forEach {
            assertArrayEquals(mac, labParseMac(it))
        }
        listOf("", "02:11:22:aa:bb", "zz:11:22:aa:bb:cc", "00:00:00:00:00:00", "ff:ff:ff:ff:ff:ff").forEach {
            assertNull(it, labParseMac(it))
        }
    }

    @Test
    fun `magic packet is six FF then the address sixteen times`() {
        val packet = labMagicPacket(mac)
        assertEquals(102, packet.size)
        assertArrayEquals(ByteArray(6) { 0xFF.toByte() }, packet.copyOfRange(0, 6))
        repeat(16) { assertArrayEquals(mac, packet.copyOfRange(6 + it * 6, 12 + it * 6)) }
    }

    @Test
    fun `learns the address only from a resolved entry of the same host`() {
        val table =
            """
            IP address       HW type     Flags       HW address            Mask     Device
            10.0.0.1      0x1         0x2         02:00:00:00:00:01     *        wlan0
            10.0.0.170    0x1         0x2         02:00:00:00:00:02     *        wlan0
            10.0.0.17     0x1         0x2         02:11:22:aa:bb:cc     *        wlan0
            10.0.0.18     0x1         0x0         00:00:00:00:00:00     *        wlan0
            """.trimIndent()
        assertEquals("02:11:22:aa:bb:cc", labMacFromArp(table, "10.0.0.17"))
        assertNull(labMacFromArp(table, "10.0.0.18"))
        assertNull(labMacFromArp(table, "10.0.0.99"))
    }

    @Test
    fun `finds host and port in the server address`() {
        assertEquals("10.0.0.17" to 8096, labHostPort("http://10.0.0.17:8096"))
        assertEquals("media.home" to 443, labHostPort("https://media.home/jellyfin"))
        assertNull(labHostPort("not an address"))
    }

    /** The packet may only be sent from the button: fails if anything else starts calling it. */
    @Test
    fun `only the buttons wake or sleep the PC`() {
        val root = File("src/main/java").takeIf { it.exists() } ?: File("app/src/main/java")
        val sources = root.walk().filter { it.extension == "kt" }.toList()
        assertTrue(sources.size > 100)

        fun users(text: String) = sources.filter { text in it.readText() }.map { it.name }.toSet()
        assertEquals(setOf("LabPower.kt"), users("akePc.wake("))
        assertEquals(setOf("LabPower.kt"), users("sleepPc.sleep("))
        assertEquals(setOf("LabPower.kt"), users("viewModel.wake("))
        assertEquals(setOf("NavDrawer.kt"), users("powerViewModel.sleep("))
        assertEquals(emptySet<String>(), users("powerViewModel.wake("))
        assertEquals(setOf("LabPower.kt", "LabSleepPc.kt"), users("LabSleepPc"))
        assertEquals(setOf("LabPower.kt", "LabWakePc.kt", "MainActivity.kt"), users("LabWakePc"))
    }

    @Test
    fun `checking the server tells a closed port from an open one`() =
        runBlocking {
            val wakePc = LabWakePc(mockk())
            val socket = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
            val url = "http://127.0.0.1:${socket.localPort}"
            assertTrue(wakePc.isServerUp(url, Duration.ZERO))
            socket.close()
            assertFalse(wakePc.isServerUp(url, Duration.ZERO))
        }

    @Test
    fun `sleep asks the plugin and reads its answer`() =
        runBlocking {
            var sent: Request? = null

            fun client(code: Int) =
                OkHttpClient
                    .Builder()
                    .addInterceptor {
                        sent = it.request()
                        Response
                            .Builder()
                            .request(it.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(code)
                            .message("")
                            .body("".toResponseBody())
                            .build()
                    }.build()
            assertEquals(LabSleepPc.Result.GOING_TO_SLEEP, LabSleepPc(client(204)).sleep("http://10.0.0.5:8096/"))
            assertEquals("POST", sent?.method)
            assertEquals("http://10.0.0.5:8096/Sahra/Sleep", sent?.url.toString())
            assertEquals(LabSleepPc.Result.NOT_SET_UP, LabSleepPc(client(404)).sleep("http://10.0.0.5:8096"))
            assertEquals(LabSleepPc.Result.FAILED, LabSleepPc(client(401)).sleep("http://10.0.0.5:8096"))
        }
}
