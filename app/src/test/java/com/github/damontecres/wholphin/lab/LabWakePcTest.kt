package com.github.damontecres.wholphin.lab

import com.github.damontecres.wholphin.services.LabWakePc
import com.github.damontecres.wholphin.services.labHostPort
import com.github.damontecres.wholphin.services.labMacFromArp
import com.github.damontecres.wholphin.services.labMagicPacket
import com.github.damontecres.wholphin.services.labParseMac
import com.github.damontecres.wholphin.ui.lab.LabWakeViewModel
import io.mockk.coVerify
import io.mockk.mockk
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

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

    @Test
    fun `opening the app never wakes the PC`() {
        val wakePc = mockk<LabWakePc>(relaxed = true)
        val viewModel =
            LabWakeViewModel(mockk(relaxed = true), wakePc, mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true))
        viewModel.dismissAddress()
        coVerify(exactly = 0) { wakePc.wake(any()) }
    }

    /** The packet may only be sent from the button: fails if anything else starts calling it. */
    @Test
    fun `only the button code calls wake`() {
        val root = File("src/main/java").takeIf { it.exists() } ?: File("app/src/main/java")
        val sources = root.walk().filter { it.extension == "kt" }.toList()
        assert(sources.size > 100)
        fun users(text: String) = sources.filter { text in it.readText() }.map { it.name }.toSet()
        assertEquals(setOf("LabWake.kt"), users("wakePc.wake("))
        assertEquals(setOf("LabWake.kt", "LabWakePc.kt"), users("LabWakePc"))
        assertEquals(setOf("NavDrawer.kt"), users("wakeViewModel.wake("))
    }
}
