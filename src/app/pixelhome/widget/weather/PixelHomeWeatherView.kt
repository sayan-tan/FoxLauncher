package app.pixelhome.widget.weather

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import app.pixelhome.settings.SettingsWeatherFragment
import app.pixelhome.settings.prefs.LabelColors
import app.pixelhome.theme.FontOverride
import com.android.launcher3.LauncherFiles
import com.android.launcher3.LauncherPrefChangeListener
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.R
import com.android.launcher3.settings.SettingsActivity
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

class PixelHomeWeatherView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private lateinit var emptyView: TextView
    private lateinit var compactGroup: View
    private lateinit var editorialGroup: View
    private lateinit var forecastGroup: View

    // Compact
    private lateinit var compactIconContainer: View
    private lateinit var compactIcon: ImageView
    private lateinit var compactTemp: TextView
    private lateinit var compactCondition: TextView
    private lateinit var compactCity: TextView

    // Editorial
    private lateinit var editorialCity: TextView
    private lateinit var editorialIcon: ImageView
    private lateinit var editorialTemp: TextView
    private lateinit var editorialCondition: TextView
    private lateinit var editorialHiLo: TextView

    // Forecast
    private lateinit var forecastIcon: ImageView
    private lateinit var forecastCity: TextView
    private lateinit var forecastTemp: TextView
    private lateinit var forecastHiLo: TextView
    private lateinit var forecastRows: List<Triple<TextView, ImageView, TextView>>

    private var isPreview = false
    private var isLoading = false

    private val weatherPrefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (isPreview) return@OnSharedPreferenceChangeListener
        when (key) {
            WeatherRepository.KEY_LAYOUT -> renderCurrentState()
            WeatherRepository.KEY_CITY,
            WeatherRepository.KEY_LAT,
            WeatherRepository.KEY_LON,
            WeatherRepository.KEY_UNIT -> {
                renderCurrentState()
                refreshWeather(force = true)
            }
        }
    }

    private val launcherPrefListener = LauncherPrefChangeListener { _ ->
        applyClockColor()
    }

    private val fontPrefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == FontOverride.PREF_KEY) {
            applyFontRecursive(this)
        }
    }

    override fun onFinishInflate() {
        super.onFinishInflate()
        emptyView = findViewById(R.id.pixelhome_weather_empty)
        compactGroup = findViewById(R.id.pixelhome_weather_compact)
        editorialGroup = findViewById(R.id.pixelhome_weather_editorial)
        forecastGroup = findViewById(R.id.pixelhome_weather_forecast)

        compactIconContainer = findViewById(R.id.weather_compact_icon_bg)
        compactIcon = findViewById(R.id.weather_compact_icon)
        compactTemp = findViewById(R.id.weather_compact_temp)
        compactCondition = findViewById(R.id.weather_compact_condition)
        compactCity = findViewById(R.id.weather_compact_city)

        editorialCity = findViewById(R.id.weather_editorial_city)
        editorialIcon = findViewById(R.id.weather_editorial_icon)
        editorialTemp = findViewById(R.id.weather_editorial_temp)
        editorialCondition = findViewById(R.id.weather_editorial_condition)
        editorialHiLo = findViewById(R.id.weather_editorial_hilo)

        forecastIcon = findViewById(R.id.weather_forecast_icon)
        forecastCity = findViewById(R.id.weather_forecast_city)
        forecastTemp = findViewById(R.id.weather_forecast_temp)
        forecastHiLo = findViewById(R.id.weather_forecast_hilo)
        forecastRows = listOf(
            Triple(
                findViewById(R.id.weather_forecast_day0_name),
                findViewById(R.id.weather_forecast_day0_icon),
                findViewById(R.id.weather_forecast_day0_temps),
            ),
            Triple(
                findViewById(R.id.weather_forecast_day1_name),
                findViewById(R.id.weather_forecast_day1_icon),
                findViewById(R.id.weather_forecast_day1_temps),
            ),
            Triple(
                findViewById(R.id.weather_forecast_day2_name),
                findViewById(R.id.weather_forecast_day2_icon),
                findViewById(R.id.weather_forecast_day2_temps),
            ),
        )

        applyFontRecursive(this)
        applyClockColor()

        setOnClickListener {
            if (isPreview || isLoading) return@setOnClickListener
            if (!WeatherRepository.hasCity(context)) {
                openSettings()
            } else {
                refreshWeather(force = true)
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (isPreview) return
        WeatherRepository.seedFromGlanceIfEmpty(context)
        WeatherRepository.registerListener(context, weatherPrefListener)
        LauncherPrefs.get(context).addListener(
            launcherPrefListener,
            LauncherPrefs.CLOCK_COLOR,
            LauncherPrefs.CLOCK_COLOR_CUSTOM,
        )
        context.getSharedPreferences(LauncherFiles.SHARED_PREFERENCES_KEY, Context.MODE_PRIVATE)
            .registerOnSharedPreferenceChangeListener(fontPrefListener)

        applyFontRecursive(this)
        applyClockColor()
        renderCurrentState()
        if (WeatherRepository.hasCity(context) && WeatherRepository.isStale(context)) {
            refreshWeather(force = false)
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        if (isPreview) return
        WeatherRepository.unregisterListener(context, weatherPrefListener)
        LauncherPrefs.get(context).removeListener(
            launcherPrefListener,
            LauncherPrefs.CLOCK_COLOR,
            LauncherPrefs.CLOCK_COLOR_CUSTOM,
        )
        context.getSharedPreferences(LauncherFiles.SHARED_PREFERENCES_KEY, Context.MODE_PRIVATE)
            .unregisterOnSharedPreferenceChangeListener(fontPrefListener)
    }

    fun bindPreview() {
        isPreview = true
        isClickable = false
        val today = LocalDate.now()
        val sample = WeatherSnapshot(
            city = "Bengaluru",
            temp = 27,
            weatherCode = 2,
            isDay = true,
            daily = listOf(
                WeatherDay(today.toString(), 2, 31, 20),
                WeatherDay(today.plusDays(1).toString(), 61, 29, 19),
                WeatherDay(today.plusDays(2).toString(), 0, 32, 21),
            ),
        )
        bindSnapshot(sample, WeatherRepository.LAYOUT_COMPACT)
    }

    private fun renderCurrentState() {
        if (!WeatherRepository.hasCity(context)) {
            emptyView.visibility = View.VISIBLE
            compactGroup.visibility = View.GONE
            editorialGroup.visibility = View.GONE
            forecastGroup.visibility = View.GONE
            contentDescription = context.getString(R.string.weather_widget_empty_city)
            return
        }
        val cached = WeatherRepository.getCached(context)
        if (cached != null) {
            bindSnapshot(cached, WeatherRepository.getLayout(context))
        } else {
            emptyView.visibility = View.GONE
            compactGroup.visibility = View.GONE
            editorialGroup.visibility = View.GONE
            forecastGroup.visibility = View.GONE
        }
    }

    private fun bindSnapshot(snapshot: WeatherSnapshot, layout: String) {
        emptyView.visibility = View.GONE
        compactGroup.visibility = if (layout == WeatherRepository.LAYOUT_COMPACT) View.VISIBLE else View.GONE
        editorialGroup.visibility = if (layout == WeatherRepository.LAYOUT_EDITORIAL) View.VISIBLE else View.GONE
        forecastGroup.visibility = if (layout == WeatherRepository.LAYOUT_FORECAST) View.VISIBLE else View.GONE

        val shortCity = snapshot.city.substringBefore(',').trim().ifEmpty { snapshot.city }
        val tempStr = "${snapshot.temp}\u00B0"
        val condStr = context.getString(WeatherRepository.conditionRes(snapshot.weatherCode))
        val iconRes = WeatherRepository.iconRes(snapshot.weatherCode, snapshot.isDay)
        val today = snapshot.daily.firstOrNull()
        val hiLoStr = if (today != null) {
            context.getString(R.string.weather_widget_hilo_format, today.tempMax, today.tempMin)
        } else {
            ""
        }

        // Compact
        compactIcon.setImageResource(iconRes)
        compactTemp.text = tempStr
        compactCondition.text = condStr
        compactCity.text = shortCity

        // Editorial
        editorialCity.text = shortCity
        editorialIcon.setImageResource(iconRes)
        editorialTemp.text = tempStr
        editorialCondition.text = condStr
        editorialHiLo.text = hiLoStr
        editorialHiLo.visibility = if (hiLoStr.isNotEmpty()) View.VISIBLE else View.GONE

        // Forecast
        forecastIcon.setImageResource(iconRes)
        forecastCity.text = shortCity
        forecastTemp.text = tempStr
        forecastHiLo.text = hiLoStr
        forecastHiLo.visibility = if (hiLoStr.isNotEmpty()) View.VISIBLE else View.GONE
        forecastRows.forEachIndexed { index, (dayView, dayIcon, dayTemps) ->
            val d = snapshot.daily.getOrNull(index)
            val rowParent = dayView.parent as? View
            if (d != null) {
                rowParent?.visibility = View.VISIBLE
                dayView.text = formatWeekday(d.date)
                dayIcon.setImageResource(WeatherRepository.iconRes(d.weatherCode, isDay = true))
                dayTemps.text = "${d.tempMax}\u00B0 / ${d.tempMin}\u00B0"
            } else {
                rowParent?.visibility = View.GONE
            }
        }

        contentDescription = "$shortCity, $tempStr, $condStr"
    }

    private fun formatWeekday(isoDate: String): String = runCatching {
        LocalDate.parse(isoDate).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
    }.getOrDefault(isoDate)

    private fun applyClockColor() {
        val color = LabelColors.clockColor(context)
        val tint = ColorStateList.valueOf(color)
        applyColorRecursive(this, color, tint)
        val bg = compactIconContainer.background?.mutate()
        if (bg is GradientDrawable) {
            val strokePx = (1.5f * resources.displayMetrics.density).toInt().coerceAtLeast(1)
            bg.setStroke(strokePx, color)
            compactIconContainer.background = bg
        }
    }

    private fun applyColorRecursive(view: View, color: Int, tint: ColorStateList) {
        when (view) {
            is TextView -> view.setTextColor(color)
            is ImageView -> view.imageTintList = tint
            is ViewGroup -> {
                for (i in 0 until view.childCount) {
                    applyColorRecursive(view.getChildAt(i), color, tint)
                }
            }
        }
    }

    private fun applyFontRecursive(view: View) {
        when (view) {
            is TextView -> FontOverride.applyTypeface(view)
            is ViewGroup -> {
                for (i in 0 until view.childCount) {
                    applyFontRecursive(view.getChildAt(i))
                }
            }
        }
    }

    private fun openSettings() {
        context.startActivity(
            Intent(context, SettingsActivity::class.java)
                .putExtra(SettingsActivity.EXTRA_FRAGMENT, SettingsWeatherFragment::class.java.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun refreshWeather(force: Boolean) {
        if (!WeatherRepository.hasCity(context)) return
        isLoading = true
        alpha = 0.6f
        WeatherRepository.fetch(context, force) { snapshot ->
            isLoading = false
            alpha = 1f
            if (isAttachedToWindow && snapshot != null) {
                bindSnapshot(snapshot, WeatherRepository.getLayout(context))
            }
        }
    }
}
