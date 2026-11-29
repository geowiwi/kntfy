package com.geowiwi.kntfy.data

import com.geowiwi.kntfy.extension.jsonWithUnknownKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings saved by earlier builds must still load after the cleanup. */
class ConfigDataTest {

    @Test
    fun `old configuration with sms fields still loads`() {
        val old = """[{"isActive":true,"notifyOnStop":false,"notifyOnStart":true,"indoorMode":false,
            "startMessage":"I started","karooKey":"abc123","phoneNumbers":["34600000000"],"emails":[],
            "emailFrom":"","delayIntents":240.0,"activeProvider":"TEXTBELT",
            "customMessage1":{"name":"","message":"Running late #dst#","istracking":false,"isdistance":true,"status":"IDLE"}}]"""

        val config = jsonWithUnknownKeys.decodeFromString<List<ConfigData>>(old).single()

        assertEquals("abc123", config.karooKey)
        assertFalse(config.indoorMode)
        assertEquals("Running late #dst#", config.customMessage1.message)
        assertEquals(240.0, config.delayIntents, 0.0)
    }

    @Test
    fun `old webhook settings load as ntfy settings`() {
        val old = """[{"id":0,"name":"","url":"https://ntfy.sh/test","header":"Title: Karoo","post":"%status%",
            "enabled":true,"actionOnStop":true,"statusTextOnStop":"Done","actionOnStart":true,
            "statusTextOnStart":"Go","onlyIfLocation":false,"location":{"lat":0.0,"lng":0.0},"status":"IDLE"}]"""

        val config = jsonWithUnknownKeys.decodeFromString<List<NtfyConfig>>(old).single()

        assertEquals("https://ntfy.sh/test", config.url)
        assertEquals("Title: Karoo", config.header)
        assertTrue(config.actionOnStop)
        assertEquals("Done", config.statusTextOnStop)
        assertEquals("Go", config.statusTextOnStart)
    }

    @Test
    fun `fresh install sends on start without a location filter`() {
        val config = jsonWithUnknownKeys.decodeFromString<List<NtfyConfig>>(defaultNtfyConfig).single()
        assertTrue(config.actionOnStart)
        assertFalse(config.onlyIfLocation)
    }
}
