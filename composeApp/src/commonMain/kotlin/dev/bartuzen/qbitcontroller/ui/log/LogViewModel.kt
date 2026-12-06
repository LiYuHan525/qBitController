package dev.bartuzen.qbitcontroller.ui.log

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bartuzen.qbitcontroller.data.SettingsManager
import dev.bartuzen.qbitcontroller.data.repositories.log.LogRepository
import dev.bartuzen.qbitcontroller.model.Log
import dev.bartuzen.qbitcontroller.network.RequestResult
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

class LogViewModel(
    private val serverId: Int,
    private val repository: LogRepository,
    private val settingsManager: SettingsManager,
) : ViewModel() {
    private val _logs = MutableStateFlow<List<Log>?>(null)
    val logs = _logs.asStateFlow()

    private val eventChannel = Channel<Event>()
    val eventFlow = eventChannel.receiveAsFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing = _isRefreshing.asStateFlow()

    init {
        if (settingsManager.showLogsTab.value) {
            loadLogs()
        } else {
            _logs.value = emptyList()
        }
    }

    private fun updateLogs() = viewModelScope.launch {
        if (!settingsManager.showLogsTab.value) {
            _logs.value = emptyList()
            return@launch
        }
        when (val result = repository.getLog(serverId)) {
            is RequestResult.Success -> {
                _logs.value = result.data.reversed()
            }
            is RequestResult.Error -> {
                eventChannel.send(Event.Error(result))
            }
        }
    }

    fun loadLogs() {
        if (!settingsManager.showLogsTab.value) {
            _logs.value = emptyList()
            return
        }
        if (!isLoading.value) {
            _isLoading.value = true
            updateLogs().invokeOnCompletion {
                _isLoading.value = false
            }
        }
    }

    fun refreshLogs() {
        if (!settingsManager.showLogsTab.value) {
            _logs.value = emptyList()
            return
        }
        if (!isRefreshing.value) {
            _isRefreshing.value = true
            updateLogs().invokeOnCompletion {
                _isRefreshing.value = false
            }
        }
    }

    sealed class Event {
        data class Error(val error: RequestResult.Error) : Event()
    }
}
