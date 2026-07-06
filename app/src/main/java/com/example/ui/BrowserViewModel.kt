package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BrowserDatabase
import com.example.data.BrowserRepository
import com.example.data.Bookmark
import com.example.data.HistoryEntry
import com.example.BuildConfig
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.json.JSONArray

data class BrowserTab(
    val id: String = java.util.UUID.randomUUID().toString(),
    val url: String = "tix://home",
    val title: String = "Novo Separador",
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDesktopMode: Boolean = false
)

class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: BrowserRepository

    init {
        val database = BrowserDatabase.getDatabase(application)
        repository = BrowserRepository(database.browserDao())
    }

    // Tab state management
    private val _tabs = MutableStateFlow<List<BrowserTab>>(listOf(BrowserTab()))
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow<String>(_tabs.value[0].id)
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    // Global settings and overlays
    private val _isInPrivate = MutableStateFlow(false)
    val isInPrivate: StateFlow<Boolean> = _isInPrivate.asStateFlow()

    // UI Overlay Toggles
    private val _isMenuVisible = MutableStateFlow(false)
    val isMenuVisible: StateFlow<Boolean> = _isMenuVisible.asStateFlow()

    private val _isTabsSwitcherVisible = MutableStateFlow(false)
    val isTabsSwitcherVisible: StateFlow<Boolean> = _isTabsSwitcherVisible.asStateFlow()

    private val _isBookmarksVisible = MutableStateFlow(false)
    val isBookmarksVisible: StateFlow<Boolean> = _isBookmarksVisible.asStateFlow()

    private val _isHistoryVisible = MutableStateFlow(false)
    val isHistoryVisible: StateFlow<Boolean> = _isHistoryVisible.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    // Room Database Flows
    val bookmarks = repository.allBookmarks.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val history = repository.allHistory.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun getActiveTab(): BrowserTab? {
        return _tabs.value.find { it.id == _activeTabId.value }
    }

    // Tab operations
    fun openNewTab(url: String = "tix://home") {
        val newTab = BrowserTab(url = url)
        _tabs.value = _tabs.value + newTab
        _activeTabId.value = newTab.id
        _isTabsSwitcherVisible.value = false
        _isMenuVisible.value = false
    }

    fun closeTab(tabId: String) {
        val currentTabs = _tabs.value
        if (currentTabs.size <= 1) {
            // Keep at least one tab open
            val newTab = BrowserTab()
            _tabs.value = listOf(newTab)
            _activeTabId.value = newTab.id
            return
        }

        val tabToClose = currentTabs.find { it.id == tabId } ?: return
        val remainingTabs = currentTabs.filter { it.id != tabId }
        _tabs.value = remainingTabs

        if (_activeTabId.value == tabId) {
            // Active tab was closed, pick a new active tab
            _activeTabId.value = remainingTabs.last().id
        }
    }

    fun closeAllTabs() {
        val newTab = BrowserTab()
        _tabs.value = listOf(newTab)
        _activeTabId.value = newTab.id
        _isTabsSwitcherVisible.value = false
    }

    fun selectTab(tabId: String) {
        if (_tabs.value.any { it.id == tabId }) {
            _activeTabId.value = tabId
            _isTabsSwitcherVisible.value = false
        }
    }

    // Navigation and URL manipulation
    fun navigateTo(input: String) {
        val cleanedUrl = cleanUrlOrSearch(input)
        updateActiveTabUrl(cleanedUrl)
        _searchQuery.value = ""
    }

    fun updateActiveTabUrl(url: String) {
        updateActiveTab { it.copy(url = url, title = if (url == "tix://home") "Novo Separador" else url) }
    }

    fun updateActiveTabProgress(progress: Int, isLoading: Boolean) {
        updateActiveTab { it.copy(progress = progress, isLoading = isLoading) }
    }

    fun updateActiveTabNavigationState(canGoBack: Boolean, canGoForward: Boolean) {
        updateActiveTab { it.copy(canGoBack = canGoBack, canGoForward = canGoForward) }
    }

    fun updateActiveTabTitle(title: String) {
        updateActiveTab { it.copy(title = title) }
        // Save to history if we're not in private browsing mode and it's a valid URL
        val activeTab = getActiveTab()
        if (activeTab != null && !activeTab.url.startsWith("tix://") && !_isInPrivate.value) {
            viewModelScope.launch {
                repository.addHistoryEntry(title, activeTab.url)
            }
        }
    }

    fun toggleDesktopMode() {
        updateActiveTab { it.copy(isDesktopMode = !it.isDesktopMode) }
        _isMenuVisible.value = false
    }

    private fun updateActiveTab(transform: (BrowserTab) -> BrowserTab) {
        _tabs.value = _tabs.value.map { tab ->
            if (tab.id == _activeTabId.value) {
                transform(tab)
            } else {
                tab
            }
        }
    }

    // Settings & State Toggles
    fun setMenuVisible(visible: Boolean) {
        _isMenuVisible.value = visible
    }

    fun setTabsSwitcherVisible(visible: Boolean) {
        _isTabsSwitcherVisible.value = visible
    }

    fun setBookmarksVisible(visible: Boolean) {
        _isBookmarksVisible.value = visible
    }

    fun setHistoryVisible(visible: Boolean) {
        _isHistoryVisible.value = visible
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleInPrivate() {
        _isInPrivate.value = !_isInPrivate.value
        _isMenuVisible.value = false
    }

    // Database access
    fun addCurrentPageToBookmarks() {
        val activeTab = getActiveTab() ?: return
        if (activeTab.url.startsWith("tix://")) return
        viewModelScope.launch {
            repository.addBookmark(activeTab.title, activeTab.url)
        }
        _isMenuVisible.value = false
    }

    fun removeBookmark(url: String) {
        viewModelScope.launch {
            repository.removeBookmarkByUrl(url)
        }
    }

    fun deleteHistoryEntry(id: Int) {
        viewModelScope.launch {
            repository.deleteHistoryEntry(id)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    // Utility to handle Edge-like search parsing
    private fun cleanUrlOrSearch(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return "tix://home"

        // Handled internal routes
        if (trimmed.equals("tix://home", ignoreCase = true) || trimmed.equals("about:blank", ignoreCase = true)) {
            return "tix://home"
        }

        // Check if it's already a complete scheme
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("file://") || trimmed.startsWith("javascript:")) {
            return trimmed
        }

        // Check if it has domain shape like google.com, gusto-atlas.run.app, etc.
        val hasDot = trimmed.contains(".") && !trimmed.contains(" ")
        val hasNoSpaces = !trimmed.contains(" ")
        if (hasDot && hasNoSpaces && trimmed.length > 3) {
            return "https://$trimmed"
        }

        // Otherwise append to Gusto Atlas search engine
        return try {
            val encodedQuery = URLEncoder.encode(trimmed, "UTF-8")
            "https://gusto-atlas-1087375508773.us-west1.run.app/?q=$encodedQuery"
        } catch (e: Exception) {
            "https://gusto-atlas-1087375508773.us-west1.run.app/?q=$trimmed"
        }
    }
}
