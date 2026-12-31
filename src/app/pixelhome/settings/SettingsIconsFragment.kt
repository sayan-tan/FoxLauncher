package app.pixelhome.settings

import androidx.preference.Preference
import app.pixelhome.graphics.IconShapeDrawables
import app.pixelhome.settings.common.AbstractSettingsFragment
import app.pixelhome.settings.icons.CustomIconShape
import app.pixelhome.settings.prefs.AdaptiveIcons
import app.pixelhome.util.isResourceHackSupported
import android.view.View
import app.pixelhome.settings.prefs.LabelColor
import app.pixelhome.settings.prefs.LabelColors
import app.pixelhome.settings.prefs.LabelVisibility
import app.pixelhome.widget.radio.RadioGroupPreference
import com.android.launcher3.BuildConfig
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.R
import com.android.launcher3.graphics.ThemeManager
import com.android.launcher3.Utilities
import com.android.launcher3.shapes.ShapesProvider
import com.android.launcher3.util.DisplayController

public final class SettingsIconsFragment: AbstractSettingsFragment() {

    companion object {
        const val NOTIFICATION_DOTS_PREFERENCE_KEY: String = "pref_icon_badging"
        const val ICON_SIZE_KEY: String = "pref_icon_bitmap_size"
        const val ICON_LABEL_SIZE_KEY: String = "pref_icon_label_size"
        const val ICON_SHAPE_KEY: String = "pref_icon_shape"
        const val NOTIFICATION_BADGE_COUNT_KEY: String = "pref_notification_badge_count"
        const val LABEL_VISIBILITY_KEY: String = "pref_label_visibility_mode"
        const val LABEL_COLOR_KEY: String = "pref_label_color"
        const val LABEL_COLOR_CUSTOM_KEY: String = "pref_label_color_custom"
        const val ADAPTIVE_ICONS_KEY: String = "pref_adaptive_icons"
    }

    override fun getPreferenceScreenResId() = R.xml.pixelhome_prefs_icons

    override fun getPreferenceTitle(): Int? = R.string.pref_category_icons_title

    override fun initPreference(preference: Preference, info: DisplayController.Info): Boolean {
        when (preference.key) {
            NOTIFICATION_DOTS_PREFERENCE_KEY -> return BuildConfig.NOTIFICATION_DOTS_ENABLED
            ICON_SHAPE_KEY -> {
                preference as RadioGroupPreference
                preference.asEnum(ShapesProvider.IconShape::class.java).apply {
                    setDefaultValue(ThemeManager.PREF_ICON_SHAPE.defaultValue)
                    setTextProvider { ctx, shape -> ctx.getString(shape.title) }
                    setIconProvider { ctx, shape -> IconShapeDrawables.getShapePreviewDrawable(ctx, shape) }
                    // Custom: the button on its right opens the website's editor
                    setExtraActionProvider { _, shape ->
                        if (shape == ShapesProvider.IconShape.CUSTOM) android.view.View.OnClickListener { CustomIconShape.openEditor(it.context) } else null
                    }
                }
                return true
            }
            LABEL_VISIBILITY_KEY -> {
                preference as RadioGroupPreference
                preference.asEnum(LabelVisibility::class.java).apply {
                    setDefaultValue(LauncherPrefs.LABEL_VISIBILITY.defaultValue)
                    setTextProvider { ctx, mode -> ctx.getString(mode.title) }
                }
                return true
            }
            LABEL_COLOR_KEY -> {
                preference as RadioGroupPreference
                preference.asEnum(LabelColor::class.java).apply {
                    setDefaultValue(LauncherPrefs.LABEL_COLOR.defaultValue)
                    setTextProvider { ctx, mode -> ctx.getString(mode.title) }
                    setExtraActionProvider { ctx, mode ->
                        if (mode != LabelColor.CUSTOM) null
                        else View.OnClickListener {
                            val prefs = LauncherPrefs.get(ctx)
                            LabelColors.showPicker(ctx, prefs.get(LauncherPrefs.LABEL_COLOR_CUSTOM)) { color ->
                                prefs.put(
                                    LauncherPrefs.LABEL_COLOR_CUSTOM to color,
                                    LauncherPrefs.LABEL_COLOR to LabelColor.CUSTOM,
                                )
                            }
                        }
                    }
                }
                return true
            }
            ADAPTIVE_ICONS_KEY -> {
                preference as RadioGroupPreference
                preference.asEnum(AdaptiveIcons::class.java).apply {
                    setDefaultValue(LauncherPrefs.ADAPTIVE_ICONS.defaultValue)
                    setTextProvider { ctx, mode -> ctx.getString(mode.title) }
                    // Greyed out when a platform update moved AssetManager.setConfiguration again
                    setEnabledProvider { _, mode ->
                        mode != AdaptiveIcons.FORCE_LEGACY || isResourceHackSupported()
                    }
                    setOnSelected { _ ->
                        context?.let {
                            app.pixelhome.icons.IconPackProgress.start(it)
                            app.pixelhome.icons.IconReloader.reloadAll(it)
                        }
                    }
                }
                return true
            }
            ThemeManager.KEY_THEMED_ICONS -> return Utilities.ATLEAST_T
            else -> return true
        }
    }
}