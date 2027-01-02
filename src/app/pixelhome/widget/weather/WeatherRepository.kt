package app.pixelhome.widget.weather

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import app.pixelhome.settings.SettingsGlanceFragment
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.R
import com.android.launcher3.util.Executors.MAIN_EXECUTOR
import com.android.launcher3.util.Executors.THREAD_POOL_EXECUTOR
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

data class WeatherDay(
    val date: String,
    val weatherCode: Int,
    val tempMax: Int,
    val tempMin: Int,
)

data class WeatherSnapshot(
    val city: String,
    val temp: Int,
    val weatherCode: Int,
    val isDay: Boolean,
    val daily: List<WeatherDay>,
)

object WeatherRepository {

    private const val TAG = "WeatherRepository"
    private const val PREFS_NAME = "pixelhome_weather_widget"

    const val KEY_LAYOUT = "layout"
    const val KEY_CITY = "city"
    const val KEY_LAT = "lat"
    const val KEY_LON = "lon"
    const val KEY_UNIT = "unit"
    const val KEY_REFRESH_MINUTES = "refresh_minutes"
    private const val KEY_CACHE_JSON = "cache_json"
    private const val KEY_CACHE_TIME = "cache_time"
    private const val KEY_SEEDED_FROM_GLANCE = "seeded_from_glance"

    const val LAYOUT_COMPACT = "compact"
    const val LAYOUT_EDITORIAL = "editorial"
    const val LAYOUT_FORECAST = "forecast"

    const val UNIT_CELSIUS = "c"
    const val UNIT_FAHRENHEIT = "f"

    const val DEFAULT_REFRESH_MINUTES = 60
    const val MIN_REFRESH_MINUTES = 15

    private const val TIMEOUT_MS = 10_000

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun registerListener(context: Context, listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs(context).registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(context: Context, listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs(context).unregisterOnSharedPreferenceChangeListener(listener)
    }

    /**
     * One-time read-only seed from Glance weather prefs if the weather widget has no city yet.
     * Never writes to Glance prefs.
     */
    fun seedFromGlanceIfEmpty(context: Context) {
        val p = prefs(context)
        if (p.getBoolean(KEY_SEEDED_FROM_GLANCE, false)) return
        if (hasCity(context)) {
            p.edit().putBoolean(KEY_SEEDED_FROM_GLANCE, true).apply()
            return
        }
        val lp = LauncherPrefs.get(context)
        val lat = lp.get(LauncherPrefs.GLANCE_WEATHER_LAT)
        val lon = lp.get(LauncherPrefs.GLANCE_WEATHER_LON)
        val city = lp.get(LauncherPrefs.GLANCE_WEATHER_CITY)
        val unit = if (lp.get(LauncherPrefs.GLANCE_WEATHER_UNIT) == SettingsGlanceFragment.UNIT_FAHRENHEIT) {
            UNIT_FAHRENHEIT
        } else {
            UNIT_CELSIUS
        }
        val editor = p.edit().putBoolean(KEY_SEEDED_FROM_GLANCE, true)
        if (lat.isNotBlank() && lon.isNotBlank() && city.isNotBlank()) {
            editor.putString(KEY_CITY, city)
                .putString(KEY_LAT, lat)
                .putString(KEY_LON, lon)
                .putString(KEY_UNIT, unit)
        }
        editor.apply()
    }

    fun getLayout(context: Context): String =
        prefs(context).getString(KEY_LAYOUT, LAYOUT_COMPACT) ?: LAYOUT_COMPACT

    fun setLayout(context: Context, layout: String) {
        prefs(context).edit().putString(KEY_LAYOUT, layout).apply()
    }

    fun getCity(context: Context): String =
        prefs(context).getString(KEY_CITY, "").orEmpty()

    fun hasCity(context: Context): Boolean {
        val p = prefs(context)
        return !p.getString(KEY_LAT, null).isNullOrBlank() &&
            !p.getString(KEY_LON, null).isNullOrBlank()
    }

    fun setCity(context: Context, displayName: String, lat: Double, lon: Double) {
        prefs(context).edit()
            .putString(KEY_CITY, displayName)
            .putString(KEY_LAT, lat.toString())
            .putString(KEY_LON, lon.toString())
            .remove(KEY_CACHE_JSON)
            .remove(KEY_CACHE_TIME)
            .apply()
    }

    fun getUnit(context: Context): String =
        prefs(context).getString(KEY_UNIT, UNIT_CELSIUS) ?: UNIT_CELSIUS

    fun setUnit(context: Context, unit: String) {
        prefs(context).edit()
            .putString(KEY_UNIT, unit)
            .remove(KEY_CACHE_TIME)
            .apply()
    }

    fun getRefreshMinutes(context: Context): Int =
        prefs(context).getInt(KEY_REFRESH_MINUTES, DEFAULT_REFRESH_MINUTES)
            .coerceAtLeast(MIN_REFRESH_MINUTES)

    fun setRefreshMinutes(context: Context, minutes: Int) {
        prefs(context).edit()
            .putInt(KEY_REFRESH_MINUTES, minutes.coerceAtLeast(MIN_REFRESH_MINUTES))
            .apply()
    }

    fun isStale(context: Context): Boolean {
        val last = prefs(context).getLong(KEY_CACHE_TIME, 0L)
        if (last <= 0L) return true
        val intervalMs = getRefreshMinutes(context) * 60_000L
        return System.currentTimeMillis() - last >= intervalMs
    }

    fun getCached(context: Context): WeatherSnapshot? {
        val raw = prefs(context).getString(KEY_CACHE_JSON, null) ?: return null
        return runCatching { deserializeSnapshot(JSONObject(raw)) }.getOrNull()
    }

    fun fetch(context: Context, force: Boolean, onResult: (WeatherSnapshot?) -> Unit) {
        val appContext = context.applicationContext
        val p = prefs(appContext)
        val lat = p.getString(KEY_LAT, "").orEmpty()
        val lon = p.getString(KEY_LON, "").orEmpty()
        val city = p.getString(KEY_CITY, "").orEmpty()
        if (lat.isBlank() || lon.isBlank()) {
            onResult(null)
            return
        }
        if (!force && !isStale(appContext)) {
            onResult(getCached(appContext))
            return
        }
        val unitParam = if (getUnit(appContext) == UNIT_FAHRENHEIT) "fahrenheit" else "celsius"
        val urlStr = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,weather_code,is_day" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min" +
            "&forecast_days=3" +
            "&temperature_unit=$unitParam" +
            "&timezone=auto"

        THREAD_POOL_EXECUTOR.execute {
            val snapshot = requestForecast(urlStr, city)
            if (snapshot != null) {
                p.edit()
                    .putString(KEY_CACHE_JSON, serializeSnapshot(snapshot).toString())
                    .putLong(KEY_CACHE_TIME, System.currentTimeMillis())
                    .apply()
            }
            MAIN_EXECUTOR.execute { onResult(snapshot) }
        }
    }

    private fun requestForecast(urlStr: String, city: String): WeatherSnapshot? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "Open-Meteo returned HTTP ${conn.responseCode}")
                return null
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            parseForecastJson(JSONObject(body), city)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch weather", e)
            null
        } finally {
            conn?.disconnect()
        }
    }

    internal fun parseForecastJson(root: JSONObject, city: String): WeatherSnapshot? {
        val current = root.optJSONObject("current") ?: return null
        if (!current.has("temperature_2m") || !current.has("weather_code")) return null
        val temp = current.getDouble("temperature_2m").roundToInt()
        val code = current.getInt("weather_code")
        val isDay = current.optInt("is_day", 1) == 1

        val dailyList = mutableListOf<WeatherDay>()
        val daily = root.optJSONObject("daily")
        if (daily != null) {
            val dates = daily.optJSONArray("time")
            val codes = daily.optJSONArray("weather_code")
            val maxs = daily.optJSONArray("temperature_2m_max")
            val mins = daily.optJSONArray("temperature_2m_min")
            if (dates != null && codes != null && maxs != null && mins != null) {
                val count = minOf(dates.length(), codes.length(), maxs.length(), mins.length(), 3)
                for (i in 0 until count) {
                    dailyList += WeatherDay(
                        date = dates.getString(i),
                        weatherCode = codes.getInt(i),
                        tempMax = maxs.getDouble(i).roundToInt(),
                        tempMin = mins.getDouble(i).roundToInt(),
                    )
                }
            }
        }
        return WeatherSnapshot(
            city = city,
            temp = temp,
            weatherCode = code,
            isDay = isDay,
            daily = dailyList,
        )
    }

    private fun serializeSnapshot(s: WeatherSnapshot): JSONObject = JSONObject().apply {
        put("city", s.city)
        put("temp", s.temp)
        put("weatherCode", s.weatherCode)
        put("isDay", s.isDay)
        put("daily", JSONArray().apply {
            s.daily.forEach { d ->
                put(JSONObject().apply {
                    put("date", d.date)
                    put("weatherCode", d.weatherCode)
                    put("tempMax", d.tempMax)
                    put("tempMin", d.tempMin)
                })
            }
        })
    }

    private fun deserializeSnapshot(obj: JSONObject): WeatherSnapshot {
        val dailyArr = obj.optJSONArray("daily")
        val daily = buildList {
            if (dailyArr != null) {
                for (i in 0 until dailyArr.length()) {
                    val d = dailyArr.getJSONObject(i)
                    add(
                        WeatherDay(
                            date = d.getString("date"),
                            weatherCode = d.getInt("weatherCode"),
                            tempMax = d.getInt("tempMax"),
                            tempMin = d.getInt("tempMin"),
                        )
                    )
                }
            }
        }
        return WeatherSnapshot(
            city = obj.optString("city"),
            temp = obj.getInt("temp"),
            weatherCode = obj.getInt("weatherCode"),
            isDay = obj.optBoolean("isDay", true),
            daily = daily,
        )
    }

    fun iconRes(code: Int, isDay: Boolean): Int = when (code) {
        0, 1 -> if (isDay) R.drawable.ic_weather_clear_day else R.drawable.ic_weather_clear_night
        2, 3 -> R.drawable.ic_weather_cloudy
        45, 48 -> R.drawable.ic_weather_fog
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> R.drawable.ic_weather_rain
        71, 73, 75, 77, 85, 86 -> R.drawable.ic_weather_snow
        95, 96, 99 -> R.drawable.ic_weather_thunderstorm
        else -> if (isDay) R.drawable.ic_weather_clear_day else R.drawable.ic_weather_clear_night
    }

    fun conditionRes(code: Int): Int = when (code) {
        0 -> R.string.weather_cond_clear
        1 -> R.string.weather_cond_mainly_clear
        2 -> R.string.weather_cond_partly_cloudy
        3 -> R.string.weather_cond_overcast
        45, 48 -> R.string.weather_cond_fog
        51, 53, 55 -> R.string.weather_cond_drizzle
        56, 57 -> R.string.weather_cond_freezing_drizzle
        61, 63, 65 -> R.string.weather_cond_rain
        66, 67 -> R.string.weather_cond_freezing_rain
        71, 73, 75, 77 -> R.string.weather_cond_snow
        80, 81, 82 -> R.string.weather_cond_showers
        85, 86 -> R.string.weather_cond_snow_showers
        95, 96, 99 -> R.string.weather_cond_thunderstorm
        else -> R.string.weather_cond_clear
    }
}
