package com.example.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class KaiThemeMode(val label: String, val subtitle: String) {
    OLED_BLACK("Pure OLED Black", "True #000000 black with frosted Kai glass"),
    GLASS_MIDNIGHT("Kai Glass Midnight", "Deep violet-black cinema glass"),
    CINEMA_DARK("Obsidian Dark", "Classic dark slate cinema theme")
}

enum class KaiAccentPreset(val label: String, val color: Color, val containerColor: Color) {
    KAI_CYAN("Kai Cyan", Color(0xFF38BDF8), Color(0xFF0C4A6E)),
    STREMIO_VIOLET("Stremio Violet", Color(0xFF9B7BFF), Color(0xFF2E1065)),
    CINEMA_AMBER("Cinema Gold", Color(0xFFF59E0B), Color(0xFF78350F)),
    EMERALD_NEON("Emerald", Color(0xFF10B981), Color(0xFF064E3B)),
    CRIMSON_PULSE("Crimson", Color(0xFFF43F5E), Color(0xFF881337))
}

enum class PosterSizeMode(val label: String, val tvWidthDp: Int, val phoneWidthDp: Int) {
    COMPACT("Compact", 94, 118),
    STANDARD("Standard", 108, 136),
    LARGE("Large", 128, 156)
}

enum class HeroSourceFilter(val label: String) {
    ALL("All"),
    MOVIES("Movies"),
    SERIES("Series")
}

enum class PlayerAspectMode(val label: String) {
    FIT("Fit"),
    ZOOM("Zoom"),
    FILL("Stretch")
}

enum class DolbyVisionMode(val label: String, val shortLabel: String) {
    AUTO("Auto (Smart Fallback)", "Auto"),
    ALWAYS_DV("Always Dolby Vision", "Always DV"),
    PREFER_HDR10("Prefer HDR10 (Compat)", "Prefer HDR10")
}

enum class SubtitleColorPreset(val label: String, val argb: Int, val previewColor: Color) {
    WHITE("White", android.graphics.Color.WHITE, Color.White),
    YELLOW("Yellow", android.graphics.Color.rgb(255, 224, 102), Color(0xFFFFE066)),
    CYAN("Cyan", android.graphics.Color.rgb(56, 189, 248), Color(0xFF38BDF8))
}

enum class SubtitleBgStyle(val label: String, val bgArgb: Int, val edgeType: Int) {
    NONE_SHADOW("Drop Shadow", android.graphics.Color.TRANSPARENT, 2),
    SEMI_BLACK("Frosted Box", android.graphics.Color.argb(150, 0, 0, 0), 0),
    SOLID_BLACK("Solid Black", android.graphics.Color.argb(235, 0, 0, 0), 0)
}

data class LanguageOption(val code: String, val label: String)

val SupportedLanguageOptions = listOf(
    LanguageOption("en", "English"),
    LanguageOption("es", "Spanish"),
    LanguageOption("fr", "French"),
    LanguageOption("de", "German"),
    LanguageOption("ja", "Japanese"),
    LanguageOption("ko", "Korean"),
    LanguageOption("pt", "Portuguese"),
    LanguageOption("it", "Italian"),
    LanguageOption("und", "Original")
)

val SupportedSubtitleLanguageOptions = listOf(
    LanguageOption("en", "English"),
    LanguageOption("es", "Spanish"),
    LanguageOption("fr", "French"),
    LanguageOption("de", "German"),
    LanguageOption("ja", "Japanese"),
    LanguageOption("ko", "Korean"),
    LanguageOption("pt", "Portuguese"),
    LanguageOption("it", "Italian"),
    LanguageOption("off", "Off")
)

data class KaiSettings(
    // Appearance & OLED Theme
    val themeMode: KaiThemeMode = KaiThemeMode.OLED_BLACK,
    val accentPreset: KaiAccentPreset = KaiAccentPreset.KAI_CYAN,
    val posterSize: PosterSizeMode = PosterSizeMode.STANDARD,
    val showRatingsOnPosters: Boolean = true,
    val showWatchedBadges: Boolean = true,

    // Home & Navigation
    val showHeroBanner: Boolean = true,
    val heroAutoRotate: Boolean = true,
    val heroSourceFilter: HeroSourceFilter = HeroSourceFilter.ALL,
    val focusPreviewOnHome: Boolean = true,
    val autoHideSidebarOnTv: Boolean = true,

    // Playback & Automation
    val autoPlayNextEpisode: Boolean = true,
    val upNextCountdownSec: Int = 10,
    val defaultPlaybackSpeed: Float = 1.0f,
    val seekStepSeconds: Int = 10,
    val skipIntroSeconds: Int = 85,
    val showSkipIntroButton: Boolean = false,
    val skipIntroDisplaySeconds: Int = 15, // 0 = stay visible through full opening window; 10..60 = auto-hide timer
    val defaultAspectRatio: PlayerAspectMode = PlayerAspectMode.FIT,
    val preferHighestQualityBadge: Boolean = true,
    val hudAutoHideSeconds: Int = 5,
    val liveTimeshiftMinutes: Int = 10, // 0 = Off; 5, 10, 20 = Fullscreen Live TV pause & rewind buffer
    val dolbyVisionMode: DolbyVisionMode = DolbyVisionMode.AUTO,

    // Smart Audio & Subtitles
    val preferredAudioLanguage: String = "en",
    val preferredSubtitleLanguage: String = "en",
    val subtitlesEnabledByDefault: Boolean = false,
    val subtitleFontSizeSp: Float = 20f,
    val subtitleColorPreset: SubtitleColorPreset = SubtitleColorPreset.WHITE,
    val subtitleBackgroundStyle: SubtitleBgStyle = SubtitleBgStyle.NONE_SHADOW
)

val LocalKaiSettings = staticCompositionLocalOf { KaiSettings() }

class KaiSettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<KaiSettings> = _settings.asStateFlow()

    private fun load(): KaiSettings {
        val theme = prefs.getString(KEY_THEME_MODE, null)
            ?.let { name -> KaiThemeMode.entries.firstOrNull { it.name == name } }
            ?: KaiThemeMode.OLED_BLACK
        val accent = prefs.getString(KEY_ACCENT_PRESET, null)
            ?.let { name -> KaiAccentPreset.entries.firstOrNull { it.name == name } }
            ?: KaiAccentPreset.KAI_CYAN
        val posterSize = prefs.getString(KEY_POSTER_SIZE, null)
            ?.let { name -> PosterSizeMode.entries.firstOrNull { it.name == name } }
            ?: PosterSizeMode.STANDARD
        val heroFilter = prefs.getString(KEY_HERO_FILTER, null)
            ?.let { name -> HeroSourceFilter.entries.firstOrNull { it.name == name } }
            ?: HeroSourceFilter.ALL
        val aspect = prefs.getString(KEY_DEFAULT_ASPECT, null)
            ?.let { name -> PlayerAspectMode.entries.firstOrNull { it.name == name } }
            ?: PlayerAspectMode.FIT
        val subColor = prefs.getString(KEY_SUB_COLOR, null)
            ?.let { name -> SubtitleColorPreset.entries.firstOrNull { it.name == name } }
            ?: SubtitleColorPreset.WHITE
        val subBg = prefs.getString(KEY_SUB_BG, null)
            ?.let { name -> SubtitleBgStyle.entries.firstOrNull { it.name == name } }
            ?: SubtitleBgStyle.NONE_SHADOW
        val dvMode = prefs.getString(KEY_DOLBY_VISION_MODE, null)
            ?.let { name -> DolbyVisionMode.entries.firstOrNull { it.name == name } }
            ?: DolbyVisionMode.AUTO

        return KaiSettings(
            themeMode = theme,
            accentPreset = accent,
            posterSize = posterSize,
            showRatingsOnPosters = prefs.getBoolean(KEY_SHOW_RATINGS, true),
            showWatchedBadges = prefs.getBoolean(KEY_SHOW_WATCHED_BADGES, true),
            showHeroBanner = prefs.getBoolean(KEY_SHOW_HERO, true),
            heroAutoRotate = prefs.getBoolean(KEY_HERO_ROTATE, true),
            heroSourceFilter = heroFilter,
            focusPreviewOnHome = prefs.getBoolean(KEY_FOCUS_PREVIEW, true),
            autoHideSidebarOnTv = prefs.getBoolean(KEY_AUTOHIDE_SIDEBAR, true),
            autoPlayNextEpisode = prefs.getBoolean(KEY_AUTO_PLAY_NEXT, true),
            upNextCountdownSec = prefs.getInt(KEY_UP_NEXT_SEC, 10).coerceIn(5, 20),
            defaultPlaybackSpeed = prefs.getFloat(KEY_PLAYBACK_SPEED, 1.0f).coerceIn(0.5f, 2.0f),
            seekStepSeconds = prefs.getInt(KEY_SEEK_STEP_SEC, 10).coerceIn(5, 60),
            skipIntroSeconds = prefs.getInt(KEY_SKIP_INTRO_SEC, 85).coerceIn(30, 180),
            showSkipIntroButton = prefs.getBoolean(KEY_SHOW_SKIP_INTRO, false),
            skipIntroDisplaySeconds = prefs.getInt(KEY_SKIP_INTRO_DISPLAY_SEC, 15).let { raw ->
                if (raw <= 0) 0 else raw.coerceIn(10, 120)
            },
            defaultAspectRatio = aspect,
            preferHighestQualityBadge = prefs.getBoolean(KEY_SORT_HIGHEST_QUALITY, true),
            hudAutoHideSeconds = prefs.getInt(KEY_HUD_HIDE_SEC, 5).coerceIn(3, 12),
            liveTimeshiftMinutes = prefs.getInt(KEY_LIVE_TIMESHIFT_MINUTES, 10).let { raw ->
                when {
                    raw <= 0 -> 0
                    raw <= 5 -> 5
                    raw <= 10 -> 10
                    else -> 20
                }
            },
            dolbyVisionMode = dvMode,
            preferredAudioLanguage = prefs.getString(KEY_AUDIO_LANG, "en") ?: "en",
            preferredSubtitleLanguage = prefs.getString(KEY_SUB_LANG, "en") ?: "en",
            subtitlesEnabledByDefault = prefs.getBoolean(KEY_SUBS_DEFAULT, false),
            subtitleFontSizeSp = prefs.getFloat(KEY_SUB_FONT_SIZE, 20f).coerceIn(14f, 32f),
            subtitleColorPreset = subColor,
            subtitleBackgroundStyle = subBg
        )
    }

    fun update(transform: (KaiSettings) -> KaiSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        save(next)
    }

    fun resetDefaults() {
        val defaults = KaiSettings()
        _settings.value = defaults
        save(defaults)
    }

    private fun save(s: KaiSettings) {
        prefs.edit()
            .putString(KEY_THEME_MODE, s.themeMode.name)
            .putString(KEY_ACCENT_PRESET, s.accentPreset.name)
            .putString(KEY_POSTER_SIZE, s.posterSize.name)
            .putBoolean(KEY_SHOW_RATINGS, s.showRatingsOnPosters)
            .putBoolean(KEY_SHOW_WATCHED_BADGES, s.showWatchedBadges)
            .putBoolean(KEY_SHOW_HERO, s.showHeroBanner)
            .putBoolean(KEY_HERO_ROTATE, s.heroAutoRotate)
            .putString(KEY_HERO_FILTER, s.heroSourceFilter.name)
            .putBoolean(KEY_FOCUS_PREVIEW, s.focusPreviewOnHome)
            .putBoolean(KEY_AUTOHIDE_SIDEBAR, s.autoHideSidebarOnTv)
            .putBoolean(KEY_AUTO_PLAY_NEXT, s.autoPlayNextEpisode)
            .putInt(KEY_UP_NEXT_SEC, s.upNextCountdownSec)
            .putFloat(KEY_PLAYBACK_SPEED, s.defaultPlaybackSpeed)
            .putInt(KEY_SEEK_STEP_SEC, s.seekStepSeconds)
            .putInt(KEY_SKIP_INTRO_SEC, s.skipIntroSeconds)
            .putBoolean(KEY_SHOW_SKIP_INTRO, s.showSkipIntroButton)
            .putInt(KEY_SKIP_INTRO_DISPLAY_SEC, s.skipIntroDisplaySeconds)
            .putString(KEY_DEFAULT_ASPECT, s.defaultAspectRatio.name)
            .putBoolean(KEY_SORT_HIGHEST_QUALITY, s.preferHighestQualityBadge)
            .putInt(KEY_HUD_HIDE_SEC, s.hudAutoHideSeconds)
            .putInt(KEY_LIVE_TIMESHIFT_MINUTES, s.liveTimeshiftMinutes)
            .putString(KEY_DOLBY_VISION_MODE, s.dolbyVisionMode.name)
            .putString(KEY_AUDIO_LANG, s.preferredAudioLanguage)
            .putString(KEY_SUB_LANG, s.preferredSubtitleLanguage)
            .putBoolean(KEY_SUBS_DEFAULT, s.subtitlesEnabledByDefault)
            .putFloat(KEY_SUB_FONT_SIZE, s.subtitleFontSizeSp)
            .putString(KEY_SUB_COLOR, s.subtitleColorPreset.name)
            .putString(KEY_SUB_BG, s.subtitleBackgroundStyle.name)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "streamsync_prefs"
        private const val KEY_THEME_MODE = "kai_theme_mode"
        private const val KEY_ACCENT_PRESET = "kai_accent_preset"
        private const val KEY_POSTER_SIZE = "kai_poster_size"
        private const val KEY_SHOW_RATINGS = "kai_show_ratings"
        private const val KEY_SHOW_WATCHED_BADGES = "kai_show_watched_badges"
        private const val KEY_SHOW_HERO = "kai_show_hero"
        private const val KEY_HERO_ROTATE = "kai_hero_rotate"
        private const val KEY_HERO_FILTER = "kai_hero_filter"
        private const val KEY_FOCUS_PREVIEW = "kai_focus_preview"
        private const val KEY_AUTOHIDE_SIDEBAR = "kai_autohide_sidebar"
        private const val KEY_AUTO_PLAY_NEXT = "auto_play_next_episode"
        private const val KEY_UP_NEXT_SEC = "kai_up_next_sec"
        private const val KEY_PLAYBACK_SPEED = "kai_playback_speed"
        private const val KEY_SEEK_STEP_SEC = "kai_seek_step_sec"
        private const val KEY_SKIP_INTRO_SEC = "kai_skip_intro_sec"
        private const val KEY_SHOW_SKIP_INTRO = "kai_show_skip_intro"
        private const val KEY_SKIP_INTRO_DISPLAY_SEC = "kai_skip_intro_display_sec"
        private const val KEY_DEFAULT_ASPECT = "kai_default_aspect"
        private const val KEY_SORT_HIGHEST_QUALITY = "kai_sort_highest_quality"
        private const val KEY_HUD_HIDE_SEC = "kai_hud_hide_sec"
        private const val KEY_LIVE_TIMESHIFT_MINUTES = "kai_live_timeshift_minutes"
        private const val KEY_DOLBY_VISION_MODE = "kai_dolby_vision_mode"
        private const val KEY_AUDIO_LANG = "kai_audio_lang"
        private const val KEY_SUB_LANG = "kai_sub_lang"
        private const val KEY_SUBS_DEFAULT = "kai_subs_default"
        private const val KEY_SUB_FONT_SIZE = "kai_sub_font_size"
        private const val KEY_SUB_COLOR = "kai_sub_color"
        private const val KEY_SUB_BG = "kai_sub_bg"
    }
}
