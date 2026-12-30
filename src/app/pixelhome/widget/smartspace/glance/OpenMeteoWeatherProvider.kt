package app.pixelhome.widget.smartspace.glance

import android.content.Context
import android.graphics.drawable.Icon
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import app.pixelhome.settings.SettingsGlanceFragment
import com.android.launcher3.LauncherPrefChangeListener
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.R
import com.android.launcher3.util.Executors
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt

/**
 * Fetches current weather from Open-Meteo (https://open-meteo.com) for the user-configured city,
 * caching the last result in LauncherPrefs so it renders immediately offline or after reboot.
 */
class OpenMeteoWeatherProvider(context: Context) :
    SmartspaceDataSource(context, LauncherPrefs.GLANCE_WEATHER) {

    data class CityResult(
        val name: String,
        val admin1: String?,
        val country: String?,
        val latitude: Double,
        val longitude: Double,
    ) {
        val displayName: String
            get() = listOfNotNull(name, admin1?.takeIf { it.isNotBlank() }, country?.takeIf { it.isNotBlank() })
                .distinct()
                .joinToString(", ")
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var active = false
    private var fetching = false

    private val refreshRunnable = Runnable { fetchIfNeeded(force = true) }

    private val settingsListener = LauncherPrefChangeListener { _ ->
        if (!active) return@LauncherPrefChangeListener
        publishCached()
        fetchIfNeeded(force = true)
    }

    override fun startSource() {
        active = true
        LauncherPrefs.get(context).addListener(
            settingsListener,
            LauncherPrefs.GLANCE_WEATHER_LAT,
            LauncherPrefs.GLANCE_WEATHER_LON,
            LauncherPrefs.GLANCE_WEATHER_UNIT,
            LauncherPrefs.GLANCE_WEATHER_REFRESH_MINUTES,
        )
        publishCached()
        fetchIfNeeded(force = false)
    }

    override fun stopSource() {
        active = false
        mainHandler.removeCallbacks(refreshRunnable)
        LauncherPrefs.get(context).removeListener(
            settingsListener,
            LauncherPrefs.GLANCE_WEATHER_LAT,
            LauncherPrefs.GLANCE_WEATHER_LON,
            LauncherPrefs.GLANCE_WEATHER_UNIT,
            LauncherPrefs.GLANCE_WEATHER_REFRESH_MINUTES,
        )
    }

    override fun onVisible() {
        if (active) fetchIfNeeded(force = false)
    }

    private fun refreshIntervalMs(): Long {
        val mins = LauncherPrefs.GLANCE_WEATHER_REFRESH_MINUTES.get(context).coerceAtLeast(15)
        return mins * 60_000L
    }

    private fun scheduleNextRefresh() {
        mainHandler.removeCallbacks(refreshRunnable)
        if (active) {
            mainHandler.postDelayed(refreshRunnable, refreshIntervalMs())
        }
    }

    private fun publishCached() {
        val prefs = LauncherPrefs.get(context)
        val lat = prefs.get(LauncherPrefs.GLANCE_WEATHER_LAT)
        val lon = prefs.get(LauncherPrefs.GLANCE_WEATHER_LON)
        if (lat.isBlank() || lon.isBlank()) {
            publish(emptyList())
            return
        }
        val temp = prefs.get(LauncherPrefs.GLANCE_WEATHER_CACHE_TEMP)
        val code = prefs.get(LauncherPrefs.GLANCE_WEATHER_CACHE_CODE)
        val isDay = prefs.get(LauncherPrefs.GLANCE_WEATHER_CACHE_DAY)
        if (temp.isNotEmpty() && code >= 0) {
            publish(listOf(buildWeatherCard(temp, code, isDay)))
        }
    }

    private fun fetchIfNeeded(force: Boolean) {
        if (!active || fetching) return
        val prefs = LauncherPrefs.get(context)
        val lat = prefs.get(LauncherPrefs.GLANCE_WEATHER_LAT)
        val lon = prefs.get(LauncherPrefs.GLANCE_WEATHER_LON)
        if (lat.isBlank() || lon.isBlank()) {
            publish(emptyList())
            return
        }
        val lastTime = prefs.get(LauncherPrefs.GLANCE_WEATHER_CACHE_TIME)
        val now = System.currentTimeMillis()
        if (!force && lastTime > 0L && now - lastTime < refreshIntervalMs()) {
            scheduleNextRefresh()
            return
        }

        val useFahrenheit = prefs.get(LauncherPrefs.GLANCE_WEATHER_UNIT) == SettingsGlanceFragment.UNIT_FAHRENHEIT
        val unitParam = if (useFahrenheit) "fahrenheit" else "celsius"
        val urlStr = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,weather_code,is_day" +
            "&temperature_unit=$unitParam"

        fetching = true
        Executors.THREAD_POOL_EXECUTOR.execute {
            val result = runCatching {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    requestMethod = "GET"
                }
                try {
                    if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                        error("HTTP ${conn.responseCode}")
                    }
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val current = JSONObject(body).getJSONObject("current")
                    val temp = "${current.getDouble("temperature_2m").roundToInt()}°"
                    val code = current.getInt("weather_code")
                    val isDay = current.optInt("is_day", 1) == 1
                    Triple(temp, code, isDay)
                } finally {
                    conn.disconnect()
                }
            }
            mainHandler.post {
                fetching = false
                if (!active) return@post
                result.onSuccess { (temp, code, isDay) ->
                    prefs.put(LauncherPrefs.GLANCE_WEATHER_CACHE_TEMP, temp)
                    prefs.put(LauncherPrefs.GLANCE_WEATHER_CACHE_CODE, code)
                    prefs.put(LauncherPrefs.GLANCE_WEATHER_CACHE_DAY, isDay)
                    prefs.put(LauncherPrefs.GLANCE_WEATHER_CACHE_TIME, System.currentTimeMillis())
                    publish(listOf(buildWeatherCard(temp, code, isDay)))
                }.onFailure { err ->
                    Log.w(TAG, "Open-Meteo weather fetch failed", err)
                }
                scheduleNextRefresh()
            }
        }
    }

    private fun buildWeatherCard(temp: String, code: Int, isDay: Boolean): GlanceCard {
        val label = conditionLabel(code)
        val iconRes = weatherIconRes(code, isDay)
        return GlanceCard(
            title = "$temp $label",
            subtitle = temp,
            icon = Icon.createWithResource(context, iconRes),
            score = GlanceCard.SCORE_WEATHER,
            isWeather = true,
            onClick = View.OnClickListener { fetchIfNeeded(force = true) },
        )
    }

    companion object {
        private const val TAG = "OpenMeteoWeather"

        fun searchCity(query: String): List<CityResult> {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return emptyList()
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val urlStr = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=5&language=en&format=json"
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                requestMethod = "GET"
            }
            return try {
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return emptyList()
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val results = JSONObject(body).optJSONArray("results") ?: return emptyList()
                buildList {
                    for (i in 0 until results.length()) {
                        val obj = results.getJSONObject(i)
                        add(
                            CityResult(
                                name = obj.getString("name"),
                                admin1 = obj.optString("admin1").takeIf { it.isNotEmpty() },
                                country = obj.optString("country").takeIf { it.isNotEmpty() },
                                latitude = obj.getDouble("latitude"),
                                longitude = obj.getDouble("longitude"),
                            )
                        )
                    }
                }
            } finally {
                conn.disconnect()
            }
        }

        private fun weatherIconRes(code: Int, isDay: Boolean): Int = when (code) {
            0, 1 -> if (isDay) R.drawable.ic_weather_clear_day else R.drawable.ic_weather_clear_night
            2, 3 -> R.drawable.ic_weather_cloudy
            45, 48 -> R.drawable.ic_weather_fog
            51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> R.drawable.ic_weather_rain
            71, 73, 75, 77, 85, 86 -> R.drawable.ic_weather_snow
            95, 96, 99 -> R.drawable.ic_weather_thunderstorm
            else -> if (isDay) R.drawable.ic_weather_clear_day else R.drawable.ic_weather_clear_night
        }

        private fun conditionLabel(code: Int): String = when (code) {
            0 -> "Clear"
            1 -> "Mainly clear"
            2 -> "Partly cloudy"
            3 -> "Overcast"
            45, 48 -> "Fog"
            51, 53, 55 -> "Drizzle"
            56, 57 -> "Freezing drizzle"
            61, 63, 65 -> "Rain"
            66, 67 -> "Freezing rain"
            71, 73, 75, 77 -> "Snow"
            80, 81, 82 -> "Showers"
            85, 86 -> "Snow showers"
            95, 96, 99 -> "Thunderstorm"
            else -> ""
        }
    }
}
