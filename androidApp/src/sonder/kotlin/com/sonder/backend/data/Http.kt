package com.sonder.backend.data

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** One shared client for the few plain fetches Sonder makes itself (playlist cover art). */
object Http {
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}
