package com.geowiwi.kntfy.datatype

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.geowiwi.kntfy.data.StepStatus
import com.geowiwi.kntfy.extension.kntfyExtension
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Handles taps on the in-ride field. First tap asks for confirmation, second tap sends.
 * Tapping while a result is shown resets the field.
 */
class UnifiedActionCallback : ActionCallback {
    companion object {
        val MESSAGE_TEXT = ActionParameters.Key<String>("message_text")
        val STATUS = ActionParameters.Key<String>("status")

        private const val CONFIRM_TIMEOUT = 30_000L
        private const val RAPID_TAP_WINDOW = 2_000L

        private var lastClickTime: Long = 0
        private var consecutiveClicks: Int = 0
        private var confirmTimeoutJob: Job? = null

        private const val NTFY_ID = 0
    }

    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val extension = kntfyExtension.getInstance() ?: return
        try {
            val currentStatus = parameters[STATUS]
                ?.let { runCatching { StepStatus.valueOf(it) }.getOrNull() }
                ?: StepStatus.IDLE
            val messageText = parameters[MESSAGE_TEXT].orEmpty()
            val currentTime = System.currentTimeMillis()

            when (currentStatus) {
                StepStatus.EXECUTING -> {
                    // Three quick taps while sending clears a stuck field.
                    consecutiveClicks++
                    if (consecutiveClicks >= 3 && currentTime - lastClickTime < RAPID_TAP_WINDOW) {
                        resetState(extension)
                    }
                }

                StepStatus.IDLE -> {
                    consecutiveClicks = 0
                    extension.updateNtfyStatus(NTFY_ID, StepStatus.FIRST)
                    confirmTimeoutJob?.cancel()
                    confirmTimeoutJob = CoroutineScope(Dispatchers.IO).launch {
                        delay(CONFIRM_TIMEOUT)
                        resetState(extension)
                    }
                }

                StepStatus.FIRST -> {
                    consecutiveClicks = 0
                    confirmTimeoutJob?.cancel()
                    confirmTimeoutJob = null
                    extension.executeCustomAction(NTFY_ID, messageText)
                }

                else -> {
                    consecutiveClicks = 0
                    resetState(extension)
                }
            }

            lastClickTime = currentTime
        } catch (e: Exception) {
            Timber.e(e, "Error in UnifiedActionCallback")
            resetState(extension)
        }
    }

    private fun resetState(extension: kntfyExtension) {
        confirmTimeoutJob?.cancel()
        confirmTimeoutJob = null
        consecutiveClicks = 0
        extension.updateNtfyStatus(NTFY_ID, StepStatus.IDLE)
    }
}
