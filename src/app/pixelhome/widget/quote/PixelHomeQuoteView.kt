package app.pixelhome.widget.quote

import android.content.Context
import android.content.Intent
import android.util.AttributeSet
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import app.pixelhome.settings.SettingsQuoteFragment
import com.android.launcher3.R
import com.android.launcher3.settings.SettingsActivity

class PixelHomeQuoteView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private lateinit var quoteText: TextView
    private lateinit var quoteAuthor: TextView
    private var isPreview = false
    private var isLoading = false

    override fun onFinishInflate() {
        super.onFinishInflate()
        quoteText = findViewById(R.id.pixelhome_quote_text)
        quoteAuthor = findViewById(R.id.pixelhome_quote_author)
        setOnClickListener {
            if (isPreview || isLoading) return@setOnClickListener
            if (!QuoteRepository.hasApiKey(context)) {
                openSettings()
            } else {
                refreshQuote(forceRandom = true)
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (isPreview) return

        val cached = QuoteRepository.getCached(context)
        if (cached != null) {
            bindQuote(cached)
            if (QuoteRepository.isStaleForToday(context)) {
                refreshQuote(forceRandom = false)
            }
        } else if (!QuoteRepository.hasApiKey(context)) {
            quoteText.setText(R.string.quote_widget_missing_key)
            quoteAuthor.visibility = View.GONE
        } else {
            bindPreviewQuote()
            refreshQuote(forceRandom = false)
        }
    }

    fun bindPreview() {
        isPreview = true
        isClickable = false
        bindPreviewQuote()
    }

    private fun openSettings() {
        context.startActivity(
            Intent(context, SettingsActivity::class.java)
                .putExtra(SettingsActivity.EXTRA_FRAGMENT, SettingsQuoteFragment::class.java.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun bindPreviewQuote() {
        bindQuote(
            Quote(
                text = context.getString(R.string.quote_widget_preview_text),
                author = context.getString(R.string.quote_widget_preview_author)
            )
        )
    }

    private fun bindQuote(quote: Quote) {
        quoteText.text = "\u201C${quote.text}\u201D"
        if (quote.author.isNotEmpty()) {
            quoteAuthor.text = "\u2014 ${quote.author}"
            quoteAuthor.visibility = View.VISIBLE
        } else {
            quoteAuthor.visibility = View.GONE
        }
        contentDescription = buildString {
            append(quote.text)
            if (quote.author.isNotEmpty()) {
                append(", ")
                append(quote.author)
            }
        }
    }

    private fun refreshQuote(forceRandom: Boolean) {
        if (!QuoteRepository.hasApiKey(context)) return
        isLoading = true
        alpha = 0.6f
        QuoteRepository.fetchQuote(context, forceRandom) { quote ->
            isLoading = false
            alpha = 1f
            if (isAttachedToWindow && quote != null) {
                bindQuote(quote)
            }
        }
    }
}
