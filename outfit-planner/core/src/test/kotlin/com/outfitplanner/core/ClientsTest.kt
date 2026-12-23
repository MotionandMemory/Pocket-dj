package com.outfitplanner.core

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.Base64
import kotlin.test.*

class ClientsTest {
    private var status = 200
    private var reply = ""
    private var path = ""
    private var sent = ""
    private var key: String? = null
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { x ->
            path = x.requestURI.toString()
            sent = x.requestBody.readBytes().decodeToString()
            key = x.requestHeaders.getFirst("x-goog-api-key")
            val b = reply.toByteArray()
            x.sendResponseHeaders(status, b.size.toLong())
            x.responseBody.use { it.write(b) }
        }
        start()
    }
    private val base = "http://127.0.0.1:${server.address.port}"
    private val gemini = GeminiClient("k123", base = base)
    @AfterTest fun stop() = server.stop(0)

    private fun parts(p: String) = """{"candidates":[{"content":{"parts":[$p]}}]}"""
    private fun b64(s: String) = Base64.getEncoder().encodeToString(s.toByteArray())

    @Test fun pressSendsPhotoAndReturnsFinalPicture() {
        reply = parts("""{"thought":true,"inlineData":{"mimeType":"image/png","data":"${b64("draft")}"}},
            {"text":"Done"},{"inlineData":{"mimeType":"image/png","data":"${b64("final")}"}}""")
        assertEquals("final", gemini.press("photo".toByteArray()).decodeToString())
        assertEquals("/v1beta/models/gemini-nano-banana-3:generateContent", path)
        assertEquals("k123", key)
        assertTrue(b64("photo") in sent && "TRANSPARENT" in sent && "k123" !in sent)
    }
    @Test fun pressWithoutPictureIsReadableError() {
        reply = parts("""{"text":"I can't"}""")
        assertFailsWith<ServiceError> { gemini.press(ByteArray(1)) }
    }
    @Test fun badKeyGivesReadableError() {
        status = 400
        reply = """{"error":{"message":"API key not valid. Please pass a valid API key."}}"""
        val e = assertFailsWith<ServiceError> { gemini.ask("hi") }
        assertTrue("key" in e.message && "k123" !in e.message)
    }
    @Test fun tooManyRequestsMentionsBilling() {
        status = 429
        assertTrue("billing" in assertFailsWith<ServiceError> { gemini.ask("hi") }.message)
    }
    @Test fun noConnectionIsReadableError() {
        server.stop(0)
        assertTrue("connection" in assertFailsWith<ServiceError> { gemini.ask("hi") }.message)
    }
    @Test fun labelsAreReadAndClamped() {
        reply = parts("""{"text":${kotlinx.serialization.json.JsonPrimitive("""{"name":"Red tee","category":"TOP","colors":["Red"],"warmth":9,"dressiness":0}""")}}""")
        assertEquals(Labels("Red tee", Category.TOP, listOf("red"), 5, 1), gemini.label(ByteArray(1)))
    }
    @Test fun strangeLabelsFallBackToDefaults() {
        reply = parts("""{"text":"{\"category\":\"HAT\"}"}""")
        assertEquals(Labels(), gemini.label(ByteArray(1)))
    }
    @Test fun weatherAveragesTheDay() {
        reply = """{"daily":{"apparent_temperature_max":[12.0],"apparent_temperature_min":[4.0]}}"""
        assertEquals(8.0, WeatherClient(base).tempC(41.234, -87.987))
        assertTrue("latitude=41.2&longitude=-88.0" in path)
    }
    @Test fun weatherFailureGivesNull() {
        status = 500
        assertNull(WeatherClient(base).tempC(1.0, 1.0))
    }
}
