package app.pixelhome.settings

import android.content.Intent
import android.view.View
import androidx.core.os.bundleOf
import androidx.preference.Preference
import app.pixelhome.settings.common.AbstractSettingsFragment
import app.pixelhome.settings.prefs.LabelColor
import app.pixelhome.settings.prefs.LabelColors
import app.pixelhome.widget.SettingsSwitchPreference
import app.pixelhome.widget.radio.RadioGroupPreference
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.R
import com.android.launcher3.settings.SettingsActivity
import com.android.launcher3.util.DisplayController
import com.android.settingslib.widget.SegmentedButtonPreference

/** Settings of the Clock widget, opened from the widget itself. */
class SettingsClockFragment : AbstractSettingsFragment() {

    companion object {
        /** 0: start (default), 1: center, 2: end */
        const val ALIGNMENT = "pref_clock_alignment"
        const val OPEN_APP = "pref_clock_open_app"
        const val GLANCE = "pref_clock_glance"
        const val COLOR = "pref_clock_color"
        const val COLOR_CUSTOM = "pref_clock_color_custom"
    }

    override fun getPreferenceScreenResId() = R.xml.pixelhome_prefs_clock

    override fun getPreferenceTitle(): Int? = R.string.smartspace_mode_clock

    override fun initPreference(preference: Preference, info: DisplayController.Info): Boolean {
        if (preference.key == ALIGNMENT) (preference as SegmentedButtonPreference).apply {
            setUpButton(0, "", R.drawable.ic_pref_align_start)
            setUpButton(1, "", R.drawable.ic_pref_align_center)
            setUpButton(2, "", R.drawable.ic_pref_align_end)
            for (i in 0..2) setButtonVisibility(i, true)
            setCheckedIndex(LauncherPrefs.CLOCK_ALIGNMENT.get(context))
            setOnButtonClickListener { _, _, _ -> LauncherPrefs.get(context).put(LauncherPrefs.CLOCK_ALIGNMENT, getCheckedIndex()) }
        }
        if (preference.key == COLOR) (preference as RadioGroupPreference).asEnum(LabelColor::class.java).apply {
            setDefaultValue(LauncherPrefs.CLOCK_COLOR.defaultValue)
            setTextProvider { ctx, mode -> ctx.getString(mode.title) }
            setExtraActionProvider { ctx, mode ->
                if (mode != LabelColor.CUSTOM) null
                else View.OnClickListener {
                    val prefs = LauncherPrefs.get(ctx)
                    LabelColors.showPicker(ctx, prefs.get(LauncherPrefs.CLOCK_COLOR_CUSTOM)) { color ->
                        prefs.put(
                            LauncherPrefs.CLOCK_COLOR_CUSTOM to color,
                            LauncherPrefs.CLOCK_COLOR to LabelColor.CUSTOM,
                        )
                    }
                }
            }
        }
        // Its gear opens the At a Glance settings
        if (preference.key == GLANCE) (preference as SettingsSwitchPreference).onSettingsClick = View.OnClickListener {
            startActivity(Intent(it.context, SettingsActivity::class.java)
                .putExtra(SettingsActivity.EXTRA_FRAGMENT, SettingsGlanceFragment::class.java.name)
                .putExtra(SettingsActivity.EXTRA_FRAGMENT_ARGS, bundleOf(SettingsGlanceFragment.CONTENT_ONLY to true)))
        }
        return true
    }
}
