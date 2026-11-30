package com.example

import com.example.data.network.DynamicServerClientFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `dynamic server client factory normalizes urls and websocket paths`() {
        assertEquals(
            "https://bot.example.com/",
            DynamicServerClientFactory.normalizeBaseUrl("https://bot.example.com")
        )
        assertEquals(
            "wss://bot.example.com/ws/orders",
            DynamicServerClientFactory.buildWebSocketUrl("https://bot.example.com/")
        )
        assertEquals(
            "ws://192.168.1.50:8000/ws/orders",
            DynamicServerClientFactory.buildWebSocketUrl("http://192.168.1.50:8000")
        )
        assertTrue(DynamicServerClientFactory.isValidEndpointUrl("https://100.64.0.1:8443"))
        assertFalse(DynamicServerClientFactory.isValidEndpointUrl("ftp://192.168.1.50"))
        assertTrue(DynamicServerClientFactory.isInsecureCleartextUrl("http://192.168.1.50:8000"))
        assertFalse(DynamicServerClientFactory.isInsecureCleartextUrl("https://bot.example.com"))
    }
}
