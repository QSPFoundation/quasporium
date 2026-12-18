package com.pixnpunk.network

import android.net.TrafficStats
import okhttp3.OkHttpClient
import java.net.InetAddress
import java.net.Socket
import javax.net.SocketFactory

internal class TaggedSocketFactory(
    val tag: TrafficTag,
    private val delegate: SocketFactory = getDefault()
) : SocketFactory() {

    private inline fun tagged(create: () -> Socket): Socket {
        val previousTag = TrafficStats.getThreadStatsTag()
        TrafficStats.setThreadStatsTag(tag.value)
        try {
            return create().also { it.soTimeout }
        } finally {
            TrafficStats.setThreadStatsTag(previousTag)
        }
    }

    override fun createSocket(): Socket =
        tagged { delegate.createSocket() }

    override fun createSocket(host: String, port: Int): Socket =
        tagged { delegate.createSocket(host, port) }

    override fun createSocket(
        host: String,
        port: Int,
        localHost: InetAddress,
        localPort: Int
    ): Socket =
        tagged {
            delegate.createSocket(
                host,
                port,
                localHost,
                localPort
            )
        }

    override fun createSocket(host: InetAddress, port: Int): Socket =
        tagged { delegate.createSocket(host, port) }

    override fun createSocket(
        address: InetAddress,
        port: Int,
        localAddress: InetAddress,
        localPort: Int
    ): Socket =
        tagged {
            delegate.createSocket(
                address,
                port,
                localAddress,
                localPort
            )
        }
}

internal fun OkHttpClient.withTrafficTag(tag: TrafficTag): OkHttpClient =
    newBuilder().socketFactory(TaggedSocketFactory(tag)).build()
