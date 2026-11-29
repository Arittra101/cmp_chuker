package org.getscol.scol_chuker

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig

/**
 * No-op twin of the real factory — returns a plain client configured only by [config], with no
 * inspector plugin attached.
 */
fun createChuckerHttpClient(
    config: HttpClientConfig<*>.() -> Unit = {},
): HttpClient = HttpClient {
    config()
}
