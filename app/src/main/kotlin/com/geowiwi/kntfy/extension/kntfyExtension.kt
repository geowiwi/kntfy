package com.geowiwi.kntfy.extension

import com.geowiwi.kntfy.BuildConfig
import com.geowiwi.kntfy.data.StepStatus
import com.geowiwi.kntfy.datatype.CustomActionDataType
import com.geowiwi.kntfy.extension.managers.ConfigurationManager
import com.geowiwi.kntfy.extension.managers.NtfyManager
import com.geowiwi.kntfy.extension.managers.RideStateManager
import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.extension.KarooExtension
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import timber.log.Timber
import kotlin.coroutines.CoroutineContext

// The id must match android:id in res/xml/extension_info.xml.
class kntfyExtension : KarooExtension("kntfy", BuildConfig.VERSION_NAME), CoroutineScope {

    private val job = SupervisorJob()
    override val coroutineContext: CoroutineContext
        get() = Dispatchers.Main + job

    lateinit var karooSystem: KarooSystemService

    private lateinit var configManager: ConfigurationManager
    private lateinit var rideStateManager: RideStateManager
    private lateinit var ntfyManager: NtfyManager

    companion object {
        private var instance: kntfyExtension? = null

        fun getInstance(): kntfyExtension? = instance

        internal fun setInstance(ext: kntfyExtension) {
            instance = ext
        }
    }

    override val types by lazy {
        listOf(
            CustomActionDataType("custom-one", applicationContext, karooSystem),
        )
    }

    override fun onCreate() {
        super.onCreate()
        setInstance(this)

        Timber.d("kntfy service created")

        karooSystem = KarooSystemService(applicationContext)
        configManager = ConfigurationManager(applicationContext)
        ntfyManager = NtfyManager(applicationContext, karooSystem, this)
        ntfyManager.restorePendingStates()
        rideStateManager = RideStateManager(karooSystem, ntfyManager, configManager, this)

        karooSystem.connect { connected ->
            if (connected) {
                Timber.d("Connected to Karoo system")
                rideStateManager.observeRideState()
            } else {
                Timber.w("Failed to connect to Karoo system")
            }
        }
        resetStuckState()
    }

    fun updateNtfyStatus(ntfyId: Int, status: StepStatus) {
        ntfyManager.updateStatus(ntfyId, status)
    }

    fun executeCustomAction(ntfyId: Int, customText: String?) {
        ntfyManager.executeCustomWithStateTransitions(ntfyId, customText)
    }

    /** Clears an EXECUTING status left behind if the service was killed mid-send. */
    private fun resetStuckState() {
        launch(Dispatchers.IO) {
            try {
                val configs = configManager.loadNtfyConfigFlow().firstOrNull() ?: emptyList()
                configs.filter { it.status == StepStatus.EXECUTING }.forEach {
                    Timber.d("Resetting stuck EXECUTING state for ntfy ${it.id}")
                    updateNtfyStatus(it.id, StepStatus.IDLE)
                }
            } catch (e: Exception) {
                Timber.e(e, "Error checking for stuck states")
            }
        }
    }

    override fun onDestroy() {
        karooSystem.disconnect()
        job.cancel()
        instance = null
        super.onDestroy()
    }
}
