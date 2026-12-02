package com.metrolist.shared.network

import io.ktor.client.HttpClient

/** Metrolist's shared HTTP client: Sonder's, through its OkHttp transport (no WebDAV credentials). */
fun createHttpClient(): HttpClient = com.metrolist.shared.repository.SonderLyricsRepository.http
