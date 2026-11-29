package com.geowiwi.kntfy.extension.managers

import android.content.Context
import androidx.core.content.edit

/** Remembers the in-ride field's status across service restarts. */
class NtfyStateStore(context: Context) {
    // File and key names kept from the webhook days so pending states survive updates.
    private val preferences = context.getSharedPreferences("webhook_states", Context.MODE_PRIVATE)

    fun saveState(ntfyId: Int, status: String, targetTime: Long) {
        preferences.edit {
            putString("webhook_$ntfyId.status", status)
            putLong("webhook_$ntfyId.targetTime", targetTime)
            putLong("webhook_$ntfyId.startTime", System.currentTimeMillis())
        }
    }

    fun getState(ntfyId: Int): Pair<String?, Long> {
        val status = preferences.getString("webhook_$ntfyId.status", null)
        val targetTime = preferences.getLong("webhook_$ntfyId.targetTime", 0L)
        return Pair(status, targetTime)
    }

    fun clearState(ntfyId: Int) {
        preferences.edit {
            remove("webhook_$ntfyId.status")
            remove("webhook_$ntfyId.targetTime")
            remove("webhook_$ntfyId.startTime")
        }
    }
}
