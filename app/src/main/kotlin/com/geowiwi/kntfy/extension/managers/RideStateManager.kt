package com.geowiwi.kntfy.extension.managers

import com.geowiwi.kntfy.extension.streamActiveRideProfile
import com.geowiwi.kntfy.extension.streamRide
import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.models.ActiveRideProfile
import io.hammerhead.karooext.models.RideProfile
import io.hammerhead.karooext.models.RideState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import timber.log.Timber

/** Watches the Karoo ride state and sends ntfy notifications on start, pause, resume and stop. */
class RideStateManager(
    private val karooSystem: KarooSystemService,
    private val ntfyManager: NtfyManager,
    private val configManager: ConfigurationManager,
    private val scope: CoroutineScope
) {
    private var lastRideState: RideState? = null
    private var isFirstRecordingSinceBoot = true
    private var wasRecording = false
    private var wasPaused = false

    fun observeRideState() {
        scope.launch {
            karooSystem.streamRide()
                .combine(
                    karooSystem.streamActiveRideProfile()
                        .catch { emit(defaultActiveRideProfile()) }
                        .onStart { emit(defaultActiveRideProfile()) }
                ) { rideState, activeProfile ->
                    Pair(rideState, activeProfile)
                }
                .collect { (rideState, activeProfile) ->
                    processRideStateChange(rideState, activeProfile)
                }
        }
    }

    private fun defaultActiveRideProfile(): ActiveRideProfile {
        return ActiveRideProfile(
            profile = RideProfile(
                id = "default",
                name = "Default Profile",
                pages = emptyList(),
                indoor = false,
                defaultActivityType = "cycling",
                routingPreference = "fastest"
            )
        )
    }

    private fun sendEvent(eventType: String) {
        scope.launch {
            ntfyManager.handleEvent(eventType, 0)
        }
    }

    private suspend fun processRideStateChange(
        newRideState: RideState,
        activeProfile: ActiveRideProfile
    ) {
        if (lastRideState == newRideState) return

        Timber.d("Ride state changed: $newRideState")

        val config = configManager.loadPreferencesFlow().first().firstOrNull()
        val isIndoor = activeProfile.profile.indoor
        Timber.d("Indoor profile: $isIndoor")

        if (!isIndoor || config?.indoorMode == false) {
            when (newRideState) {
                is RideState.Recording -> {
                    if (lastRideState == null || lastRideState is RideState.Idle) {
                        if (isFirstRecordingSinceBoot) {
                            isFirstRecordingSinceBoot = false
                            sendEvent("start")
                        }
                    } else if (lastRideState is RideState.Paused) {
                        sendEvent("resume")
                    }
                }

                is RideState.Paused -> {
                    if (wasRecording) sendEvent("pause")
                }

                is RideState.Idle -> {
                    if (wasRecording || wasPaused) {
                        // Allow a new "start" after this ride ends.
                        isFirstRecordingSinceBoot = true
                        sendEvent("stop")
                    }
                }
            }
        }

        lastRideState = newRideState

        when (newRideState) {
            is RideState.Recording -> {
                wasRecording = true
                wasPaused = false
            }
            is RideState.Paused -> {
                wasPaused = true
                wasRecording = false
            }
            is RideState.Idle -> {
                wasRecording = false
                wasPaused = false
            }
        }
    }
}
