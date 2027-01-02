package app.pixelhome.settings

import android.app.AlertDialog
import android.os.Handler
import android.os.Looper
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.preference.ListPreference
import androidx.preference.Preference
import app.pixelhome.settings.common.AbstractSettingsFragment
import app.pixelhome.widget.CustomSeekBarPreference
import app.pixelhome.widget.smartspace.glance.OpenMeteoWeatherProvider
import app.pixelhome.widget.weather.WeatherRepository
import com.android.launcher3.R
import com.android.launcher3.util.DisplayController
import com.android.launcher3.util.Executors

/** Settings of the Weather widget, opened from the widget's configure action. */
class SettingsWeatherFragment : AbstractSettingsFragment() {

    companion object {
        const val LAYOUT = "pref_weather_layout"
        const val CITY = "pref_weather_city"
        const val UNIT = "pref_weather_unit"
        const val REFRESH = "pref_weather_refresh"
    }

    private var cityPref: Preference? = null
    private var unitPref: Preference? = null

    override fun getPreferenceScreenResId() = R.xml.pixelhome_prefs_weather

    override fun getPreferenceTitle(): Int = R.string.weather_widget_label

    override fun initPreference(preference: Preference, info: DisplayController.Info): Boolean {
        val ctx = preference.context
        WeatherRepository.seedFromGlanceIfEmpty(ctx)
        when (preference.key) {
            LAYOUT -> (preference as ListPreference).apply {
                value = WeatherRepository.getLayout(ctx)
                setOnPreferenceChangeListener { _, newValue ->
                    val layout = (newValue as? String) ?: WeatherRepository.LAYOUT_COMPACT
                    WeatherRepository.setLayout(ctx, layout)
                    true
                }
            }

            CITY -> {
                cityPref = preference
                updateCitySummary()
                preference.setOnPreferenceClickListener {
                    showCitySearchDialog()
                    true
                }
            }

            UNIT -> {
                unitPref = preference
                updateUnitSummary()
                preference.setOnPreferenceClickListener {
                    showUnitPickerDialog()
                    true
                }
            }

            REFRESH -> (preference as CustomSeekBarPreference).apply {
                setDefaultValue(WeatherRepository.DEFAULT_REFRESH_MINUTES)
                value = WeatherRepository.getRefreshMinutes(ctx)
                setOnPreferenceChangeListener { _, newValue ->
                    val mins = (newValue as? Int) ?: WeatherRepository.DEFAULT_REFRESH_MINUTES
                    WeatherRepository.setRefreshMinutes(ctx, mins)
                    true
                }
            }
        }
        return true
    }

    private fun updateCitySummary() {
        val city = WeatherRepository.getCity(requireContext())
        cityPref?.summary = city.ifBlank { getString(R.string.pref_glance_weather_city_not_set) }
    }

    private fun updateUnitSummary() {
        val unit = WeatherRepository.getUnit(requireContext())
        unitPref?.summary = getString(
            if (unit == WeatherRepository.UNIT_FAHRENHEIT) R.string.pref_glance_weather_unit_fahrenheit
            else R.string.pref_glance_weather_unit_celsius
        )
    }

    private fun showUnitPickerDialog() {
        val ctx = requireContext()
        val items = arrayOf(
            getString(R.string.pref_glance_weather_unit_celsius),
            getString(R.string.pref_glance_weather_unit_fahrenheit),
        )
        val current = if (WeatherRepository.getUnit(ctx) == WeatherRepository.UNIT_FAHRENHEIT) 1 else 0
        AlertDialog.Builder(ctx)
            .setTitle(R.string.pref_glance_weather_unit_title)
            .setSingleChoiceItems(items, current) { dialog, which ->
                val unit = if (which == 1) WeatherRepository.UNIT_FAHRENHEIT else WeatherRepository.UNIT_CELSIUS
                WeatherRepository.setUnit(ctx, unit)
                updateUnitSummary()
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showCitySearchDialog() {
        val ctx = requireContext()
        val input = EditText(ctx).apply {
            hint = getString(R.string.pref_glance_weather_city_hint)
            setText(WeatherRepository.getCity(ctx))
            setSingleLine(true)
        }
        val container = FrameLayout(ctx).apply {
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
        }
        AlertDialog.Builder(ctx)
            .setTitle(R.string.pref_glance_weather_city_title)
            .setView(container)
            .setPositiveButton(android.R.string.search_go) { _, _ ->
                val query = input.text.toString().trim()
                if (query.isEmpty()) return@setPositiveButton
                Toast.makeText(ctx, R.string.pref_glance_weather_city_searching, Toast.LENGTH_SHORT).show()
                Executors.THREAD_POOL_EXECUTOR.execute {
                    val results = runCatching { OpenMeteoWeatherProvider.searchCity(query) }.getOrDefault(emptyList())
                    Handler(Looper.getMainLooper()).post {
                        if (!isAdded) return@post
                        if (results.isEmpty()) {
                            Toast.makeText(ctx, R.string.pref_glance_weather_city_not_found, Toast.LENGTH_SHORT).show()
                            return@post
                        }
                        if (results.size == 1) {
                            saveSelectedCity(results[0])
                        } else {
                            val labels = results.map { it.displayName }.toTypedArray()
                            AlertDialog.Builder(ctx)
                                .setTitle(R.string.pref_glance_weather_city_title)
                                .setItems(labels) { _, which -> saveSelectedCity(results[which]) }
                                .setNegativeButton(android.R.string.cancel, null)
                                .show()
                        }
                    }
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun saveSelectedCity(city: OpenMeteoWeatherProvider.CityResult) {
        WeatherRepository.setCity(requireContext(), city.displayName, city.latitude, city.longitude)
        updateCitySummary()
    }

    override fun onResume() {
        super.onResume()
        updateCitySummary()
        updateUnitSummary()
    }
}
