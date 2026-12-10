package com.neyman.radio_player

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import org.json.JSONArray

class SettingsManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("radio_prefs", Context.MODE_PRIVATE)

    var hideDuplicates: Boolean
        get() = prefs.getBoolean("hide_duplicates", false)
        set(value) = prefs.edit().putBoolean("hide_duplicates", value).apply()

    var minBitrate: Int
        get() = prefs.getInt("min_bitrate", 0)
        set(value) = prefs.edit().putInt("min_bitrate", value).apply()

    var bufferSeconds: Int
        get() = prefs.getInt("buffer_seconds", 5)
        set(value) = prefs.edit().putInt("buffer_seconds", value).apply()

    var recFormat: String
        get() = prefs.getString("rec_format", ".mp3") ?: ".mp3"
        set(value) = prefs.edit().putString("rec_format", value).apply()

    var recFolderUri: String
        get() = prefs.getString("rec_folder_uri", "") ?: ""
        set(value) = prefs.edit().putString("rec_folder_uri", value).apply()

    var batteryOptAsked: Boolean
        get() = prefs.getBoolean("battery_opt_asked", false)
        set(value) = prefs.edit().putBoolean("battery_opt_asked", value).apply()

    var autoplayAtStart: Boolean // Новый параметр для автовоспроизведения
        get() = prefs.getBoolean("autoplay_at_start", false)
        set(value) = prefs.edit().putBoolean("autoplay_at_start", value).apply()

    var autoReconnect: Boolean
        get() = prefs.getBoolean("auto_reconnect", false)
        set(value) = prefs.edit().putBoolean("auto_reconnect", value).apply()

    var autoSwitchOnFail: Boolean
        get() = prefs.getBoolean("auto_switch_on_fail", false)
        set(value) = prefs.edit().putBoolean("auto_switch_on_fail", value).apply()

    var audioFocusEnabled: Boolean
        get() = prefs.getBoolean("audio_focus_enabled", false)
        set(value) = prefs.edit().putBoolean("audio_focus_enabled", value).apply()

    var pauseOnUnplug: Boolean
        get() = prefs.getBoolean("pause_on_unplug", false)
        set(value) = prefs.edit().putBoolean("pause_on_unplug", value).apply()

    var fadeInOutEnabled: Boolean
        get() = prefs.getBoolean("fade_in_out", true)
        set(value) = prefs.edit().putBoolean("fade_in_out", value).apply()

    var trackHistoryEnabled: Boolean
        get() = prefs.getBoolean("track_history_enabled", false)
        set(value) = prefs.edit().putBoolean("track_history_enabled", value).apply()

    var trackHistoryLimit: Int
        get() = prefs.getInt("track_history_limit", 100)
        set(value) = prefs.edit().putInt("track_history_limit", value).apply()

    var stationHistoryEnabled: Boolean
        get() = prefs.getBoolean("station_history_enabled", false)
        set(value) = prefs.edit().putBoolean("station_history_enabled", value).apply()

    var stationHistoryLimit: Int
        get() = prefs.getInt("station_history_limit", 100)
        set(value) = prefs.edit().putInt("station_history_limit", value).apply()

    var localDatabaseEnabled: Boolean
        get() = prefs.getBoolean("local_database_enabled", false)
        set(value) = prefs.edit().putBoolean("local_database_enabled", value).apply()

    var autoCheckUpdates: Boolean
        get() = prefs.getBoolean("auto_check_updates", true)
        set(value) = prefs.edit().putBoolean("auto_check_updates", value).apply()

    var loggingEnabled: Boolean
        get() = prefs.getBoolean("logging_enabled", false)
        set(value) = prefs.edit().putBoolean("logging_enabled", value).apply()

    var tabsModeEnabled: Boolean
        get() = prefs.getBoolean("tabs_mode_enabled", false)
        set(value) = prefs.edit().putBoolean("tabs_mode_enabled", value).apply()

    var translateCatalogNames: Boolean
        get() = prefs.getBoolean("translate_catalog_names", false)
        set(value) = prefs.edit().putBoolean("translate_catalog_names", value).apply()

    var volumeNormalization: Boolean
        get() = prefs.getBoolean("volume_normalization", false)
        set(value) = prefs.edit().putBoolean("volume_normalization", value).apply()

    var splitRecordingByTracks: Boolean
        get() = prefs.getBoolean("split_recording_by_tracks", false)
        set(value) = prefs.edit().putBoolean("split_recording_by_tracks", value).apply()

    var eqEnabled: Boolean
        get() = prefs.getBoolean("eq_enabled", false)
        set(value) = prefs.edit().putBoolean("eq_enabled", value).apply()

    var eqPreset: String
        get() = prefs.getString("eq_preset", "flat") ?: "flat"
        set(value) = prefs.edit().putString("eq_preset", value).apply()

    fun getEqBands(): FloatArray {
        val bands = FloatArray(5)
        for (i in 0 until 5) {
            bands[i] = prefs.getFloat("eq_band_$i", 0f)
        }
        return bands
    }

    fun saveEqBands(bands: FloatArray) {
        val editor = prefs.edit()
        for (i in 0 until 5) {
            editor.putFloat("eq_band_$i", if (i < bands.size) bands[i] else 0f)
        }
        editor.apply()
    }

    fun applyPreset(preset: String) {
        eqPreset = preset
        val bands = when (preset) {
            "bass_boost" -> floatArrayOf(8f, 5f, 0f, 0f, 0f)
            "rock" -> floatArrayOf(5f, 3f, -1f, 3f, 6f)
            "pop" -> floatArrayOf(-1f, 2f, 5f, 2f, -1f)
            "jazz" -> floatArrayOf(4f, 2f, -2f, 2f, 4f)
            "classical" -> floatArrayOf(5f, 3f, -2f, 4f, 4f)
            "vocal" -> floatArrayOf(-2f, 1f, 5f, 3f, -1f)
            "electronic" -> floatArrayOf(6f, 4f, 0f, 2f, 5f)
            else -> floatArrayOf(0f, 0f, 0f, 0f, 0f)
        }
        saveEqBands(bands)
    }

    fun getTheme(): String = prefs.getString("app_theme", "system") ?: "system"
    fun saveTheme(theme: String) = prefs.edit().putString("app_theme", theme).apply()

    fun applyTheme(theme: String? = null) {
        val t = theme ?: getTheme()
        val mode = when (t) {
            "light" -> AppCompatDelegate.MODE_NIGHT_NO
            "dark" -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    fun getLanguage(): String = prefs.getString("app_language", "system") ?: "system"
    fun saveLanguage(lang: String) = prefs.edit().putString("app_language", lang).apply()

    fun applySettings() {
        applyTheme(getTheme())
    }

    fun saveFavorites(favorites: List<Station>) {
        // Use JSON for reliable storage (StringSet can lose data on app updates)
        val arr = JSONArray()
        for (station in favorites) {
            arr.put(station.toJson())
        }
        prefs.edit().putString("favorites_json", arr.toString()).apply()
    }

    fun loadFavorites(): ArrayList<Station> {
        val favList = ArrayList<Station>()
        
        // Try loading from new JSON format first
        val jsonStr = prefs.getString("favorites_json", null)
        if (jsonStr != null) {
            try {
                val arr = JSONArray(jsonStr)
                for (i in 0 until arr.length()) {
                    favList.add(Station.fromJson(arr.getJSONObject(i)))
                }
                return favList
            } catch (e: Exception) { }
        }
        
        // Fallback: migrate from old StringSet format
        val favSet = prefs.getStringSet("favorites_set", null)
        if (favSet != null && favSet.isNotEmpty()) {
            for (str in favSet) {
                val parts = str.split("|")
                if (parts.size >= 3) {
                    favList.add(Station(parts[0], parts[1], parts[2]))
                } else if (parts.size >= 2) {
                    favList.add(Station(parts[0], parts[1], ""))
                }
            }
            // Migrate to new format and clean up old one
            saveFavorites(favList)
            prefs.edit().remove("favorites_set").apply()
        }
        
        return favList
    }

    fun saveCustomStations(customList: List<Station>) {
        val arr = JSONArray()
        for (station in customList) {
            arr.put(station.toJson())
        }
        prefs.edit().putString("custom_stations_json", arr.toString()).apply()
    }

    fun loadCustomStations(): ArrayList<Station> {
        val list = ArrayList<Station>()
        val jsonStr = prefs.getString("custom_stations_json", null)
        if (jsonStr != null) {
            try {
                val arr = JSONArray(jsonStr)
                for (i in 0 until arr.length()) {
                    list.add(Station.fromJson(arr.getJSONObject(i)))
                }
                return list
            } catch (e: Exception) { }
        }
        val favs = loadFavorites()
        val customFavs = favs.filter { it.country == "Custom" }
        if (customFavs.isNotEmpty()) {
            list.addAll(customFavs)
            saveCustomStations(list)
        }
        return list
    }

    // Сохранение и загрузка последней станции
    fun saveLastStation(station: Station) {
        prefs.edit()
            .putString("last_station_name", station.name)
            .putString("last_station_url", station.url)
            .putString("last_station_country", station.country)
            .apply()
    }

    fun getLastStation(): Station? {
        val name = prefs.getString("last_station_name", null)
        val url = prefs.getString("last_station_url", null)
        val country = prefs.getString("last_station_country", "") ?: ""
        if (name != null && url != null) {
            return Station(name, url, country)
        }
        return null
    }

    // История прослушанных треков
    fun loadTrackHistory(): ArrayList<String> {
        val list = ArrayList<String>()
        val jsonStr = prefs.getString("track_history_json", null) ?: return list
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val t = arr.optString(i, "")
                if (t.isNotEmpty()) list.add(t)
            }
        } catch (e: Exception) {}
        return list
    }

    fun addTrackToHistory(track: String) {
        val clean = track.trim()
        if (!trackHistoryEnabled || clean.isEmpty()) return
        val list = loadTrackHistory()
        list.remove(clean)
        list.add(0, clean)
        val limit = trackHistoryLimit.coerceAtLeast(1)
        while (list.size > limit) list.removeAt(list.size - 1)
        val arr = JSONArray()
        for (t in list) arr.put(t)
        prefs.edit().putString("track_history_json", arr.toString()).apply()
    }

    fun trimTrackHistory() {
        val list = loadTrackHistory()
        val limit = trackHistoryLimit.coerceAtLeast(1)
        if (list.size <= limit) return
        while (list.size > limit) list.removeAt(list.size - 1)
        val arr = JSONArray()
        for (t in list) arr.put(t)
        prefs.edit().putString("track_history_json", arr.toString()).apply()
    }

    fun clearTrackHistory() {
        prefs.edit().remove("track_history_json").apply()
    }

    // История прослушанных станций (Недавние)
    fun loadStationHistory(): ArrayList<Station> {
        val list = ArrayList<Station>()
        val jsonStr = prefs.getString("station_history_json", null) ?: return list
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                list.add(Station.fromJson(arr.getJSONObject(i)))
            }
        } catch (e: Exception) {}
        return list
    }

    fun addStationToHistory(station: Station) {
        if (!stationHistoryEnabled || station.url.isBlank()) return
        val list = loadStationHistory()
        list.removeAll { it.url == station.url }
        list.add(0, station)
        val limit = stationHistoryLimit.coerceAtLeast(1)
        while (list.size > limit) list.removeAt(list.size - 1)
        val arr = JSONArray()
        for (s in list) arr.put(s.toJson())
        prefs.edit().putString("station_history_json", arr.toString()).apply()
    }

    fun trimStationHistory() {
        val list = loadStationHistory()
        val limit = stationHistoryLimit.coerceAtLeast(1)
        if (list.size <= limit) return
        while (list.size > limit) list.removeAt(list.size - 1)
        val arr = JSONArray()
        for (s in list) arr.put(s.toJson())
        prefs.edit().putString("station_history_json", arr.toString()).apply()
    }

    fun clearStationHistory() {
        prefs.edit().remove("station_history_json").apply()
    }

    fun loadSelectedTabsOrder(): ArrayList<String> {
        val list = ArrayList<String>()
        val jsonStr = prefs.getString("selected_tabs_json", null)
        if (jsonStr != null) {
            try {
                val arr = JSONArray(jsonStr)
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i, "")
                    if (id in ALL_TAB_IDS && id !in list) {
                        list.add(id)
                    }
                }
            } catch (_: Exception) {}
        }
        if (list.isEmpty()) {
            list.addAll(DEFAULT_TABS)
        }
        return ArrayList(list.take(MAX_TABS))
    }

    fun saveSelectedTabsOrder(tabs: List<String>) {
        val arr = JSONArray()
        for (id in tabs.filter { it in ALL_TAB_IDS }.distinct().take(MAX_TABS)) {
            arr.put(id)
        }
        prefs.edit().putString("selected_tabs_json", arr.toString()).apply()
    }

    fun loadRecordingSchedules(): ArrayList<RecordingSchedule> {
        val list = ArrayList<RecordingSchedule>()
        val jsonStr = prefs.getString("recording_schedules_json", null) ?: return list
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                list.add(RecordingSchedule.fromJson(arr.getJSONObject(i)))
            }
        } catch (_: Exception) {}
        return list
    }

    fun saveRecordingSchedules(schedules: List<RecordingSchedule>) {
        val arr = JSONArray()
        for (s in schedules) {
            arr.put(s.toJson())
        }
        prefs.edit().putString("recording_schedules_json", arr.toString()).apply()
    }

    companion object {
        val PRESET_NAMES = arrayOf("flat", "bass_boost", "rock", "pop", "jazz", "classical", "vocal", "electronic", "custom")
        const val MAX_TABS = 5
        val DEFAULT_TABS = listOf("FAVORITES", "COUNTRIES", "GENRES", "TOP_STATIONS", "SEARCH")
        val ALL_TAB_IDS = listOf(
            "SEARCH",
            "COUNTRIES",
            "GENRES",
            "TOP_STATIONS",
            "FAVORITES",
            "CUSTOM_STATIONS",
            "RECENT_STATIONS",
            "TRACK_HISTORY",
            "SCHEDULED_RECORDINGS"
        )
    }
}
