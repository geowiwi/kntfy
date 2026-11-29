package com.geowiwi.kntfy.extension

import com.geowiwi.kntfy.data.GpsCoordinates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NtfyRequestTest {

    @Test
    fun `blank template sends the status text`() {
        assertEquals("Started", NtfyRequest.buildMessage("", "Started"))
        assertEquals("Started", NtfyRequest.buildMessage("   ", "Started"))
    }

    @Test
    fun `status placeholder is replaced`() {
        assertEquals("Ride update: Started", NtfyRequest.buildMessage("Ride update: %status%", "Started"))
    }

    @Test
    fun `template without placeholder is sent as is`() {
        assertEquals("Hello", NtfyRequest.buildMessage("Hello", "Started"))
    }

    @Test
    fun `both distance placeholder spellings are replaced`() {
        assertEquals("12 km left", NtfyRequest.buildMessage("", "#dst# left", "12 km"))
        assertEquals("12 km left", NtfyRequest.buildMessage("#dist# left", "Started", "12 km"))
        assertTrue(NtfyRequest.containsDistancePlaceholder("x #dist#"))
        assertTrue(NtfyRequest.containsDistancePlaceholder("x #dst#"))
        assertFalse(NtfyRequest.containsDistancePlaceholder("no distance"))
    }

    @Test
    fun `headers are parsed one per line`() {
        val headers = NtfyRequest.parseHeaders("Title: My ride\nPriority: high\nnot a header\n: empty")
        assertEquals(mapOf("Title" to "My ride", "Priority" to "high"), headers)
    }

    @Test
    fun `header values may contain colons`() {
        assertEquals(mapOf("Click" to "https://example.com/a"), NtfyRequest.parseHeaders("Click: https://example.com/a"))
    }

    @Test
    fun `plain text is the default content type and body is utf8`() {
        val request = NtfyRequest.build("", "Ride 🚴 äöü")
        assertEquals("text/plain; charset=utf-8", request.headers["Content-Type"])
        assertEquals("Ride 🚴 äöü", request.body!!.toString(Charsets.UTF_8))
    }

    @Test
    fun `custom headers are kept and custom content type wins`() {
        val request = NtfyRequest.build("Title: Karoo\ncontent-type: text/markdown", "**hi**")
        assertEquals("Karoo", request.headers["Title"])
        assertEquals("text/markdown", request.headers["content-type"])
        assertNull(request.headers["Content-Type"])
    }

    @Test
    fun `blank message sends no body`() {
        assertNull(NtfyRequest.build("", "").body)
    }

    @Test
    fun `json content type turns key value lines into an object`() {
        val request = NtfyRequest.build("Content-Type: application/json", "topic: rides\nmessage: Started")
        assertEquals("""{"topic":"rides","message":"Started"}""", request.body!!.toString(Charsets.UTF_8))
    }

    @Test
    fun `json content type sends a json object unchanged`() {
        val json = """{"topic":"rides","message":"Started"}"""
        val request = NtfyRequest.build("Content-Type: application/json", json)
        assertEquals(json, request.body!!.toString(Charsets.UTF_8))
    }

    @Test
    fun `distances are formatted per unit system`() {
        assertEquals("0", NtfyRequest.formatDistance(0.0, imperial = false))
        assertEquals("850 m", NtfyRequest.formatDistance(850.4, imperial = false))
        assertEquals("12 km", NtfyRequest.formatDistance(12_345.0, imperial = false))
        assertEquals("7 mi", NtfyRequest.formatDistance(11_500.0, imperial = true))
    }

    @Test
    fun `distance between two points`() {
        val vienna = GpsCoordinates(48.2082, 16.3738)
        val bratislava = GpsCoordinates(48.1486, 17.1077)
        assertEquals(0.0, NtfyRequest.distanceKm(vienna, vienna), 1e-9)
        assertEquals(55.0, NtfyRequest.distanceKm(vienna, bratislava), 2.0)
    }
}
