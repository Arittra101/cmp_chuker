package org.getscol.scol_chuker.plugin

import io.ktor.client.plugins.api.createClientPlugin

/**
 * No-op twin of the real [InspectorPlugin]. Installing it is free: it registers no interceptor,
 * so traffic is neither read nor stored.
 */
val InspectorPlugin = createClientPlugin("InspectorPlugin") { }
