package com.geowiwi.kntfy.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

const val karooUrl = "https://dashboard.hammerhead.io/live/"

/** Text sent when the in-ride "Custom Action" field is tapped. */
@Serializable
data class customMessage(
    var name: String = "",
    var message: String = "",
)

/**
 * General settings from the "Configuration" tab.
 *
 * Stored as JSON under the "configdata" DataStore key. Older builds stored extra
 * fields here (phone numbers, provider, SMS templates); they are ignored on read.
 */
@Serializable
data class ConfigData(
    val isActive: Boolean = true,
    val indoorMode: Boolean = true,
    val customMessage1: customMessage = customMessage(),
    val karooKey: String = "",
    val delayIntents: Double = 60.0 * 4.0, // minutes
)

val defaultConfigData = Json.encodeToString(listOf(ConfigData()))

@Serializable
data class GpsCoordinates(
    val lat: Double,
    val lng: Double,
)

/**
 * ntfy settings from the "ntfy" tab.
 *
 * Field names are kept as they were when this was a generic webhook, so settings
 * saved by earlier builds (DataStore key "webhook") still load.
 */
@Serializable
data class NtfyConfig(
    val id: Int = 0,
    val name: String = "",
    val url: String = "",
    val header: String = "",
    val post: String = "",
    val enabled: Boolean = false,
    val actionOnStop: Boolean = false,
    val statusTextOnStop: String = "Stopped",
    val actionOnStart: Boolean = true,
    val statusTextOnStart: String = "Started",
    val actionOnPause: Boolean = false,
    val statusTextOnPause: String = "Paused",
    val actionOnResume: Boolean = false,
    val statusTextOnResume: String = "Resumed",
    val actionOnCustom: Boolean = true,
    val statusTextOnCustom: String = "Custom",
    val onlyIfLocation: Boolean = false,
    val location: GpsCoordinates = GpsCoordinates(0.0, 0.0),
    val status: StepStatus = StepStatus.IDLE,
)

enum class StepStatus { IDLE, FIRST, CONFIRM, EXECUTING, SUCCESS, ERROR, NOT_AVAILABLE, CANCEL }

val previewNtfyConfig = listOf(NtfyConfig(id = 0))
val defaultNtfyConfig = Json.encodeToString(previewNtfyConfig)
