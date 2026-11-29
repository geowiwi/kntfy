package com.geowiwi.kntfy.datatype

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.glance.appwidget.RemoteViewsCompositionResult
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.geowiwi.kntfy.R
import com.geowiwi.kntfy.data.NtfyConfig
import com.geowiwi.kntfy.data.StepStatus
import com.geowiwi.kntfy.extension.managers.ConfigurationManager
import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.extension.DataTypeImpl
import io.hammerhead.karooext.internal.ViewEmitter
import io.hammerhead.karooext.models.ShowCustomStreamState
import io.hammerhead.karooext.models.UpdateGraphicConfig
import io.hammerhead.karooext.models.ViewConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import timber.log.Timber

/** In-ride data field: tap twice to send the custom message to ntfy. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
class CustomActionDataType(
    datatype: String,
    private val context: Context,
    @Suppress("unused") private val karooSystem: KarooSystemService,
) : DataTypeImpl("kntfy", datatype) {

    private val glance = GlanceRemoteViews()
    private val configManager by lazy { ConfigurationManager(context) }

    override fun startView(context: Context, config: ViewConfig, emitter: ViewEmitter) {
        val scopeJob = Job()
        val scope = CoroutineScope(Dispatchers.IO + scopeJob)

        val configJob = scope.launch {
            emitter.onNext(UpdateGraphicConfig(showHeader = false))
            emitter.onNext(ShowCustomStreamState(message = "", color = null))
            awaitCancellation()
        }

        val viewJob = scope.launch {
            try {
                configManager.loadPreferencesFlow()
                    .combine(configManager.loadNtfyConfigFlow()) { configData, ntfyConfigs ->
                        Pair(configData.firstOrNull()?.customMessage1?.message.orEmpty(), ntfyConfigs.firstOrNull())
                    }
                    .collect { (customText, ntfy) ->
                        emitter.updateView(render(context, ntfy, customText, config).remoteViews)
                    }
            } catch (e: CancellationException) {
                // Normal when the field is removed from the screen.
            } catch (e: Exception) {
                Timber.e(e, "Error updating view: ${e.message}")
                emitter.updateView(render(context, null, "", config).remoteViews)
            }
        }

        emitter.setCancellable {
            configJob.cancel()
            viewJob.cancel()
            scope.cancel()
            scopeJob.cancel()
        }
    }

    private suspend fun render(
        context: Context,
        ntfy: NtfyConfig?,
        customText: String,
        config: ViewConfig,
    ): RemoteViewsCompositionResult {
        val available = ntfy != null && ntfy.url.isNotEmpty()
        val status = if (available) ntfy!!.status else StepStatus.NOT_AVAILABLE

        val displayMessage = when (status) {
            StepStatus.IDLE -> context.getString(R.string.idle_action)
            StepStatus.FIRST -> context.getString(R.string.action_tap_to_confirm)
            StepStatus.CONFIRM -> context.getString(R.string.action_confirm)
            StepStatus.EXECUTING -> context.getString(R.string.action_executing)
            StepStatus.CANCEL -> context.getString(R.string.action_cancelled)
            StepStatus.SUCCESS -> context.getString(R.string.action_success)
            StepStatus.ERROR -> context.getString(R.string.action_error)
            StepStatus.NOT_AVAILABLE -> context.getString(R.string.action_not_available)
        }

        return glance.compose(context, DpSize.Unspecified) {
            var modifier = GlanceModifier.fillMaxSize().padding(5.dp)

            if (!config.preview && available) {
                modifier = modifier.clickable(
                    onClick = actionRunCallback<UnifiedActionCallback>(
                        actionParametersOf(
                            UnifiedActionCallback.MESSAGE_TEXT to customText,
                            UnifiedActionCallback.STATUS to status.name,
                        )
                    )
                )
            }

            Box(
                modifier = modifier,
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = displayMessage,
                    style = TextStyle(
                        fontSize = TextUnit(16f, TextUnitType.Sp),
                        textAlign = TextAlign.Center,
                        color = ColorProvider(Color.Black, Color.White)
                    )
                )
            }
        }
    }
}
