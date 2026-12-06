package dev.bartuzen.qbitcontroller.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.bartuzen.qbitcontroller.data.SettingsManager
import dev.bartuzen.qbitcontroller.model.JellyfinLibrarySearchState
import dev.bartuzen.qbitcontroller.model.JellyfinSearchMode
import dev.bartuzen.qbitcontroller.network.JellyfinApiService
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class JellyfinSearchViewModel(
    private val settingsManager: SettingsManager,
    private val jellyfinApiService: JellyfinApiService,
) : ViewModel() {
    val isJellyfinConfigured = combine(
        settingsManager.jellyfinServerUrl.flow,
        settingsManager.jellyfinApiKey.flow,
    ) { url, key ->
        url.isNotBlank() && key.isNotBlank()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = settingsManager.jellyfinServerUrl.value.isNotBlank() &&
            settingsManager.jellyfinApiKey.value.isNotBlank(),
    )

    private val _searchMode = MutableStateFlow(JellyfinSearchMode.CODE_OR_TITLE)
    val searchMode = _searchMode.asStateFlow()

    private val _searchState = MutableStateFlow<JellyfinLibrarySearchState>(JellyfinLibrarySearchState.Idle)
    val searchState = _searchState.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing = _isRefreshing.asStateFlow()

    private var searchJob: Job? = null
    private var lastQuery: String = ""

    fun setSearchMode(mode: JellyfinSearchMode, currentQuery: String) {
        if (_searchMode.value == mode) {
            return
        }
        _searchMode.value = mode
        if (currentQuery.isNotBlank()) {
            search(currentQuery)
        }
    }

    fun search(query: String, isRefresh: Boolean = false) {
        searchJob?.cancel()

        val trimmed = query.trim()
        lastQuery = trimmed
        val mode = _searchMode.value

        if (!isJellyfinConfigured.value) {
            _isRefreshing.value = false
            _searchState.value = JellyfinLibrarySearchState.NotConfigured
            return
        }

        if (trimmed.isEmpty()) {
            _isRefreshing.value = false
            _searchState.value = JellyfinLibrarySearchState.Idle
            return
        }

        if (isRefresh) {
            _isRefreshing.value = true
        } else {
            _searchState.value = JellyfinLibrarySearchState.Searching(trimmed, mode)
        }

        searchJob = viewModelScope.launch {
            try {
                _searchState.value = jellyfinApiService.searchLibrary(
                    rawQuery = trimmed,
                    mode = mode,
                )
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun refresh(currentQuery: String) {
        val target = currentQuery.trim().ifEmpty { lastQuery }
        if (target.isNotEmpty()) {
            search(target, isRefresh = true)
        }
    }

    fun clear() {
        searchJob?.cancel()
        lastQuery = ""
        _isRefreshing.value = false
        _searchState.value = JellyfinLibrarySearchState.Idle
    }
}
