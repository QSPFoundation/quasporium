package com.pixnpunk.network

import coil3.ImageLoader
import io.ktor.client.HttpClient
import okhttp3.Cache
import okhttp3.OkHttpClient
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.module
import java.io.File

private val imagesHttpClient = named("imagesHttpClient")

val downloadsHttpClient = named("downloadsHttpClient")

fun networkModule(userAgent: String): Module = module {
    single<OkHttpClient> {
        OkHttpClient.Builder()
            .cache(
                Cache(
                    File(androidContext().cacheDir, "http_cache"),
                    50L * 1024L * 1024L
                )
            )
            .addInterceptor(UserAgentInterceptor(userAgent))
            .build()
    }

    single<HttpClient> { apiHttpClient(get(), TrafficTag.CATALOG) }

    single<HttpClient>(downloadsHttpClient) { apiHttpClient(get(), TrafficTag.DOWNLOADS) }

    single<HttpClient>(imagesHttpClient) { imageHttpClient(get()) }

    single<ImageLoader> {
        imageLoader(androidContext()) { get<HttpClient>(imagesHttpClient) }
    }
}
