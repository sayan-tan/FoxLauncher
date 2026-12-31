package app.pixelhome.settings

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.annotation.VisibleForTesting
import androidx.preference.Preference
import app.pixelhome.graphics.WorkspaceBlurUtils
import app.pixelhome.settings.common.AbstractSettingsFragment
import app.pixelhome.settings.hiddenapps.HiddenAppsRepository
import app.pixelhome.theme.ThemeOverride
import app.pixelhome.widget.search.SearchProvider
import com.android.launcher3.BuildConfig
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.R
import com.android.launcher3.graphics.ThemeManager
import com.android.launcher3.util.DisplayController

public final class SettingsRootFragment: AbstractSettingsFragment() {

    companion object {
        @VisibleForTesting
        const val DEVELOPER_OPTIONS_KEY: String = "pref_developer_options"
        const val MATERIAL_YOU_TINT: String = "pref_material_you_tint"
        private const val DEFAULT_LAUNCHER_BANNER_KEY = "pref_default_launcher_banner"
        private const val ROOT_GENERAL_KEY = "pref_root_general"
        private const val ROOT_ICONS_KEY = "pref_root_icons"
        private const val ROOT_HOME_KEY = "pref_root_home"
        private const val ROOT_DRAWER_KEY = "pref_root_drawer"
        private const val ROOT_QSB_KEY = "pref_root_qsb"
    }

    override fun getPreferenceScreenResId() = R.xml.pixelhome_prefs_root

    override fun initPreference(preference: Preference, info: DisplayController.Info): Boolean {
        when (preference.key) {
            DEVELOPER_OPTIONS_KEY -> {
                if (BuildConfig.IS_STUDIO_BUILD) {
                    preference.setOrder(0)
                }
                return mDeveloperOptionsEnabled
            }
            DEFAULT_LAUNCHER_BANNER_KEY -> {
                preference.isSelectable = true
                preference.setOnPreferenceClickListener {
                    requireContext().startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                    true
                }
                return true
            }
            else -> return true
        }
    }

    override fun onResume() {
        super.onResume()
        val ctx = context ?: return
        updateDefaultLauncherBanner(ctx)
        updateDynamicSummaries(ctx)
    }

    private fun updateDefaultLauncherBanner(ctx: Context) {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val defaultPkg = ctx.packageManager
            .resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
        findPreference<Preference>(DEFAULT_LAUNCHER_BANNER_KEY)?.isVisible =
            defaultPkg != ctx.packageName
    }

    private fun updateDynamicSummaries(ctx: Context) {
        val prefs = LauncherPrefs.getPrefs(ctx)
        val launcherPrefs = LauncherPrefs.get(ctx)

        // Theme & Effects
        val themeRes = when (prefs.getInt(SettingsGeneralFragment.LAUNCHER_THEME_DAY_NIGHT, ThemeOverride.defaultTheme)) {
            1 -> R.string.pref_label_ui_mode_day
            2 -> R.string.pref_label_ui_mode_night
            else -> R.string.pref_label_ui_mode_system
        }
        val generalParts = mutableListOf(ctx.getString(themeRes))
        if (WorkspaceBlurUtils.isBlurSupportedSDK && LauncherPrefs.BLUR_PREVIEW.get(ctx)) {
            generalParts.add(ctx.getString(R.string.pref_summary_blur_on))
        }
        findPreference<Preference>(ROOT_GENERAL_KEY)?.summary = generalParts.joinToString(" · ")

        // Icons
        val shape = launcherPrefs.get(ThemeManager.PREF_ICON_SHAPE)
        val iconsParts = mutableListOf(ctx.getString(shape.title))
        if (prefs.getBoolean(ThemeManager.KEY_THEMED_ICONS, false)) {
            iconsParts.add(ctx.getString(R.string.pref_summary_themed_icons_on))
        }
        findPreference<Preference>(ROOT_ICONS_KEY)?.summary = iconsParts.joinToString(" · ")

        // Home screen
        val isTablet = InvariantDeviceProfile.INSTANCE.get(ctx).deviceType == InvariantDeviceProfile.TYPE_TABLET
        val gridW = prefs.getInt(SettingsHomeFragment.GRID_SIZE_WIDTH, LauncherPrefs.defaultGridWidth(isTablet))
        val gridH = prefs.getInt(SettingsHomeFragment.GRID_SIZE_HEIGHT, LauncherPrefs.defaultGridHeight(isTablet))
        val homeParts = mutableListOf(ctx.getString(R.string.pref_summary_grid_format, gridW, gridH))
        if (prefs.getBoolean(SettingsHomeFragment.DOUBLE_TAP_TO_SLEEP, false)) {
            homeParts.add(ctx.getString(R.string.pref_double_tap_to_sleep_title))
        }
        findPreference<Preference>(ROOT_HOME_KEY)?.summary = homeParts.joinToString(" · ")

        // App drawer
        val drawerType = launcherPrefs.get(LauncherPrefs.DRAWER_TYPE)
        val drawerParts = mutableListOf(ctx.getString(drawerType.label))
        val hiddenCount = HiddenAppsRepository.getHiddenComponents(ctx).size
        if (hiddenCount > 0) {
            drawerParts.add(ctx.getString(R.string.pref_summary_hidden_apps_count, hiddenCount))
        }
        findPreference<Preference>(ROOT_DRAWER_KEY)?.summary = drawerParts.joinToString(" · ")

        // Search (QSB)
        val qsbSummary = if (!LauncherPrefs.QSB_SHOW_SEARCH_BAR.get(ctx)) {
            ctx.getString(R.string.pref_summary_qsb_off)
        } else {
            val provider = LauncherPrefs.QSB_SEARCH_PROVIDER.get(ctx)
            if (provider == SearchProvider.APPS_ONLY) ctx.getString(R.string.pref_qsb_provider_apps_only)
            else provider.displayName
        }
        findPreference<Preference>(ROOT_QSB_KEY)?.summary = qsbSummary
    }
}