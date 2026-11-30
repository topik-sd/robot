package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.notifications.NotificationHelper
import com.example.data.network.DynamicServerClientFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches BotControl`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("BotControl", appName)
    }

    @Test
    fun `dynamic server client factory normalizes urls and websocket paths`() {
        assertEquals("https://bot.example.com/", DynamicServerClientFactory.normalizeBaseUrl("https://bot.example.com"))
        assertEquals("wss://bot.example.com/ws/orders", DynamicServerClientFactory.buildWebSocketUrl("https://bot.example.com/"))
        assertEquals("ws://192.168.1.50:8000/ws/orders", DynamicServerClientFactory.buildWebSocketUrl("http://192.168.1.50:8000"))
        assertTrue(DynamicServerClientFactory.isValidEndpointUrl("https://100.64.0.1:8443"))
        assertTrue(DynamicServerClientFactory.isInsecureCleartextUrl("http://192.168.1.50:8000"))
        assertFalse(DynamicServerClientFactory.isInsecureCleartextUrl("https://bot.example.com"))
    }

    @Test
    fun `notification helper initializes channels safely`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = NotificationHelper(context)
        helper.ensureChannels()
    }
}
