package com.neyman.radio_player

import android.Manifest
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.DialogInterface
import android.content.*
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.*
import android.provider.DocumentsContract
import android.view.Gravity
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.os.LocaleListCompat
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.*
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {
    private val TAG = "RadioAppLog"
    private lateinit var settings: SettingsManager

    private val stations = ArrayList<Station>()
    private val countries = ArrayList<String>()
    private val genres = ArrayList<String>()
    private var favorites = ArrayList<Station>()
    private var customStations = ArrayList<Station>()
    private var updateDbStatusUi: (() -> Unit)? = null
    private var allLoadedCustomStations = ArrayList<Station>()
    private var currentPlaylist = ArrayList<Station>()
    private var currentStationIndex = -1
    private var recentStations = ArrayList<Station>()
    private lateinit var btnRecentTab: Button
    private lateinit var btnTrackHistoryTab: Button
    private var currentAudioCodec = ""
    private var currentAudioBitrate = 0
    private var currentAudioSampleRate = 0
    private var currentAudioChannels = 0

    private lateinit var navLayout: LinearLayout
    private lateinit var navScroll: ScrollView
    private lateinit var tabBarScroll: HorizontalScrollView
    private lateinit var tabBarLayout: LinearLayout
    private lateinit var btnInlineSearch: Button
    private lateinit var btnSortStations: Button
    private var currentStationSort = "name_asc"
    private var swipeStartX = 0f
    private var swipeStartY = 0f
    private var swipeStartTime = 0L
    private lateinit var listView: ListView
    private lateinit var settingsScroll: ScrollView
    private lateinit var listAdapter: ArrayAdapter<String>
    private lateinit var stationNameText: TextView
    private lateinit var btnPlayPause: Button
    private lateinit var miniPlayerLayout: LinearLayout
    private lateinit var folderDisplay: TextView
    private lateinit var countrySearchEdit: EditText
    private lateinit var countrySearchLayout: LinearLayout
    private var allCountries = ArrayList<String>()
    private var allCountriesRaw = ArrayList<String>()
    private var countriesRaw = ArrayList<String>()
    private var genresRaw = ArrayList<String>()
    private var allLoadedStations = ArrayList<Station>()
    private var displayedSchedules = ArrayList<RecordingSchedule>()
    private var m3uImportTarget = "CUSTOM"

    private var currentMode = "MAIN_MENU"
    private var preSettingsMode = "MAIN_MENU"
    private var currentCountryName = ""
    private var currentGenreName = ""
    private val currentLang: String
        get() {
            if (!::settings.isInitialized) {
                val sysLang = Locale.getDefault().language.lowercase(Locale.ROOT)
                return when {
                    sysLang.startsWith("tr") -> "tr"
                    sysLang.startsWith("az") -> "az"
                    sysLang.startsWith("en") -> "en"
                    else -> "ru"
                }
            }
            val userLang = settings.getLanguage()
            return if (userLang == "system") {
                val sysLang = Locale.getDefault().language.lowercase(Locale.ROOT)
                when {
                    sysLang.startsWith("tr") -> "tr"
                    sysLang.startsWith("az") -> "az"
                    sysLang.startsWith("en") -> "en"
                    else -> "ru"
                }
            } else {
                userLang
            }
        }
    private val isTr: Boolean get() = currentLang == "tr"
    private val isAz: Boolean get() = currentLang == "az"
    private val isEn: Boolean get() = currentLang == "en"
    private var currentSongMetadata = ""
    private var currentPlayingStationName = ""
    private var currentPlayingStationUrl = ""
    private var consecutiveErrorSkips = 0
    private val autoSwitchHandler = Handler(Looper.getMainLooper())

    private val isRecording: Boolean get() = PlaybackService.isRecording

    private val API_SERVERS = listOf(
        "all.api.radio-browser.info",
        "de2.api.radio-browser.info",
        "de1.api.radio-browser.info",
        "nl1.api.radio-browser.info",
        "at1.api.radio-browser.info",
        "fi1.api.radio-browser.info"
    )

    private val MAIN_GENRES = listOf(
        "60s", "70s", "80s", "90s", "2000s", "acoustic", "adult", "adult contemporary", "alternative", "ambient",
        "blues", "chillout", "classic hits", "classic rock", "classical", "community radio", "country",
        "dance", "deep house", "disco", "easy listening", "electronic", "folk", "funk",
        "gospel", "hard rock", "hip hop", "hits", "house", "indie", "jazz", "latin", "lofi", "lounge", "love",
        "metal", "oldies", "pop", "public radio", "punk", "rap", "reggae", "retro", "rnb", "rock", "soul",
        "soundtrack", "techno", "top 40", "trance", "african", "arabic", "asian", "bollywood", "christian", "christmas",
        "contemporary", "instrumental", "irish", "islamic", "japanese", "jewish", "korean",
        "meditation", "minimal", "nature", "news", "opera", "polish", "portuguese", "russian",
        "salsa", "smooth jazz", "spanish", "sports", "swing", "talk", "tango", "tropical",
        "turkish", "urban", "variety", "world"
    )

    private val playbackReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                "com.neyman.radio.READY" -> {
                    consecutiveErrorSkips = 0
                    autoSwitchHandler.removeCallbacksAndMessages(null)
                    val name = intent.getStringExtra("name") ?: ""
                    val title = intent.getStringExtra("title") ?: ""
                    val url = intent.getStringExtra("url") ?: ""
                    if (url.isNotEmpty()) {
                        currentPlayingStationUrl = url
                    }
                    if (name.isNotEmpty()) {
                        currentPlayingStationName = name
                    }
                    if (title.isNotEmpty()) {
                        currentSongMetadata = title
                    }
                    val stName = if (currentPlayingStationName.isNotEmpty()) currentPlayingStationName else name
                    val displayText = if (currentSongMetadata.isNotEmpty() && !currentSongMetadata.equals(stName, ignoreCase = true)) {
                        "$stName - $currentSongMetadata"
                    } else {
                        stName
                    }
                    stationNameText.text = displayText
                    btnPlayPause.text = getStr("Пауза", "Duraklat")
                }
                "com.neyman.radio.METADATA" -> {
                    val title = intent.getStringExtra("title") ?: ""
                    updateSongInfo(title)
                }
                "com.neyman.radio.STATE" -> {
                    val isPlaying = intent.getBooleanExtra("isPlaying", false)
                    btnPlayPause.text = if (isPlaying) getStr("Пауза", "Duraklat") else getStr("Воспроизвести", "Oynat")
                }
                "com.neyman.radio.ERROR" -> {
                    val errCode = intent.getIntExtra("error_code", -1)
                    val errUrl = intent.getStringExtra("url") ?: ""
                    if (errUrl.isNotEmpty() && currentPlayingStationUrl.isNotEmpty() && errUrl != currentPlayingStationUrl) {
                        return
                    }
                    val stName = if (currentPlayingStationName.isNotEmpty()) currentPlayingStationName
                                 else if (currentStationIndex != -1 && currentPlaylist.isNotEmpty()) currentPlaylist[currentStationIndex].name else ""
                    val errText = if (errCode != -1) " (Code: $errCode)" else ""
                    stationNameText.text = getStr("Ошибка: ", "Hata: ") + stName + errText
                    btnPlayPause.text = getStr("Воспроизвести", "Oynat")
                    stationNameText.announceForAccessibility(getStr("Ошибка воспроизведения", "Çalma hatası"))

                    if (settings.autoSwitchOnFail && currentPlaylist.size > 1) {
                        consecutiveErrorSkips++
                        if (consecutiveErrorSkips < currentPlaylist.size) {
                            val skipMsg = getStr("Станция не работает. Переключение на следующую...", "İstasyon çalışmıyor. Sonrakine geçiliyor...")
                            Toast.makeText(this@MainActivity, skipMsg, Toast.LENGTH_SHORT).show()
                            stationNameText.announceForAccessibility(skipMsg)

                            autoSwitchHandler.removeCallbacksAndMessages(null)
                            autoSwitchHandler.postDelayed({
                                playNext(isAutoSwitch = true)
                            }, 1200L)
                        } else {
                            consecutiveErrorSkips = 0
                            val allFailMsg = getStr("Все станции в списке недоступны", "Listedeki tüm istasyonlar kullanılamıyor")
                            Toast.makeText(this@MainActivity, allFailMsg, Toast.LENGTH_LONG).show()
                            stationNameText.announceForAccessibility(allFailMsg)
                        }
                    }
                }
                "com.neyman.radio.AUDIO_INFO" -> {
                    currentAudioCodec = intent.getStringExtra("codec") ?: ""
                    currentAudioBitrate = intent.getIntExtra("bitrate", 0)
                    currentAudioSampleRate = intent.getIntExtra("sample_rate", 0)
                    currentAudioChannels = intent.getIntExtra("channels", 0)
                }
                "com.neyman.radio.RECONNECTING" -> {
                    val attempt = intent.getIntExtra("attempt", 1)
                    val max = intent.getIntExtra("max", 5)
                    val stName = if (currentPlayingStationName.isNotEmpty()) currentPlayingStationName
                                 else if (currentStationIndex != -1 && currentPlaylist.isNotEmpty()) currentPlaylist[currentStationIndex].name else ""
                    val msg = getStr("Переподключение ($attempt/$max): ", "Yeniden bağlanıyor ($attempt/$max): ", "Reconnecting ($attempt/$max): ", "Yenidən qoşulur ($attempt/$max): ") + stName
                    stationNameText.text = msg
                    btnPlayPause.text = getStr("Воспроизвести", "Oynat")
                    stationNameText.announceForAccessibility(msg)
                }
                "com.neyman.radio.UNPLUGGED" -> {
                    btnPlayPause.text = getStr("Воспроизвести", "Oynat")
                    val msg = getStr("Наушники отключены. Воспроизведение на паузе.", "Kulaklık çıkarıldı. Oynatma duraklatıldı.")
                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                    stationNameText.announceForAccessibility(msg)
                }
                "com.neyman.radio.NEXT" -> playNext(isAutoSwitch = false)
                "com.neyman.radio.PREV" -> playPrev()
                "com.neyman.radio.STOP_APP" -> attemptExit(force = true)
                "com.neyman.radio.RECORD_STATE" -> {
                    val msg = intent.getStringExtra("message")
                    if (!msg.isNullOrEmpty()) {
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                        stationNameText.announceForAccessibility(msg)
                    }
                    if (currentMode == "SCHEDULED_RECORDINGS") {
                        refreshScheduledRecordingsList()
                    }
                }
            }
        }
    }

    private val folderPickerLauncher = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            settings.recFolderUri = uri.toString()
            folderDisplay.text = getStr("Папка для записей: Выбрана своя папка", "Kayıt Klasörü: Özel klasör seçildi")
            Toast.makeText(this, getStr("Папка выбрана", "Klasör seçildi"), Toast.LENGTH_SHORT).show()
        }
    }

    private val logExportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            thread {
                try {
                    val logContent = AppLogger.buildExportContent(this@MainActivity)
                    contentResolver.openOutputStream(uri)?.use { it.write(logContent.toByteArray(Charsets.UTF_8)) }
                    runOnUiThread {
                        Toast.makeText(
                            this@MainActivity,
                            getStr("Лог сохранен!", "Günlük kaydedildi!", "Log saved!", "Jurnal saxlanıldı!"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } catch (_: Exception) {}
            }
        }
    }

    private val exportFavoritesLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            thread {
                try {
                    val json = getSharedPreferences("radio_prefs", Context.MODE_PRIVATE).getString("favorites_json", "[]") ?: "[]"
                    contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                    runOnUiThread { Toast.makeText(this@MainActivity, getStr("Избранное успешно сохранено", "Favoriler başarıyla dışa aktarıldı"), Toast.LENGTH_LONG).show() }
                } catch (e: Exception) {}
            }
        }
    }

    private val importFavoritesLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            thread {
                try {
                    val bytes = contentResolver.openInputStream(uri)?.readBytes() ?: return@thread
                    val newFavs = ArrayList<Station>()

                    try {
                        val fileText = String(bytes, Charsets.UTF_8)
                        val arr = JSONArray(fileText)
                        for (i in 0 until arr.length()) newFavs.add(Station.fromJson(arr.getJSONObject(i)))
                    } catch (e: Exception) {
                        val unpickler = net.razorvine.pickle.Unpickler()
                        val data = unpickler.loads(bytes)
                        if (data is ArrayList<*>) {
                            for (item in data) {
                                if (item is HashMap<*, *>) {
                                    val name = item["name"] as? String ?: ""
                                    val url = item["url_resolved"] as? String ?: item["url"] as? String ?: ""
                                    if (name.isNotEmpty() && url.isNotEmpty() && newFavs.none { it.url == url }) {
                                        newFavs.add(Station(name, url, "Imported"))
                                    }
                                }
                            }
                        }
                    }
                    
                    if (newFavs.isNotEmpty()) {
                        runOnUiThread {
                            favorites.clear()
                            favorites.addAll(newFavs)
                            settings.saveFavorites(favorites)
                            if (currentMode == "FAVORITES") updateList(favorites.map { it.name })
                            Toast.makeText(this@MainActivity, getStr("Восстановлено ${newFavs.size} станций!", "${newFavs.size} istasyon geri yüklendi!", "Restored ${newFavs.size} stations!", "${newFavs.size} stansiya bərpa edildi!"), Toast.LENGTH_LONG).show()
                        }
                    } else {
                        runOnUiThread { Toast.makeText(this@MainActivity, getStr("Станции не найдены", "İstasyonlar bulunamadı"), Toast.LENGTH_SHORT).show() }
                    }
                } catch (e: Exception) { runOnUiThread { Toast.makeText(this@MainActivity, getStr("Ошибка файла", "Dosya hatası"), Toast.LENGTH_SHORT).show() } }
            }
        }
    }

    
    private val importDatabaseLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            importLocalDatabaseFromUri(uri)
        }
    }

    private var m3uExportData: String? = null

    private val exportM3uLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
        if (uri != null && !m3uExportData.isNullOrEmpty()) {
            val data = m3uExportData ?: ""
            thread {
                try {
                    contentResolver.openOutputStream(uri)?.use { it.write(data.toByteArray(Charsets.UTF_8)) }
                    runOnUiThread { Toast.makeText(this@MainActivity, getStr("M3U успешно сохранен", "M3U başarıyla kaydedildi"), Toast.LENGTH_LONG).show() }
                } catch (e: Exception) {
                    runOnUiThread { Toast.makeText(this@MainActivity, getStr("Ошибка сохранения M3U", "M3U kaydetme hatası"), Toast.LENGTH_SHORT).show() }
                } finally {
                    m3uExportData = null
                }
            }
        }
    }

    private val importM3uLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            thread {
                try {
                    val bytes = contentResolver.openInputStream(uri)?.readBytes() ?: return@thread
                    val fileContent = String(bytes, Charsets.UTF_8)
                    val imported = parseM3uContent(fileContent)
                    if (imported.isNotEmpty()) {
                        runOnUiThread {
                            var added = 0
                            if (m3uImportTarget == "FAVORITES") {
                                for (st in imported) {
                                    if (favorites.none { it.url == st.url }) {
                                        favorites.add(st)
                                        added++
                                    }
                                }
                                settings.saveFavorites(favorites)
                                if (currentMode == "FAVORITES") updateList(favorites.map { it.name })
                                Toast.makeText(this@MainActivity, getStr("Добавлено $added станций из M3U в избранное!", "$added istasyon M3U'dan favorilere eklendi!", "Added $added stations from M3U to favorites!", "M3U-dan sevimlilərə $added stansiya əlavə edildi!"), Toast.LENGTH_LONG).show()
                            } else {
                                for (st in imported) {
                                    if (customStations.none { it.url == st.url }) {
                                        customStations.add(st)
                                        added++
                                    }
                                }
                                settings.saveCustomStations(customStations)
                                allLoadedCustomStations.clear()
                                allLoadedCustomStations.addAll(customStations)
                                if (currentMode == "CUSTOM_STATIONS") {
                                    filterCustomStations(countrySearchEdit.text.toString())
                                }
                                Toast.makeText(this@MainActivity, getStr("Добавлено $added пользовательских станций из M3U!", "$added kullanıcı istasyonu M3U'dan eklendi!", "Added $added custom stations from M3U!", "M3U-dan $added istifadəçi stansiyası əlavə edildi!"), Toast.LENGTH_LONG).show()
                            }
                        }
                    } else {
                        runOnUiThread { Toast.makeText(this@MainActivity, getStr("В M3U файле станции не найдены", "M3U dosyasında istasyon bulunamadı"), Toast.LENGTH_SHORT).show() }
                    }
                } catch (e: Exception) {
                    runOnUiThread { Toast.makeText(this@MainActivity, getStr("Ошибка чтения M3U файла", "M3U dosyası okuma hatası"), Toast.LENGTH_SHORT).show() }
                }
            }
        }
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    private fun isNightModeActive(): Boolean {
        val currentNightMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return currentNightMode == Configuration.UI_MODE_NIGHT_YES
    }

    companion object {
        private var hasAutoCheckedUpdate = false
    }

    private var pendingApkToInstall: File? = null

    private val installUnknownAppsLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val apk = pendingApkToInstall
        if (apk != null && apk.exists()) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls()) {
                installApkFile(apk)
            }
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        settings = SettingsManager(this)
        settings.applyTheme()
        super.onCreate(savedInstanceState)
        
        // isTr dynamically evaluated via property
        favorites = settings.loadFavorites()
        customStations = settings.loadCustomStations()
        allLoadedCustomStations.clear()
        allLoadedCustomStations.addAll(customStations)
        checkBatteryOptimization()
        
        val filter = IntentFilter().apply {
            addAction("com.neyman.radio.READY")
            addAction("com.neyman.radio.METADATA")
            addAction("com.neyman.radio.STATE")
            addAction("com.neyman.radio.ERROR")
            addAction("com.neyman.radio.AUDIO_INFO")
            addAction("com.neyman.radio.RECONNECTING")
            addAction("com.neyman.radio.UNPLUGGED")
            addAction("com.neyman.radio.NEXT")
            addAction("com.neyman.radio.PREV")
            addAction("com.neyman.radio.STOP_APP")
            addAction("com.neyman.radio.RECORD_STATE")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(playbackReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(playbackReceiver, filter)
        }
        
        val permissionsToRequest = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED) permissionsToRequest.add(Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) permissionsToRequest.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
        if (permissionsToRequest.isNotEmpty()) requestPermissionLauncher.launch(permissionsToRequest.toTypedArray())
        
        val mainLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        navLayout = LinearLayout(this).apply { 
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(48, 48, 48, 48)
        }
        val btnParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(0, 16, 0, 16) }
        
        val btnSearchTab = Button(this).apply { text = getStr("Поиск", "Arama"); isAllCaps = false; layoutParams = btnParams }
        val btnCountriesTab = Button(this).apply { text = getStr("Страны", "Ülkeler"); isAllCaps = false; layoutParams = btnParams }
        val btnGenresTab = Button(this).apply { text = getStr("Жанры", "Türler"); isAllCaps = false; layoutParams = btnParams }
        val btnTopTab = Button(this).apply { text = getStr("Популярные", "Popüler"); isAllCaps = false; layoutParams = btnParams }
        val btnFavTab = Button(this).apply { text = getStr("Избранное", "Favoriler"); isAllCaps = false; layoutParams = btnParams }
        val btnCustomTab = Button(this).apply { text = getStr("Пользовательские станции", "Kullanıcı İstasyonları"); isAllCaps = false; layoutParams = btnParams }
        btnRecentTab = Button(this).apply { 
            text = getStr("История станций", "Son Çalınan İstasyonlar")
            isAllCaps = false
            layoutParams = btnParams
            visibility = if (settings.stationHistoryEnabled) View.VISIBLE else View.GONE
        }
        btnTrackHistoryTab = Button(this).apply {
            text = getStr("История треков", "Son dinlenen şarkılar")
            isAllCaps = false
            layoutParams = btnParams
            visibility = if (settings.trackHistoryEnabled) View.VISIBLE else View.GONE
            setOnClickListener { showTrackHistoryDialog() }
        }

        navLayout.addView(btnSearchTab)
        navLayout.addView(btnCountriesTab)
        navLayout.addView(btnGenresTab)
        navLayout.addView(btnTopTab)
        navLayout.addView(btnFavTab)
        navLayout.addView(btnCustomTab)
        navLayout.addView(btnRecentTab)
        navLayout.addView(btnTrackHistoryTab)

        listView = ListView(this)
        listAdapter = object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, ArrayList()) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent)
                
                ViewCompat.setAccessibilityDelegate(view, null)
                if (currentMode == "COUNTRIES" || currentMode == "GENRES") return view

                val list = when (currentMode) {
                    "FAVORITES" -> favorites
                    "CUSTOM_STATIONS" -> customStations
                    "RECENT_STATIONS" -> recentStations
                    else -> stations
                }
                if (position >= 0 && position < list.size) {
                    ViewCompat.setAccessibilityDelegate(view, object : AccessibilityDelegateCompat() {
                        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                            super.onInitializeAccessibilityNodeInfo(host, info)
                            val station = list[position]
                            val isFav = favorites.any { it.url == station.url }
                            
                            info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(101, if (isFav) getStr("Удалить из избранного", "Favorilerden çıkar") else getStr("Добавить в избранное", "Favorilere ekle")))
                            info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(102, getStr("Скопировать название песни", "Şarkı adını kopyala")))
                            info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(103, getStr("Информация", "Bilgi")))
                            info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(104, getStr("Поделиться", "Paylaş")))
                            info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(105, getStr("Экспортировать в M3U", "M3U olarak dışa aktar")))
                            info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(112, getStr("Искать песню в Spotify", "Şarkıyı Spotify'da Ara")))
                            info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(113, getStr("Искать песню в Deezer", "Şarkıyı Deezer'da Ara")))
                            if (currentMode == "CUSTOM_STATIONS") {
                                info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(106, getStr("Удалить из пользовательских", "Kullanıcı istasyonlarından sil")))
                            }
                            if (currentMode == "FAVORITES" && favorites.size > 1) {
                                if (position > 0) {
                                    info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(107, getStr("Переместить вверх", "Yukarı taşı")))
                                    info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(110, getStr("Переместить в самое начало", "En başa taşı")))
                                }
                                if (position < favorites.size - 1) {
                                    info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(108, getStr("Переместить вниз", "Aşağı taşı")))
                                    info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(111, getStr("Переместить в самый конец", "En sona taşı")))
                                }
                                info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(109, getStr("Переместить на позицию...", "Konuma taşı...")))
                            }
                        }

                        override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean {
                            if (position >= list.size) return false
                            val station = list[position]
                            when (action) {
                                101 -> { toggleFavorite(station); return true }
                                102 -> { copySongMetadata(station); return true }
                                103 -> { showStationInfo(station); return true }
                                104 -> { shareStation(station); return true }
                                105 -> { exportStationsToM3u(listOf(station), "${station.name.replace(Regex("[^a-zA-Z0-9.-]"), "_")}.m3u"); return true }
                                112 -> {
                                    val track = if (currentStationIndex != -1 && currentPlaylist.getOrNull(currentStationIndex)?.url == station.url && currentSongMetadata.isNotEmpty()) currentSongMetadata else station.name
                                    openSpotifySearch(track)
                                    return true
                                }
                                113 -> {
                                    val track = if (currentStationIndex != -1 && currentPlaylist.getOrNull(currentStationIndex)?.url == station.url && currentSongMetadata.isNotEmpty()) currentSongMetadata else station.name
                                    openDeezerSearch(track)
                                    return true
                                }
                                106 -> { if (currentMode == "CUSTOM_STATIONS") { removeCustomStation(station); return true } }
                                107 -> {
                                    if (currentMode == "FAVORITES") {
                                        val cur = favorites.indexOfFirst { it.url == station.url }
                                        if (cur > 0) moveFavorite(cur, cur - 1)
                                        return true
                                    }
                                }
                                108 -> {
                                    if (currentMode == "FAVORITES") {
                                        val cur = favorites.indexOfFirst { it.url == station.url }
                                        if (cur != -1 && cur < favorites.size - 1) moveFavorite(cur, cur + 1)
                                        return true
                                    }
                                }
                                109 -> {
                                    if (currentMode == "FAVORITES") {
                                        showMoveFavoriteDialog(station)
                                        return true
                                    }
                                }
                                110 -> {
                                    if (currentMode == "FAVORITES") {
                                        val cur = favorites.indexOfFirst { it.url == station.url }
                                        if (cur > 0) moveFavorite(cur, 0)
                                        return true
                                    }
                                }
                                111 -> {
                                    if (currentMode == "FAVORITES") {
                                        val cur = favorites.indexOfFirst { it.url == station.url }
                                        if (cur != -1 && cur < favorites.size - 1) moveFavorite(cur, favorites.size - 1)
                                        return true
                                    }
                                }
                            }
                            return super.performAccessibilityAction(host, action, args)
                        }
                    })
                }
                return view
            }
        }
        listView.adapter = listAdapter

        settingsScroll = ScrollView(this).apply { visibility = View.GONE }
        settingsScroll.addView(createSettingsLayout())

        val isNight = isNightModeActive()
        val panelTopDivider = GradientDrawable().apply {
            setColor(if (isNight) Color.parseColor("#E2E8F0") else Color.parseColor("#111827"))
        }
        val panelBody = GradientDrawable().apply {
            setColor(if (isNight) Color.parseColor("#181A20") else Color.parseColor("#E8EDF2"))
        }
        val panelBg = LayerDrawable(arrayOf(panelTopDivider, panelBody)).apply {
            setLayerInset(1, 0, dpToPx(2), 0, 0)
        }

        fun styleContrastPlayerButton(btn: Button, isPrimary: Boolean) {
            val fillColor = if (isNight) {
                if (isPrimary) Color.parseColor("#FFFFFF") else Color.parseColor("#E8EEF5")
            } else {
                if (isPrimary) Color.parseColor("#0A2E5C") else Color.parseColor("#1A202C")
            }
            val strokeColor = if (isNight) Color.parseColor("#FFFFFF") else Color.parseColor("#000000")
            val textColor = if (isNight) Color.parseColor("#000000") else Color.parseColor("#FFFFFF")
            val rippleColor = if (isNight) Color.parseColor("#33000000") else Color.parseColor("#44FFFFFF")

            val shape = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpToPx(10).toFloat()
                setColor(fillColor)
                setStroke(dpToPx(2), strokeColor)
            }
            btn.background = RippleDrawable(ColorStateList.valueOf(rippleColor), shape, null)
            btn.backgroundTintList = null
            btn.setTextColor(textColor)
        }

        miniPlayerLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(12), dpToPx(10), dpToPx(12), dpToPx(10))
            background = panelBg
        }

        stationNameText = TextView(this).apply {
            text = getStr("Радио не выбрано", "Radyo seçilmedi")
            textSize = 18f
            setTextColor(if (isNight) Color.parseColor("#FFFFFF") else Color.parseColor("#000000"))
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dpToPx(8), dpToPx(4), dpToPx(8), dpToPx(8))
            isFocusable = true
            setOnClickListener { showMiniPlayerMenu() }
        }
        
        val controlsLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val btnControlParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(dpToPx(5), dpToPx(2), dpToPx(5), dpToPx(4))
        }

        val btnPrevBtn = Button(this).apply {
            text = getStr("Предыдущий", "Önceki")
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            minHeight = dpToPx(56)
            setPadding(dpToPx(4), dpToPx(12), dpToPx(4), dpToPx(12))
            layoutParams = btnControlParams
            setOnClickListener { playPrev() }
        }.also { styleContrastPlayerButton(it, isPrimary = false) }
        btnPlayPause = Button(this).apply {
            text = getStr("Воспроизвести", "Oynat")
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            minHeight = dpToPx(56)
            setPadding(dpToPx(4), dpToPx(12), dpToPx(4), dpToPx(12))
            layoutParams = btnControlParams
            setOnClickListener { togglePlayPause() }
        }.also { styleContrastPlayerButton(it, isPrimary = true) }
        val btnNextBtn = Button(this).apply {
            text = getStr("Следующий", "Sonraki")
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            minHeight = dpToPx(56)
            setPadding(dpToPx(4), dpToPx(12), dpToPx(4), dpToPx(12))
            layoutParams = btnControlParams
            setOnClickListener { playNext() }
        }.also { styleContrastPlayerButton(it, isPrimary = false) }
        
        controlsLayout.addView(btnPrevBtn)
        controlsLayout.addView(btnPlayPause)
        controlsLayout.addView(btnNextBtn)
        miniPlayerLayout.addView(stationNameText)
        miniPlayerLayout.addView(controlsLayout)

        tabBarLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpToPx(6), dpToPx(4), dpToPx(6), dpToPx(4))
        }
        tabBarScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            visibility = View.GONE
            isFillViewport = true
            addView(tabBarLayout, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        mainLayout.addView(tabBarScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        navScroll = ScrollView(this).apply { isFillViewport = true }
        navScroll.addView(navLayout, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        mainLayout.addView(navScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        countrySearchLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(16, 8, 16, 8)
        }
        countrySearchEdit = EditText(this).apply {
            hint = getStr("Поиск страны...", "Ülke ara...")
            setSingleLine(true)
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH && currentMode == "SEARCH_RESULTS") {
                    val q = text.toString().trim()
                    if (q.isNotEmpty()) fetchStations(q, isSearch = true)
                    true
                } else {
                    false
                }
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    val q = s?.toString() ?: ""
                    when (currentMode) {
                        "COUNTRIES" -> filterCountries(q)
                        "STATIONS_OF_COUNTRY", "STATIONS_OF_GENRE", "TOP_STATIONS", "SEARCH_RESULTS" -> filterStations(q)
                        "CUSTOM_STATIONS" -> filterCustomStations(q)
                    }
                }
            })
        }
        btnInlineSearch = Button(this).apply {
            text = getStr("Найти", "Ara")
            isAllCaps = false
            visibility = View.GONE
            setOnClickListener {
                val q = countrySearchEdit.text.toString().trim()
                if (q.isNotEmpty()) fetchStations(q, isSearch = true)
            }
        }
        btnSortStations = Button(this).apply {
            text = getStr("Сортировка", "Sıralama", "Sort", "Sıralama")
            isAllCaps = false
            visibility = View.GONE
            setOnClickListener { showStationSortDialog() }
        }
        countrySearchLayout.addView(countrySearchEdit)
        countrySearchLayout.addView(btnInlineSearch)
        countrySearchLayout.addView(btnSortStations)
        mainLayout.addView(countrySearchLayout, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        mainLayout.addView(listView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        mainLayout.addView(settingsScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        mainLayout.addView(miniPlayerLayout, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        setContentView(mainLayout)
        rebuildTabBar()
        updateUIForMode()

        btnSearchTab.setOnClickListener { switchToSection("SEARCH") }
        btnCountriesTab.setOnClickListener { switchToSection("COUNTRIES") }
        btnGenresTab.setOnClickListener { switchToSection("GENRES") }
        btnTopTab.setOnClickListener { switchToSection("TOP_STATIONS") }
        btnFavTab.setOnClickListener { switchToSection("FAVORITES") }
        btnCustomTab.setOnClickListener { switchToSection("CUSTOM_STATIONS") }
        btnRecentTab.setOnClickListener { switchToSection("RECENT_STATIONS") }

        listView.setOnItemClickListener { _, _, position, _ ->
            when (currentMode) {
                "COUNTRIES" -> {
                    val rawCountry = if (position in countriesRaw.indices) countriesRaw[position] else countries[position]
                    loadStationsByCountry(rawCountry.substringBefore(" ("))
                }
                "GENRES" -> {
                    val rawGenre = if (position in genresRaw.indices) genresRaw[position] else genres[position]
                    loadStationsByGenre(rawGenre.substringBefore(" ("))
                }
                "FAVORITES" -> playStation(position, favorites)
                "CUSTOM_STATIONS" -> playStation(position, customStations)
                "RECENT_STATIONS" -> playStation(position, recentStations)
                "TRACK_HISTORY" -> {
                    val tracks = settings.loadTrackHistory()
                    if (position in tracks.indices) showTrackActionDialog(tracks[position])
                }
                "SCHEDULED_RECORDINGS" -> {
                    if (position == 0) {
                        showAddScheduleDialog()
                    } else if (position - 1 in displayedSchedules.indices) {
                        showScheduleActionDialog(displayedSchedules[position - 1])
                    }
                }
                else -> playStation(position, stations)
            }
        }
        
        listView.setOnItemLongClickListener { _, _, position, _ ->
            if (currentMode == "COUNTRIES") {
                if (position in countries.indices) {
                    val rawEntry = if (position in countriesRaw.indices) countriesRaw[position] else countries[position]
                    val countryName = rawEntry.substringBefore(" (")
                    val displayName = countries[position].substringBefore(" (")
                    val options = arrayOf(
                        getStr("Экспортировать станции страны в M3U", "Ülke istasyonlarını M3U olarak dışa aktar")
                    )
                    AlertDialog.Builder(this)
                        .setTitle(displayName)
                        .setItems(options) { _, which ->
                            when (which) {
                                0 -> exportCountryStationsToM3u(countryName)
                            }
                        }.show()
                    return@setOnItemLongClickListener true
                }
                return@setOnItemLongClickListener false
            }
            if (currentMode == "GENRES" || currentMode == "TRACK_HISTORY" || currentMode == "SCHEDULED_RECORDINGS") return@setOnItemLongClickListener false
            val list = when (currentMode) {
                "FAVORITES" -> favorites
                "CUSTOM_STATIONS" -> customStations
                "RECENT_STATIONS" -> recentStations
                else -> stations
            }
            if (position in list.indices) { showStationListMenu(list[position]); true } else false
        }

        if (settings.tabsModeEnabled) {
            val tabs = settings.loadSelectedTabsOrder()
            if (tabs.isNotEmpty()) {
                switchToSection(tabs[0], fromTab = true)
            }
        }

        val lastStation = settings.getLastStation()
        if (lastStation != null) {
            currentPlayingStationName = lastStation.name
            stationNameText.text = lastStation.name
            if (settings.autoplayAtStart) {
                currentPlaylist = arrayListOf(lastStation)
                currentStationIndex = 0
                playStation(0, currentPlaylist)
            }
        }

        if (settings.autoCheckUpdates && !hasAutoCheckedUpdate) {
            hasAutoCheckedUpdate = true
            checkAppUpdates(manual = false)
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (::settings.isInitialized && settings.tabsModeEnabled && currentMode != "SETTINGS") {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    swipeStartX = ev.rawX
                    swipeStartY = ev.rawY
                    swipeStartTime = System.currentTimeMillis()
                }
                MotionEvent.ACTION_UP -> {
                    val dx = ev.rawX - swipeStartX
                    val dy = ev.rawY - swipeStartY
                    val dt = System.currentTimeMillis() - swipeStartTime
                    if (dt < 600 && kotlin.math.abs(dx) > dpToPx(80) && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 2.0f) {
                        val loc = IntArray(2)
                        tabBarScroll.getLocationOnScreen(loc)
                        if (swipeStartY < loc[1] || swipeStartY > loc[1] + tabBarScroll.height) {
                            if (dx < 0) moveTab(1) else moveTab(-1)
                        }
                    }
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun getActiveTabId(): String {
        return when (currentMode) {
            "SEARCH_RESULTS" -> "SEARCH"
            "STATIONS_OF_COUNTRY" -> "COUNTRIES"
            "STATIONS_OF_GENRE" -> "GENRES"
            else -> currentMode
        }
    }

    private fun getTabTitle(tabId: String): String {
        return when (tabId) {
            "SEARCH" -> getStr("Поиск", "Arama", "Search", "Axtarış")
            "COUNTRIES" -> getStr("Страны", "Ülkeler", "Countries", "Ölkələr")
            "GENRES" -> getStr("Жанры", "Türler", "Genres", "Janrlar")
            "TOP_STATIONS" -> getStr("Популярные", "Popüler", "Popular", "Populyar")
            "FAVORITES" -> getStr("Избранное", "Favoriler", "Favorites", "Sevimlilər")
            "CUSTOM_STATIONS" -> getStr("Пользовательские станции", "Kullanıcı İstasyonları", "Custom stations", "İstifadəçi stansiyaları")
            "RECENT_STATIONS" -> getStr("История станций", "Son Çalınan İstasyonlar", "Station history", "Stansiya tarixçəsi")
            "TRACK_HISTORY" -> getStr("История треков", "Son dinlenen şarkılar", "Track history", "Son dinlənilən mahnılar")
            "SCHEDULED_RECORDINGS" -> getStr("Запланированная запись", "Planlı Kayıt", "Scheduled recording", "Planlı yazılış")
            else -> tabId
        }
    }

    private fun rebuildTabBar() {
        if (!::tabBarLayout.isInitialized) return
        tabBarLayout.removeAllViews()
        if (!settings.tabsModeEnabled) {
            tabBarScroll.visibility = View.GONE
            return
        }
        val tabs = settings.loadSelectedTabsOrder()
        val isNight = isNightModeActive()
        val activeId = getActiveTabId()

        for ((index, tabId) in tabs.withIndex()) {
            val isSelectedTab = (tabId == activeId)
            val btn = Button(this).apply {
                text = getTabTitle(tabId)
                isAllCaps = false
                isSelected = isSelectedTab
                textSize = 14f
                setTypeface(null, if (isSelectedTab) Typeface.BOLD else Typeface.NORMAL)
                setPadding(dpToPx(12), dpToPx(8), dpToPx(12), dpToPx(8))
                minHeight = dpToPx(44)
                val fill = if (isSelectedTab) {
                    if (isNight) Color.parseColor("#FFFFFF") else Color.parseColor("#0A2E5C")
                } else {
                    if (isNight) Color.parseColor("#2A2F3A") else Color.parseColor("#DCE3EC")
                }
                val txtColor = if (isSelectedTab) {
                    if (isNight) Color.parseColor("#000000") else Color.parseColor("#FFFFFF")
                } else {
                    if (isNight) Color.parseColor("#FFFFFF") else Color.parseColor("#000000")
                }
                val shape = GradientDrawable().apply {
                    cornerRadius = dpToPx(8).toFloat()
                    setColor(fill)
                    setStroke(dpToPx(1), if (isNight) Color.parseColor("#90A4AE") else Color.parseColor("#1A202C"))
                }
                background = shape
                backgroundTintList = null
                setTextColor(txtColor)
                val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(dpToPx(3), dpToPx(2), dpToPx(3), dpToPx(2))
                }
                layoutParams = lp
                val posDesc = "${index + 1} / ${tabs.size}"
                contentDescription = "${getTabTitle(tabId)}, $posDesc"
                setOnClickListener { switchToSection(tabId, fromTab = true) }
            }
            tabBarLayout.addView(btn)
        }
        tabBarScroll.visibility = if (currentMode == "SETTINGS") View.GONE else View.VISIBLE
    }

    private fun moveTab(delta: Int) {
        val tabs = settings.loadSelectedTabsOrder()
        if (tabs.size <= 1) return
        val curIdx = tabs.indexOf(getActiveTabId()).takeIf { it >= 0 } ?: 0
        val nextIdx = (curIdx + delta + tabs.size) % tabs.size
        val nextTabId = tabs[nextIdx]
        switchToSection(nextTabId, fromTab = true)
        tabBarLayout.announceForAccessibility(getTabTitle(nextTabId))
    }

    private fun switchToSection(sectionId: String, fromTab: Boolean = false) {
        when (sectionId) {
            "SEARCH" -> {
                if (settings.tabsModeEnabled) {
                    currentMode = "SEARCH_RESULTS"
                    updateUIForMode()
                    countrySearchEdit.setText("")
                    updateList(stations.map { it.name })
                    countrySearchEdit.requestFocus()
                } else {
                    showSearchDialog()
                }
            }
            "COUNTRIES" -> {
                currentMode = "COUNTRIES"
                updateUIForMode()
                if (countries.isEmpty()) {
                    loadCountries()
                } else {
                    countrySearchEdit.setText("")
                    countries.clear()
                    countries.addAll(allCountries)
                    countriesRaw.clear()
                    countriesRaw.addAll(allCountriesRaw)
                    updateList(countries)
                    listView.announceForAccessibility(getStr("Загружено ${countries.size} стран", "${countries.size} ülke yüklendi", "Loaded ${countries.size} countries", "${countries.size} ölkə yükləndi"))
                }
            }
            "GENRES" -> {
                currentMode = "GENRES"
                updateUIForMode()
                if (genres.isEmpty()) {
                    loadGenres()
                } else {
                    updateList(genres)
                    listView.announceForAccessibility(getStr("Загружено ${genres.size} жанров", "${genres.size} tür yüklendi", "Loaded ${genres.size} genres", "${genres.size} janr yükləndi"))
                }
            }
            "TOP_STATIONS" -> {
                currentMode = "TOP_STATIONS"
                updateUIForMode()
                if (settings.localDatabaseEnabled && RadioDatabaseManager.hasDatabase(this)) {
                    stationNameText.announceForAccessibility(getStr("Загрузка...", "Yükleniyor..."))
                    thread {
                        val list = RadioDatabaseManager.getPopularStations(this, 100, settings.minBitrate, settings.hideDuplicates)
                        stations.clear()
                        stations.addAll(list)
                        allLoadedStations.clear()
                        allLoadedStations.addAll(list)
                        runOnUiThread {
                            updateList(stations.map { it.name })
                            val stCount = stations.size
                            listView.announceForAccessibility(getStr("Загружено $stCount станций из локальной базы", "Yerel veritabanından $stCount istasyon yüklendi", "Loaded $stCount stations from local database", "Yerli bazadan $stCount stansiya yükləndi"))
                        }
                    }
                    return
                }
                fetchStations("topclick/100")
            }
            "FAVORITES" -> {
                currentMode = "FAVORITES"
                updateUIForMode()
                updateList(favorites.map { it.name })
                listView.announceForAccessibility(getStr("В избранном ${favorites.size} станций", "Favorilerde ${favorites.size} istasyon var", "${favorites.size} stations in favorites", "Sevimlilərdə ${favorites.size} stansiya var"))
            }
            "CUSTOM_STATIONS" -> {
                currentMode = "CUSTOM_STATIONS"
                updateUIForMode()
                countrySearchEdit.setText("")
                customStations.clear()
                customStations.addAll(allLoadedCustomStations)
                updateList(customStations.map { it.name })
                val cSize = customStations.size
                listView.announceForAccessibility(getStr("Пользовательских станций: $cSize", "Kullanıcı istasyonları: $cSize", "Custom stations: $cSize", "İstifadəçi stansiyaları: $cSize"))
            }
            "RECENT_STATIONS" -> {
                currentMode = "RECENT_STATIONS"
                updateUIForMode()
                recentStations = settings.loadStationHistory()
                updateList(recentStations.map { it.name })
                val rSize = recentStations.size
                listView.announceForAccessibility(if (rSize == 0) getStr("История станций пуста", "İstasyon geçmişi boş") else getStr("Недавних станций: $rSize", "Son çalınan istasyon: $rSize", "Recent stations: $rSize", "Son stansiyalar: $rSize"))
            }
            "TRACK_HISTORY" -> {
                if (settings.tabsModeEnabled) {
                    currentMode = "TRACK_HISTORY"
                    updateUIForMode()
                    val tracks = settings.loadTrackHistory()
                    updateList(tracks)
                } else {
                    showTrackHistoryDialog()
                }
            }
            "SCHEDULED_RECORDINGS" -> {
                currentMode = "SCHEDULED_RECORDINGS"
                updateUIForMode()
                refreshScheduledRecordingsList()
            }
        }
    }

    private fun updateUIForMode() {
        countrySearchLayout.visibility = View.GONE
        btnInlineSearch.visibility = View.GONE
        btnSortStations.visibility = View.GONE
        val tabsOn = settings.tabsModeEnabled
        when (currentMode) {
            "MAIN_MENU" -> { 
                if (tabsOn) {
                    val firstTab = settings.loadSelectedTabsOrder().firstOrNull() ?: "FAVORITES"
                    switchToSection(firstTab, fromTab = true)
                    return
                }
                navScroll.visibility = View.VISIBLE; navLayout.visibility = View.VISIBLE; listView.visibility = View.GONE; settingsScroll.visibility = View.GONE
                miniPlayerLayout.visibility = View.VISIBLE
                btnRecentTab.visibility = if (settings.stationHistoryEnabled) View.VISIBLE else View.GONE
                btnTrackHistoryTab.visibility = if (settings.trackHistoryEnabled) View.VISIBLE else View.GONE
                supportActionBar?.setDisplayHomeAsUpEnabled(false)
                supportActionBar?.title = "Radio Player"
            }
            "SEARCH_RESULTS" -> { 
                navScroll.visibility = View.GONE; navLayout.visibility = View.GONE; listView.visibility = View.VISIBLE; settingsScroll.visibility = View.GONE
                miniPlayerLayout.visibility = View.VISIBLE
                countrySearchLayout.visibility = View.VISIBLE
                btnSortStations.visibility = View.VISIBLE
                if (tabsOn) {
                    btnInlineSearch.visibility = View.VISIBLE
                    countrySearchEdit.hint = getStr("Поиск по названию...", "İsimle ara...")
                } else {
                    countrySearchEdit.hint = getStr("Поиск станции...", "İstasyon ara...")
                }
                supportActionBar?.setDisplayHomeAsUpEnabled(!tabsOn)
                supportActionBar?.title = if (tabsOn) getTabTitle("SEARCH") else getStr("Результаты поиска", "Arama Sonuçları") 
            }
            "COUNTRIES" -> { 
                navScroll.visibility = View.GONE; navLayout.visibility = View.GONE; listView.visibility = View.VISIBLE; settingsScroll.visibility = View.GONE
                miniPlayerLayout.visibility = View.VISIBLE; countrySearchLayout.visibility = View.VISIBLE
                countrySearchEdit.hint = getStr("Поиск страны...", "Ülke ara...")
                supportActionBar?.setDisplayHomeAsUpEnabled(!tabsOn)
                supportActionBar?.title = getStr("Страны", "Ülkeler") 
            }
            "GENRES" -> { 
                navScroll.visibility = View.GONE; navLayout.visibility = View.GONE; listView.visibility = View.VISIBLE; settingsScroll.visibility = View.GONE
                miniPlayerLayout.visibility = View.VISIBLE
                supportActionBar?.setDisplayHomeAsUpEnabled(!tabsOn)
                supportActionBar?.title = getStr("Жанры", "Türler") 
            }
            "STATIONS_OF_COUNTRY" -> { 
                navScroll.visibility = View.GONE; navLayout.visibility = View.GONE; listView.visibility = View.VISIBLE; settingsScroll.visibility = View.GONE
                miniPlayerLayout.visibility = View.VISIBLE; countrySearchLayout.visibility = View.VISIBLE
                btnSortStations.visibility = View.VISIBLE
                countrySearchEdit.hint = getStr("Поиск станции...", "İstasyon ara...")
                supportActionBar?.setDisplayHomeAsUpEnabled(true)
                supportActionBar?.title = currentCountryName 
            }
            "STATIONS_OF_GENRE" -> { 
                navScroll.visibility = View.GONE; navLayout.visibility = View.GONE; listView.visibility = View.VISIBLE; settingsScroll.visibility = View.GONE
                miniPlayerLayout.visibility = View.VISIBLE; countrySearchLayout.visibility = View.VISIBLE
                btnSortStations.visibility = View.VISIBLE
                countrySearchEdit.hint = getStr("Поиск станции...", "İstasyon ara...")
                supportActionBar?.setDisplayHomeAsUpEnabled(true)
                supportActionBar?.title = currentGenreName 
            }
            "TOP_STATIONS" -> { 
                navScroll.visibility = View.GONE; navLayout.visibility = View.GONE; listView.visibility = View.VISIBLE; settingsScroll.visibility = View.GONE
                miniPlayerLayout.visibility = View.VISIBLE; countrySearchLayout.visibility = View.VISIBLE
                btnSortStations.visibility = View.VISIBLE
                countrySearchEdit.hint = getStr("Поиск станции...", "İstasyon ara...")
                supportActionBar?.setDisplayHomeAsUpEnabled(!tabsOn)
                supportActionBar?.title = getStr("Популярные станции", "Popüler İstasyonlar") 
            }
            "FAVORITES" -> { 
                navScroll.visibility = View.GONE; navLayout.visibility = View.GONE; listView.visibility = View.VISIBLE; settingsScroll.visibility = View.GONE
                miniPlayerLayout.visibility = View.VISIBLE
                supportActionBar?.setDisplayHomeAsUpEnabled(!tabsOn)
                supportActionBar?.title = getStr("Избранное", "Favoriler") 
            }
            "CUSTOM_STATIONS" -> { 
                navScroll.visibility = View.GONE; navLayout.visibility = View.GONE; listView.visibility = View.VISIBLE; settingsScroll.visibility = View.GONE
                miniPlayerLayout.visibility = View.VISIBLE; countrySearchLayout.visibility = View.VISIBLE
                countrySearchEdit.hint = getStr("Поиск среди своих станций...", "Kullanıcı istasyonlarında ara...")
                supportActionBar?.setDisplayHomeAsUpEnabled(!tabsOn)
                supportActionBar?.title = getStr("Пользовательские станции", "Kullanıcı İstasyonları") 
            }
            "RECENT_STATIONS" -> { 
                navScroll.visibility = View.GONE; navLayout.visibility = View.GONE; listView.visibility = View.VISIBLE; settingsScroll.visibility = View.GONE
                miniPlayerLayout.visibility = View.VISIBLE
                supportActionBar?.setDisplayHomeAsUpEnabled(!tabsOn)
                supportActionBar?.title = getStr("История станций", "Son Çalınan İstasyonlar") 
            }
            "TRACK_HISTORY" -> {
                navScroll.visibility = View.GONE; navLayout.visibility = View.GONE; listView.visibility = View.VISIBLE; settingsScroll.visibility = View.GONE
                miniPlayerLayout.visibility = View.VISIBLE
                supportActionBar?.setDisplayHomeAsUpEnabled(!tabsOn)
                supportActionBar?.title = getStr("История треков", "Son dinlenen şarkılar")
            }
            "SCHEDULED_RECORDINGS" -> {
                navScroll.visibility = View.GONE; navLayout.visibility = View.GONE; listView.visibility = View.VISIBLE; settingsScroll.visibility = View.GONE
                miniPlayerLayout.visibility = View.VISIBLE
                supportActionBar?.setDisplayHomeAsUpEnabled(!tabsOn)
                supportActionBar?.title = getTabTitle("SCHEDULED_RECORDINGS")
            }
            "SETTINGS" -> { 
                navScroll.visibility = View.GONE; navLayout.visibility = View.GONE; listView.visibility = View.GONE; settingsScroll.visibility = View.VISIBLE
                miniPlayerLayout.visibility = View.GONE
                supportActionBar?.setDisplayHomeAsUpEnabled(true)
                supportActionBar?.title = getStr("Настройки", "Ayarlar") 
            }
        }
        rebuildTabBar()
        invalidateOptionsMenu()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        menu.clear()
        if (currentMode == "SETTINGS") {
            return super.onPrepareOptionsMenu(menu)
        }
        val tabsOn = settings.tabsModeEnabled
        val selectedTabs = if (tabsOn) settings.loadSelectedTabsOrder() else emptyList()

        menu.add(0, 1, 0, getStr("Настройки", "Ayarlar", "Settings", "Ayarlar"))
        if (!tabsOn) {
            menu.add(0, 9, 0, getTabTitle("SCHEDULED_RECORDINGS"))
        } else {
            for ((idx, secId) in SettingsManager.ALL_TAB_IDS.withIndex()) {
                if (secId in selectedTabs) continue
                if (secId == "RECENT_STATIONS" && !settings.stationHistoryEnabled) continue
                if (secId == "TRACK_HISTORY" && !settings.trackHistoryEnabled) continue
                menu.add(0, 100 + idx, 0, getTabTitle(secId))
            }
        }
        if (currentMode == "CUSTOM_STATIONS") {
            menu.add(0, 3, 0, getStr("Добавить станцию", "İstasyon Ekle", "Add Station", "Stansiya əlavə et"))
        }
        if (currentMode == "CUSTOM_STATIONS" || currentMode == "FAVORITES") {
            menu.add(0, 4, 0, getStr("Экспорт в M3U", "M3U Olarak Dışa Aktar", "Export to M3U", "M3U kimi ixrac et"))
        }
        if (currentMode == "RECENT_STATIONS" && recentStations.isNotEmpty()) {
            menu.add(0, 6, 0, getStr("Очистить историю", "Geçmişi Temizle", "Clear History", "Tarixçəni təmizlə"))
        }
        menu.add(0, 8, 0, getStr("Справка", "Kılavuz", "Help", "Kömək"))
        menu.add(0, 7, 0, getStr("О программе", "Hakkında", "About", "Proqram haqqında"))
        menu.add(0, 2, 0, getStr("Выход", "Çıkış", "Exit", "Çıxış"))
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId >= 100 && item.itemId < 100 + SettingsManager.ALL_TAB_IDS.size) {
            val secId = SettingsManager.ALL_TAB_IDS[item.itemId - 100]
            switchToSection(secId, fromTab = false)
            return true
        }
        when (item.itemId) {
            android.R.id.home -> onBackPressed()
            1 -> { preSettingsMode = currentMode; currentMode = "SETTINGS"; updateUIForMode() }
            2 -> attemptExit(force = true)
            3 -> showAddCustomStationMenu()
            4 -> {
                val toExport = when (currentMode) {
                    "FAVORITES" -> favorites
                    "CUSTOM_STATIONS" -> allLoadedCustomStations
                    "RECENT_STATIONS" -> recentStations
                    else -> if (stations.isNotEmpty()) stations else favorites
                }
                exportStationsToM3u(toExport, "radio_playlist.m3u")
            }
            6 -> clearStationHistoryDialog()
            7 -> showAboutDialog()
            8 -> showHelpDialog()
            9 -> switchToSection("SCHEDULED_RECORDINGS", fromTab = false)
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onBackPressed() {
        when (currentMode) {
            "STATIONS_OF_COUNTRY" -> { currentMode = "COUNTRIES"; countrySearchEdit.setText(""); updateUIForMode(); countries.clear(); countries.addAll(allCountries); countriesRaw.clear(); countriesRaw.addAll(allCountriesRaw); updateList(countries) }
            "STATIONS_OF_GENRE" -> { currentMode = "GENRES"; updateUIForMode(); updateList(genres) }
            "SETTINGS" -> {
                currentMode = if (settings.tabsModeEnabled && preSettingsMode == "MAIN_MENU") {
                    settings.loadSelectedTabsOrder().firstOrNull() ?: "FAVORITES"
                } else {
                    preSettingsMode
                }
                updateUIForMode()
            }
            "COUNTRIES", "GENRES", "TOP_STATIONS", "FAVORITES", "CUSTOM_STATIONS", "RECENT_STATIONS", "SEARCH_RESULTS", "TRACK_HISTORY", "SCHEDULED_RECORDINGS" -> {
                if (settings.tabsModeEnabled) {
                    super.onBackPressed()
                } else {
                    currentMode = "MAIN_MENU"
                    updateUIForMode()
                }
            }
            else -> super.onBackPressed()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_NEXT -> { playNext(); return true }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { playPrev(); return true }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { togglePlayPause(); return true }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun getStr(ru: String, tr: String, en: String = "", az: String = ""): String {
        return when (currentLang) {
            "tr" -> LocalizationData.TR_OVERRIDE[ru] ?: LocalizationData.TR_OVERRIDE[tr] ?: tr
            "en" -> if (en.isNotEmpty()) en else (LocalizationData.EN[ru] ?: LocalizationData.EN[tr] ?: ru)
            "az" -> if (az.isNotEmpty()) az else (LocalizationData.AZ[ru] ?: LocalizationData.AZ[tr] ?: tr)
            else -> ru
        }
    }

    private fun addSettingItem(layout: LinearLayout, title: String, displayNames: Array<String>, values: Array<String>, currentValue: () -> String, onSelected: (String) -> Unit): Button {
        val btn = Button(this).apply {
            isAllCaps = false
            val current = currentValue()
            val idx = values.indexOf(current).takeIf { it >= 0 } ?: 0
            text = "$title: ${displayNames[idx]}"
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dpToPx(16), dpToPx(14), dpToPx(16), dpToPx(14))
            minHeight = dpToPx(56)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dpToPx(4), 0, dpToPx(4))
            }
            setOnClickListener {
                val currentDialogIdx = values.indexOf(currentValue()).takeIf { it >= 0 } ?: 0
                AlertDialog.Builder(this@MainActivity)
                    .setTitle(title)
                    .setSingleChoiceItems(displayNames, currentDialogIdx) { dialog, which ->
                        text = "$title: ${displayNames[which]}"
                        onSelected(values[which])
                        dialog.dismiss()
                    }
                    .setNegativeButton(getStr("Отмена", "İptal"), null)
                    .show()
            }
        }
        layout.addView(btn)
        return btn
    }

    private fun addSwitchSetting(
        layout: LinearLayout,
        title: String,
        isChecked: Boolean,
        onCheckedChange: (Boolean) -> Unit
    ): Switch {
        val sw = Switch(this).apply {
            text = title
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            this.isChecked = isChecked
            setPadding(dpToPx(12), dpToPx(14), dpToPx(12), dpToPx(14))
            minHeight = dpToPx(56)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dpToPx(4), 0, dpToPx(4))
            }
            setOnCheckedChangeListener { _, isCheckedVal ->
                onCheckedChange(isCheckedVal)
            }
        }
        layout.addView(sw)
        return sw
    }

    private fun notifyEqUpdated() {
        try {
            val intent = Intent(this, PlaybackService::class.java).apply {
                action = "UPDATE_EQ"
            }
            startService(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun getEqPresetDisplayName(preset: String): String {
        return when (preset.lowercase(Locale.ROOT)) {
            "flat" -> getStr("Обычный (Flat)", "Düz (Flat)")
            "bass_boost" -> getStr("Усиление басов", "Bas Güçlendirme")
            "rock" -> getStr("Рок", "Rock")
            "pop" -> getStr("Поп", "Pop")
            "jazz" -> getStr("Джаз", "Caz")
            "classical" -> getStr("Классика", "Klasik")
            "vocal" -> getStr("Вокал", "Vokal")
            "electronic" -> getStr("Электронная", "Elektronik")
            "custom" -> getStr("Пользовательский", "Özel")
            else -> preset
        }
    }

    private fun getEqSettingSummary(): String {
        return if (!settings.eqEnabled) {
            getStr("Эквалайзер: Выключен", "Ekolayzer: Kapalı")
        } else {
            getStr("Эквалайзер: ", "Ekolayzer: ") + getEqPresetDisplayName(settings.eqPreset)
        }
    }

    private fun showEqSelectionDialog(onUpdated: () -> Unit) {
        val options = arrayOf("off", "flat", "bass_boost", "rock", "pop", "jazz", "classical", "vocal", "electronic", "custom")
        val displayNames: Array<CharSequence> = options.map { opt ->
            if (opt == "off") getStr("Выключен", "Kapalı") as CharSequence
            else getEqPresetDisplayName(opt) as CharSequence
        }.toTypedArray()

        val currentIndex = if (!settings.eqEnabled) {
            0
        } else {
            val idx = options.indexOf(settings.eqPreset.lowercase(Locale.ROOT))
            if (idx >= 0) idx else 1
        }

        AlertDialog.Builder(this)
            .setTitle(getStr("Эквалайзер (5 полос)", "Ses Ekolayzeri (5 Bant)"))
            .setSingleChoiceItems(displayNames, currentIndex) { dialog: DialogInterface, which: Int ->
                val chosen = options[which]
                if (chosen == "off") {
                    settings.eqEnabled = false
                    notifyEqUpdated()
                    Toast.makeText(this, getStr("Эквалайзер выключен", "Ekolayzer kapalı"), Toast.LENGTH_SHORT).show()
                    onUpdated()
                    dialog.dismiss()
                } else if (chosen == "custom") {
                    settings.eqEnabled = true
                    settings.eqPreset = "custom"
                    notifyEqUpdated()
                    onUpdated()
                    dialog.dismiss()
                    showEqManualDialog {
                        onUpdated()
                    }
                } else {
                    settings.eqEnabled = true
                    settings.applyPreset(chosen)
                    notifyEqUpdated()
                    Toast.makeText(this, getStr("Эквалайзер: ", "Ekolayzer: ") + getEqPresetDisplayName(chosen), Toast.LENGTH_SHORT).show()
                    onUpdated()
                    dialog.dismiss()
                }
            }
            .setNegativeButton(getStr("Отмена", "İptal"), null)
            .show()
    }

    private fun showEqManualDialog(onBandsChanged: () -> Unit) {
        val bandNamesRu = arrayOf("60 Гц (Глубокий бас)", "230 Гц (Бас)", "910 Гц (Средние)", "3.6 кГц (Высокие средние)", "14 кГц (Высокие)")
        val bandNamesTr = arrayOf("60 Hz (Derin Bas)", "230 Hz (Bas)", "910 Hz (Orta)", "3.6 kHz (Üst Orta)", "14 kHz (Tiz)")
        val bandNamesEn = arrayOf("60 Hz (Deep Bass)", "230 Hz (Bass)", "910 Hz (Midrange)", "3.6 kHz (Upper Mid)", "14 kHz (Treble)")
        val bandNamesAz = arrayOf("60 Hz (Dərin bas)", "230 Hz (Bas)", "910 Hz (Orta tezliklər)", "3.6 kHz (Yuxarı orta)", "14 kHz (Yüksək tezliklər)")
        
        val dialogLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(24), dpToPx(16), dpToPx(24), dpToPx(16))
        }
        val dialogScroll = ScrollView(this).apply { addView(dialogLayout) }
        
        val bands = settings.getEqBands()
        val valueLabels = mutableListOf<TextView>()
        val seekBars = mutableListOf<SeekBar>()
        
        for (i in 0 until 5) {
            val bandLabel = TextView(this).apply {
                text = getStr(bandNamesRu[i], bandNamesTr[i], bandNamesEn[i], bandNamesAz[i])
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setPadding(0, dpToPx(8), 0, dpToPx(2))
            }
            val gainVal = bands[i].toInt()
            val gainText = if (gainVal > 0) "+$gainVal dB" else "$gainVal dB"
            val valLabel = TextView(this).apply {
                text = gainText
                textSize = 13f
            }
            valueLabels.add(valLabel)
            
            val seekBar = SeekBar(this).apply {
                max = 24
                progress = (bands[i] + 12f).toInt().coerceIn(0, 24)
                contentDescription = getStr(bandNamesRu[i], bandNamesTr[i], bandNamesEn[i], bandNamesAz[i])
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                        if (fromUser) {
                            val g = progress - 12
                            bands[i] = g.toFloat()
                            valLabel.text = if (g > 0) "+$g dB" else "$g dB"
                            settings.saveEqBands(bands)
                            settings.eqPreset = "custom"
                            notifyEqUpdated()
                            onBandsChanged()
                        }
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            }
            seekBars.add(seekBar)
            
            dialogLayout.addView(bandLabel)
            dialogLayout.addView(valLabel)
            dialogLayout.addView(seekBar)
        }
        
        AlertDialog.Builder(this)
            .setTitle(getStr("Ручная настройка (5 полос)", "Manuel Ayar (5 Bant)"))
            .setView(dialogScroll)
            .setNeutralButton(getStr("Сбросить в 0", "Sıfırla")) { _, _ ->
                settings.saveEqBands(floatArrayOf(0f, 0f, 0f, 0f, 0f))
                settings.eqPreset = "custom"
                notifyEqUpdated()
                onBandsChanged()
            }
            .setPositiveButton(getStr("Готово", "Tamam"), null)
            .show()
    }

    private fun createSettingsLayout(): LinearLayout {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 32, 32, 32) }
        fun addHeader(text: String) { layout.addView(TextView(this).apply { this.text = text; textSize = 16f; setTypeface(null, Typeface.BOLD); setPadding(0, 24, 0, 8) }) }

        addSettingItem(layout, getStr("Тема оформления", "Tema"), arrayOf(getStr("Системная", "Sistem"), getStr("Светлая", "Açık"), getStr("Темная", "Koyu")), arrayOf("system", "light", "dark"), { settings.getTheme() }) { newTheme ->
            settings.saveTheme(newTheme); settings.applySettings()
        }

        val langDisplayNames = arrayOf(
            getStr("Системный", "Sistem", "System", "Sistem"),
            "Azərbaycan dili",
            "English",
            "Türkçe",
            "Русский"
        )
        val langValues = arrayOf("system", "az", "en", "tr", "ru")
        addSettingItem(layout, getStr("Язык приложения", "Uygulama Dili", "App Language", "Tətbiq dili"), langDisplayNames, langValues, { settings.getLanguage() }) { newLang ->
            settings.saveLanguage(newLang)
            val tag = if (newLang == "system") "" else newLang
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
            recreate()
        }

        lateinit var btnEditTabs: Button
        addSwitchSetting(
            layout,
            getStr("Использовать вкладки (экспериментально)", "Sekmeleri kullan (deneysel)", "Use tabs (experimental)", "Vərəqlərdən istifadə et (eksperimental)"),
            settings.tabsModeEnabled
        ) { enabled ->
            settings.tabsModeEnabled = enabled
            btnEditTabs.visibility = if (enabled) View.VISIBLE else View.GONE
            if (enabled) {
                preSettingsMode = settings.loadSelectedTabsOrder().firstOrNull() ?: "FAVORITES"
            } else {
                preSettingsMode = "MAIN_MENU"
            }
            rebuildTabBar()
            invalidateOptionsMenu()
        }

        btnEditTabs = Button(this).apply {
            isAllCaps = false
            text = getStr("Редактировать вкладки (до 5)", "Sekmeleri düzenle (en fazla 5)", "Edit tabs (up to 5)", "Vərəqləri redaktə et (maks. 5)")
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dpToPx(16), dpToPx(14), dpToPx(16), dpToPx(14))
            minHeight = dpToPx(56)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dpToPx(4), 0, dpToPx(4))
            }
            visibility = if (settings.tabsModeEnabled) View.VISIBLE else View.GONE
            setOnClickListener { showEditTabsDialog() }
        }
        layout.addView(btnEditTabs)

        lateinit var btnTuneCustom: Button
        val btnEqSetting = Button(this).apply {
            isAllCaps = false
            text = getEqSettingSummary()
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dpToPx(16), dpToPx(14), dpToPx(16), dpToPx(14))
            minHeight = dpToPx(56)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dpToPx(4), 0, dpToPx(4))
            }
        }

        btnTuneCustom = Button(this).apply {
            isAllCaps = false
            text = getStr("Поднастроить эквалайзер (5 полос)...", "Ekolayzeri ince ayarla (5 bant)...")
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dpToPx(16), dpToPx(14), dpToPx(16), dpToPx(14))
            minHeight = dpToPx(56)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dpToPx(4), 0, dpToPx(4))
            }
            visibility = if (settings.eqEnabled && settings.eqPreset.equals("custom", ignoreCase = true)) View.VISIBLE else View.GONE
            setOnClickListener {
                showEqManualDialog {
                    btnEqSetting.text = getEqSettingSummary()
                }
            }
        }

        btnEqSetting.setOnClickListener {
            showEqSelectionDialog {
                btnEqSetting.text = getEqSettingSummary()
                btnTuneCustom.visibility = if (settings.eqEnabled && settings.eqPreset.equals("custom", ignoreCase = true)) View.VISIBLE else View.GONE
            }
        }

        layout.addView(btnEqSetting)
        layout.addView(btnTuneCustom)

        addSwitchSetting(layout, getStr("Плавное нарастание и затухание звука", "Sesin yumuşak açılması ve kısılması"), settings.fadeInOutEnabled) {
            settings.fadeInOutEnabled = it
        }

        addSwitchSetting(
            layout,
            getStr("Выравнивание громкости (компрессор/лимитер)", "Ses seviyesi dengeleme (kompresör/sınırlayıcı)", "Volume normalization (compressor/limiter)", "Səs səviyyəsini tarazlaşdırma (kompressor/limiter)"),
            settings.volumeNormalization
        ) { isChecked ->
            settings.volumeNormalization = isChecked
            val eqIntent = Intent(this@MainActivity, PlaybackService::class.java).apply {
                action = "UPDATE_EQ"
            }
            startService(eqIntent)
        }

        addSwitchSetting(
            layout,
            getStr("Разделять запись по трекам при смене метаданных", "Meta veri değiştiğinde kaydı parçalara böl", "Split recording by tracks on metadata change", "Metadata dəyişdikdə yazılışı treklərə böl"),
            settings.splitRecordingByTracks
        ) {
            settings.splitRecordingByTracks = it
        }

        addSwitchSetting(
            layout,
            getStr("Переводить названия стран и жанров на язык интерфейса", "Ülke ve tür adlarını arayüz diline çevir", "Translate country and genre names", "Ölkə və janr adlarını interfeys dilinə tərcümə et"),
            settings.translateCatalogNames
        ) { isChecked ->
            settings.translateCatalogNames = isChecked
            countries.clear()
            allCountries.clear()
            allCountriesRaw.clear()
            countriesRaw.clear()
            genres.clear()
            genresRaw.clear()
        }

        addSwitchSetting(layout, getStr("Автовоспроизведение при запуске", "Başlangıçta otomatik oynat"), settings.autoplayAtStart) {
            settings.autoplayAtStart = it
        }

        addSwitchSetting(layout, getStr("Скрывать дубликаты станций", "Kopyaları Gizle"), settings.hideDuplicates) {
            settings.hideDuplicates = it
        }

        addSettingItem(layout, getStr("Качество записи", "Kayıt Kalitesi"), arrayOf(getStr("По умолчанию (то что дает сервер)", "Varsayılan (sunucunun sağladığı)"), "64 kbps", "128 kbps", "192 kbps", "320 kbps"), arrayOf("0", "64", "128", "192", "320"), { settings.minBitrate.toString() }) { newBit ->
            settings.minBitrate = newBit.toInt()
        }

        addSettingItem(layout, getStr("Буферизация (Защита от заиканий)", "Önbelleğe Alma (Saniye)"), arrayOf("3 " + getStr("сек", "sn"), "5 " + getStr("сек", "sn") + getStr(" (По умолчанию)", " (Varsayılan)"), "10 " + getStr("сек", "sn"), "20 " + getStr("сек", "sn")), arrayOf("3", "5", "10", "20"), { settings.bufferSeconds.toString() }) { newBuf ->
            settings.bufferSeconds = newBuf.toInt()
        }

        addSwitchSetting(layout, getStr("Автопереподключение при обрыве сети", "Ağ kesildiğinde otomatik yeniden bağlan"), settings.autoReconnect) {
            settings.autoReconnect = it
        }

        addSwitchSetting(
            layout,
            getStr("Переключать на следующую при нерабочей станции", "Çalışmayan istasyonda otomatik sonrakine geç"),
            settings.autoSwitchOnFail
        ) { isChecked ->
            settings.autoSwitchOnFail = isChecked
            val msg = if (isChecked) {
                getStr("Автопереключение при нерабочей станции включено", "Çalışmayan istasyonda otomatik geçiş açık")
            } else {
                getStr("Автопереключение при нерабочей станции выключено", "Çalışmayan istasyonda otomatik geçiş kapalı")
            }
            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
            listView.announceForAccessibility(msg)
        }

        addSwitchSetting(layout, getStr("Управление аудиофокусом", "Ses Odağı Yönetimi"), settings.audioFocusEnabled) {
            settings.audioFocusEnabled = it
        }

        addSwitchSetting(layout, getStr("Автопауза при отключении наушников", "Kulaklık çıkarıldığında otomatik duraklat"), settings.pauseOnUnplug) {
            settings.pauseOnUnplug = it
        }

        lateinit var btnTrackLimit: Button
        addSwitchSetting(layout, getStr("История прослушанных треков", "Son dinlenen şarkılar"), settings.trackHistoryEnabled) {
            settings.trackHistoryEnabled = it
            btnTrackHistoryTab.visibility = if (it) View.VISIBLE else View.GONE
            btnTrackLimit.visibility = if (it) View.VISIBLE else View.GONE
        }

        val trackLimitNames = arrayOf(
            "15",
            "30",
            "50",
            "100" + getStr(" (По умолчанию)", " (Varsayılan)"),
            "200",
            "500"
        )
        val trackLimitValues = arrayOf("15", "30", "50", "100", "200", "500")
        btnTrackLimit = addSettingItem(
            layout,
            getStr("Количество хранимых треков", "Saklanan şarkı sayısı", "Stored tracks limit", "Saxlanılan mahnı sayı"),
            trackLimitNames,
            trackLimitValues,
            { settings.trackHistoryLimit.toString() }
        ) { newLimit ->
            settings.trackHistoryLimit = newLimit.toInt()
            settings.trimTrackHistory()
        }
        btnTrackLimit.visibility = if (settings.trackHistoryEnabled) View.VISIBLE else View.GONE

        lateinit var btnStationLimit: Button
        addSwitchSetting(layout, getStr("История станций (Недавние)", "Son çalınan istasyonlar geçmişi"), settings.stationHistoryEnabled) {
            settings.stationHistoryEnabled = it
            btnRecentTab.visibility = if (it) View.VISIBLE else View.GONE
            btnStationLimit.visibility = if (it) View.VISIBLE else View.GONE
        }

        val stationLimitNames = arrayOf(
            "20",
            "50",
            "100" + getStr(" (По умолчанию)", " (Varsayılan)"),
            "200",
            "500"
        )
        val stationLimitValues = arrayOf("20", "50", "100", "200", "500")
        btnStationLimit = addSettingItem(
            layout,
            getStr("Количество хранимых станций", "Saklanan istasyon sayısı", "Stored stations limit", "Saxlanılan stansiya sayı"),
            stationLimitNames,
            stationLimitValues,
            { settings.stationHistoryLimit.toString() }
        ) { newLimit ->
            settings.stationHistoryLimit = newLimit.toInt()
            settings.trimStationHistory()
        }
        btnStationLimit.visibility = if (settings.stationHistoryEnabled) View.VISIBLE else View.GONE

        val currentFolderText = if (settings.recFolderUri.isNotEmpty()) getStr("Выбрана своя папка", "Özel klasör seçildi") else getStr("Папка Music на телефоне", "Telefonda Music klasörü")
        folderDisplay = Button(this).apply {
            isAllCaps = false
            text = getStr("Папка для записей: ", "Kayıt Klasörü: ") + currentFolderText
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dpToPx(16), dpToPx(14), dpToPx(16), dpToPx(14))
            minHeight = dpToPx(56)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dpToPx(4), 0, dpToPx(4))
            }
            setOnClickListener { folderPickerLauncher.launch(null) }
        }
        layout.addView(folderDisplay)
        
        addHeader(getStr("Локальная база радиостанций", "Yerel Radyo Veritabanı"))

        val tvDbStatus = TextView(this).apply {
            textSize = 14f
            setPadding(dpToPx(16), dpToPx(4), dpToPx(16), dpToPx(8))
        }

        lateinit var btnDeleteDb: Button
        lateinit var swLocalDb: Switch

        val updateStatusBlock = {
            if (RadioDatabaseManager.hasDatabase(this@MainActivity)) {
                val stats = RadioDatabaseManager.getStats(this@MainActivity)
                if (stats != null) {
                    val stCount = stats.stationsCount
                    val cCount = stats.countriesCount
                    tvDbStatus.text = getStr(
                        "Статус: База загружена ($stCount станций, $cCount стран)",
                        "Durum: Veritabanı yüklendi ($stCount istasyon, $cCount ülke)",
                        "Status: Database loaded ($stCount stations, $cCount countries)",
                        "Status: Baza yükləndi ($stCount stansiya, $cCount ölkə)"
                    )
                } else {
                    tvDbStatus.text = getStr(
                        "Статус: База загружена",
                        "Durum: Veritabanı yüklendi"
                    )
                }
                btnDeleteDb.visibility = View.VISIBLE
            } else {
                tvDbStatus.text = getStr(
                    "Статус: База не установлена (скачайте или укажите файл)",
                    "Durum: Veritabanı yüklü değil (indirin veya dosya seçin)"
                )
                btnDeleteDb.visibility = View.GONE
            }
            swLocalDb.isChecked = settings.localDatabaseEnabled
        }
        updateDbStatusUi = updateStatusBlock

        swLocalDb = addSwitchSetting(
            layout,
            getStr("Использовать локальную базу (рекомендуется для пользователей из России)", "Yerel veritabanını kullan (Rusya'daki kullanıcılar için önerilir)"),
            settings.localDatabaseEnabled
        ) { isChecked ->
            if (isChecked && !RadioDatabaseManager.hasDatabase(this@MainActivity)) {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle(getStr("Локальная база", "Yerel Veritabanı"))
                    .setMessage(getStr(
                        "Файл базы radio_database.json не найден. Вы можете скачать его прямо сейчас или выбрать готовый файл с компьютера.",
                        "radio_database.json veritabanı dosyası bulunamadı. Şimdi indirebilir veya bilgisayardan hazır dosyayı seçebilirsiniz."
                    ))
                    .setPositiveButton(getStr("Скачать базу", "Veritabanını İndir")) { _, _ ->
                        startDatabaseDownload()
                    }
                    .setNeutralButton(getStr("Выбрать файл", "Dosya Seç")) { _, _ ->
                        importDatabaseLauncher.launch(arrayOf("*/*"))
                    }
                    .setNegativeButton(getStr("Отмена", "İptal")) { _, _ ->
                        swLocalDb.isChecked = false
                        settings.localDatabaseEnabled = false
                    }
                    .show()
            } else {
                settings.localDatabaseEnabled = isChecked
                countries.clear()
                genres.clear()
                val statusMsg = if (isChecked) {
                    getStr("Локальная база включена", "Yerel veritabanı etkinleştirildi")
                } else {
                    getStr("Локальная база выключена (используются серверы)", "Yerel veritabanı kapatıldı (sunucular kullanılıyor)")
                }
                Toast.makeText(this@MainActivity, statusMsg, Toast.LENGTH_SHORT).show()
                listView.announceForAccessibility(statusMsg)
            }
        }

        layout.addView(tvDbStatus)

        val btnDownloadDb = Button(this).apply {
            isAllCaps = false
            text = getStr("Скачать / обновить базу радиостанций", "Radyo veritabanını indir / güncelle")
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dpToPx(16), dpToPx(14), dpToPx(16), dpToPx(14))
            minHeight = dpToPx(56)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dpToPx(4), 0, dpToPx(4))
            }
            setOnClickListener {
                startDatabaseDownload()
            }
        }

        val btnSelectDbFile = Button(this).apply {
            isAllCaps = false
            text = getStr("Выбрать файл radio_database.json с устройства", "Cihazdan radio_database.json dosyasını seç")
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dpToPx(16), dpToPx(14), dpToPx(16), dpToPx(14))
            minHeight = dpToPx(56)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dpToPx(4), 0, dpToPx(4))
            }
            setOnClickListener {
                importDatabaseLauncher.launch(arrayOf("*/*"))
            }
        }

        btnDeleteDb = Button(this).apply {
            isAllCaps = false
            text = getStr("Удалить локальную базу", "Yerel veritabanını sil")
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dpToPx(16), dpToPx(14), dpToPx(16), dpToPx(14))
            minHeight = dpToPx(56)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dpToPx(4), 0, dpToPx(4))
            }
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle(getStr("Удаление базы", "Veritabanını Sil"))
                    .setMessage(getStr("Вы уверены, что хотите удалить локальную базу radio_database.json?", "radio_database.json yerel veritabanını silmek istediğinizden emin misiniz?"))
                    .setPositiveButton(getStr("Удалить", "Sil")) { _, _ ->
                        RadioDatabaseManager.deleteDatabase(this@MainActivity)
                        settings.localDatabaseEnabled = false
                        swLocalDb.isChecked = false
                        visibility = View.GONE
                        updateStatusBlock()
                        countries.clear()
                        genres.clear()
                        val msg = getStr("Локальная база удалена", "Yerel veritabanı silindi")
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                        listView.announceForAccessibility(msg)
                    }
                    .setNegativeButton(getStr("Отмена", "İptal"), null)
                    .show()
            }
        }

        layout.addView(btnDownloadDb)
        layout.addView(btnSelectDbFile)
        layout.addView(btnDeleteDb)
        updateStatusBlock()

        addHeader(getStr("Резервная копия избранного", "Favori Yedekleme"))
        val backupLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dpToPx(4), 0, dpToPx(4))
            }
        }
        backupLayout.addView(Button(this).apply {
            isAllCaps = false
            text = getStr("Экспорт избранного", "Favorileri Dışa Aktar")
            minHeight = dpToPx(56)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(0, 0, dpToPx(4), 0) }
            setOnClickListener { exportFavoritesLauncher.launch("radio_favorites.json") }
        })
        backupLayout.addView(Button(this).apply {
            isAllCaps = false
            text = getStr("Импорт избранного", "Favorileri İçe Aktar")
            minHeight = dpToPx(56)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dpToPx(4), 0, 0, 0) }
            setOnClickListener { importFavoritesLauncher.launch(arrayOf("*/*")) }
        })
        layout.addView(backupLayout)

        val btnBattery = Button(this).apply {
            isAllCaps = false
            text = getStr("Отключить оптимизацию батареи", "Pil optimizasyonunu devre dışı bırak")
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dpToPx(16), dpToPx(14), dpToPx(16), dpToPx(14))
            minHeight = dpToPx(56)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dpToPx(4), 0, dpToPx(4))
            }
            setOnClickListener { requestBatteryOptimizationExemption() }
        }
        layout.addView(btnBattery)
        
        lateinit var btnLogSave: Button
        lateinit var btnLogClear: Button
        var ignoreLoggingSwitchEvent = false
        lateinit var loggingSwitch: Switch
        loggingSwitch = addSwitchSetting(
            layout,
            getStr("Логирование отладки", "Hata ayıklama günlüğü", "Debug logging", "Xəta jurnalı"),
            settings.loggingEnabled
        ) { isCheckedVal ->
            if (ignoreLoggingSwitchEvent) return@addSwitchSetting
            if (isCheckedVal) {
                val warnTitle = getStr("Логирование отладки", "Hata Ayıklama Günlüğü", "Debug Logging", "Xəta jurnalı")
                val warnMsg = when (currentLang) {
                    "tr" -> "Günlük kaydı yalnızca hata ayıklama ve sorun giderme içindir. Uygulama kişisel verilerinizi toplamaz ve göndermez. Günlük yalnızca cihazınızda yerel olarak saklanır."
                    "en" -> "Logging is strictly for debugging and troubleshooting. The app does not collect or transmit your personal data. The log is stored locally on your device only."
                    "az" -> "Jurnal qeydiyyatı yalnız xətaların aşkarlanması üçündür. Tətbiq şəxsi məlumatlarınızı toplamır və göndərmir. Jurnal yalnız cihazınızda yerli olaraq saxlanılır."
                    else -> "Логирование предназначено только для отладки и диагностики ошибок. Приложение не собирает и не отправляет ваши личные данные. Журнал хранится только локально на устройстве."
                }
                AlertDialog.Builder(this@MainActivity)
                    .setTitle(warnTitle)
                    .setMessage(warnMsg)
                    .setCancelable(false)
                    .setPositiveButton(getStr("Включить", "Etkinleştir", "Enable", "Aktivləşdir")) { _, _ ->
                        settings.loggingEnabled = true
                        btnLogSave.visibility = View.VISIBLE
                        btnLogClear.visibility = View.VISIBLE
                        AppLogger.log(this@MainActivity, "Settings", "Debug logging enabled")
                    }
                    .setNegativeButton(getStr("Отмена", "İptal", "Cancel", "Ləğv et")) { _, _ ->
                        ignoreLoggingSwitchEvent = true
                        loggingSwitch.isChecked = false
                        ignoreLoggingSwitchEvent = false
                        settings.loggingEnabled = false
                        btnLogSave.visibility = View.GONE
                        btnLogClear.visibility = View.GONE
                    }
                    .show()
            } else {
                settings.loggingEnabled = false
                btnLogSave.visibility = View.GONE
                btnLogClear.visibility = View.GONE
            }
        }

        btnLogSave = Button(this).apply {
            isAllCaps = false
            text = getStr("Сохранить лог в файл", "Günlüğü dosyaya kaydet", "Save log to file", "Jurnalı fayla saxla")
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dpToPx(16), dpToPx(14), dpToPx(16), dpToPx(14))
            minHeight = dpToPx(56)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dpToPx(4), 0, dpToPx(4))
            }
            visibility = if (settings.loggingEnabled) View.VISIBLE else View.GONE
            setOnClickListener {
                val timestamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
                logExportLauncher.launch("RadioPlayer_Log_$timestamp.txt")
            }
        }
        layout.addView(btnLogSave)

        btnLogClear = Button(this).apply {
            isAllCaps = false
            text = getStr("Очистить лог", "Günlüğü temizle", "Clear log", "Jurnalı təmizlə")
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dpToPx(16), dpToPx(14), dpToPx(16), dpToPx(14))
            minHeight = dpToPx(56)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dpToPx(4), 0, dpToPx(4))
            }
            visibility = if (settings.loggingEnabled) View.VISIBLE else View.GONE
            setOnClickListener {
                AppLogger.clear(this@MainActivity)
                Toast.makeText(
                    this@MainActivity,
                    getStr("Лог очищен", "Günlük temizlendi", "Log cleared", "Jurnal təmizləndi"),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        layout.addView(btnLogClear)

        addSwitchSetting(
            layout,
            getStr("Автоматически проверять обновления", "Güncellemeleri otomatik kontrol et", "Auto-check for updates", "Yeniləmələri avtomatik yoxla"),
            settings.autoCheckUpdates
        ) {
            settings.autoCheckUpdates = it
        }

        val btnCheckUpdates = Button(this).apply {
            isAllCaps = false
            text = getStr("Проверить обновления", "Güncellemeleri kontrol et", "Check for updates", "Yeniləmələri yoxla")
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dpToPx(16), dpToPx(14), dpToPx(16), dpToPx(14))
            minHeight = dpToPx(56)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dpToPx(4), 0, dpToPx(4))
            }
            setOnClickListener { checkAppUpdates(manual = true) }
        }
        layout.addView(btnCheckUpdates)

        val btnHelp = Button(this).apply {
            isAllCaps = false
            text = getStr("Справка по приложению", "Kullanım Kılavuzu", "User Guide", "İstifadəçi bələdçisi")
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dpToPx(16), dpToPx(14), dpToPx(16), dpToPx(14))
            minHeight = dpToPx(56)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dpToPx(4), 0, dpToPx(4))
            }
            setOnClickListener { showHelpDialog() }
        }
        layout.addView(btnHelp)
        
        return layout
    }

    private fun showMiniPlayerMenu() {
        if (currentStationIndex == -1 || currentPlaylist.isEmpty()) return
        val station = currentPlaylist[currentStationIndex]
        val isFav = favorites.any { it.url == station.url }
        val isCustom = allLoadedCustomStations.any { it.url == station.url }
        
        val actions = mutableListOf<Pair<String, () -> Unit>>()
        actions.add(Pair(getStr("Скопировать название песни", "Şarkı adını kopyala")) {
            copySongMetadata(station)
        })
        val trackToSearch = if (currentSongMetadata.isNotEmpty()) currentSongMetadata else station.name
        actions.add(Pair(getStr("Найти песню (Spotify, Deezer...)", "Şarkıyı ara (Spotify, Deezer...)")) {
            showTrackActionDialog(trackToSearch)
        })
        actions.add(Pair(if (isFav) getStr("Удалить из избранного", "Favorilerden çıkar") else getStr("Добавить в избранное", "Favorilere ekle")) {
            toggleFavorite(station)
        })
        actions.add(Pair(getStr("Экспортировать станцию в M3U", "İstasyonu M3U olarak dışa aktar")) {
            exportStationsToM3u(listOf(station), "${station.name.replace(Regex("[^a-zA-Z0-9.-]"), "_")}.m3u")
        })
        actions.add(Pair(if (isRecording) getStr("Остановить запись", "Kaydı Durdur") else getStr("Начать запись потока", "Akışı Kaydet")) {
            toggleRecording()
        })
        val timerTitle = if (PlaybackService.isSleepTimerActive) {
            getStr("Отменить таймер сна (осталось ${PlaybackService.remainingSleepMinutes} мин)", "Kapanış zamanlayıcısını iptal et (${PlaybackService.remainingSleepMinutes} dk kaldı)", "Cancel sleep timer (${PlaybackService.remainingSleepMinutes} min left)", "Yuxu taymerini ləğv et (${PlaybackService.remainingSleepMinutes} dəq qaldı)")
        } else {
            getStr("Таймер сна", "Kapanış Zamanlayıcısı")
        }
        actions.add(Pair(timerTitle) {
            if (PlaybackService.isSleepTimerActive) {
                cancelServiceSleepTimer()
            } else {
                showTimerDialog()
            }
        })
        actions.add(Pair(getStr("Информация о станции", "İstasyon bilgisi", "Station info", "Stansiya məlumatı")) {
            showStationInfo(station)
        })
        if (settings.trackHistoryEnabled) {
            actions.add(Pair(getStr("История треков", "Son dinlenen şarkılar")) {
                showTrackHistoryDialog()
            })
        }
        if (isCustom) {
            actions.add(Pair(getStr("Удалить из пользовательских", "Kullanıcı istasyonlarından sil")) {
                removeCustomStation(station)
            })
        }

        val titles = actions.map { it.first }.toTypedArray()
        AlertDialog.Builder(this).setTitle(station.name).setItems(titles) { _, w ->
            actions[w].second.invoke()
        }.show()
    }

    private fun showStationListMenu(station: Station) {
        val isFav = favorites.any { it.url == station.url }
        val isCustom = allLoadedCustomStations.any { it.url == station.url }
        val actions = mutableListOf<Pair<String, () -> Unit>>()

        actions.add(Pair(if (isFav) getStr("Удалить из избранного", "Favorilerden çıkar") else getStr("Добавить в избранное", "Favorilere ekle")) {
            toggleFavorite(station)
        })
        actions.add(Pair(getStr("Поделиться ссылкой", "Bağlantıyı paylaş")) {
            shareStation(station)
        })
        actions.add(Pair(getStr("Информация о станции", "İstasyon bilgisi")) {
            showStationInfo(station)
        })
        actions.add(Pair(getStr("Скопировать название песни", "Şarkı adını kopyala")) {
            copySongMetadata(station)
        })
        val listTrackToSearch = if (currentStationIndex != -1 && currentPlaylist.getOrNull(currentStationIndex)?.url == station.url && currentSongMetadata.isNotEmpty()) currentSongMetadata else station.name
        actions.add(Pair(getStr("Найти песню (Spotify, Deezer...)", "Şarkıyı ara (Spotify, Deezer...)")) {
            showTrackActionDialog(listTrackToSearch)
        })
        actions.add(Pair(getStr("Экспортировать станцию в M3U", "İstasyonu M3U olarak dışa aktar")) {
            exportStationsToM3u(listOf(station), "${station.name.replace(Regex("[^a-zA-Z0-9.-]"), "_")}.m3u")
        })

        if (currentMode == "FAVORITES" && favorites.isNotEmpty()) {
            if (favorites.size > 1) {
                val idx = favorites.indexOfFirst { it.url == station.url }
                if (idx > 0) {
                    actions.add(Pair(getStr("Переместить выше", "Yukarı taşı")) {
                        val cur = favorites.indexOfFirst { it.url == station.url }
                        if (cur > 0) moveFavorite(cur, cur - 1)
                    })
                }
                if (idx != -1 && idx < favorites.size - 1) {
                    actions.add(Pair(getStr("Переместить ниже", "Aşağı taşı")) {
                        val cur = favorites.indexOfFirst { it.url == station.url }
                        if (cur != -1 && cur < favorites.size - 1) moveFavorite(cur, cur + 1)
                    })
                }
                actions.add(Pair(getStr("Переместить на позицию...", "Konuma taşı...")) {
                    showMoveFavoriteDialog(station)
                })
            }
            actions.add(Pair(getStr("Экспортировать ВСЕ избранные в M3U", "Tüm favorileri M3U olarak dışa aktar")) {
                exportStationsToM3u(favorites, "radio_favorites.m3u")
            })
        }

        if (currentMode == "CUSTOM_STATIONS" || isCustom) {
            actions.add(Pair(getStr("Экспортировать ВСЕ свои станции в M3U", "Tüm kullanıcı istasyonlarını M3U olarak dışa aktar")) {
                exportStationsToM3u(allLoadedCustomStations, "custom_radio_stations.m3u")
            })
            actions.add(Pair(getStr("Удалить из пользовательских", "Kullanıcı istasyonlarından sil")) {
                removeCustomStation(station)
            })
        }

        val titles = actions.map { it.first }.toTypedArray()
        AlertDialog.Builder(this).setTitle(station.name).setItems(titles) { _, which ->
            actions[which].second.invoke()
        }.show()
    }

    private fun showStationInfo(station: Station) {
        val isCurrentPlaying = currentStationIndex != -1 && currentPlaylist.isNotEmpty() && currentPlaylist[currentStationIndex].url == station.url
        val items = mutableListOf<String>()
        items.add(getStr("Название: ", "Adı: ", "Name: ", "Adı: ") + station.name)
        if (station.country.isNotEmpty()) {
            items.add(getStr("Страна: ", "Ülke: ", "Country: ", "Ölkə: ") + station.country)
        }
        val website = if (station.homepage.isNotEmpty()) station.homepage else getStr("Не указан", "Belirtilmemiş", "Not specified", "Göstərilməyib")
        items.add(getStr("Веб-сайт: ", "Web sitesi: ", "Website: ", "Veb-sayt: ") + website)
        if (isCurrentPlaying) {
            if (currentAudioCodec.isNotEmpty()) {
                items.add(getStr("Аудиокодек: ", "Ses Kodeği: ", "Audio Codec: ", "Audio kodek: ") + currentAudioCodec)
            }
            if (currentAudioBitrate > 0) {
                items.add(getStr("Битрейт: ", "Bit Hızı: ", "Bitrate: ", "Bit sürəti: ") + "$currentAudioBitrate kbps")
            }
            if (currentAudioSampleRate > 0) {
                val chanStr = if (currentAudioChannels == 1) getStr("Моно", "Mono", "Mono", "Mono") else getStr("Стерео", "Stereo", "Stereo", "Stereo")
                items.add(getStr("Формат звука: ", "Ses Formatı: ", "Audio Format: ", "Səs formatı: ") + "$currentAudioSampleRate Hz, $chanStr")
            }
        }

        val titles = items.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(getStr("Информация о станции", "İstasyon Bilgisi", "Station Info", "Stansiya məlumatı"))
            .setItems(titles) { _, which ->
                val selected = titles[which]
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Station Info", selected))
                if (selected.contains("http://", ignoreCase = true) || selected.contains("https://", ignoreCase = true)) {
                    val rawUrl = selected.substring(selected.indexOf("http")).trim()
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl)))
                    } catch (e: Exception) {
                        Toast.makeText(this, getStr("Скопировано: ", "Kopyalandı: ", "Copied: ", "Kopyalandı: ") + rawUrl, Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(this, getStr("Скопировано: ", "Kopyalandı: ", "Copied: ", "Kopyalandı: ") + selected, Toast.LENGTH_SHORT).show()
                }
            }
            .setPositiveButton(getStr("Закрыть", "Kapat", "Close", "Bağla"), null)
            .show()
    }

    private fun showAboutDialog() {
        val about = LocalizationData.getAboutData(currentLang)
        val devLabel = getStr("Разработчик: ", "Geliştirici: ", "Developer: ", "Tərtibatçı: ")
        val msg = "${about.appName} v${about.version}\n\n" +
                  "$devLabel${about.developer}\n\n" +
                  about.description
        AlertDialog.Builder(this)
            .setTitle(getStr("О программе", "Hakkında", "About", "Proqram haqqında"))
            .setMessage(msg)
            .setNeutralButton(getStr("Проверить обновления", "Güncellemeleri kontrol et", "Check for updates", "Yeniləmələri yoxla")) { _, _ ->
                checkAppUpdates(manual = true)
            }
            .setPositiveButton(getStr("Закрыть", "Kapat", "Close", "Bağla"), null)
            .show()
    }

    private fun checkAppUpdates(manual: Boolean) {
        var checkingDialog: AlertDialog? = null
        if (manual) {
            checkingDialog = AlertDialog.Builder(this)
                .setTitle(getStr("Проверка обновлений", "Güncelleme Kontrolü", "Checking for Updates", "Yeniləmə yoxlanışı"))
                .setMessage(getStr("Поиск новой версии...", "Yeni sürüm aranıyor...", "Checking for a new version...", "Yeni versiya axtarılır..."))
                .setCancelable(false)
                .show()
        }

        UpdateManager.checkForUpdate(this) { info, error ->
            runOnUiThread {
                checkingDialog?.dismiss()
                if (isFinishing || isDestroyed) return@runOnUiThread

                if (info != null) {
                    showUpdateAvailableDialog(info)
                } else if (manual) {
                    if (error != null) {
                        val errPrefix = getStr("Ошибка проверки обновлений: ", "Güncelleme kontrol hatası: ", "Update check failed: ", "Yeniləmə yoxlanışı xətası: ")
                        AlertDialog.Builder(this)
                            .setTitle(getStr("Ошибка", "Hata", "Error", "Xəta"))
                            .setMessage("$errPrefix$error")
                            .setPositiveButton("OK", null)
                            .show()
                    } else {
                        val curVer = UpdateManager.getCurrentVersionName(this)
                        val upToDateMsg = when (currentLang) {
                            "tr" -> "En güncel sürümü kullanıyorsunuz ($curVer)."
                            "en" -> "You already have the latest version ($curVer)."
                            "az" -> "Sizdə ən son versiya quraşdırılıb ($curVer)."
                            else -> "У вас установлена последняя версия ($curVer)."
                        }
                        AlertDialog.Builder(this)
                            .setTitle(getStr("Обновлений нет", "Güncelleme Yok", "No Updates", "Yeniləmə yoxdur"))
                            .setMessage(upToDateMsg)
                            .setPositiveButton("OK", null)
                            .show()
                    }
                }
            }
        }
    }

    private fun showUpdateAvailableDialog(info: UpdateManager.UpdateInfo) {
        val curVer = UpdateManager.getCurrentVersionName(this)
        val header = when (currentLang) {
            "tr" -> "Yeni sürüm mevcut: ${info.version} (mevcut: $curVer)"
            "en" -> "New version available: ${info.version} (current: $curVer)"
            "az" -> "Yeni versiya mövcuddur: ${info.version} (cari: $curVer)"
            else -> "Доступна новая версия: ${info.version} (текущая: $curVer)"
        }
        val localizedNotes = UpdateManager.extractLocalizedNotes(info.releaseNotes, currentLang)
        val notes = if (localizedNotes.isNotEmpty()) "\n\n$localizedNotes" else ""

        AlertDialog.Builder(this)
            .setTitle(getStr("Доступно обновление", "Güncelleme Mevcut", "Update Available", "Yeniləmə mövcuddur"))
            .setMessage("$header$notes")
            .setPositiveButton(getStr("Обновить", "Güncelle", "Update", "Yenilə")) { _, _ ->
                startApkDownload(info)
            }
            .setNeutralButton(getStr("Скачать в браузере", "Tarayıcıda indir", "Download in browser", "Brauzerdə endir")) { _, _ ->
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl)))
                } catch (e: Exception) {
                    Toast.makeText(this, getStr("Не удалось открыть браузер", "Tarayıcı açılamadı", "Failed to open browser", "Brauzer açıla bilmədi"), Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(getStr("Позже", "Daha Sonra", "Later", "Sonra"), null)
            .show()
    }

    private fun startApkDownload(info: UpdateManager.UpdateInfo) {
        var cancelled = false
        val progressLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(24), dpToPx(16), dpToPx(24), dpToPx(16))
        }
        val tvProgress = TextView(this).apply {
            text = getStr("Загрузка обновления...", "Güncelleme indiriliyor...", "Downloading update...", "Yeniləmə endirilir...")
            textSize = 16f
        }
        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dpToPx(12), 0, 0)
            }
        }
        progressLayout.addView(tvProgress)
        progressLayout.addView(progressBar)

        val dialog = AlertDialog.Builder(this)
            .setTitle(getStr("Загрузка обновления", "Güncelleme İndiriliyor", "Downloading Update", "Yeniləmə endirilir"))
            .setView(progressLayout)
            .setCancelable(false)
            .setNegativeButton(getStr("Отмена", "İptal", "Cancel", "Ləğv et")) { _, _ ->
                cancelled = true
            }
            .create()
        dialog.show()

        UpdateManager.downloadApk(
            context = this,
            apkUrl = info.apkUrl,
            expectedSize = info.apkSize,
            isCancelled = { cancelled },
            onProgress = { downloaded, total ->
                runOnUiThread {
                    if (total > 0) {
                        progressBar.isIndeterminate = false
                        progressBar.max = 100
                        val pct = ((downloaded * 100) / total).toInt().coerceIn(0, 100)
                        progressBar.progress = pct
                        val mbDone = String.format(Locale.US, "%.1f", downloaded / (1024.0 * 1024.0))
                        val mbTotal = String.format(Locale.US, "%.1f", total / (1024.0 * 1024.0))
                        tvProgress.text = when (currentLang) {
                            "tr" -> "İndiriliyor: $pct% ($mbDone / $mbTotal MB)"
                            "en" -> "Downloading: $pct% ($mbDone / $mbTotal MB)"
                            "az" -> "Endirilir: $pct% ($mbDone / $mbTotal MB)"
                            else -> "Загружено: $pct% ($mbDone / $mbTotal МБ)"
                        }
                    }
                }
            },
            onFinished = { file, err ->
                runOnUiThread {
                    dialog.dismiss()
                    if (cancelled || isFinishing || isDestroyed) return@runOnUiThread
                    if (file != null && file.exists()) {
                        installApkFile(file)
                    } else {
                        val errPrefix = getStr("Ошибка загрузки обновления: ", "Güncelleme indirme hatası: ", "Update download failed: ", "Yeniləmə endirmə xətası: ")
                        AlertDialog.Builder(this)
                            .setTitle(getStr("Ошибка", "Hata", "Error", "Xəta"))
                            .setMessage("$errPrefix${err ?: ""}")
                            .setPositiveButton("OK", null)
                            .show()
                    }
                }
            }
        )
    }

    private fun installApkFile(apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            pendingApkToInstall = apkFile
            val permMsg = when (currentLang) {
                "tr" -> "Güncellemeyi yüklemek için bu kaynaktan uygulama yükleme izni vermeniz gerekiyor."
                "en" -> "To install the update, please allow installing apps from this source."
                "az" -> "Yeniləməni quraşdırmaq üçün bu mənbədən tətbiq quraşdırmasına icazə verin."
                else -> "Для установки обновления разрешите установку приложений из этого источника."
            }
            AlertDialog.Builder(this)
                .setTitle(getStr("Разрешение на установку", "Yükleme İzni", "Install Permission", "Quraşdırma icazəsi"))
                .setMessage(permMsg)
                .setPositiveButton(getStr("Разрешить", "İzin Ver", "Allow", "İcazə ver")) { _, _ ->
                    val intent = Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    installUnknownAppsLauncher.launch(intent)
                }
                .setNegativeButton(getStr("Отмена", "İptal", "Cancel", "Ləğv et"), null)
                .show()
            return
        }

        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, getStr("Ошибка запуска установки: ", "Yükleme başlatma hatası: ", "Failed to launch installer: ", "Quraşdırma başladılmadı: ") + (e.localizedMessage ?: ""), Toast.LENGTH_LONG).show()
        }
    }

    private fun showHelpDialog() {
        val topics = LocalizationData.getHelpTopics(currentLang)
        val titles = topics.map { it.title }.toMutableList()
        titles.add(getStr("Читать всю справку целиком", "Tam kullanım kılavuzunu oku", "Read complete user manual", "Tam bələdçini oxu"))

        AlertDialog.Builder(this)
            .setTitle(getStr("Справка по приложению", "Kullanım Kılavuzu", "User Guide", "İstifadəçi bələdçisi"))
            .setItems(titles.toTypedArray()) { _, which ->
                if (which < topics.size) {
                    val topic = topics[which]
                    showHelpTopicDialog(topic.title, listOf(Pair(null, topic.content)))
                } else {
                    val sections = topics.map { Pair(it.title, it.content) }
                    showHelpTopicDialog(
                        getStr("Справка по приложению", "Kullanım Kılavuzu", "User Guide", "İstifadəçi bələdçisi"),
                        sections
                    )
                }
            }
            .setNegativeButton(getStr("Закрыть", "Kapat", "Close", "Bağla"), null)
            .show()
    }

    private fun showHelpTopicDialog(title: String, sections: List<Pair<String?, String>>) {
        val items = ArrayList<Pair<String, Boolean>>() // text, isHeading
        for ((heading, body) in sections) {
            if (!heading.isNullOrEmpty()) {
                items.add(Pair(heading, true))
            }
            for (para in body.split("\n\n")) {
                val clean = para.trim()
                if (clean.isNotEmpty()) {
                    items.add(Pair(clean, false))
                }
            }
        }

        val textColor = if (isNightModeActive()) Color.WHITE else Color.BLACK
        val adapter = object : ArrayAdapter<Pair<String, Boolean>>(this, android.R.layout.simple_list_item_1, items) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val tv = (convertView as? TextView) ?: TextView(this@MainActivity)
                val (itemText, isHeading) = items[position]
                tv.text = itemText
                tv.setTextColor(textColor)
                if (isHeading) {
                    tv.textSize = 18f
                    tv.setTypeface(null, Typeface.BOLD)
                    tv.setPadding(dpToPx(20), dpToPx(14), dpToPx(20), dpToPx(4))
                    ViewCompat.setAccessibilityHeading(tv, true)
                } else {
                    tv.textSize = 16f
                    tv.setTypeface(null, Typeface.NORMAL)
                    tv.setLineSpacing(0f, 1.25f)
                    tv.setPadding(dpToPx(20), dpToPx(4), dpToPx(20), dpToPx(8))
                    ViewCompat.setAccessibilityHeading(tv, false)
                }
                return tv
            }
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle(title)
            .setAdapter(adapter, null)
            .setPositiveButton(getStr("Назад", "Geri", "Back", "Geri")) { _, _ ->
                showHelpDialog()
            }
            .setNegativeButton(getStr("Закрыть", "Kapat", "Close", "Bağla"), null)
            .setOnCancelListener {
                showHelpDialog()
            }
            .create()
        dialog.listView?.divider = null
        dialog.listView?.dividerHeight = 0
        dialog.show()
    }

    private fun updateSongInfo(title: String) {
        val cleanTitle = title.trim()
        val stName = if (currentPlayingStationName.isNotEmpty()) currentPlayingStationName
                     else if (currentStationIndex != -1 && currentPlaylist.isNotEmpty()) currentPlaylist[currentStationIndex].name 
                     else settings.getLastStation()?.name ?: ""
        
        if (cleanTitle.isNotEmpty() && 
            !cleanTitle.equals(stName, ignoreCase = true) && 
            cleanTitle != "Радио" && cleanTitle != "Radyo" && 
            !cleanTitle.equals("unknown", ignoreCase = true)) {
            
            val isNew = cleanTitle != currentSongMetadata
            currentSongMetadata = cleanTitle
            runOnUiThread {
                val fullText = if (stName.isNotEmpty()) "$stName - $cleanTitle" else cleanTitle
                stationNameText.text = fullText
                if (isNew) {
                    stationNameText.announceForAccessibility(fullText)
                }
            }
        }
    }

    private fun copySongMetadata(station: Station) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val textToCopy = if (currentSongMetadata.isNotEmpty()) currentSongMetadata else station.name
        clipboard.setPrimaryClip(ClipData.newPlainText("Song Info", textToCopy))
        Toast.makeText(this, getStr("Скопировано: ", "Kopyalandı: ") + textToCopy, Toast.LENGTH_SHORT).show()
    }

    private fun showTimerDialog() {
        val options = arrayOf(
            "15 " + getStr("мин", "dk"),
            "30 " + getStr("мин", "dk"),
            "45 " + getStr("мин", "dk"),
            "60 " + getStr("мин", "dk"),
            "90 " + getStr("мин", "dk"),
            getStr("Своё время (минут)...", "Özel süre (dakika)...")
        )
        val minutes = intArrayOf(15, 30, 45, 60, 90)

        AlertDialog.Builder(this)
            .setTitle(getStr("Таймер сна (остановить через):", "Kapanış zamanlayıcısı:"))
            .setItems(options) { _, which ->
                if (which in minutes.indices) {
                    val m = minutes[which]
                    startServiceSleepTimer(m)
                } else {
                    showCustomTimerDialog()
                }
            }
            .setNegativeButton(getStr("Отмена", "İptal"), null)
            .show()
    }

    private fun showCustomTimerDialog() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = getStr("Количество минут", "Dakika sayısı")
        }
        AlertDialog.Builder(this)
            .setTitle(getStr("Своё время таймера", "Özel zamanlayıcı süresi"))
            .setView(input)
            .setPositiveButton("OK") { _, _ ->
                val entered = input.text.toString().trim().toIntOrNull()
                if (entered != null && entered > 0) {
                    startServiceSleepTimer(entered)
                } else {
                    Toast.makeText(this, getStr("Введите корректное число минут", "Geçerli bir dakika sayısı girin"), Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(getStr("Отмена", "İptal"), null)
            .show()
    }

    private fun startServiceSleepTimer(mins: Int) {
        val intent = Intent(this, PlaybackService::class.java).apply {
            action = "START_SLEEP_TIMER"
            putExtra("minutes", mins)
        }
        startService(intent)
        Toast.makeText(this, getStr("Таймер сна установлен на $mins мин.", "Zamanlayıcı $mins dakikaya ayarlandı.", "Sleep timer set to $mins min.", "Yuxu taymeri $mins dəqiqəyə quruldu."), Toast.LENGTH_SHORT).show()
    }

    private fun cancelServiceSleepTimer() {
        val intent = Intent(this, PlaybackService::class.java).apply {
            action = "CANCEL_SLEEP_TIMER"
        }
        startService(intent)
        Toast.makeText(this, getStr("Таймер сна отменен", "Zamanlayıcı iptal edildi"), Toast.LENGTH_SHORT).show()
    }

    private fun toggleRecording() {
        if (isRecording) {
            val stopIntent = Intent(this, PlaybackService::class.java).apply {
                action = "STOP_RECORDING"
            }
            startService(stopIntent)
            return
        }
        if (currentStationIndex == -1 || currentPlaylist.isEmpty()) return
        val station = currentPlaylist[currentStationIndex]
        val recIntent = Intent(this, PlaybackService::class.java).apply {
            action = "START_RECORDING"
            putExtra("url", station.url)
            putExtra("name", station.name)
        }
        ContextCompat.startForegroundService(this, recIntent)
    }

    private fun showEditTabsDialog() {
        val selected = settings.loadSelectedTabsOrder().toMutableList()
        val orderedAll = mutableListOf<String>().apply {
            addAll(selected)
            for (id in SettingsManager.ALL_TAB_IDS) {
                if (id !in this) add(id)
            }
        }

        val scroll = ScrollView(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(16), dpToPx(12), dpToPx(16), dpToPx(12))
        }
        scroll.addView(container)

        fun buildRows() {
            container.removeAllViews()
            val infoTv = TextView(this).apply {
                text = when (currentLang) {
                    "tr" -> "En fazla ${SettingsManager.MAX_TABS} sekme seçebilirsiniz (${selected.size}/${SettingsManager.MAX_TABS}). Diğer bölümler menüde yer alacaktır."
                    "en" -> "Select up to ${SettingsManager.MAX_TABS} tabs (${selected.size}/${SettingsManager.MAX_TABS}). Remaining items stay in the top menu."
                    "az" -> "Ən çoxu ${SettingsManager.MAX_TABS} vərəq seçə bilərsiniz (${selected.size}/${SettingsManager.MAX_TABS}). Qalan bölmələr menyuda olacaq."
                    else -> "Выберите до ${SettingsManager.MAX_TABS} вкладок (${selected.size}/${SettingsManager.MAX_TABS}). Остальные пункты останутся в меню."
                }
                textSize = 14f
                setPadding(0, 0, 0, dpToPx(10))
            }
            container.addView(infoTv)

            for ((idx, id) in orderedAll.withIndex()) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dpToPx(4), 0, dpToPx(4))
                }
                val cb = CheckBox(this).apply {
                    text = getTabTitle(id)
                    textSize = 15f
                    isChecked = id in selected
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        if (isChecked) {
                            if (selected.size >= SettingsManager.MAX_TABS) {
                                isChecked = false
                                val limitMsg = when (currentLang) {
                                    "tr" -> "En fazla ${SettingsManager.MAX_TABS} sekme seçilebilir"
                                    "en" -> "Maximum ${SettingsManager.MAX_TABS} tabs allowed"
                                    "az" -> "Maksimum ${SettingsManager.MAX_TABS} vərəq seçilə bilər"
                                    else -> "Максимум ${SettingsManager.MAX_TABS} вкладок"
                                }
                                Toast.makeText(this@MainActivity, limitMsg, Toast.LENGTH_SHORT).show()
                            } else {
                                selected.add(id)
                                buildRows()
                            }
                        } else {
                            if (selected.size <= 1) {
                                isChecked = true
                                val minMsg = when (currentLang) {
                                    "tr" -> "En az 1 sekme kalmalıdır"
                                    "en" -> "At least 1 tab is required"
                                    "az" -> "Ən azı 1 vərəq qalmalıdır"
                                    else -> "Должна остаться минимум 1 вкладка"
                                }
                                Toast.makeText(this@MainActivity, minMsg, Toast.LENGTH_SHORT).show()
                            } else {
                                selected.remove(id)
                                buildRows()
                            }
                        }
                    }
                }
                row.addView(cb)

                val btnUp = Button(this).apply {
                    text = getStr("Вверх", "Yukarı", "Up", "Yuxarı")
                    isAllCaps = false
                    isEnabled = idx > 0
                    setOnClickListener {
                        if (idx > 0) {
                            Collections.swap(orderedAll, idx, idx - 1)
                            val newSel = orderedAll.filter { it in selected }
                            selected.clear()
                            selected.addAll(newSel)
                            buildRows()
                        }
                    }
                }
                val btnDown = Button(this).apply {
                    text = getStr("Вниз", "Aşağı", "Down", "Aşağı")
                    isAllCaps = false
                    isEnabled = idx < orderedAll.size - 1
                    setOnClickListener {
                        if (idx < orderedAll.size - 1) {
                            Collections.swap(orderedAll, idx, idx + 1)
                            val newSel = orderedAll.filter { it in selected }
                            selected.clear()
                            selected.addAll(newSel)
                            buildRows()
                        }
                    }
                }
                row.addView(btnUp)
                row.addView(btnDown)
                container.addView(row)
            }
        }
        buildRows()

        AlertDialog.Builder(this)
            .setTitle(getStr("Редактировать вкладки", "Sekmeleri Düzenle", "Edit Tabs", "Vərəqləri redaktə et"))
            .setView(scroll)
            .setPositiveButton(getStr("Готово", "Tamam", "Done", "Hazırdır")) { _, _ ->
                val finalTabs = orderedAll.filter { it in selected }.take(SettingsManager.MAX_TABS)
                settings.saveSelectedTabsOrder(finalTabs)
                if (settings.tabsModeEnabled) {
                    preSettingsMode = finalTabs.firstOrNull() ?: "FAVORITES"
                }
                rebuildTabBar()
                invalidateOptionsMenu()
            }
            .setNegativeButton(getStr("Отмена", "İptal", "Cancel", "Ləğv et"), null)
            .show()
    }

    private fun refreshScheduledRecordingsList() {
        displayedSchedules = settings.loadRecordingSchedules()
        val addLabel = getStr("+ Добавить расписание записи", "+ Kayıt Planı Ekle", "+ Add Scheduled Recording", "+ Planlı yazılış əlavə et")
        val sdf = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
        val items = mutableListOf(addLabel)
        for (s in displayedSchedules) {
            val statusStr = if (s.enabled) getStr("Вкл", "Açık", "On", "Aktiv") else getStr("Выкл", "Kapalı", "Off", "Bağlı")
            val repeatStr = if (s.repeatMode == "daily") getStr("Ежедневно", "Her gün", "Daily", "Hər gün") else getStr("Один раз", "Bir kez", "Once", "Bir dəfə")
            val soundStr = if (s.withSound) getStr("со звуком", "sesli", "with audio", "səsli") else getStr("тихо", "sessiz", "silent", "səssiz")
            val timeStr = sdf.format(Date(s.triggerTimeMillis))
            items.add("${s.stationName} | $timeStr (${s.durationMinutes} ${getStr("мин", "dk", "min", "dəq")}) | $repeatStr, $soundStr [$statusStr]")
        }
        updateList(items)
    }

    private fun showScheduleActionDialog(sch: RecordingSchedule) {
        val toggleTitle = if (sch.enabled) {
            getStr("Выключить расписание", "Planı devre dışı bırak", "Disable schedule", "Planı söndür")
        } else {
            getStr("Включить расписание", "Planı etkinleştir", "Enable schedule", "Planı aktiv et")
        }
        val deleteTitle = getStr("Удалить", "Sil", "Delete", "Sil")
        val options = arrayOf(toggleTitle, deleteTitle)
        AlertDialog.Builder(this)
            .setTitle(sch.stationName)
            .setItems(options) { _, which ->
                val list = settings.loadRecordingSchedules()
                val idx = list.indexOfFirst { it.id == sch.id }
                if (idx == -1) return@setItems
                if (which == 0) {
                    val nowEnabled = !list[idx].enabled
                    var triggerTime = list[idx].triggerTimeMillis
                    if (nowEnabled && triggerTime <= System.currentTimeMillis()) {
                        triggerTime = RecordingScheduler.computeNextDailyTrigger(triggerTime)
                    }
                    val updated = list[idx].copy(enabled = nowEnabled, triggerTimeMillis = triggerTime)
                    list[idx] = updated
                    settings.saveRecordingSchedules(list)
                    if (nowEnabled) RecordingScheduler.scheduleAlarm(this, updated) else RecordingScheduler.cancelAlarm(this, updated.id)
                } else {
                    RecordingScheduler.cancelAlarm(this, list[idx].id)
                    list.removeAt(idx)
                    settings.saveRecordingSchedules(list)
                }
                refreshScheduledRecordingsList()
            }
            .setNegativeButton(getStr("Закрыть", "Kapat", "Close", "Bağla"), null)
            .show()
    }

    private fun showAddScheduleDialog() {
        val candidates = ArrayList<Station>()
        if (currentStationIndex != -1 && currentPlaylist.isNotEmpty()) {
            candidates.add(currentPlaylist[currentStationIndex])
        }
        for (s in favorites) {
            if (candidates.none { it.url == s.url }) candidates.add(s)
        }
        for (s in allLoadedCustomStations) {
            if (candidates.none { it.url == s.url }) candidates.add(s)
        }
        for (s in settings.loadStationHistory()) {
            if (candidates.none { it.url == s.url }) candidates.add(s)
        }

        if (candidates.isEmpty()) {
            val emptyMsg = when (currentLang) {
                "tr" -> "Önce bir istasyon çalın veya favorilere / kullanıcı istasyonlarına ekleyin"
                "en" -> "Please play a station or add one to Favorites or Custom Stations first"
                "az" -> "Əvvəlcə bir stansiya oxudun və ya Sevimlilərə / İstifadəçi stansiyalarına əlavə edin"
                else -> "Сначала включите радиостанцию или добавьте её в Избранное / Пользовательские"
            }
            Toast.makeText(this, emptyMsg, Toast.LENGTH_LONG).show()
            return
        }

        var selectedStation = candidates[0]
        val cal = Calendar.getInstance().apply { add(Calendar.MINUTE, 5) }
        var durationMins = 30
        var repeatMode = "once"
        var withSound = false
        var postAction = "keep"

        val scroll = ScrollView(this)
        val dlgLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(20), dpToPx(12), dpToPx(20), dpToPx(12))
        }
        scroll.addView(dlgLayout)

        val sdf = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())

        val btnStation = Button(this).apply {
            isAllCaps = false
            text = getStr("Станция: ", "İstasyon: ", "Station: ", "Stansiya: ") + selectedStation.name
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setOnClickListener {
                val names = candidates.map { it.name }.toTypedArray()
                AlertDialog.Builder(this@MainActivity)
                    .setTitle(getStr("Выберите станцию", "İstasyon seçin", "Select station", "Stansiya seçin"))
                    .setItems(names) { _, w ->
                        selectedStation = candidates[w]
                        text = getStr("Станция: ", "İstasyon: ", "Station: ", "Stansiya: ") + selectedStation.name
                    }
                    .show()
            }
        }
        dlgLayout.addView(btnStation)

        val btnDateTime = Button(this).apply {
            isAllCaps = false
            text = getStr("Начало: ", "Başlangıç: ", "Start: ", "Başlama: ") + sdf.format(cal.time)
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setOnClickListener {
                DatePickerDialog(this@MainActivity, { _, y, m, d ->
                    cal.set(Calendar.YEAR, y)
                    cal.set(Calendar.MONTH, m)
                    cal.set(Calendar.DAY_OF_MONTH, d)
                    TimePickerDialog(this@MainActivity, { _, hh, mm ->
                        cal.set(Calendar.HOUR_OF_DAY, hh)
                        cal.set(Calendar.MINUTE, mm)
                        cal.set(Calendar.SECOND, 0)
                        text = getStr("Начало: ", "Başlangıç: ", "Start: ", "Başlama: ") + sdf.format(cal.time)
                    }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
                }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
            }
        }
        dlgLayout.addView(btnDateTime)

        val durValues = intArrayOf(15, 30, 60, 90, 120, 180)
        val minUnit = getStr("мин", "dk", "min", "dəq")
        val btnDuration = Button(this).apply {
            isAllCaps = false
            text = getStr("Длительность: ", "Süre: ", "Duration: ", "Müddət: ") + "$durationMins $minUnit"
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setOnClickListener {
                val labels = durValues.map { "$it $minUnit" }.toTypedArray()
                AlertDialog.Builder(this@MainActivity)
                    .setTitle(getStr("Длительность записи", "Kayıt süresi", "Recording duration", "Yazılış müddəti"))
                    .setItems(labels) { _, w ->
                        durationMins = durValues[w]
                        text = getStr("Длительность: ", "Süre: ", "Duration: ", "Müddət: ") + "$durationMins $minUnit"
                    }
                    .show()
            }
        }
        dlgLayout.addView(btnDuration)

        val repeatNames = arrayOf(
            getStr("Один раз", "Bir kez", "Once", "Bir dəfə"),
            getStr("Каждый день", "Her gün", "Daily", "Hər gün")
        )
        val repeatVals = arrayOf("once", "daily")
        val btnRepeat = Button(this).apply {
            isAllCaps = false
            text = getStr("Повтор: ", "Tekrar: ", "Repeat: ", "Təkrar: ") + repeatNames[0]
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle(getStr("Повтор", "Tekrar", "Repeat", "Təkrar"))
                    .setItems(repeatNames) { _, w ->
                        repeatMode = repeatVals[w]
                        text = getStr("Повтор: ", "Tekrar: ", "Repeat: ", "Təkrar: ") + repeatNames[w]
                    }
                    .show()
            }
        }
        dlgLayout.addView(btnRepeat)

        val modeNames = arrayOf(
            getStr("Тихая запись (без звука)", "Sessiz kayıt (arkaplanda)", "Silent recording (muted)", "Səssiz yazılış (arxa planda)"),
            getStr("Запись со звуком", "Sesli kayıt (oynatarak)", "Record with audio", "Səsli yazılış (oxutma ilə)")
        )
        val btnSoundMode = Button(this).apply {
            isAllCaps = false
            text = getStr("Режим: ", "Mod: ", "Mode: ", "Rejim: ") + modeNames[0]
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle(getStr("Режим записи", "Kayıt modu", "Recording mode", "Yazılış rejimi"))
                    .setItems(modeNames) { _, w ->
                        withSound = (w == 1)
                        text = getStr("Режим: ", "Mod: ", "Mode: ", "Rejim: ") + modeNames[w]
                    }
                    .show()
            }
        }
        dlgLayout.addView(btnSoundMode)

        val postNames = arrayOf(
            getStr("Ничего не делать", "Hiçbir şey yapma", "Do nothing", "Heç nə etmə"),
            getStr("Остановить воспроизведение", "Oynatmayı durdur", "Stop playback", "Oxutmanı dayandır"),
            getStr("Закрыть программу", "Uygulamayı kapat", "Close app", "Proqramı bağla")
        )
        val postVals = arrayOf("keep", "stop_playback", "close_app")
        val btnPostAction = Button(this).apply {
            isAllCaps = false
            text = getStr("После записи: ", "Kayıt sonrası: ", "After recording: ", "Yazılışdan sonra: ") + postNames[0]
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle(getStr("После окончания записи", "Kayıt bittikten sonra", "After recording finishes", "Yazılış bitdikdən sonra"))
                    .setItems(postNames) { _, w ->
                        postAction = postVals[w]
                        text = getStr("После записи: ", "Kayıt sonrası: ", "After recording: ", "Yazılışdan sonra: ") + postNames[w]
                    }
                    .show()
            }
        }
        dlgLayout.addView(btnPostAction)

        AlertDialog.Builder(this)
            .setTitle(getStr("Новое расписание записи", "Yeni Kayıt Planı", "New Scheduled Recording", "Yeni planlı yazılış"))
            .setView(scroll)
            .setPositiveButton(getStr("Сохранить", "Kaydet", "Save", "Saxla")) { _, _ ->
                if (cal.timeInMillis <= System.currentTimeMillis()) {
                    if (repeatMode == "daily") {
                        cal.add(Calendar.DAY_OF_YEAR, 1)
                    } else {
                        val pastMsg = getStr("Выберите время в будущем", "İleri bir tarih ve saat seçin", "Please select a future time", "Gələcək tarix və vaxt seçin")
                        Toast.makeText(this, pastMsg, Toast.LENGTH_LONG).show()
                        return@setPositiveButton
                    }
                }
                val newSchedule = RecordingSchedule(
                    id = System.currentTimeMillis(),
                    stationName = selectedStation.name,
                    stationUrl = selectedStation.url,
                    stationCountry = selectedStation.country,
                    triggerTimeMillis = cal.timeInMillis,
                    durationMinutes = durationMins,
                    repeatMode = repeatMode,
                    withSound = withSound,
                    postAction = postAction,
                    enabled = true
                )
                val list = settings.loadRecordingSchedules()
                list.add(0, newSchedule)
                settings.saveRecordingSchedules(list)
                RecordingScheduler.scheduleAlarm(this, newSchedule)
                refreshScheduledRecordingsList()

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !RecordingScheduler.canScheduleExact(this)) {
                    val permMsg = when (currentLang) {
                        "tr" -> "Tam zamanında kayıt için lütfen 'Alarmlar ve hatırlatıcılar' iznini verin."
                        "en" -> "For exact-time recording, please grant the 'Alarms & reminders' permission."
                        "az" -> "Dəqiq vaxtda yazılış üçün 'Zəngli saatlar və xatırladıcılar' icazəsini verin."
                        else -> "Для точного запуска записи по расписанию разрешите доступ «Будильники и напоминания»."
                    }
                    AlertDialog.Builder(this)
                        .setTitle(getStr("Разрешение на расписание", "Planlama İzni", "Schedule Permission", "Cədvəl icazəsi"))
                        .setMessage(permMsg)
                        .setPositiveButton(getStr("Разрешить", "İzin Ver", "Allow", "İcazə ver")) { _, _ ->
                            try {
                                val intent = Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                    data = Uri.parse("package:$packageName")
                                }
                                startActivity(intent)
                            } catch (_: Exception) {}
                        }
                        .setNegativeButton(getStr("Позже", "Daha Sonra", "Later", "Sonra"), null)
                        .show()
                }
            }
            .setNegativeButton(getStr("Отмена", "İptal", "Cancel", "Ləğv et"), null)
            .show()
    }
    
    
    private fun parseM3uContent(content: String): List<Station> {
        val list = ArrayList<Station>()
        var currentTitle = ""
        for (rawLine in content.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                currentTitle = if (line.contains(",")) {
                    line.substringAfterLast(",").trim()
                } else {
                    val tvgMatch = Regex("tvg-name=\"([^\"]+)\"", RegexOption.IGNORE_CASE).find(line)
                    tvgMatch?.groupValues?.get(1)?.trim() ?: ""
                }
            } else if (!line.startsWith("#")) {
                if (line.startsWith("http://", ignoreCase = true) || line.startsWith("https://", ignoreCase = true) || line.startsWith("mms://", ignoreCase = true) || line.startsWith("rtsp://", ignoreCase = true)) {
                    val name = if (currentTitle.isNotEmpty()) currentTitle else {
                        line.substringBefore("?").substringAfterLast("/").ifEmpty { "Custom Radio" }
                    }
                    list.add(Station(name, line, "M3U"))
                    currentTitle = ""
                }
            }
        }
        return list
    }

    private fun buildM3uString(stationList: List<Station>): String {
        val sb = StringBuilder()
        sb.append("#EXTM3U\n")
        for (st in stationList) {
            val cleanName = st.name.replace("\n", " ").trim()
            sb.append("#EXTINF:-1,")
            sb.append(cleanName)
            sb.append("\n")
            sb.append(st.url.trim())
            sb.append("\n")
        }
        return sb.toString()
    }

    private fun exportStationsToM3u(stationsList: List<Station>, fileName: String) {
        if (stationsList.isEmpty()) {
            Toast.makeText(this, getStr("Список пуст", "Liste boş"), Toast.LENGTH_SHORT).show()
            return
        }
        m3uExportData = buildM3uString(stationsList)
        exportM3uLauncher.launch(fileName)
    }

    private fun importLocalDatabaseFromUri(uri: Uri) {
        val progressDialog = AlertDialog.Builder(this)
            .setTitle(getStr("Импорт базы", "Veritabanını İçe Aktar"))
            .setMessage(getStr("Чтение и проверка файла radio_database.json...", "radio_database.json dosyası okunuyor ve doğrulanıyor..."))
            .setCancelable(false)
            .create()
        progressDialog.show()

        thread {
            try {
                val inStream = contentResolver.openInputStream(uri)
                    ?: throw IOException(getStr("Не удалось открыть файл", "Dosya açılamadı"))
                val stats = inStream.use { RadioDatabaseManager.importDatabase(this, it, currentLang, isTr) }
                runOnUiThread {
                    progressDialog.dismiss()
                    settings.localDatabaseEnabled = true
                    countries.clear()
                    genres.clear()
                    updateDbStatusUi?.invoke()
                    val msg = getStr(
                        "Локальная база успешно загружена: ${stats.stationsCount} станций, ${stats.countriesCount} стран!",
                        "Yerel veritabanı başarıyla yüklendi: ${stats.stationsCount} istasyon, ${stats.countriesCount} ülke!",
                        "Local database loaded: ${stats.stationsCount} stations, ${stats.countriesCount} countries!",
                        "Yerli baza uğurla yükləndi: ${stats.stationsCount} stansiya, ${stats.countriesCount} ölkə!"
                    )
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                    listView.announceForAccessibility(msg)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    progressDialog.dismiss()
                    AlertDialog.Builder(this)
                        .setTitle(getStr("Ошибка импорта", "İçe Aktarma Hatası"))
                        .setMessage(e.localizedMessage ?: e.toString())
                        .setPositiveButton(getStr("ОК", "Tamam"), null)
                        .show()
                }
            }
        }
    }

    private fun startDatabaseDownload() {
        val progressView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(24), dpToPx(16), dpToPx(24), dpToPx(16))
        }
        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            setPadding(0, 0, 0, dpToPx(12))
        }
        val tvProgress = TextView(this).apply {
            text = getStr("Подключение к серверу...", "Sunucuya bağlanılıyor...")
            textSize = 14f
        }
        progressView.addView(progressBar)
        progressView.addView(tvProgress)

        var downloadDialog: AlertDialog? = null
        downloadDialog = AlertDialog.Builder(this)
            .setTitle(getStr("Загрузка локальной базы", "Yerel Veritabanı İndiriliyor"))
            .setView(progressView)
            .setCancelable(false)
            .setNegativeButton(getStr("Отмена", "İptal")) { dialog, _ ->
                RadioDatabaseManager.cancelDownload()
                dialog.dismiss()
            }
            .create()
        downloadDialog.show()

        RadioDatabaseManager.downloadDatabase(
            context = this,
            lang = currentLang,
            isTr = isTr,
            onProgress = { count, message ->
                runOnUiThread {
                    tvProgress.text = message
                    tvProgress.announceForAccessibility(message)
                }
            },
            onFinished = { success, errorMsg, stats ->
                runOnUiThread {
                    downloadDialog?.dismiss()
                    if (success && stats != null) {
                        settings.localDatabaseEnabled = true
                        countries.clear()
                        genres.clear()
                        updateDbStatusUi?.invoke()
                        val msg = getStr(
                            "Локальная база успешно скачана: ${stats.stationsCount} станций, ${stats.countriesCount} стран!",
                            "Yerel veritabanı başarıyla indirildi: ${stats.stationsCount} istasyon, ${stats.countriesCount} ülke!",
                            "Local database downloaded: ${stats.stationsCount} stations, ${stats.countriesCount} countries!",
                            "Yerli baza uğurla endirildi: ${stats.stationsCount} stansiya, ${stats.countriesCount} ölkə!"
                        )
                        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                        listView.announceForAccessibility(msg)
                    } else if (!errorMsg.isNullOrEmpty() && !errorMsg.contains("отменена", ignoreCase = true) && !errorMsg.contains("iptal", ignoreCase = true) && !errorMsg.contains("cancel", ignoreCase = true) && !errorMsg.contains("ləğv", ignoreCase = true)) {
                        AlertDialog.Builder(this)
                            .setTitle(getStr("Ошибка загрузки", "İndirme Hatası"))
                            .setMessage(errorMsg)
                            .setPositiveButton(getStr("ОК", "Tamam"), null)
                            .show()
                    }
                }
            }
        )
    }

    private fun exportCountryStationsToM3u(country: String) {
        if (settings.localDatabaseEnabled && RadioDatabaseManager.hasDatabase(this)) {
            Toast.makeText(this, getStr("Экспорт станций...", "İstasyonlar dışa aktarılıyor..."), Toast.LENGTH_SHORT).show()
            thread {
                val countryStations = RadioDatabaseManager.getStationsByCountry(this, country, settings.minBitrate, settings.hideDuplicates)
                if (countryStations.isNotEmpty()) {
                    m3uExportData = buildM3uString(countryStations)
                    val safeFileName = "${country.replace(Regex("[^a-zA-Z0-9.-]"), "_")}_stations.m3u"
                    runOnUiThread { exportM3uLauncher.launch(safeFileName) }
                } else {
                    runOnUiThread { Toast.makeText(this@MainActivity, getStr("Станции не найдены", "İstasyonlar bulunamadı"), Toast.LENGTH_SHORT).show() }
                }
            }
            return
        }
        Toast.makeText(this, getStr("Загрузка станций для экспорта...", "Dışa aktarım için istasyonlar yükleniyor..."), Toast.LENGTH_SHORT).show()
        thread {
            try {
                val res = fetchJsonWithFallback("bycountry/" + URLEncoder.encode(country, "UTF-8"))
                val countryStations = ArrayList<Station>()
                for (i in 0 until res.length()) {
                    val o = res.getJSONObject(i)
                    val url = if (o.optString("url_resolved").isNotEmpty()) o.optString("url_resolved") else o.optString("url")
                    if (url.isNotEmpty()) countryStations.add(Station.fromJson(o))
                }
                if (countryStations.isNotEmpty()) {
                    m3uExportData = buildM3uString(countryStations)
                    val safeFileName = "${country.replace(Regex("[^a-zA-Z0-9.-]"), "_")}_stations.m3u"
                    runOnUiThread {
                        exportM3uLauncher.launch(safeFileName)
                    }
                } else {
                    runOnUiThread {
                        Toast.makeText(this@MainActivity, getStr("Станции не найдены", "İstasyonlar bulunamadı"), Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this@MainActivity, getStr("Ошибка загрузки станций", "İstasyon yükleme hatası"), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun showTrackHistoryDialog() {
        val tracks = settings.loadTrackHistory()
        if (tracks.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle(getStr("История треков", "Son dinlenen şarkılar"))
                .setMessage(getStr("История прослушанных треков пуста", "Son dinlenen şarkılar listesi boş"))
                .setPositiveButton("OK", null)
                .show()
            return
        }

        val titles = tracks.toTypedArray()
        val limit = settings.trackHistoryLimit
        AlertDialog.Builder(this)
            .setTitle(
                getStr(
                    "История треков (последние $limit)",
                    "Son dinlenen şarkılar (son $limit)",
                    "Track history (last $limit)",
                    "Son dinlənilən mahnılar (son $limit)"
                )
            )
            .setItems(titles) { _, which ->
                val track = tracks[which]
                showTrackActionDialog(track)
            }
            .setNeutralButton(getStr("Очистить историю", "Geçmişi Temizle")) { _, _ ->
                settings.clearTrackHistory()
                Toast.makeText(this, getStr("История треков очищена", "Son dinlenen şarkılar temizlendi"), Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(getStr("Закрыть", "Kapat"), null)
            .show()
    }

    private fun openSpotifySearch(track: String) {
        val query = track.trim()
        if (query.isEmpty()) return
        try {
            val uri = Uri.parse("spotify:search:" + Uri.encode(query))
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(intent)
        } catch (e: Exception) {
            try {
                val webUri = Uri.parse("https://open.spotify.com/search/" + URLEncoder.encode(query, "UTF-8"))
                val webIntent = Intent(Intent.ACTION_VIEW, webUri).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                startActivity(webIntent)
            } catch (e2: Exception) {
                Toast.makeText(this, getStr("Не удалось открыть Spotify", "Spotify açılamadı"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun openDeezerSearch(track: String) {
        val query = track.trim()
        if (query.isEmpty()) return
        try {
            val uri = Uri.parse("deezer-query://www.deezer.com/search/" + Uri.encode(query))
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(intent)
        } catch (e: Exception) {
            try {
                val webUri = Uri.parse("https://www.deezer.com/search/" + URLEncoder.encode(query, "UTF-8"))
                val webIntent = Intent(Intent.ACTION_VIEW, webUri).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                startActivity(webIntent)
            } catch (e2: Exception) {
                Toast.makeText(this, getStr("Не удалось открыть Deezer", "Deezer açılamadı"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun openYouTubeSearch(track: String) {
        val query = track.trim()
        if (query.isEmpty()) return
        try {
            val ytIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + URLEncoder.encode(query, "UTF-8"))).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(ytIntent)
        } catch (e: Exception) {
            Toast.makeText(this, getStr("Ошибка открытия YouTube", "YouTube açma hatası"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun openWebSearch(track: String) {
        val query = track.trim()
        if (query.isEmpty()) return
        try {
            val webIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                putExtra(android.app.SearchManager.QUERY, query)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(webIntent)
        } catch (e: Exception) {
            try {
                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + URLEncoder.encode(query, "UTF-8"))).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                startActivity(browserIntent)
            } catch (e2: Exception) {
                Toast.makeText(this, getStr("Ошибка открытия поиска", "Arama açma hatası"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun copyTrackTitle(track: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Track Info", track))
        Toast.makeText(this, getStr("Скопировано: ", "Kopyalandı: ") + track, Toast.LENGTH_SHORT).show()
    }

    private fun showTrackActionDialog(track: String) {
        val options = arrayOf(
            getStr("Искать в Spotify", "Spotify'da Ara"),
            getStr("Искать в Deezer", "Deezer'da Ara"),
            getStr("Искать на YouTube", "YouTube'da Ara"),
            getStr("Искать в браузере", "İnternette Ara"),
            getStr("Скопировать название", "Şarkı adını kopyala")
        )
        AlertDialog.Builder(this)
            .setTitle(track)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> openSpotifySearch(track)
                    1 -> openDeezerSearch(track)
                    2 -> openYouTubeSearch(track)
                    3 -> openWebSearch(track)
                    4 -> copyTrackTitle(track)
                }
            }
            .setNegativeButton(getStr("Отмена", "İptal"), null)
            .show()
    }

    private fun clearStationHistoryDialog() {
        AlertDialog.Builder(this)
            .setTitle(getStr("Очистить историю станций?", "İstasyon geçmişi temizlensin mi?"))
            .setPositiveButton(getStr("Очистить", "Temizle")) { _, _ ->
                settings.clearStationHistory()
                recentStations.clear()
                updateList(emptyList())
                Toast.makeText(this, getStr("История очищена", "Geçmiş temizlendi"), Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(getStr("Отмена", "İptal"), null)
            .show()
    }

    private fun showAddCustomStationMenu() {
        val options = arrayOf(
            getStr("Добавить с URL", "URL ile ekle"),
            getStr("Добавить M3U", "M3U ekle")
        )
        AlertDialog.Builder(this)
            .setTitle(getStr("Добавить станцию", "İstasyon Ekle"))
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showAddCustomStationDialog()
                    1 -> {
                        m3uImportTarget = "CUSTOM"
                        importM3uLauncher.launch(arrayOf("*/*"))
                    }
                }
            }
            .setNegativeButton(getStr("Отмена", "İptal"), null)
            .show()
    }

    private fun showAddCustomStationDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 24)
        }
        val nameInput = EditText(this).apply {
            hint = getStr("Название станции", "İstasyon Adı")
            setSingleLine(true)
        }
        val urlInput = EditText(this).apply {
            hint = getStr("URL станции", "İstasyon URL'si")
            setSingleLine(true)
        }
        layout.addView(nameInput)
        layout.addView(urlInput)

        AlertDialog.Builder(this)
            .setTitle(getStr("Добавить станцию", "İstasyon Ekle"))
            .setView(layout)
            .setPositiveButton(getStr("Добавить", "Ekle")) { _, _ ->
                val name = nameInput.text.toString().trim()
                val url = urlInput.text.toString().trim()
                if (name.isEmpty() || url.isEmpty()) {
                    Toast.makeText(this, getStr("Заполните название и URL", "Ad ve URL giriniz"), Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (allLoadedCustomStations.any { it.url == url }) {
                    Toast.makeText(this, getStr("Эта станция уже добавлена", "Bu istasyon zaten eklendi"), Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val newStation = Station(name, url, "Custom")
                allLoadedCustomStations.add(newStation)
                settings.saveCustomStations(allLoadedCustomStations)
                if (currentMode == "CUSTOM_STATIONS") {
                    filterCustomStations(countrySearchEdit.text.toString())
                }
                Toast.makeText(this, getStr("Станция успешно добавлена!", "İstasyon başarıyla eklendi!"), Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(getStr("Отмена", "İptal"), null)
            .show()
    }

    private fun removeCustomStation(station: Station) {
        AlertDialog.Builder(this)
            .setTitle(getStr("Удаление станции", "İstasyonu Sil"))
            .setMessage(getStr("Удалить станцию \"${station.name}\" из списка пользовательских?", "\"${station.name}\" kullanıcı istasyonları listesinden silinsin mi?", "Remove station \"${station.name}\" from custom list?", "\"${station.name}\" stansiyası istifadəçi siyahısından silinsin?"))
            .setPositiveButton(getStr("Удалить", "Sil")) { _, _ ->
                customStations.removeAll { it.url == station.url }
                allLoadedCustomStations.removeAll { it.url == station.url }
                settings.saveCustomStations(allLoadedCustomStations)
                if (currentMode == "CUSTOM_STATIONS") {
                    filterCustomStations(countrySearchEdit.text.toString())
                }
                Toast.makeText(this, getStr("Станция удалена", "İstasyon silindi"), Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(getStr("Отмена", "İptal"), null)
            .show()
    }

    private fun checkBatteryOptimization() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null && !pm.isIgnoringBatteryOptimizations(packageName)) {
                if (!settings.batteryOptAsked) {
                    settings.batteryOptAsked = true
                    showBatteryOptimizationDialog()
                }
            }
        }
    }

    private fun showBatteryOptimizationDialog() {
        AlertDialog.Builder(this)
            .setTitle(getStr("Фоновая работа и батарея", "Arka Planda Çalışma ve Pil"))
            .setMessage(getStr(
                "Для непрерывного воспроизведения и записи радио при выключенном экране рекомендуется отключить ограничения батареи для приложения.",
                "Ekran kapalıyken radyonun kesintisiz çalması ve kaydetmesi için uygulama için pil kısıtlamalarını devre dışı bırakmanız önerilir."
            ))
            .setPositiveButton(getStr("Разрешить", "İzin Ver")) { _, _ ->
                requestBatteryOptimizationExemption()
            }
            .setNegativeButton(getStr("Позже", "Daha Sonra"), null)
            .show()
    }

    private fun requestBatteryOptimizationExemption() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val intent = Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            } catch (e: Exception) {
                try {
                    val intent = Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    startActivity(intent)
                } catch (e2: Exception) {
                    Toast.makeText(this, getStr("Не удалось открыть настройки батареи", "Pil ayarları açılamadı"), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
private fun showSearchDialog() {
        val input = EditText(this).apply { hint = getStr("Название", "Adı") }
        AlertDialog.Builder(this).setTitle(getStr("Поиск", "Arama")).setView(input)
            .setPositiveButton(getStr("Найти", "Bul")) { _, _ -> 
                val q = input.text.toString().trim()
                if (q.isNotEmpty()) { 
                    currentMode = "SEARCH_RESULTS"
                    updateUIForMode()
                    fetchStations(q, isSearch = true) 
                } 
            }
            .setNegativeButton(getStr("Отмена", "İptal"), null).show(); input.requestFocus()
    }

    private fun playStation(index: Int, playlist: List<Station>, isAutoSwitch: Boolean = false) {
        if (playlist.isEmpty() || index !in playlist.indices) return
        
        if (!isAutoSwitch) {
            consecutiveErrorSkips = 0
            autoSwitchHandler.removeCallbacksAndMessages(null)
        }

        currentPlaylist = ArrayList(playlist)
        currentStationIndex = index
        val station = currentPlaylist[index]
        
        settings.saveLastStation(station)
        if (settings.stationHistoryEnabled) {
            settings.addStationToHistory(station)
        }
        currentAudioCodec = ""
        currentAudioBitrate = 0
        currentAudioSampleRate = 0
        currentAudioChannels = 0
        
        currentPlayingStationName = station.name
        currentPlayingStationUrl = station.url
        currentSongMetadata = ""
        stationNameText.text = station.name
        btnPlayPause.text = getStr("Пауза", "Duraklat")
        
        val intent = Intent(this, PlaybackService::class.java).apply {
            action = "PLAY_STATION"
            putExtra("url", station.url)
            putExtra("name", station.name)
        }
        ContextCompat.startForegroundService(this, intent)
    }

    private fun togglePlayPause() {
        consecutiveErrorSkips = 0
        autoSwitchHandler.removeCallbacksAndMessages(null)
        if (currentStationIndex == -1 || currentPlaylist.isEmpty()) {
            val lastStation = settings.getLastStation()
            if (lastStation != null) {
                currentPlaylist = arrayListOf(lastStation)
                currentStationIndex = 0
                playStation(0, currentPlaylist)
            }
            return
        }

        val intent = Intent(this, PlaybackService::class.java).apply { action = "TOGGLE" }
        ContextCompat.startForegroundService(this, intent)
    }

    private fun playNext(isAutoSwitch: Boolean = false) {
        if (currentPlaylist.isEmpty()) return
        if (!isAutoSwitch) {
            consecutiveErrorSkips = 0
            autoSwitchHandler.removeCallbacksAndMessages(null)
        }
        val nextIdx = if (currentStationIndex + 1 >= currentPlaylist.size) 0 else currentStationIndex + 1
        playStation(nextIdx, currentPlaylist, isAutoSwitch = isAutoSwitch)
    }

    private fun playPrev() {
        if (currentPlaylist.isEmpty()) return
        consecutiveErrorSkips = 0
        autoSwitchHandler.removeCallbacksAndMessages(null)
        val prevIdx = if (currentStationIndex - 1 < 0) currentPlaylist.size - 1 else currentStationIndex - 1
        playStation(prevIdx, currentPlaylist, isAutoSwitch = false)
    }

    private fun fetchJsonWithFallback(endpoint: String): JSONArray {
        for (server in API_SERVERS) {
            try {
                val fullUrl = "https://$server/json/$endpoint"
                val c = (URL(fullUrl).openConnection() as HttpURLConnection).apply { 
                    connectTimeout = 5000 
                    readTimeout = 5000 
                    setRequestProperty("User-Agent", "radio_player") 
                }
                if (c.responseCode == 200) {
                    return JSONArray(c.inputStream.bufferedReader().use { it.readText() })
                }
            } catch (e: Exception) {
                continue
            }
        }
        return JSONArray()
    }

    private fun fetchStations(endpoint: String, isSearch: Boolean = false) {
        if (isSearch && settings.localDatabaseEnabled && RadioDatabaseManager.hasDatabase(this)) {
            stationNameText.announceForAccessibility(getStr("Поиск...", "Aranıyor..."))
            thread {
                val list = RadioDatabaseManager.searchStations(this, endpoint, settings.minBitrate, settings.hideDuplicates)
                stations.clear()
                stations.addAll(list)
                allLoadedStations.clear()
                allLoadedStations.addAll(list)
                runOnUiThread {
                    currentStationSort = "name_asc"
                    applyStationSortAndFilter("")
                    val stCount = stations.size
                    listView.announceForAccessibility(getStr("Найдено $stCount станций в локальной базе", "Yerel veritabanında $stCount istasyon bulundu", "Found $stCount stations in local database", "Yerli bazada $stCount stansiya tapıldı"))
                }
            }
            return
        }
        stationNameText.announceForAccessibility(getStr("Загрузка...", "Yükleniyor..."))
        thread {
            try {
                val apiPath = if (isSearch) {
                    "stations/search?name=${URLEncoder.encode(endpoint, "UTF-8")}&hidebroken=true&limit=100000"
                } else {
                    val sep = if (endpoint.contains("?")) "&" else "?"
                    "stations/$endpoint${sep}hidebroken=true&limit=100000"
                }
                
                val res = fetchJsonWithFallback(apiPath)
                var rawList = ArrayList<JSONObject>()
                for (i in 0 until res.length()) { rawList.add(res.getJSONObject(i)) }
                if (settings.hideDuplicates) { rawList = ArrayList(StationDeduplicator.removeDuplicates(rawList)) }
                
                stations.clear()
                for (o in rawList) {
                    if (o.optInt("bitrate", 0) < settings.minBitrate) continue
                    val url = if (o.optString("url_resolved").isNotEmpty()) o.optString("url_resolved") else o.optString("url")
                    if (url.isNotEmpty()) stations.add(Station.fromJson(o))
                }
                stations.sortBy { it.name.lowercase(Locale.getDefault()) }
                allLoadedStations.clear()
                allLoadedStations.addAll(stations)
                runOnUiThread { 
                    currentStationSort = "name_asc"
                    if (currentMode == "STATIONS_OF_COUNTRY" || currentMode == "STATIONS_OF_GENRE" || currentMode == "TOP_STATIONS") {
                        countrySearchEdit.setText("")
                    }
                    applyStationSortAndFilter("")
                    val stCount = stations.size; listView.announceForAccessibility(getStr("Загружено $stCount станций", "$stCount istasyon yüklendi", "Loaded $stCount stations", "$stCount stansiya yükləndi"))
                }
            } catch (e: Exception) {}
        }
    }

    private fun formatCountryDisplay(rawEntry: String): String {
        val rawName = rawEntry.substringBefore(" (")
        val suffix = if (rawEntry.contains(" (")) " (" + rawEntry.substringAfter(" (") else ""
        val disp = CatalogTranslations.translateCountry(rawName, currentLang, settings.translateCatalogNames)
        return "$disp$suffix"
    }

    private fun formatGenreDisplay(rawEntry: String): String {
        val rawName = rawEntry.substringBefore(" (")
        val suffix = if (rawEntry.contains(" (")) " (" + rawEntry.substringAfter(" (") else ""
        val disp = if (settings.translateCatalogNames) {
            CatalogTranslations.translateGenre(rawName, currentLang, true)
        } else {
            rawName.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
        }
        return "$disp$suffix"
    }

    private fun loadCountries() {
        stationNameText.announceForAccessibility(getStr("Загрузка...", "Yükleniyor..."))
        if (settings.localDatabaseEnabled && RadioDatabaseManager.hasDatabase(this)) {
            thread {
                val rawList = RadioDatabaseManager.getCountries(this, settings.hideDuplicates)
                val pairs = rawList.map { raw -> Pair(formatCountryDisplay(raw), raw) }
                    .sortedBy { it.first.lowercase(Locale.getDefault()) }
                val dispList = pairs.map { it.first }
                val sortedRaw = pairs.map { it.second }
                runOnUiThread {
                    countries.clear(); countries.addAll(dispList)
                    allCountries.clear(); allCountries.addAll(dispList)
                    countriesRaw.clear(); countriesRaw.addAll(sortedRaw)
                    allCountriesRaw.clear(); allCountriesRaw.addAll(sortedRaw)
                    countrySearchEdit.setText("")
                    updateList(countries)
                    listView.announceForAccessibility(getStr("Загружено ${countries.size} стран из локальной базы", "Yerel veritabanından ${countries.size} ülke yüklendi", "Loaded ${countries.size} countries from local database", "Yerli bazadan ${countries.size} ölkə yükləndi"))
                }
            }
            return
        }
        thread {
            try {
                val res = fetchJsonWithFallback("countries?hidebroken=true")
                val rawList = ArrayList<String>()
                for (i in 0 until res.length()) {
                    val o = res.getJSONObject(i)
                    if (o.optInt("stationcount") > 0) rawList.add(o.optString("name") + " (" + o.optInt("stationcount") + ")")
                }
                val pairs = rawList.map { raw -> Pair(formatCountryDisplay(raw), raw) }
                    .sortedBy { it.first.lowercase(Locale.getDefault()) }
                val dispList = pairs.map { it.first }
                val sortedRaw = pairs.map { it.second }
                runOnUiThread { 
                    countries.clear(); countries.addAll(dispList)
                    allCountries.clear(); allCountries.addAll(dispList)
                    countriesRaw.clear(); countriesRaw.addAll(sortedRaw)
                    allCountriesRaw.clear(); allCountriesRaw.addAll(sortedRaw)
                    countrySearchEdit.setText("")
                    updateList(countries) 
                    listView.announceForAccessibility(getStr("Загружено ${countries.size} стран", "${countries.size} ülke yüklendi", "Loaded ${countries.size} countries", "${countries.size} ölkə yükləndi"))
                }
            } catch (e: Exception) {}
        }
    }
    
    private fun loadGenres() {
        stationNameText.announceForAccessibility(getStr("Загрузка...", "Yükleniyor..."))
        if (settings.localDatabaseEnabled && RadioDatabaseManager.hasDatabase(this)) {
            thread {
                val rawList = RadioDatabaseManager.getGenres(this, MAIN_GENRES)
                val dispList = rawList.map { formatGenreDisplay(it) }
                runOnUiThread {
                    genresRaw.clear()
                    genresRaw.addAll(rawList)
                    genres.clear()
                    genres.addAll(dispList)
                    updateList(genres)
                    listView.announceForAccessibility(getStr("Загружено ${genres.size} жанров из локальной базы", "Yerel veritabanından ${genres.size} tür yüklendi", "Loaded ${genres.size} genres from local database", "Yerli bazadan ${genres.size} janr yükləndi"))
                }
            }
            return
        }
        
        genresRaw.clear()
        genresRaw.addAll(MAIN_GENRES)
        genres.clear()
        genres.addAll(MAIN_GENRES.map { formatGenreDisplay(it) })
        updateList(genres)
        
        thread {
            try {
                val res = fetchJsonWithFallback("tags?hidebroken=true")
                val tagCounts = HashMap<String, Int>()
                for (i in 0 until res.length()) { 
                    val o = res.getJSONObject(i)
                    val name = o.optString("name").lowercase(Locale.US)
                    tagCounts[name] = o.optInt("stationcount")
                }
                
                val updatedRaw = ArrayList<String>()
                val updatedDisp = ArrayList<String>()
                for (genre in MAIN_GENRES) {
                    val count = tagCounts[genre] ?: 0
                    val rawEntry = if (count > 0) "$genre ($count)" else genre
                    updatedRaw.add(rawEntry)
                    updatedDisp.add(formatGenreDisplay(rawEntry))
                }
                
                runOnUiThread { 
                    genresRaw.clear()
                    genresRaw.addAll(updatedRaw)
                    genres.clear()
                    genres.addAll(updatedDisp)
                    updateList(genres) 
                    listView.announceForAccessibility(getStr("Загружено ${genres.size} жанров", "${genres.size} tür yüklendi", "Loaded ${genres.size} genres", "${genres.size} janr yükləndi"))
                }
            } catch (e: Exception) {}
        }
    }

    private fun filterCountries(query: String) {
        if (query.isEmpty()) {
            countries.clear()
            countries.addAll(allCountries)
            countriesRaw.clear()
            countriesRaw.addAll(allCountriesRaw)
            updateList(countries)
        } else {
            val lowerQuery = query.lowercase(Locale.getDefault())
            val filteredDisp = ArrayList<String>()
            val filteredRaw = ArrayList<String>()
            for (i in allCountries.indices) {
                val disp = allCountries[i]
                val raw = if (i in allCountriesRaw.indices) allCountriesRaw[i] else disp
                if (disp.lowercase(Locale.getDefault()).contains(lowerQuery) ||
                    raw.lowercase(Locale.getDefault()).contains(lowerQuery)) {
                    filteredDisp.add(disp)
                    filteredRaw.add(raw)
                }
            }
            countries.clear()
            countries.addAll(filteredDisp)
            countriesRaw.clear()
            countriesRaw.addAll(filteredRaw)
            updateList(countries)
        }
    }
    private fun getPrimaryGenre(st: Station): String {
        val rawTags = st.tags.split(",").map { it.trim().lowercase(Locale.US) }.filter { it.isNotEmpty() }
        if (rawTags.isEmpty()) return ""
        val chosen = rawTags.firstOrNull { it in MAIN_GENRES } ?: rawTags.first()
        return if (settings.translateCatalogNames) {
            CatalogTranslations.translateGenre(chosen, currentLang, true)
        } else {
            chosen.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
        }
    }

    private fun getTranslatedCountry(st: Station): String {
        val raw = st.country.trim()
        if (raw.isEmpty()) return ""
        return CatalogTranslations.translateCountry(raw, currentLang, settings.translateCatalogNames)
    }

    private fun formatStationListItem(st: Station): String {
        return when (currentStationSort) {
            "genre_asc" -> {
                val g = getPrimaryGenre(st)
                if (g.isNotEmpty()) "${st.name} ($g)" else st.name
            }
            "country_asc" -> {
                val c = getTranslatedCountry(st)
                if (c.isNotEmpty()) "${st.name} ($c)" else st.name
            }
            "bitrate_desc" -> {
                if (st.bitrate > 0) "${st.name} (${st.bitrate} kbps)" else st.name
            }
            else -> st.name
        }
    }

    private fun applyStationSortAndFilter(query: String = countrySearchEdit.text?.toString() ?: "") {
        val baseList = if (query.isEmpty()) {
            allLoadedStations
        } else {
            val lowerQuery = query.lowercase(Locale.getDefault())
            allLoadedStations.filter {
                it.name.lowercase(Locale.getDefault()).contains(lowerQuery) ||
                    it.tags.lowercase(Locale.getDefault()).contains(lowerQuery) ||
                    it.country.lowercase(Locale.getDefault()).contains(lowerQuery)
            }
        }
        val sortedList = when (currentStationSort) {
            "name_desc" -> baseList.sortedByDescending { it.name.lowercase(Locale.getDefault()) }
            "bitrate_desc" -> baseList.sortedWith(
                compareByDescending<Station> { it.bitrate }
                    .thenBy { it.name.lowercase(Locale.getDefault()) }
            )
            "popularity_desc" -> baseList.sortedWith(
                compareByDescending<Station> { it.popularity }
                    .thenBy { it.name.lowercase(Locale.getDefault()) }
            )
            "genre_asc" -> baseList.sortedWith(
                compareBy<Station> { getPrimaryGenre(it).ifEmpty { "\uFFFF" }.lowercase(Locale.getDefault()) }
                    .thenBy { it.name.lowercase(Locale.getDefault()) }
            )
            "country_asc" -> baseList.sortedWith(
                compareBy<Station> { getTranslatedCountry(it).ifEmpty { "\uFFFF" }.lowercase(Locale.getDefault()) }
                    .thenBy { it.name.lowercase(Locale.getDefault()) }
            )
            else -> baseList.sortedBy { it.name.lowercase(Locale.getDefault()) }
        }
        stations.clear()
        stations.addAll(sortedList)
        updateList(stations.map { formatStationListItem(it) })
    }

    private fun showStationSortDialog() {
        val sortKeys = arrayOf("name_asc", "name_desc", "bitrate_desc", "popularity_desc", "genre_asc", "country_asc")
        val sortLabels = arrayOf(
            getStr("По названию (А–Я) — по умолчанию", "Ada göre (A-Z) — varsayılan", "By name (A-Z) — default", "Ada görə (A-Z) — standart"),
            getStr("По названию (Я–А)", "Ada göre (Z-A)", "By name (Z-A)", "Ada görə (Z-A)"),
            getStr("По битрейту (убывание)", "Bit hızına göre (yüksekten düşüğe)", "By bitrate (highest first)", "Bit sürətinə görə (yüksəkdən aşağı)"),
            getStr("По популярности", "Popülerliğe göre", "By popularity", "Populyarlığa görə"),
            getStr("По жанру (А–Я)", "Türe göre (A-Z)", "By genre (A-Z)", "Janra görə (A-Z)"),
            getStr("По стране (А–Я)", "Ülkeye göre (A-Z)", "By country (A-Z)", "Ölkəyə görə (A-Z)")
        )
        val checkedIdx = sortKeys.indexOf(currentStationSort).let { if (it >= 0) it else 0 }
        AlertDialog.Builder(this)
            .setTitle(getStr("Сортировка станций", "İstasyon Sıralaması", "Sort Stations", "Stansiyaların sıralanması"))
            .setSingleChoiceItems(sortLabels, checkedIdx) { dialog, which ->
                currentStationSort = sortKeys[which]
                btnSortStations.contentDescription = getStr("Сортировка: ", "Sıralama: ", "Sort: ", "Sıralama: ") + sortLabels[which]
                applyStationSortAndFilter()
                listView.announceForAccessibility(getStr("Сортировка: ", "Sıralama: ", "Sorted: ", "Sıralama: ") + sortLabels[which])
                dialog.dismiss()
            }
            .setNegativeButton(getStr("Отмена", "İptal", "Cancel", "Ləğv et"), null)
            .show()
    }

    private fun filterStations(query: String) {
        applyStationSortAndFilter(query)
    }

    private fun filterCustomStations(query: String) {
        if (query.isEmpty()) {
            customStations.clear()
            customStations.addAll(allLoadedCustomStations)
            updateList(customStations.map { it.name })
        } else {
            val lowerQuery = query.lowercase(Locale.getDefault())
            val filtered = allLoadedCustomStations.filter { it.name.lowercase(Locale.getDefault()).contains(lowerQuery) }
            customStations.clear()
            customStations.addAll(filtered)
            updateList(customStations.map { it.name })
        }
    }

    private fun loadStationsByCountry(country: String) {
        currentCountryName = country
        currentMode = "STATIONS_OF_COUNTRY"
        runOnUiThread { countrySearchEdit.setText("") }
        updateUIForMode()
        if (settings.localDatabaseEnabled && RadioDatabaseManager.hasDatabase(this)) {
            stationNameText.announceForAccessibility(getStr("Загрузка...", "Yükleniyor..."))
            thread {
                val list = RadioDatabaseManager.getStationsByCountry(this, country, settings.minBitrate, settings.hideDuplicates)
                stations.clear()
                stations.addAll(list)
                allLoadedStations.clear()
                allLoadedStations.addAll(list)
                runOnUiThread {
                    currentStationSort = "name_asc"
                    countrySearchEdit.setText("")
                    applyStationSortAndFilter("")
                    val stCount = stations.size
                    listView.announceForAccessibility(getStr("Загружено $stCount станций из локальной базы", "Yerel veritabanından $stCount istasyon yüklendi", "Loaded $stCount stations from local database", "Yerli bazadan $stCount stansiya yükləndi"))
                }
            }
            return
        }
        fetchStations("bycountry/" + URLEncoder.encode(country, "UTF-8"))
    }
    
    private fun loadStationsByGenre(genre: String) {
        currentGenreName = genre
        currentMode = "STATIONS_OF_GENRE"
        updateUIForMode()
        if (settings.localDatabaseEnabled && RadioDatabaseManager.hasDatabase(this)) {
            stationNameText.announceForAccessibility(getStr("Загрузка...", "Yükleniyor..."))
            thread {
                val list = RadioDatabaseManager.getStationsByGenre(this, genre, settings.minBitrate, settings.hideDuplicates)
                stations.clear()
                stations.addAll(list)
                allLoadedStations.clear()
                allLoadedStations.addAll(list)
                runOnUiThread {
                    currentStationSort = "name_asc"
                    countrySearchEdit.setText("")
                    applyStationSortAndFilter("")
                    val stCount = stations.size
                    listView.announceForAccessibility(getStr("Загружено $stCount станций из локальной базы", "Yerel veritabanından $stCount istasyon yüklendi", "Loaded $stCount stations from local database", "Yerli bazadan $stCount stansiya yükləndi"))
                }
            }
            return
        }
        fetchStations("bytagexact/" + URLEncoder.encode(genre.lowercase(Locale.US), "UTF-8"))
    }

    private fun updateList(items: List<String>) { listAdapter.clear(); listAdapter.addAll(items); listAdapter.notifyDataSetChanged() }

    private fun toggleFavorite(station: Station) {
        val index = favorites.indexOfFirst { it.url == station.url }
        if (index != -1) { favorites.removeAt(index); Toast.makeText(this, getStr("Удалено", "Çıkarıldı"), Toast.LENGTH_SHORT).show() } 
        else { favorites.add(station); Toast.makeText(this, getStr("Добавлено", "Eklendi"), Toast.LENGTH_SHORT).show() }
        settings.saveFavorites(favorites)
        if (currentMode == "FAVORITES") updateList(favorites.map { it.name })
    }

    private fun moveFavorite(fromPos: Int, toPos: Int) {
        if (fromPos !in favorites.indices) return
        val targetPos = toPos.coerceIn(0, favorites.size - 1)
        if (fromPos == targetPos) return
        val station = favorites.removeAt(fromPos)
        favorites.add(targetPos, station)
        settings.saveFavorites(favorites)
        if (currentMode == "FAVORITES") {
            updateList(favorites.map { it.name })
            listView.post { listView.setSelection(targetPos) }
        }
        if (currentStationIndex in currentPlaylist.indices) {
            val playingUrl = currentPlaylist[currentStationIndex].url
            if (currentMode == "FAVORITES") {
                currentPlaylist = ArrayList(favorites)
                val newPlayingIdx = currentPlaylist.indexOfFirst { it.url == playingUrl }
                if (newPlayingIdx != -1) currentStationIndex = newPlayingIdx
            }
        }
        val msg = getStr(
            "${station.name}: перемещена на позицию ${targetPos + 1} из ${favorites.size}",
            "${station.name}: ${favorites.size} içinde ${targetPos + 1}. sıraya taşındı",
            "${station.name}: moved to position ${targetPos + 1} of ${favorites.size}",
            "${station.name}: ${favorites.size} içində ${targetPos + 1}-ci sıraya daşındı"
        )
        listView.announceForAccessibility(msg)
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private fun showMoveFavoriteDialog(station: Station) {
        val currentIndex = favorites.indexOfFirst { it.url == station.url }
        if (currentIndex == -1) return
        val total = favorites.size
        if (total <= 1) {
            Toast.makeText(this, getStr("В избранном только одна станция", "Favorilerde sadece bir istasyon var"), Toast.LENGTH_SHORT).show()
            return
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 24)
        }

        val infoText = TextView(this).apply {
            text = getStr(
                "${station.name}\nТекущая позиция: ${currentIndex + 1} из $total.\nВведите новую позицию (от 1 до $total):",
                "${station.name}\nMevcut sıra: $total içinde ${currentIndex + 1}.\nYeni sırayı girin (1 ile $total arası):",
                "${station.name}\nCurrent position: ${currentIndex + 1} of $total.\nEnter new position (1 to $total):",
                "${station.name}\nCari mövqe: $total içində ${currentIndex + 1}.\nYeni mövqeni daxil edin (1 - $total):"
            )
            textSize = 15f
            setPadding(0, 0, 0, 16)
        }

        val posInput = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = getStr("Позиция (1 - $total)", "Sıra (1 - $total)", "Position (1 - $total)", "Mövqe (1 - $total)")
            setText((currentIndex + 1).toString())
            selectAll()
            setSingleLine(true)
        }

        layout.addView(infoText)
        layout.addView(posInput)

        val dialog = AlertDialog.Builder(this)
            .setTitle(getStr("Переместить станцию", "İstasyonu Taşı"))
            .setView(layout)
            .setPositiveButton("OK") { _, _ ->
                val inputStr = posInput.text.toString().trim()
                val targetNum = inputStr.toIntOrNull()
                if (targetNum == null || targetNum !in 1..total) {
                    Toast.makeText(this@MainActivity, getStr("Введите число от 1 до $total", "1 ile $total arasında bir sayı girin", "Enter a number from 1 to $total", "1 ilə $total arasında rəqəm daxil edin"), Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val curIdx = favorites.indexOfFirst { it.url == station.url }
                if (curIdx != -1) moveFavorite(curIdx, targetNum - 1)
            }
            .setNegativeButton(getStr("Отмена", "İptal"), null)
            .create()

        dialog.show()
    }

    private fun shareStation(station: Station) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, station.name); putExtra(Intent.EXTRA_TEXT, getStr("Слушай ", "Dinle: ") + station.name + ": " + station.url) }
        startActivity(Intent.createChooser(shareIntent, getStr("Поделиться", "Paylaş")))
    }

    private fun attemptExit(force: Boolean = false) {
        if (isRecording && !force) {
            AlertDialog.Builder(this).setTitle(getStr("Внимание", "Uyarı"))
                .setMessage(getStr("Идет запись радио. Остановить и выйти?", "Radyo kaydı devam ediyor. Durdurup çıkılsın mı?"))
                .setPositiveButton(getStr("Выйти", "Çıkış")) { _, _ ->
                    val stopIntent = Intent(this, PlaybackService::class.java).apply { action = "STOP_SERVICE" }
                    startService(stopIntent)
                    finishAffinity()
                }
                .setNegativeButton(getStr("Отмена", "İptal"), null).show()
        } else {
            val stopIntent = Intent(this, PlaybackService::class.java).apply { action = "STOP_SERVICE" }
            startService(stopIntent)
            finishAffinity() 
        }
    }

    override fun onResume() {
        super.onResume()
        if (PlaybackService.isPlaying || PlaybackService.currentStation.isNotEmpty()) {
            if (PlaybackService.currentStation.isNotEmpty()) {
                currentPlayingStationName = PlaybackService.currentStation
            }
            if (PlaybackService.currentTitle.isNotEmpty()) {
                currentSongMetadata = PlaybackService.currentTitle
            }
            val stName = if (currentPlayingStationName.isNotEmpty()) currentPlayingStationName else (settings.getLastStation()?.name ?: "")
            val displayText = if (currentSongMetadata.isNotEmpty() && !currentSongMetadata.equals(stName, ignoreCase = true)) {
                "$stName - $currentSongMetadata"
            } else {
                stName
            }
            if (displayText.isNotEmpty()) {
                stationNameText.text = displayText
            }
            btnPlayPause.text = if (PlaybackService.isPlaying) getStr("Пауза", "Duraklat") else getStr("Воспроизвести", "Oynat")
        }
    }

    override fun onDestroy() {
        autoSwitchHandler.removeCallbacksAndMessages(null)
        unregisterReceiver(playbackReceiver)
        super.onDestroy()
    }
}