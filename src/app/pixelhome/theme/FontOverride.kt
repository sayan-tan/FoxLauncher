package app.pixelhome.theme

import android.app.Activity
import android.content.Context
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.style.MetricAffectingSpan
import android.widget.TextView
import androidx.annotation.FontRes
import androidx.annotation.StyleRes
import androidx.core.content.res.ResourcesCompat
import com.android.launcher3.LauncherFiles
import com.android.launcher3.R
import java.util.concurrent.ConcurrentHashMap

object FontOverride {

    const val PREF_KEY = "pref_launcher_font"

    enum class LauncherFont(
        val key: String,
        val displayName: String,
        @FontRes val fontResId: Int,
        @StyleRes val styleResId: Int,
    ) {
        SYSTEM("system", "", 0, 0),
        GOOGLE_SANS_FLEX(
            "google_sans_flex",
            "Google Sans Flex",
            R.font.pixelhome_font_google_sans_flex,
            R.style.FontOverlay_GoogleSansFlex,
        ),
        INTER(
            "inter",
            "Inter",
            R.font.pixelhome_font_inter,
            R.style.FontOverlay_Inter,
        ),
        PLUS_JAKARTA_SANS(
            "plus_jakarta_sans",
            "Plus Jakarta Sans",
            R.font.pixelhome_font_plus_jakarta_sans,
            R.style.FontOverlay_PlusJakartaSans,
        ),
        DM_SANS(
            "dm_sans",
            "DM Sans",
            R.font.pixelhome_font_dm_sans,
            R.style.FontOverlay_DmSans,
        ),
        MANROPE(
            "manrope",
            "Manrope",
            R.font.pixelhome_font_manrope,
            R.style.FontOverlay_Manrope,
        ),
        SPACE_GROTESK(
            "space_grotesk",
            "Space Grotesk",
            R.font.pixelhome_font_space_grotesk,
            R.style.FontOverlay_SpaceGrotesk,
        ),
        BRICOLAGE_GROTESQUE(
            "bricolage_grotesque",
            "Bricolage Grotesque",
            R.font.pixelhome_font_bricolage_grotesque,
            R.style.FontOverlay_BricolageGrotesque,
        ),
        SPACE_MONO(
            "space_mono",
            "Space Mono",
            R.font.pixelhome_font_space_mono,
            R.style.FontOverlay_SpaceMono,
        ),
        NUNITO(
            "nunito",
            "Nunito",
            R.font.pixelhome_font_nunito,
            R.style.FontOverlay_Nunito,
        ),
        JETBRAINS_MONO(
            "jetbrains_mono",
            "JetBrains Mono",
            R.font.pixelhome_font_jetbrains_mono,
            R.style.FontOverlay_JetBrainsMono,
        );

        fun label(context: Context): String =
            if (this == SYSTEM) context.getString(R.string.pref_font_system_default) else displayName

        companion object {
            fun fromKey(key: String?): LauncherFont =
                entries.firstOrNull { it.key == key } ?: SYSTEM
        }
    }

    private val typefaceCache = ConcurrentHashMap<Int, Typeface>()

    @JvmStatic
    fun getSelectedFont(context: Context): LauncherFont {
        val prefs = context.getSharedPreferences(
            LauncherFiles.SHARED_PREFERENCES_KEY, Context.MODE_PRIVATE
        )
        return LauncherFont.fromKey(prefs.getString(PREF_KEY, LauncherFont.SYSTEM.key))
    }

    @JvmStatic
    @JvmOverloads
    fun getTypeface(
        context: Context,
        font: LauncherFont = getSelectedFont(context),
    ): Typeface? {
        if (font.fontResId == 0) return null
        return typefaceCache.computeIfAbsent(font.fontResId) { resId ->
            ResourcesCompat.getFont(context, resId) ?: Typeface.DEFAULT
        }
    }

    @JvmStatic
    fun applyFontOverlay(activity: Activity): String {
        val font = getSelectedFont(activity)
        if (font.styleResId != 0) {
            activity.theme.applyStyle(font.styleResId, true)
        }
        return font.key
    }

    @JvmStatic
    fun isFontStale(context: Context, appliedKey: String?): Boolean =
        appliedKey != null && appliedKey != getSelectedFont(context).key

    @JvmStatic
    fun applyTypeface(textView: TextView) {
        val tf = getTypeface(textView.context) ?: return
        val style = textView.typeface?.style ?: Typeface.NORMAL
        textView.typeface = if (style != Typeface.NORMAL) Typeface.create(tf, style) else tf
    }

    fun styledLabel(context: Context, font: LauncherFont): CharSequence {
        val text = font.label(context)
        val tf = getTypeface(context, font) ?: return text
        return SpannableString(text).apply {
            setSpan(CustomTypefaceSpan(tf), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private class CustomTypefaceSpan(private val typeface: Typeface) : MetricAffectingSpan() {
        override fun updateDrawState(ds: TextPaint) {
            ds.typeface = typeface
        }

        override fun updateMeasureState(paint: TextPaint) {
            paint.typeface = typeface
        }
    }
}
