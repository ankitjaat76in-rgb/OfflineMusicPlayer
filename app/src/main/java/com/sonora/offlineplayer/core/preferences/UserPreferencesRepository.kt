package com.sonora.offlineplayer.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sonora.offlineplayer.core.model.EqualizerPreset
import com.sonora.offlineplayer.core.model.RepeatMode
import com.sonora.offlineplayer.core.model.SortOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "sonora_prefs")

data class UserPreferences(
    val oledBlackEnabled: Boolean = false,
    val dynamicAlbumColorsEnabled: Boolean = true,
    val filterShortAudioUnder30s: Boolean = true,
    val sortOption: SortOption = SortOption.TITLE_ASC,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val playbackSpeed: Float = 1.0f,
    val equalizerEnabled: Boolean = false,
    val equalizerPreset: EqualizerPreset = EqualizerPreset.NORMAL,
    val equalizerCustomBandsMb: List<Int> = listOf(0, 0, 0, 0, 0)
)

data class SavedQueueSnapshot(
    val songIds: List<Long>,
    val currentIndex: Int,
    val positionMs: Long
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val OLED_BLACK = booleanPreferencesKey("oled_black")
        val DYNAMIC_COLORS = booleanPreferencesKey("dynamic_colors")
        val FILTER_UNDER_30S = booleanPreferencesKey("filter_under_30s")
        val SORT_OPTION = stringPreferencesKey("sort_option")
        val SHUFFLE_ENABLED = booleanPreferencesKey("shuffle_enabled")
        val REPEAT_MODE = stringPreferencesKey("repeat_mode")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BANDS = stringPreferencesKey("eq_custom_bands")
        val LAST_QUEUE_IDS = stringPreferencesKey("last_queue_ids")
        val LAST_QUEUE_INDEX = intPreferencesKey("last_queue_index")
        val LAST_POSITION_MS = longPreferencesKey("last_position_ms")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val sortOption = runCatching {
            SortOption.valueOf(prefs[Keys.SORT_OPTION] ?: SortOption.TITLE_ASC.name)
        }.getOrDefault(SortOption.TITLE_ASC)

        val repeatMode = runCatching {
            RepeatMode.valueOf(prefs[Keys.REPEAT_MODE] ?: RepeatMode.OFF.name)
        }.getOrDefault(RepeatMode.OFF)

        val bands = (prefs[Keys.EQ_BANDS] ?: "0,0,0,0,0")
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .let { list -> if (list.size == 5) list else listOf(0, 0, 0, 0, 0) }

        UserPreferences(
            oledBlackEnabled = prefs[Keys.OLED_BLACK] ?: false,
            dynamicAlbumColorsEnabled = prefs[Keys.DYNAMIC_COLORS] ?: true,
            filterShortAudioUnder30s = prefs[Keys.FILTER_UNDER_30S] ?: true,
            sortOption = sortOption,
            shuffleEnabled = prefs[Keys.SHUFFLE_ENABLED] ?: false,
            repeatMode = repeatMode,
            playbackSpeed = (prefs[Keys.PLAYBACK_SPEED] ?: 1.0f).coerceIn(0.5f, 2.0f),
            equalizerEnabled = prefs[Keys.EQ_ENABLED] ?: false,
            equalizerPreset = EqualizerPreset.fromName(prefs[Keys.EQ_PRESET]),
            equalizerCustomBandsMb = bands
        )
    }

    suspend fun getPreferencesOnce(): UserPreferences = preferencesFlow.first()

    suspend fun setOledBlackEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.OLED_BLACK] = enabled }
    }

    suspend fun setDynamicAlbumColorsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLORS] = enabled }
    }

    suspend fun setFilterShortAudioUnder30s(enabled: Boolean) {
        context.dataStore.edit { it[Keys.FILTER_UNDER_30S] = enabled }
    }

    suspend fun setSortOption(option: SortOption) {
        context.dataStore.edit { it[Keys.SORT_OPTION] = option.name }
    }

    suspend fun setShuffleEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHUFFLE_ENABLED] = enabled }
    }

    suspend fun setRepeatMode(mode: RepeatMode) {
        context.dataStore.edit { it[Keys.REPEAT_MODE] = mode.name }
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        context.dataStore.edit { it[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.5f, 2.0f) }
    }

    suspend fun setEqualizerConfig(
        enabled: Boolean,
        preset: EqualizerPreset,
        customBandsMb: List<Int>
    ) {
        context.dataStore.edit {
            it[Keys.EQ_ENABLED] = enabled
            it[Keys.EQ_PRESET] = preset.name
            it[Keys.EQ_BANDS] = customBandsMb.joinToString(",")
        }
    }

    suspend fun saveQueueSnapshot(songIds: List<Long>, currentIndex: Int, positionMs: Long) {
        context.dataStore.edit {
            it[Keys.LAST_QUEUE_IDS] = songIds.joinToString(",")
            it[Keys.LAST_QUEUE_INDEX] = currentIndex.coerceAtLeast(0)
            it[Keys.LAST_POSITION_MS] = positionMs.coerceAtLeast(0L)
        }
    }

    suspend fun getSavedQueueSnapshot(): SavedQueueSnapshot {
        val prefs = context.dataStore.data.first()
        val ids = prefs[Keys.LAST_QUEUE_IDS]
            ?.split(",")
            ?.mapNotNull { it.trim().toLongOrNull() }
            .orEmpty()
        return SavedQueueSnapshot(
            songIds = ids,
            currentIndex = prefs[Keys.LAST_QUEUE_INDEX] ?: 0,
            positionMs = prefs[Keys.LAST_POSITION_MS] ?: 0L
        )
    }
}
