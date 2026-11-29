package com.geowiwi.kntfy.extension.managers

import android.content.Context
import com.geowiwi.kntfy.data.GpsCoordinates
import com.geowiwi.kntfy.data.NtfyConfig
import com.geowiwi.kntfy.data.StepStatus
import com.geowiwi.kntfy.extension.NtfyRequest
import com.geowiwi.kntfy.extension.getGpsFlow
import com.geowiwi.kntfy.extension.getHomeFlow
import com.geowiwi.kntfy.extension.makeHttpRequest
import com.geowiwi.kntfy.extension.streamDataMonitorFlow
import com.geowiwi.kntfy.extension.streamUserProfile
import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.models.DataType
import io.hammerhead.karooext.models.StreamState
import io.hammerhead.karooext.models.UserProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import timber.log.Timber

/** Sends ntfy notifications for ride events and for the in-ride custom action. */
class NtfyManager(
    context: Context,
    private val karooSystem: KarooSystemService,
    private val scope: CoroutineScope
) {

    private val stateStore = NtfyStateStore(context)
    private val configManager = ConfigurationManager(context)

    private fun KarooSystemService.getRemainingDistanceFlow(): Flow<Double> {
        return streamDataMonitorFlow(DataType.Type.DISTANCE_TO_DESTINATION)
            .map { state ->
                if (state is StreamState.Streaming) {
                    state.dataPoint.values["FIELD_DISTANCE_TO_DESTINATION_ID"] ?: 0.0
                } else 0.0
            }
            .catch { e ->
                Timber.e(e, "Error getting distance: ${e.message}")
                emit(0.0)
            }
    }

    private suspend fun getRemainingDistance(): String {
        return try {
            val distance = karooSystem.getRemainingDistanceFlow().first()
            val units = karooSystem.streamUserProfile().first().preferredUnit.distance
            NtfyRequest.formatDistance(distance, units == UserProfile.PreferredUnit.UnitType.IMPERIAL)
        } catch (e: Exception) {
            Timber.e(e, "Error getting remaining distance")
            "0"
        }
    }

    private suspend fun loadConfig(id: Int): NtfyConfig? =
        configManager.loadNtfyConfigFlow().first().find { it.id == id }

    /**
     * Sends the notification for [eventType] ("start", "stop", "pause", "resume" or "custom")
     * if that event is switched on. [customText], when not blank, replaces the configured
     * status text (used by the in-ride custom action).
     */
    suspend fun handleEvent(eventType: String, ntfyId: Int, customText: String? = null): Boolean {
        try {
            val config = loadConfig(ntfyId) ?: return false

            val (enabledForEvent, statusText) = when (eventType) {
                "start" -> config.actionOnStart to config.statusTextOnStart
                "stop" -> config.actionOnStop to config.statusTextOnStop
                "pause" -> config.actionOnPause to config.statusTextOnPause
                "resume" -> config.actionOnResume to config.statusTextOnResume
                "custom" -> config.actionOnCustom to config.statusTextOnCustom
                else -> false to ""
            }
            if (!enabledForEvent) return false

            val locationOk = if (config.onlyIfLocation) {
                isAtLocation(karooSystem.getHomeFlow().first())
            } else {
                true
            }
            if (!locationOk) return false

            val status = customText?.takeIf { it.isNotBlank() } ?: statusText
            return send(config, status)
        } catch (e: Exception) {
            Timber.e(e, "Error processing ntfy for event $eventType and ID $ntfyId")
            return false
        }
    }

    /** Builds and posts the notification. Returns true on an HTTP 2xx response. */
    suspend fun send(config: NtfyConfig, statusText: String): Boolean {
        try {
            if (!config.url.startsWith("http")) {
                Timber.e("Invalid ntfy URL: ${config.url}")
                return false
            }

            val needsDistance = NtfyRequest.containsDistancePlaceholder(config.post) ||
                NtfyRequest.containsDistancePlaceholder(statusText)
            val distance = if (needsDistance) getRemainingDistance() else ""
            val message = NtfyRequest.buildMessage(config.post, statusText, distance)
            val request = NtfyRequest.build(config.header, message)

            Timber.d("Sending ntfy to: ${config.url}")
            val response = karooSystem.makeHttpRequest(
                method = "POST",
                url = config.url,
                headers = request.headers,
                body = request.body
            ).first()

            val success = response.statusCode in 200..299
            if (success) {
                Timber.d("Ntfy sent successfully to: ${config.url}")
            } else {
                Timber.e("Error sending ntfy: ${response.statusCode}")
            }
            return success
        } catch (e: Exception) {
            Timber.e(e, "Error sending ntfy")
            return false
        }
    }

    fun restorePendingStates() {
        scope.launch(Dispatchers.IO) {
            try {
                val configs = configManager.loadNtfyConfigFlow().first()

                configs.forEach { config ->
                    val (statusStr, targetTime) = stateStore.getState(config.id)
                    if (statusStr == null) return@forEach

                    val status = runCatching { StepStatus.valueOf(statusStr) }.getOrDefault(StepStatus.IDLE)
                    val remainingTime = targetTime - System.currentTimeMillis()

                    if (remainingTime > 0) {
                        updateStatus(config.id, status)
                        delay(remainingTime)

                        when (status) {
                            StepStatus.EXECUTING -> {
                                updateStatus(config.id, StepStatus.SUCCESS)
                                scheduleResetToIdle(config.id, 5_000)
                            }
                            else -> {
                                updateStatus(config.id, StepStatus.IDLE)
                                stateStore.clearState(config.id)
                            }
                        }
                    } else {
                        updateStatus(config.id, StepStatus.IDLE)
                        stateStore.clearState(config.id)
                    }
                }
            } catch (e: Exception) {
                Timber.e(e, "Error restoring ntfy states: ${e.message}")
            }
        }
    }

    fun updateStatus(ntfyId: Int, newStatus: StepStatus) {
        scope.launch(Dispatchers.IO) {
            try {
                val configs = configManager.loadNtfyConfigFlow().first().toMutableList()
                val index = configs.indexOfFirst { it.id == ntfyId }

                if (index != -1) {
                    configs[index] = configs[index].copy(status = newStatus)
                    configManager.saveNtfyConfig(configs)
                    Timber.d("Ntfy $ntfyId updated to state $newStatus")
                }
            } catch (e: Exception) {
                Timber.e(e, "Error updating ntfy state")
            }
        }
    }

    private suspend fun isAtLocation(targetLocation: GpsCoordinates): Boolean {
        return try {
            val currentLocation = karooSystem.getGpsFlow().first()
            NtfyRequest.distanceKm(currentLocation, targetLocation) <= 0.070 // 70 meters
        } catch (e: Exception) {
            Timber.e(e, "Error checking location: ${e.message}")
            false
        }
    }

    private fun scheduleResetToIdle(ntfyId: Int, delayMillis: Long) {
        stateStore.saveState(ntfyId, StepStatus.FIRST.name, System.currentTimeMillis() + delayMillis)

        scope.launch(Dispatchers.IO) {
            delay(delayMillis)
            updateStatus(ntfyId, StepStatus.IDLE)
            stateStore.clearState(ntfyId)
        }
    }

    /** Runs the custom action from the in-ride field, showing progress and the result on the field. */
    fun executeCustomWithStateTransitions(ntfyId: Int, customText: String?) {
        scope.launch(Dispatchers.IO) {
            try {
                stateStore.clearState(ntfyId)
                updateStatus(ntfyId, StepStatus.EXECUTING)

                delay(4_000)

                val success = handleEvent("custom", ntfyId, customText)

                val finalState = if (success) StepStatus.SUCCESS else StepStatus.ERROR
                val visibilityTime = if (success) 4_000L else 5_000L

                updateStatus(ntfyId, finalState)
                stateStore.saveState(ntfyId, finalState.name, System.currentTimeMillis() + visibilityTime)

                delay(visibilityTime + 600)

                stateStore.clearState(ntfyId)
                updateStatus(ntfyId, StepStatus.IDLE)
            } catch (e: Exception) {
                Timber.e(e, "Error executing ntfy $ntfyId: ${e.message}")

                updateStatus(ntfyId, StepStatus.ERROR)
                stateStore.saveState(ntfyId, StepStatus.ERROR.name, System.currentTimeMillis() + 10_000)

                delay(10_600)

                stateStore.clearState(ntfyId)
                updateStatus(ntfyId, StepStatus.IDLE)
            }
        }
    }
}
