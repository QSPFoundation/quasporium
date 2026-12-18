package com.pixnpunk.network

import android.net.TrafficStats
import android.os.Build
import android.os.StrictMode
import android.os.strictmode.UntaggedSocketViolation
import android.os.strictmode.Violation
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(AndroidJUnit4::class)
class TaggedSocketFactoryTest {

    private companion object {
        const val TAG_OF_THE_CALLER = 0x0700
    }

    private val violations = CopyOnWriteArrayList<Violation>()
    private val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
    private var previousPolicy: StrictMode.VmPolicy? = null

    private val untaggedSockets: Int
        get() = violations.count { it is UntaggedSocketViolation }

    private fun connect(socket: Socket) =
        socket.use {
            it.connect(
                InetSocketAddress(
                    server.inetAddress,
                    server.localPort
                ), 1000
            )
        }

    @Before
    fun setUp() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
        previousPolicy = StrictMode.getVmPolicy()
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectUntaggedSockets()
                .penaltyListener({ it.run() }) { violations += it }
                .build()
        )
    }

    @After
    fun tearDown() {
        previousPolicy?.let(StrictMode::setVmPolicy)
        server.close()
    }

    @Test
    fun plainSocketIsReportedAsUntagged() {
        connect(Socket())

        assertEquals(1, untaggedSockets)
    }

    @Test
    fun socketFromTheFactoryIsTagged() {
        connect(
            TaggedSocketFactory(
                TrafficTag.CATALOG
            ).createSocket()
        )

        TaggedSocketFactory(TrafficTag.IMAGES)
            .createSocket(
                server.inetAddress,
                server.localPort
            )
            .close()

        assertEquals(0, untaggedSockets)
    }

    @Test
    fun threadTagIsRestored() {
        TrafficStats.setThreadStatsTag(TAG_OF_THE_CALLER)
        try {
            TaggedSocketFactory(TrafficTag.DOWNLOADS).createSocket().close()

            assertEquals(TAG_OF_THE_CALLER, TrafficStats.getThreadStatsTag())
        } finally {
            TrafficStats.clearThreadStatsTag()
        }

        connect(Socket())
        assertTrue("an untagged thread stays untagged", untaggedSockets == 1)
    }
}
