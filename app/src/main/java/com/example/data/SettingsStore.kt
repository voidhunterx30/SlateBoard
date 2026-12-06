package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.StudioSettings
import com.example.ui.theme.DefaultSavedColors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.slatePrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "slateboard_settings"
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val PALM_REJECTION = booleanPreferencesKey("palm_rejection")
        val PRESSURE_SENSITIVITY = booleanPreferencesKey("pressure_sensitivity")
        val CURVE_SMOOTHING = booleanPreferencesKey("curve_smoothing")
        val HOVER_CURSOR = booleanPreferencesKey("hover_cursor")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val SHOW_TIMER = booleanPreferencesKey("show_timer")
        val SHOW_STAGE_FRAME = booleanPreferencesKey("show_stage_frame")
        val SAVED_COLORS = stringPreferencesKey("saved_colors")
        val LAST_BOARD_ID = stringPreferencesKey("last_board_id")
        val MIGRATED_LIGHT_DEFAULT = booleanPreferencesKey("migrated_light_default")
    }

    val settingsFlow: Flow<StudioSettings> = context.slatePrefsDataStore.data.map { prefs ->
        val rawColors = prefs[Keys.SAVED_COLORS]
        val parsedColors = if (rawColors.isNullOrBlank()) {
            DefaultSavedColors
        } else {
            rawColors.split(",").mapNotNull { it.toLongOrNull(16) }.ifEmpty { DefaultSavedColors }
        }
        StudioSettings(
            palmRejection = prefs[Keys.PALM_REJECTION] ?: false,
            pressureSensitivity = prefs[Keys.PRESSURE_SENSITIVITY] ?: true,
            curveSmoothing = prefs[Keys.CURVE_SMOOTHING] ?: true,
            hoverCursor = prefs[Keys.HOVER_CURSOR] ?: true,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            showTimer = prefs[Keys.SHOW_TIMER] ?: false,
            showStageFrame = prefs[Keys.SHOW_STAGE_FRAME] ?: true,
            savedColors = parsedColors
        )
    }

    suspend fun getLastBoardId(): String? =
        context.slatePrefsDataStore.data.map { it[Keys.LAST_BOARD_ID] }.first()

    suspend fun setLastBoardId(boardId: String) {
        context.slatePrefsDataStore.edit { it[Keys.LAST_BOARD_ID] = boardId }
    }

    suspend fun consumeNeedsLightDefaultMigration(): Boolean {
        val done = context.slatePrefsDataStore.data.map { it[Keys.MIGRATED_LIGHT_DEFAULT] ?: false }.first()
        if (!done) {
            context.slatePrefsDataStore.edit { it[Keys.MIGRATED_LIGHT_DEFAULT] = true }
            return true
        }
        return false
    }

    suspend fun updateSettings(transform: (StudioSettings) -> StudioSettings) {
        context.slatePrefsDataStore.edit { prefs ->
            val current = StudioSettings(
                palmRejection = prefs[Keys.PALM_REJECTION] ?: false,
                pressureSensitivity = prefs[Keys.PRESSURE_SENSITIVITY] ?: true,
                curveSmoothing = prefs[Keys.CURVE_SMOOTHING] ?: true,
                hoverCursor = prefs[Keys.HOVER_CURSOR] ?: true,
                keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
                showTimer = prefs[Keys.SHOW_TIMER] ?: false,
                showStageFrame = prefs[Keys.SHOW_STAGE_FRAME] ?: true,
                savedColors = prefs[Keys.SAVED_COLORS]
                    ?.split(",")
                    ?.mapNotNull { it.toLongOrNull(16) }
                    ?.ifEmpty { DefaultSavedColors }
                    ?: DefaultSavedColors
            )
            val updated = transform(current)
            prefs[Keys.PALM_REJECTION] = updated.palmRejection
            prefs[Keys.PRESSURE_SENSITIVITY] = updated.pressureSensitivity
            prefs[Keys.CURVE_SMOOTHING] = updated.curveSmoothing
            prefs[Keys.HOVER_CURSOR] = updated.hoverCursor
            prefs[Keys.KEEP_SCREEN_ON] = updated.keepScreenOn
            prefs[Keys.SHOW_TIMER] = updated.showTimer
            prefs[Keys.SHOW_STAGE_FRAME] = updated.showStageFrame
            prefs[Keys.SAVED_COLORS] = updated.savedColors
                .distinct()
                .take(16)
                .joinToString(",") { it.toString(16) }
        }
    }
}
