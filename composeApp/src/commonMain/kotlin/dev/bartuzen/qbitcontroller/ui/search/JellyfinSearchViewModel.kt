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

    private val _minPremiereDate = MutableStateFlow<String?>(null)
    val minPremiereDate = _minPremiereDate.asStateFlow()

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

    fun setMinPremiereDate(date: String?, currentQuery: String) {
        val normalized = date?.trim()?.takeIf { it.isNotEmpty() }
        if (_minPremiereDate.value == normalized) {
            return
        }
        _minPremiereDate.value = normalized
        if (currentQuery.isNotBlank() || normalized != null) {
            search(currentQuery)
        } else {
            clearResults()
        }
    }

    fun searchActor(actorName: String) {
        val trimmed = actorName.trim()
        if (trimmed.isEmpty()) {
            return
        }
        _searchMode.value = JellyfinSearchMode.ACTOR
        search(trimmed)
    }

    fun search(query: String, isRefresh: Boolean = false) {
        searchJob?.cancel()

        val trimmed = query.trim()
        lastQuery = trimmed
        val mode = _searchMode.value
        val startDate = _minPremiereDate.value

        if (!isJellyfinConfigured.value) {
            _isRefreshing.value = false
            _searchState.value = JellyfinLibrarySearchState.NotConfigured
            return
        }

        if (trimmed.isEmpty() && startDate == null) {
            _isRefreshing.value = false
            _searchState.value = JellyfinLibrarySearchState.Idle
            return
        }

        if (isRefresh) {
            _isRefreshing.value = true
        } else {
            _searchState.value = JellyfinLibrarySearchState.Searching(trimmed, mode, startDate)
        }

        searchJob = viewModelScope.launch {
            try {
                _searchState.value = jellyfinApiService.searchLibrary(
                    rawQuery = trimmed,
                    mode = mode,
                    minPremiereDate = startDate,
                )
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun refresh(currentQuery: String) {
        val target = currentQuery.trim().ifEmpty { lastQuery }
        if (target.isNotEmpty() || _minPremiereDate.value != null) {
            search(target, isRefresh = true)
        }
    }

    fun clearQuery() {
        if (_minPremiereDate.value != null) {
            search("")
        } else {
            clearResults()
        }
    }

    private fun clearResults() {
        searchJob?.cancel()
        lastQuery = ""
        _isRefreshing.value = false
        _searchState.value = JellyfinLibrarySearchState.Idle
    }
}
