package app.pixelhome.widget.smartspace

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.provider.AlarmClock
import android.text.StaticLayout
import android.text.TextPaint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import androidx.core.view.children
import androidx.core.view.isVisible
import app.pixelhome.theme.FontOverride
import app.pixelhome.widget.smartspace.glance.GlanceCard
import app.pixelhome.widget.smartspace.glance.SmartspaceProvider
import com.android.launcher3.LauncherPrefChangeListener
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.R
import com.android.launcher3.Utilities
import java.util.Locale

/**
 * Simple digital clock + date + At a Glance (weather, events, flights, battery, media, torch) widget
 * for the first home screen.
 */
class PixelHomeClockView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private var dateText: TextClock? = null
    private var clockView: TextClock? = null
    private var weatherContainer: View? = null
    private var weatherIcon: ImageView? = null
    private var weatherText: TextView? = null
    private var attached = false
    private var currentLocale: Locale? = null
    private var sidePadding = 0
    private val prefListener = LauncherPrefChangeListener { _ -> applyPrefs() }

    // At a Glance's top card, under the clock
    private var glance: TextView? = null
    private var cards = emptyList<GlanceCard>()
    private val cardsListener: (List<GlanceCard>) -> Unit = { cards = it; showGlance() }
    private var listening = false

    override fun onFinishInflate() {
        super.onFinishInflate()
        clockView = findViewById<TextClock>(R.id.pixelhome_clock)?.also { FontOverride.applyTypeface(it) }
        dateText = findViewById<TextClock>(R.id.pixelhome_clock_date)?.also { FontOverride.applyTypeface(it) }
        weatherContainer = findViewById(R.id.pixelhome_clock_weather)
        weatherIcon = findViewById(R.id.pixelhome_clock_weather_icon)
        weatherText = findViewById<TextView>(R.id.pixelhome_clock_weather_text)?.also { FontOverride.applyTypeface(it) }
        // The glance chip, without its chip: looks like the date
        glance = findViewById<TextView>(R.id.pixelhome_clock_glance)?.apply {
            FontOverride.applyTypeface(this)
            background = null
            setPaddingRelative(0, 0, 0, 0)
            dateText?.let { setShadowLayer(it.shadowRadius, it.shadowDx, it.shadowDy, it.shadowColor); alpha = it.alpha }
        }
        sidePadding = paddingStart
        applyLocaleDateFormat()
        applyPrefs()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!attached) {
            attached = true
            LauncherPrefs.get(context).addListener(prefListener, LauncherPrefs.CLOCK_ALIGNMENT, LauncherPrefs.CLOCK_OPEN_APP, LauncherPrefs.CLOCK_GLANCE, LauncherPrefs.CLOCK_COLOR, LauncherPrefs.CLOCK_COLOR_CUSTOM)
            applyPrefs()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        if (attached) {
            attached = false
            LauncherPrefs.get(context).removeListener(prefListener, LauncherPrefs.CLOCK_ALIGNMENT, LauncherPrefs.CLOCK_OPEN_APP, LauncherPrefs.CLOCK_GLANCE, LauncherPrefs.CLOCK_COLOR, LauncherPrefs.CLOCK_COLOR_CUSTOM)
            setListening(false)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Glance text auto-sized to its line's height only (long text ellipsizes), before measuring to avoid a stale frame
        glance?.let { line ->
            val params = children.map { it.layoutParams as LayoutParams }
            val free = MeasureSpec.getSize(heightMeasureSpec) - paddingTop - paddingBottom - params.sumOf { it.topMargin + it.bottomMargin }
            val height = free * (line.layoutParams as LayoutParams).weight / params.sumOf { it.weight.toDouble() }.toFloat()
            val size = height * REFERENCE_SIZE / line.lineHeightAt(REFERENCE_SIZE)
            if (size > 0 && size != line.textSize) {
                line.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
                showGlance() // Resizes the icon to the text
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    /** This text's line height at [size], with the taller lines of fallback fonts (CJK...) it uses, as TextView lays it out. */
    private fun TextView.lineHeightAt(size: Float): Int {
        val text = text.ifEmpty { "A" }
        val paint = TextPaint(paint).apply { textSize = size }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, Int.MAX_VALUE / 2)
            .setIncludePad(false)
            .apply { if (Utilities.ATLEAST_P) setUseLineSpacingFromFallbacks(true) }
            .build().height
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE || !listening) return
        SmartspaceProvider.get(context).onVisible()
        showGlance() // The next alarm may have changed while away
    }

    private fun setListening(listen: Boolean) {
        if (listen == listening) return
        listening = listen
        val provider = SmartspaceProvider.get(context)
        if (listen) provider.addListener(cardsListener) else provider.removeListener(cardsListener)
    }

    /** Like At a Glance's first chip + weather row, colored like the date. */
    private fun showGlance() {
        val color = dateText?.currentTextColor ?: 0
        glance?.showCard(if (listening) chipCards(context, cards).firstOrNull() else null, color = color)
        val weatherCard = if (listening) cards.firstOrNull { it.isWeather } else null
        weatherContainer?.isVisible = weatherCard != null
        if (weatherCard != null) {
            weatherIcon?.setImageIcon(weatherCard.icon)
            weatherIcon?.imageTintList = ColorStateList.valueOf(color)
            weatherText?.text = weatherCard.title.ifEmpty { weatherCard.subtitle }
            weatherText?.setTextColor(color)
            weatherContainer?.setOnClickListener(weatherCard::launch)
        } else {
            weatherContainer?.setOnClickListener(null)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyLocaleDateFormat()
    }

    /**
     * Sets the date [TextClock]'s pattern using the locale's best weekday + month + day-of-month format
     */
    private fun applyLocaleDateFormat() {
        val clock = dateText ?: return
        val locale: Locale = resources.configuration.locales.get(0)
        if (locale == currentLocale) return
        currentLocale = locale
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, DATE_SKELETON)
        clock.format12Hour = pattern
        clock.format24Hour = pattern
    }

    /**
     * Refreshes the displayed time (useful for showing widget preview).
     *
     * A detached TextClock gets no onVisibilityAggregated, which below Android 10
     * suppresses its own setText, so there the text is written directly instead.
     */
    fun refreshClockFormat() {
        if (Utilities.ATLEAST_Q || isAttachedToWindow) {
            listOfNotNull(clockView, dateText).forEach { tc ->
                tc.format12Hour = tc.format12Hour
                tc.format24Hour = tc.format24Hour
            }
            return
        }
        val now = System.currentTimeMillis()
        val is24Hour = android.text.format.DateFormat.is24HourFormat(context)
        listOfNotNull(clockView, dateText).forEach { tc ->
            val pattern = (if (is24Hour) tc.format24Hour else tc.format12Hour)
                ?: tc.format24Hour ?: tc.format12Hour ?: return@forEach
            tc.text = android.text.format.DateFormat.format(pattern, now)
        }
    }

    /** Apply widget settings */
    private fun applyPrefs() {
        val alignment = LauncherPrefs.CLOCK_ALIGNMENT.get(context)
        val gravity = when (alignment) {
            1 -> Gravity.CENTER_HORIZONTAL
            2 -> Gravity.END
            else -> Gravity.START
        }
        listOfNotNull(clockView, dateText).forEach { it.gravity = gravity or Gravity.TOP }
        glance?.let { (it.layoutParams as LayoutParams).gravity = gravity; it.requestLayout() }
        weatherContainer?.let { (it.layoutParams as LayoutParams).gravity = gravity; it.requestLayout() }
        setPaddingRelative(sidePadding, 0, if (alignment == 0) 0 else sidePadding, 0)

        setListening(LauncherPrefs.CLOCK_GLANCE.get(context) && attached)
        setTextColor(app.pixelhome.settings.prefs.LabelColors.clockColor(context))
        showGlance()

        // Only on the time, so taps meant for the glance or the date don't open it
        val clock = clockView ?: return
        if (LauncherPrefs.CLOCK_OPEN_APP.get(context)) {
            clock.setOnClickListener {
                // The app that shows alarms, opened normally: showing them directly needs the SET_ALARM permission
                val pm = context.packageManager
                Intent(AlarmClock.ACTION_SHOW_ALARMS).resolveActivity(pm)?.packageName
                    ?.let(pm::getLaunchIntentForPackage)?.let { runCatching { context.startActivity(it) } }
            }
        } else {
            clock.setOnClickListener(null)
            clock.isClickable = false
        }
    }

    fun setTextColor(color: Int) {
        clockView?.setTextColor(color)
        dateText?.setTextColor(color)
        weatherText?.setTextColor(color)
        weatherIcon?.imageTintList = ColorStateList.valueOf(color)
        showGlance()
    }

    override fun setPadding(left: Int, top: Int, right: Int, bottom: Int) {
        super.setPadding(0, 0, 0, 0)
    }

    companion object {
        // Order-independent skeleton: weekday + month + day-of-month
        private const val DATE_SKELETON = "EEEEMMMMd"
        private const val REFERENCE_SIZE = 100f
    }
}
