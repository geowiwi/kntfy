package com.geowiwi.kntfy.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.geowiwi.kntfy.R
import com.geowiwi.kntfy.data.NtfyConfig
import com.geowiwi.kntfy.extension.NtfyRequest
import com.geowiwi.kntfy.extension.makeHttpRequest
import com.geowiwi.kntfy.extension.managers.ConfigurationManager
import io.hammerhead.karooext.KarooSystemService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NtfyConfigScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val karooSystem = remember { KarooSystemService(context) }
    val configManager = remember { ConfigurationManager(context) }
    var ntfyConfig by remember { mutableStateOf<NtfyConfig?>(null) }
    var url by remember { mutableStateOf("") }
    var postBody by remember { mutableStateOf("") }
    var statusTextOnStart by remember { mutableStateOf("") }
    var statusTextOnStop by remember { mutableStateOf("") }
    var actionOnStart by remember { mutableStateOf(true) }
    var actionOnStop by remember { mutableStateOf(false) }
    var onlyIfLocation by remember { mutableStateOf(false) }

    var isLoading by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var ignoreAutoSave by remember { mutableStateOf(true) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val settingsSaved = stringResource(R.string.settings_saved)
    val testSuccess = stringResource(R.string.ntfy_test_success)
    val testError = stringResource(R.string.ntfy_test_error)
    val urlError = stringResource(R.string.ntfy_url_error)

    LaunchedEffect(Unit) {
        karooSystem.connect { connected ->
            Timber.d(if (connected) "Connected to Karoo System" else "Error connecting to Karoo System")
        }

        launch {
            delay(500)
            ignoreAutoSave = false
        }

        launch {
            configManager.loadNtfyConfigFlow().collect { configs ->
                if (configs.isNotEmpty()) {
                    val saved = configs.first()
                    ntfyConfig = saved
                    url = saved.url
                    postBody = saved.post
                    actionOnStart = saved.actionOnStart
                    statusTextOnStart = saved.statusTextOnStart
                    actionOnStop = saved.actionOnStop
                    statusTextOnStop = saved.statusTextOnStop
                    onlyIfLocation = saved.onlyIfLocation
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { karooSystem.disconnect() }
    }

    fun saveData() {
        if (ignoreAutoSave) return

        scope.launch {
            isLoading = true
            statusMessage = null

            try {
                // Re-read so a status change from the ride service isn't overwritten.
                val current = configManager.loadNtfyConfigFlow().first().firstOrNull() ?: ntfyConfig ?: NtfyConfig()
                val updated = current.copy(
                    url = url.trim(),
                    post = postBody.trim(),
                    enabled = true,
                    statusTextOnStart = statusTextOnStart,
                    statusTextOnStop = statusTextOnStop,
                    actionOnStart = actionOnStart,
                    actionOnStop = actionOnStop,
                    onlyIfLocation = onlyIfLocation,
                )

                configManager.saveNtfyConfig(mutableListOf(updated))

                statusMessage = settingsSaved
                delay(2000)
                statusMessage = null
            } catch (e: Exception) {
                statusMessage = "Error: ${e.message}"
            } finally {
                isLoading = false
            }
        }
    }

    fun sendTest() {
        scope.launch {
            isLoading = true
            statusMessage = null

            try {
                if (!url.trim().startsWith("http")) {
                    statusMessage = urlError
                    return@launch
                }

                val message = NtfyRequest.buildMessage(postBody, context.getString(R.string.ntfy_test_message))
                val request = NtfyRequest.build(ntfyConfig?.header.orEmpty(), message)

                val response = karooSystem.makeHttpRequest(
                    method = "POST",
                    url = url.trim(),
                    headers = request.headers,
                    body = request.body
                ).first()

                Timber.d("Test response: ${response.statusCode}")

                statusMessage = if (response.statusCode in 200..299) {
                    testSuccess
                } else {
                    "$testError (${response.statusCode})"
                }
            } catch (e: Exception) {
                statusMessage = "Error: ${e.message}"
            } finally {
                isLoading = false
            }
        }
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            Card {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        stringResource(R.string.ntfy_config_title),
                        style = MaterialTheme.typography.titleMedium
                    )

                    OutlinedTextField(
                        value = url,
                        onValueChange = {
                            url = it
                        },
                        label = { Text(stringResource(R.string.ntfy_url)) },
                        placeholder = { Text(stringResource(R.string.ntfy_url_placeholder)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged {
                                if (!it.isFocused) {
                                    keyboardController?.hide()
                                    saveData()
                                }
                            },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            saveData()
                        })
                    )

                    OutlinedTextField(
                        value = postBody,
                        onValueChange = {
                            postBody = it
                        },
                        label = { Text(stringResource(R.string.ntfy_message)) },
                        placeholder = { Text(stringResource(R.string.ntfy_message_placeholder)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .onFocusChanged {
                                if (!it.isFocused) {
                                    keyboardController?.hide()
                                    saveData()
                                }
                            },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            saveData()
                        })
                    )

                    OutlinedTextField(
                        value = statusTextOnStart,
                        onValueChange = {
                            statusTextOnStart = it
                        },
                        label = { Text(stringResource(R.string.ntfy_start_status)) },
                        placeholder = { Text(stringResource(R.string.ntfy_start_status_placeholder)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .onFocusChanged {
                                if (!it.isFocused) {
                                    keyboardController?.hide()
                                    saveData()
                                }
                            },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            saveData()
                        })
                    )

                    OutlinedTextField(
                        value = statusTextOnStop,
                        onValueChange = {
                            statusTextOnStop = it
                        },
                        label = { Text(stringResource(R.string.ntfy_stop_status)) },
                        placeholder = { Text(stringResource(R.string.ntfy_stop_status_placeholder)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .onFocusChanged {
                                if (!it.isFocused) {
                                    keyboardController?.hide()
                                    saveData()
                                }
                            },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            saveData()
                        })
                    )
                }
            }

            Card {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        stringResource(R.string.ntfy_trigger_events),
                        style = MaterialTheme.typography.titleMedium
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.ntfy_only_at_home), modifier = Modifier.weight(1f))
                        Switch(
                            checked = onlyIfLocation,
                            onCheckedChange = {
                                onlyIfLocation = it
                                saveData()
                            }
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.ntfy_on_start), modifier = Modifier.weight(1f))
                        Switch(
                            checked = actionOnStart,
                            onCheckedChange = {
                                actionOnStart = it
                                saveData()
                            }
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.ntfy_on_stop), modifier = Modifier.weight(1f))
                        Switch(
                            checked = actionOnStop,
                            onCheckedChange = {
                                actionOnStop = it
                                saveData()
                            }
                        )
                    }

                }
            }

            if (url.isNotBlank()) {
                Card {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            stringResource(R.string.ntfy_test_section),
                            style = MaterialTheme.typography.titleMedium
                        )

                        Button(
                            onClick = { sendTest() },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !isLoading && url.isNotBlank()
                        ) {
                            Text(stringResource(R.string.ntfy_send_test))
                        }
                    }
                }
            }

            if (isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            statusMessage?.let { message ->
                Text(
                    text = message,
                    color = if (message.contains("Error"))
                        MaterialTheme.colorScheme.error
                    else
                        MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}