package app.pixelhome.widget.weather

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import app.pixelhome.settings.SettingsWeatherFragment
import com.android.launcher3.R
import com.android.launcher3.settings.SettingsActivity
import com.android.launcher3.widget.LauncherAppWidgetProviderInfo
import com.android.systemui.plugins.CustomWidgetPlugin

class PixelHomeWeatherWidgetPlugin(private val context: Context) : CustomWidgetPlugin {

    override fun onViewCreated(parent: AppWidgetHostView) {
        parent.removeAllViews()
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.pixelhome_weather_widget, parent, false)
        parent.addView(view)
    }

    override fun useLivePreview(): Boolean = true

    override fun createPreviewView(context: Context): View {
        val view = LayoutInflater.from(context)
            .inflate(R.layout.pixelhome_weather_widget, null, false)
        if (view is PixelHomeWeatherView) {
            view.bindPreview()
        }
        return view
    }

    override fun updateWidgetInfo(info: AppWidgetProviderInfo, context: Context) {
        info.label = context.getString(R.string.weather_widget_label)
        if (info is LauncherAppWidgetProviderInfo) {
            info.forceResizableX = true
            info.forceResizableY = true
            info.spanX = 4
            info.spanY = 1
            info.minSpanX = 2
            info.minSpanY = 1
        }
        info.minResizeWidth = 140
        info.minResizeHeight = 64
        info.minWidth = 250
        info.minHeight = 64
        info.resizeMode =
            AppWidgetProviderInfo.RESIZE_HORIZONTAL or AppWidgetProviderInfo.RESIZE_VERTICAL
        info.icon = R.drawable.ic_weather_clear_day
    }

    override fun getConfigureIntent(context: Context): Intent =
        Intent(context, SettingsActivity::class.java)
            .putExtra(SettingsActivity.EXTRA_FRAGMENT, SettingsWeatherFragment::class.java.name)
}
