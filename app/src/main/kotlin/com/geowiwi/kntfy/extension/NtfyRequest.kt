package com.geowiwi.kntfy.extension

import com.geowiwi.kntfy.data.GpsCoordinates
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure helpers that turn the saved ntfy settings into an HTTP request.
 * Kept free of Android and Karoo types so they can be unit tested on the JVM.
 */
object NtfyRequest {

    const val STATUS_PLACEHOLDER = "%status%"

    /** Both spellings are accepted: the code used `#dst#`, the README documents `#dist#`. */
    private val DISTANCE_PLACEHOLDERS = listOf("#dst#", "#dist#")

    private const val DEFAULT_CONTENT_TYPE = "text/plain; charset=utf-8"

    data class Request(
        val headers: Map<String, String>,
        val body: ByteArray?,
    )

    /** Parses one `Name: value` header per line. Lines without a colon are ignored. */
    fun parseHeaders(header: String): Map<String, String> {
        if (header.isBlank()) return emptyMap()
        return header.lines().mapNotNull { line ->
            val parts = line.split(":", limit = 2)
            if (parts.size == 2 && parts[0].isNotBlank()) parts[0].trim() to parts[1].trim() else null
        }.toMap()
    }

    /**
     * Builds the message text. If the message template is blank the status text is sent
     * on its own; otherwise `%status%` in the template is replaced by the status text.
     */
    fun buildMessage(template: String, statusText: String, distance: String = ""): String {
        val base = if (template.isBlank()) statusText else template.replace(STATUS_PLACEHOLDER, statusText)
        return DISTANCE_PLACEHOLDERS.fold(base) { acc, placeholder -> acc.replace(placeholder, distance) }
    }

    fun containsDistancePlaceholder(text: String): Boolean =
        DISTANCE_PLACEHOLDERS.any { text.contains(it) }

    fun build(header: String, message: String): Request {
        val customHeaders = parseHeaders(header)
        val contentTypeKey = customHeaders.keys.firstOrNull { it.equals("Content-Type", ignoreCase = true) }
        val contentType = contentTypeKey?.let { customHeaders[it] }?.lowercase()

        val headers = if (contentTypeKey == null) {
            mapOf("Content-Type" to DEFAULT_CONTENT_TYPE) + customHeaders
        } else {
            customHeaders
        }

        val body = when {
            message.isBlank() -> null
            contentType?.contains("json") == true -> jsonBody(message)
            else -> message.toByteArray(Charsets.UTF_8)
        }
        return Request(headers, body)
    }

    /** Sends JSON as is, or turns `key: value` lines into a JSON object. */
    private fun jsonBody(message: String): ByteArray {
        val trimmed = message.trim()
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) return trimmed.toByteArray(Charsets.UTF_8)
        val json = buildJsonObject {
            message.lines().forEach { line ->
                val parts = line.split(":", limit = 2)
                if (parts.size == 2) put(parts[0].trim(), JsonPrimitive(parts[1].trim()))
            }
        }
        return json.toString().toByteArray(Charsets.UTF_8)
    }

    /** Formats meters for the message, e.g. "850 m", "12 km", "7 mi". Returns "0" when unknown. */
    fun formatDistance(meters: Double, imperial: Boolean): String = when {
        meters <= 0.0 -> "0"
        imperial -> "${(meters / 1609.344).toInt()} mi"
        meters < 1000 -> "${meters.toInt()} m"
        else -> "${(meters / 1000).toInt()} km"
    }

    /** Great-circle distance in kilometers. */
    fun distanceKm(first: GpsCoordinates, other: GpsCoordinates): Double {
        val lat1 = Math.toRadians(first.lat)
        val lon1 = Math.toRadians(first.lng)
        val lat2 = Math.toRadians(other.lat)
        val lon2 = Math.toRadians(other.lng)
        val dlat = lat2 - lat1
        val dlon = lon2 - lon1
        val a = sin(dlat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dlon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return 6371.0 * c
    }
}
