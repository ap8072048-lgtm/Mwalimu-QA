package com.example.ui.theme

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf

enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromKey(raw: String?): ThemeMode =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

enum class ChatFontSize(val key: String, val label: String, val scale: Float) {
    SMALL("small", "Small", 0.90f),
    NORMAL("normal", "Normal", 1.0f),
    LARGE("large", "Large", 1.15f);

    companion object {
        fun fromKey(raw: String?): ChatFontSize =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: NORMAL
    }
}

object AppPrefs {
    private const val PREFS_NAME = "mwalimu_prefs"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_FONT = "chat_font_size"
    private const val KEY_HAPTICS = "haptics_enabled"
    private const val KEY_NOTIFICATIONS = "notifications_enabled"

    fun loadThemeMode(context: Context): ThemeMode =
        ThemeMode.fromKey(
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_THEME, ThemeMode.SYSTEM.key)
        )

    fun saveThemeMode(context: Context, mode: ThemeMode) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_THEME, mode.key).apply()
    }

    fun loadChatFontSize(context: Context): ChatFontSize =
        ChatFontSize.fromKey(
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_FONT, ChatFontSize.NORMAL.key)
        )

    fun saveChatFontSize(context: Context, size: ChatFontSize) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_FONT, size.key).apply()
    }

    fun loadHapticsEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_HAPTICS, true)

    fun saveHapticsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_HAPTICS, enabled).apply()
    }

    fun loadNotificationsEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_NOTIFICATIONS, true)

    fun saveNotificationsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_NOTIFICATIONS, enabled).apply()
    }
}

object DraftPrefs {
    private const val PREFS_NAME = "mwalimu_drafts"

    fun loadDraft(context: Context, conversationId: String): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(conversationId, "").orEmpty()

    fun saveDraft(context: Context, conversationId: String, text: String) {
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        if (text.isBlank()) editor.remove(conversationId) else editor.putString(conversationId, text)
        editor.apply()
    }

    fun clearDraft(context: Context, conversationId: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().remove(conversationId).apply()
    }

    fun loadAllDrafts(context: Context): Map<String, String> {
        val all = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).all
        return buildMap {
            all.forEach { (k, v) ->
                val text = v as? String
                if (!text.isNullOrBlank()) put(k, text)
            }
        }
    }
}

val LocalChatFontScale = staticCompositionLocalOf { 1.0f }
val LocalHapticsEnabled = staticCompositionLocalOf { true }
