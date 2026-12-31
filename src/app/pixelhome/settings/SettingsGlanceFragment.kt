package app.pixelhome.settings

import android.app.AlertDialog
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import androidx.preference.Preference
import androidx.preference.TwoStatePreference
import app.pixelhome.settings.common.AbstractSettingsFragment
import app.pixelhome.widget.CustomSeekBarPreference
import app.pixelhome.widget.radio.RadioGroupPreference
import app.pixelhome.widget.smartspace.GlanceProvider
import app.pixelhome.widget.smartspace.glance.NowPlayingProvider
import app.pixelhome.widget.smartspace.glance.OpenMeteoWeatherProvider
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.R
import com.android.launcher3.util.DisplayController
import com.android.launcher3.util.Executors
import com.android.settingslib.widget.SegmentedButtonPreference

/**
 * Settings of the At a Glance widget, opened from the widget itself.
 */
class SettingsGlanceFragment : AbstractSettingsFragment() {

    companion object {
        const val PROVIDER = "pref_glance_provider"
        const val GOOGLE = "pref_glance_google"
        const val ALERTS = "pref_glance_alerts"
        const val BATTERY = "pref_glance_battery"
        const val TORCH = "pref_glance_torch"
        const val MEDIA = "pref_glance_media"
        const val ALPHA = "pref_glance_alpha"
        const val THEME = "pref_glance_theme"
        const val WEATHER = "pref_glance_weather"
        const val WEATHER_CITY = "pref_glance_weather_city"
        const val WEATHER_LAT = "pref_glance_weather_lat"
        const val WEATHER_LON = "pref_glance_weather_lon"
        const val WEATHER_UNIT = "pref_glance_weather_unit"
        const val WEATHER_REFRESH = "pref_glance_weather_refresh"
        const val UNIT_CELSIUS = 0
        const val UNIT_FAHRENHEIT = 1
        /** Fragment argument: show only what the cards show (the settings tagged with a "content" extra), not how they look */
        const val CONTENT_ONLY = "content_only"
        /** Theme values, the same order as the UI theme in General: default (the launcher's), light, dark */
        const val THEME_DEFAULT = 0
        const val THEME_LIGHT = 1
    }

    override fun getPreferenceScreenResId() = R.xml.pixelhome_prefs_glance

    override fun getPreferenceTitle(): Int? = R.string.glance_widget_label

    // Untagged ones (the spacer...) hidden too in content-only mode
    override fun initAnonymousPreference(preference: Preference, info: DisplayController.Info) =
        arguments?.getBoolean(CONTENT_ONLY) != true && ownsPreference(preference)

    // All but the provider, shown only for the launcher's own widget: another provider's is shown as is
    private val launcherPrefs = mutableListOf<Preference>()

    private fun ownsPreference(preference: Preference): Boolean {
        launcherPrefs += preference
        preference.isVisible = LauncherPrefs.GLANCE_PROVIDER.get(requireContext()) == GlanceProvider.LAUNCHER
        return true
    }

    override fun initPreference(preference: Preference, info: DisplayController.Info): Boolean {
        val contentOnly = arguments?.getBoolean(CONTENT_ONLY) == true
        if (contentOnly && !preference.extras.containsKey("content")) return false
        if (preference.key == PROVIDER) {
            (preference as RadioGroupPreference).asEnum(GlanceProvider::class.java).apply {
                setDefaultValue(LauncherPrefs.GLANCE_PROVIDER.defaultValue)
                setTextProvider { c, provider -> provider.getLabel(c) }
                setEnabledProvider { c, provider -> provider.isAvailable(c) }
                // The provider's own settings, on the cog on its right
                setExtraActionProvider { c, provider ->
                    provider.openSettings?.takeIf { provider.isAvailable(c) }?.let { open -> View.OnClickListener { open(requireActivity()) } }
                }
                setOnSelected { provider -> launcherPrefs.forEach { it.isVisible = provider == GlanceProvider.LAUNCHER } }
            }
            return true
        }
        if (!contentOnly) ownsPreference(preference)
        if (preference.key == THEME) (preference as SegmentedButtonPreference).apply {
            // Same buttons as the UI theme in General
            setUpButton(0, getString(R.string.pref_subcategory_day_night), R.drawable.ic_pref_ui_mode_system)
            setUpButton(1, getString(R.string.pref_label_ui_mode_day), R.drawable.ic_pref_ui_mode_day)
            setUpButton(2, getString(R.string.pref_label_ui_mode_night), R.drawable.ic_pref_ui_mode_night)
            for (i in 0..2) setButtonVisibility(i, true)
            setCheckedIndex(LauncherPrefs.GLANCE_THEME.get(context))
            setOnButtonClickListener { _, _, _ -> LauncherPrefs.get(context).put(LauncherPrefs.GLANCE_THEME, getCheckedIndex()) }
        }
        if (preference.key == ALPHA) {
            (preference as CustomSeekBarPreference).setDefaultValue(LauncherPrefs.GLANCE_ALPHA.defaultValue)
        }
        if (preference.key == WEATHER_CITY) {
            weatherCityPref = preference
            updateWeatherCitySummary()
            preference.setOnPreferenceClickListener {
                showCitySearchDialog()
                true
            }
        }
        if (preference.key == WEATHER_UNIT) {
            weatherUnitPref = preference
            updateWeatherUnitSummary()
            preference.setOnPreferenceClickListener {
                showUnitPickerDialog()
                true
            }
        }
        if (preference.key == WEATHER_REFRESH) {
            (preference as CustomSeekBarPreference).setDefaultValue(LauncherPrefs.GLANCE_WEATHER_REFRESH_MINUTES.defaultValue)
        }
        if (preference.key == MEDIA) {
            // Saved on its own, but shown off until notification access is granted: turning it on
            // without access sends the user to notification dots, highlighted
            mediaPref = preference as TwoStatePreference
            preference.setOnPreferenceChangeListener { _, enabled ->
                val context = requireContext()
                LauncherPrefs.get(context).put(LauncherPrefs.GLANCE_MEDIA, enabled as Boolean)
                if (enabled && !NowPlayingProvider.hasNotificationAccess(context)) {
                    startActivity(NowPlayingProvider.notificationDotsSettingsIntent(context))
                    false
                } else {
                    true
                }
            }
        }
        return true
    }

    private var mediaPref: TwoStatePreference? = null
    private var weatherCityPref: Preference? = null
    private var weatherUnitPref: Preference? = null

    private fun updateWeatherCitySummary() {
        val city = LauncherPrefs.GLANCE_WEATHER_CITY.get(requireContext())
        weatherCityPref?.summary = city.ifBlank { getString(R.string.pref_glance_weather_city_not_set) }
    }

    private fun updateWeatherUnitSummary() {
        val unit = LauncherPrefs.GLANCE_WEATHER_UNIT.get(requireContext())
        weatherUnitPref?.summary = getString(
            if (unit == UNIT_FAHRENHEIT) R.string.pref_glance_weather_unit_fahrenheit
            else R.string.pref_glance_weather_unit_celsius
        )
    }

    private fun showUnitPickerDialog() {
        val ctx = requireContext()
        val items = arrayOf(
            getString(R.string.pref_glance_weather_unit_celsius),
            getString(R.string.pref_glance_weather_unit_fahrenheit),
        )
        val current = LauncherPrefs.GLANCE_WEATHER_UNIT.get(ctx)
        AlertDialog.Builder(ctx)
            .setTitle(R.string.pref_glance_weather_unit_title)
            .setSingleChoiceItems(items, current) { dialog, which ->
                LauncherPrefs.get(ctx).put(LauncherPrefs.GLANCE_WEATHER_UNIT, which)
                updateWeatherUnitSummary()
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showCitySearchDialog() {
        val ctx = requireContext()
        val input = EditText(ctx).apply {
            hint = getString(R.string.pref_glance_weather_city_hint)
            setText(LauncherPrefs.GLANCE_WEATHER_CITY.get(ctx))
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
        val prefs = LauncherPrefs.get(requireContext())
        prefs.put(LauncherPrefs.GLANCE_WEATHER_CITY, city.displayName)
        prefs.put(LauncherPrefs.GLANCE_WEATHER_LAT, city.latitude.toString())
        prefs.put(LauncherPrefs.GLANCE_WEATHER_LON, city.longitude.toString())
        updateWeatherCitySummary()
    }

    override fun onResume() {
        super.onResume()
        val context = requireContext()
        val hasAccess = NowPlayingProvider.hasNotificationAccess(context)
        mediaPref?.isChecked = LauncherPrefs.GLANCE_MEDIA.get(context) && hasAccess
        mediaPref?.summary = if (hasAccess) null else getString(R.string.title_missing_notification_access)
        updateWeatherCitySummary()
        updateWeatherUnitSummary()
    }
}
