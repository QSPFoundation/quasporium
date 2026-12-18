package com.pixnpunk.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttpConfig
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TrafficTagTest {

    private val shared = OkHttpClient.Builder()
        .addInterceptor(UserAgentInterceptor("Quasporium/1.15.0 (Android 14; foss)"))
        .build()

    private fun HttpClient.okHttp(): OkHttpClient =
        requireNotNull((engine.config as OkHttpConfig).preconfigured)

    private fun HttpClient.trafficTag(): TrafficTag =
        use { (it.okHttp().socketFactory as TaggedSocketFactory).tag }

    @Test
    fun eachClientTagsItsOwnTraffic() {
        assertEquals(TrafficTag.CATALOG, apiHttpClient(shared, TrafficTag.CATALOG).trafficTag())
        assertEquals(TrafficTag.DOWNLOADS, apiHttpClient(shared, TrafficTag.DOWNLOADS).trafficTag())
        assertEquals(TrafficTag.IMAGES, imageHttpClient(shared).trafficTag())
    }

    @Test
    fun taggedClientKeepsTheSharedConnectionsAndUserAgent() {
        val tagged = shared.withTrafficTag(TrafficTag.CATALOG)

        assertSame(shared.connectionPool, tagged.connectionPool)
        assertSame(shared.dispatcher, tagged.dispatcher)
        assertEquals(shared.interceptors, tagged.interceptors)
    }

    @Test
    fun tagsAreDistinctAndOutsideTheSystemRange() {
        val values = TrafficTag.entries.map { it.value }

        assertEquals(values.size, values.toSet().size)
        // Tags from 0xFFFFFF00 up are reserved by the system
        assertTrue(values.all { it > 0 })
    }
}
