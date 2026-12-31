package app.pixelhome.settings.prefs

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.annotation.StringRes
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.R

enum class LabelColor(@StringRes val title: Int) {
    WHITE(R.string.label_color_white),
    BLACK(R.string.label_color_black),
    CUSTOM(R.string.label_color_custom),
}

object LabelColors {
    fun resolve(mode: LabelColor, custom: Int): Int = when (mode) {
        LabelColor.WHITE -> Color.WHITE
        LabelColor.BLACK -> Color.BLACK
        LabelColor.CUSTOM -> custom
    }

    @JvmStatic
    fun color(context: Context): Int {
        val prefs = LauncherPrefs.get(context)
        return resolve(prefs.get(LauncherPrefs.LABEL_COLOR), prefs.get(LauncherPrefs.LABEL_COLOR_CUSTOM))
    }

    @JvmStatic
    fun clockColor(context: Context): Int {
        val prefs = LauncherPrefs.get(context)
        return resolve(prefs.get(LauncherPrefs.CLOCK_COLOR), prefs.get(LauncherPrefs.CLOCK_COLOR_CUSTOM))
    }

    @JvmStatic
    fun apply(view: TextView) {
        view.setTextColor(color(view.context))
    }

    fun showPicker(context: Context, initial: Int, onPicked: (Int) -> Unit) {
        var r = Color.red(initial)
        var g = Color.green(initial)
        var b = Color.blue(initial)
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val preview = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48))
            setBackgroundColor(Color.rgb(r, g, b))
        }

        fun channel(label: String, value: Int, onChange: (Int) -> Unit): LinearLayout {
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val name = TextView(context).apply {
                text = label
                layoutParams = LinearLayout.LayoutParams(dp(28), LinearLayout.LayoutParams.WRAP_CONTENT)
            }
            val bar = SeekBar(context).apply {
                max = 255
                progress = value
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                        onChange(progress)
                        preview.setBackgroundColor(Color.rgb(r, g, b))
                    }
                    override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                    override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
                })
            }
            row.addView(name)
            row.addView(bar)
            return row
        }

        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(24)
            setPadding(pad, dp(8), pad, 0)
            addView(preview)
            addView(channel("R", r) { r = it })
            addView(channel("G", g) { g = it })
            addView(channel("B", b) { b = it })
        }

        AlertDialog.Builder(context)
            .setTitle(R.string.pref_label_color_picker_title)
            .setView(column)
            .setPositiveButton(android.R.string.ok) { _, _ -> onPicked(Color.rgb(r, g, b)) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
