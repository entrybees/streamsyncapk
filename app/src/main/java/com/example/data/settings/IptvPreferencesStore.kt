package com.example.data.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class LiveTvViewMode(val label: String) {
    EPG_GRID("TV Guide"),
    CHANNEL_LIST("Channels")
}

data class IptvUserPrefs(
    val pinnedCategories: Set<String> = emptySet(),
    val hiddenCategories: Set<String> = emptySet(),
    val recentChannelKeys: List<String> = emptyList(),
    val lastChannelKey: String = "",
    val previousChannelKey: String = "",
    val viewMode: LiveTvViewMode = LiveTvViewMode.EPG_GRID,
    val showLivePreview: Boolean = true,
    val showChannelNumbers: Boolean = true
)

class IptvPreferencesStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<IptvUserPrefs> = _state.asStateFlow()

    private fun load(): IptvUserPrefs {
        val pinned = prefs.getStringSet(KEY_PINNED_CATS, emptySet()).orEmpty().toSet()
        val hidden = prefs.getStringSet(KEY_HIDDEN_CATS, emptySet()).orEmpty().toSet()
        val recentsRaw = prefs.getString(KEY_RECENT_CHANNELS, "").orEmpty()
        val recents = recentsRaw.split("|").map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(24)
        val viewMode = prefs.getString(KEY_VIEW_MODE, null)
            ?.let { name -> LiveTvViewMode.entries.firstOrNull { it.name == name } }
            ?: LiveTvViewMode.EPG_GRID
        return IptvUserPrefs(
            pinnedCategories = pinned,
            hiddenCategories = hidden,
            recentChannelKeys = recents,
            lastChannelKey = prefs.getString(KEY_LAST_CHANNEL, "").orEmpty(),
            previousChannelKey = prefs.getString(KEY_PREV_CHANNEL, "").orEmpty(),
            viewMode = viewMode,
            showLivePreview = prefs.getBoolean(KEY_SHOW_PREVIEW, true),
            showChannelNumbers = prefs.getBoolean(KEY_SHOW_NUMBERS, true)
        )
    }

    private fun commit(next: IptvUserPrefs) {
        _state.value = next
        prefs.edit()
            .putStringSet(KEY_PINNED_CATS, next.pinnedCategories)
            .putStringSet(KEY_HIDDEN_CATS, next.hiddenCategories)
            .putString(KEY_RECENT_CHANNELS, next.recentChannelKeys.joinToString("|"))
            .putString(KEY_LAST_CHANNEL, next.lastChannelKey)
            .putString(KEY_PREV_CHANNEL, next.previousChannelKey)
            .putString(KEY_VIEW_MODE, next.viewMode.name)
            .putBoolean(KEY_SHOW_PREVIEW, next.showLivePreview)
            .putBoolean(KEY_SHOW_NUMBERS, next.showChannelNumbers)
            .apply()
    }

    fun togglePinnedCategory(categoryName: String) {
        val current = _state.value
        val nextPinned = current.pinnedCategories.toMutableSet()
        val nextHidden = current.hiddenCategories.toMutableSet()
        if (nextPinned.contains(categoryName)) {
            nextPinned.remove(categoryName)
        } else {
            nextPinned.add(categoryName)
            nextHidden.remove(categoryName)
        }
        commit(current.copy(pinnedCategories = nextPinned, hiddenCategories = nextHidden))
    }

    fun toggleHiddenCategory(categoryName: String) {
        val current = _state.value
        val nextHidden = current.hiddenCategories.toMutableSet()
        val nextPinned = current.pinnedCategories.toMutableSet()
        if (nextHidden.contains(categoryName)) {
            nextHidden.remove(categoryName)
        } else {
            nextHidden.add(categoryName)
            nextPinned.remove(categoryName)
        }
        commit(current.copy(hiddenCategories = nextHidden, pinnedCategories = nextPinned))
    }

    fun unhideAllCategories() {
        commit(_state.value.copy(hiddenCategories = emptySet()))
    }

    fun recordChannelWatched(channelKey: String) {
        if (channelKey.isBlank()) return
        val current = _state.value
        val newPrevious = if (current.lastChannelKey.isNotBlank() && current.lastChannelKey != channelKey) {
            current.lastChannelKey
        } else {
            current.previousChannelKey
        }
        val updatedRecents = (listOf(channelKey) + current.recentChannelKeys.filterNot { it == channelKey }).take(24)
        commit(
            current.copy(
                recentChannelKeys = updatedRecents,
                lastChannelKey = channelKey,
                previousChannelKey = newPrevious
            )
        )
    }

    fun setViewMode(mode: LiveTvViewMode) {
        commit(_state.value.copy(viewMode = mode))
    }

    fun setShowLivePreview(enabled: Boolean) {
        commit(_state.value.copy(showLivePreview = enabled))
    }

    fun setShowChannelNumbers(enabled: Boolean) {
        commit(_state.value.copy(showChannelNumbers = enabled))
    }

    companion object {
        private const val PREFS_NAME = "streamsync_iptv_prefs"
        private const val KEY_PINNED_CATS = "iptv_pinned_categories"
        private const val KEY_HIDDEN_CATS = "iptv_hidden_categories"
        private const val KEY_RECENT_CHANNELS = "iptv_recent_channels"
        private const val KEY_LAST_CHANNEL = "iptv_last_channel"
        private const val KEY_PREV_CHANNEL = "iptv_prev_channel"
        private const val KEY_VIEW_MODE = "iptv_view_mode"
        private const val KEY_SHOW_PREVIEW = "iptv_show_preview"
        private const val KEY_SHOW_NUMBERS = "iptv_show_numbers"
    }
}
