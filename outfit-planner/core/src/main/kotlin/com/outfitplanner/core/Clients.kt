package com.outfitplanner.core

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import java.util.Locale
import kotlinx.serialization.json.*

/** A failure whose [message] can be shown to the person as it is. */
class ServiceError(override val message: String) : Exception(message)

data class Labels(
    val name: String = "",
    val category: Category = Category.TOP,
    val colors: List<String> = emptyList(),
    val warmth: Int = 3,
    val dressiness: Int = 3,
)

const val DEFAULT_IMAGE_MODEL = "gemini-nano-banana-3"
const val DEFAULT_TEXT_MODEL = "gemini-helium"

private const val PRESS_PROMPT =
    "Turn this photo of one garment or accessory into a clean product photo for a shop website. " +
        "Show it from the front, laid flat, freshly pressed with no wrinkles, in soft even light. " +
        "Keep the exact color, pattern, logo, text, buttons, seams, proportions and shape. Add nothing. " +
        "No person, hanger, mannequin, prop or shadow. Transparent background."

private val LABEL_PROMPT =
    "Describe this one item of clothing. Reply with JSON only: " +
        """{"name":"2 to 4 words","category":"${Category.entries.joinToString("|") { it.name }}",""" +
        """"colors":["main color, one plain word such as black, white, gray, navy, denim, beige, brown, red"],""" +
        """"warmth":1-5,"dressiness":1-5}. SWEATER covers sweaters, hoodies and cardigans."""

/** Calls block, so run them off the main thread. */
class GeminiClient(
    private val key: String,
    private val imageModel: String = DEFAULT_IMAGE_MODEL,
    private val textModel: String = DEFAULT_TEXT_MODEL,
    private val base: String = "https://generativelanguage.googleapis.com",
) {
    fun press(image: ByteArray): ByteArray {
        val config = buildJsonObject {
            putJsonArray("responseModalities") { add("TEXT"); add("IMAGE") }
            putJsonObject("imageConfig") {
                put("imageSize", "1K")
                put("background", "TRANSPARENT")
            }
        }
        val data = generate(imageModel, PRESS_PROMPT, image, config)
            .mapNotNull { it["inlineData"]?.jsonObject?.get("data")?.jsonPrimitive?.content }
            .lastOrNull() ?: throw ServiceError("Google didn't return a pressed picture. Try again or use the plain cutout.")
        return Base64.getDecoder().decode(data)
    }

    fun label(image: ByteArray): Labels = parseLabels(text(LABEL_PROMPT, image))

    fun ask(prompt: String): String = text(prompt, null)

    private fun text(prompt: String, image: ByteArray?): String =
        generate(textModel, prompt, image, buildJsonObject { put("responseMimeType", "application/json") })
            .mapNotNull { it["text"]?.jsonPrimitive?.content }
            .joinToString("")

    private fun generate(model: String, prompt: String, image: ByteArray?, config: JsonObject): List<JsonObject> {
        val body = buildJsonObject {
            putJsonArray("contents") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("parts") {
                        addJsonObject { put("text", prompt) }
                        if (image != null) addJsonObject {
                            putJsonObject("inlineData") {
                                put("mimeType", "image/jpeg")
                                put("data", Base64.getEncoder().encodeToString(image))
                            }
                        }
                    }
                }
            }
            put("generationConfig", config)
        }
        val reply = http("$base/v1beta/models/$model:generateContent", body.toString(), mapOf("x-goog-api-key" to key))
        return readable {
            Json.parseToJsonElement(reply).jsonObject["candidates"]?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray.orEmpty()
                .map { it.jsonObject }
                .filterNot { it["thought"]?.jsonPrimitive?.booleanOrNull == true }
        }
    }
}

private fun parseLabels(text: String): Labels = try {
    val o = Json.parseToJsonElement(text).jsonObject
    fun level(name: String) = o[name]?.jsonPrimitive?.doubleOrNull?.toInt()?.coerceIn(1, 5) ?: 3
    Labels(
        name = o["name"]?.jsonPrimitive?.contentOrNull.orEmpty().take(40),
        category = Category.entries.firstOrNull { it.name == o["category"]?.jsonPrimitive?.contentOrNull } ?: Category.TOP,
        colors = o["colors"]?.jsonArray.orEmpty().map { it.jsonPrimitive.content.lowercase() },
        warmth = level("warmth"),
        dressiness = level("dressiness"),
    )
} catch (_: IllegalArgumentException) {
    Labels()
}

/** Free weather service; needs no key. */
class WeatherClient(private val base: String = "https://api.open-meteo.com") {
    /** How warm today feels on average, or null when it cannot be found out. */
    fun tempC(lat: Double, lon: Double): Double? = try {
        val url = "$base/v1/forecast?latitude=%.1f&longitude=%.1f".format(Locale.ROOT, lat, lon) +
            "&daily=apparent_temperature_max,apparent_temperature_min&forecast_days=1&timezone=auto"
        val daily = Json.parseToJsonElement(http(url, readTimeoutMs = 10_000)).jsonObject.getValue("daily").jsonObject
        fun first(name: String) = daily.getValue(name).jsonArray.first().jsonPrimitive.double
        (first("apparent_temperature_max") + first("apparent_temperature_min")) / 2
    } catch (_: ServiceError) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: NoSuchElementException) {
        null
    }
}

private fun <T> readable(read: () -> T): T = try {
    read()
} catch (_: IllegalArgumentException) {
    throw ServiceError("Google sent an answer the app couldn't read. Try again.")
}

private fun http(
    url: String,
    body: String? = null,
    headers: Map<String, String> = emptyMap(),
    readTimeoutMs: Int = 120_000,
): String {
    try {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = readTimeoutMs
            headers.forEach(c::setRequestProperty)
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            val status = c.responseCode
            if (status in 200..299) return c.inputStream.use { it.readBytes().decodeToString() }
            val detail = c.errorStream?.use { it.readBytes().decodeToString() }.orEmpty()
            throw ServiceError(explain(status, detail))
        } finally {
            c.disconnect()
        }
    } catch (_: IOException) {
        throw ServiceError("No connection. Check your internet and try again.")
    }
}

private fun explain(status: Int, detail: String) = when {
    status == 401 || status == 403 || "API key" in detail -> "Google didn't accept your key. Check it in Settings."
    status == 404 -> "That AI model isn't available. Check the model name in Settings."
    status == 429 -> "Google's limit was reached. Wait a minute, or check that billing is on for your key."
    status >= 500 -> "The service is having trouble. Try again in a few minutes."
    else -> "The request didn't work (error $status)."
}
