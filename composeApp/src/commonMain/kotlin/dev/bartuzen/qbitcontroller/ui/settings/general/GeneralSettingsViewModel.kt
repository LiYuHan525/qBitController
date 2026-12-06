package dev.bartuzen.qbitcontroller.ui.settings.general

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bartuzen.qbitcontroller.data.SettingsManager
import dev.bartuzen.qbitcontroller.model.JellyfinConnectionTestState
import dev.bartuzen.qbitcontroller.model.JellyfinLoginState
import dev.bartuzen.qbitcontroller.network.JellyfinApiService
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class GeneralSettingsViewModel(
    settingsManager: SettingsManager,
    private val jellyfinApiService: JellyfinApiService,
) : ViewModel() {
    var rememberLastSelectedServer = settingsManager.rememberLastSelectedServer
    var hideServerUrls = settingsManager.hideServerUrls
    var notificationCheckInterval = settingsManager.notificationCheckInterval
    var areTorrentSwipeActionsEnabled = settingsManager.areTorrentSwipeActionsEnabled
    var trafficStatsInList = settingsManager.trafficStatsInList
    val checkUpdates = settingsManager.checkUpdates

    val jellyfinServerUrl = settingsManager.jellyfinServerUrl
    val jellyfinApiKey = settingsManager.jellyfinApiKey
    val jellyfinUserId = settingsManager.jellyfinUserId
    val jellyfinUsername = settingsManager.jellyfinUsername
    val jellyfinDuplicateCheckEnabled = settingsManager.jellyfinDuplicateCheckEnabled

    private val _jellyfinConnectionTestState =
        MutableStateFlow<JellyfinConnectionTestState>(JellyfinConnectionTestState.Idle)
    val jellyfinConnectionTestState = _jellyfinConnectionTestState.asStateFlow()

    private val _jellyfinLoginState = MutableStateFlow<JellyfinLoginState>(JellyfinLoginState.Idle)
    val jellyfinLoginState = _jellyfinLoginState.asStateFlow()

    private var jellyfinTestJob: Job? = null
    private var jellyfinLoginJob: Job? = null

    fun testJellyfinConnection() {
        jellyfinTestJob?.cancel()
        _jellyfinConnectionTestState.value = JellyfinConnectionTestState.Testing
        jellyfinTestJob = viewModelScope.launch {
            _jellyfinConnectionTestState.value = jellyfinApiService.testConnection(
                serverUrl = jellyfinServerUrl.value,
                apiKey = jellyfinApiKey.value,
                userId = jellyfinUserId.value,
            )
        }
    }

    fun loginJellyfin(username: String, password: String) {
        jellyfinLoginJob?.cancel()
        _jellyfinLoginState.value = JellyfinLoginState.LoggingIn
        jellyfinLoginJob = viewModelScope.launch {
            val result = jellyfinApiService.authenticateByName(
                serverUrl = jellyfinServerUrl.value,
                username = username,
                password = password,
            )
            _jellyfinLoginState.value = result
            if (result is JellyfinLoginState.Success) {
                _jellyfinConnectionTestState.value = JellyfinConnectionTestState.Success(
                    serverName = result.serverName,
                    version = result.version,
                    username = result.username,
                )
            }
        }
    }

    fun resetJellyfinLoginState() {
        jellyfinLoginJob?.cancel()
        jellyfinLoginJob = null
        _jellyfinLoginState.value = JellyfinLoginState.Idle
    }

    fun onJellyfinManualTokenChanged(token: String) {
        jellyfinApiKey.value = token
        jellyfinUserId.value = ""
        jellyfinUsername.value = ""
        resetJellyfinConnectionTest()
    }

    fun resetJellyfinConnectionTest() {
        jellyfinTestJob?.cancel()
        jellyfinTestJob = null
        _jellyfinConnectionTestState.value = JellyfinConnectionTestState.Idle
    }
}
