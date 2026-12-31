package app.pixelhome.settings

import android.content.Intent
import android.net.Uri
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.MultiSelectListPreference
import androidx.preference.Preference
import app.pixelhome.settings.common.AbstractSettingsFragment
import app.pixelhome.widget.quote.QuoteRepository
import com.android.launcher3.R
import com.android.launcher3.util.DisplayController

/** Settings of the Quote widget, opened from the widget's configure action. */
class SettingsQuoteFragment : AbstractSettingsFragment() {

    companion object {
        const val API_KEY = "pref_quote_api_key"
        const val GET_KEY = "pref_quote_get_key"
        const val MODE = "pref_quote_mode"
        const val CATEGORIES = "pref_quote_categories"
        const val AUTHOR = "pref_quote_author"
        private const val API_NINJAS_URL = "https://api-ninjas.com/profile"
    }

    override fun getPreferenceScreenResId() = R.xml.pixelhome_prefs_quote

    override fun getPreferenceTitle(): Int = R.string.quote_widget_label

    override fun initPreference(preference: Preference, info: DisplayController.Info): Boolean {
        val ctx = preference.context
        when (preference.key) {
            API_KEY -> (preference as EditTextPreference).apply {
                text = QuoteRepository.getUserApiKey(ctx)
                updateApiKeySummary(this, text)
                setOnPreferenceChangeListener { _, newValue ->
                    val key = (newValue as? String).orEmpty().trim()
                    QuoteRepository.setUserApiKey(ctx, key)
                    updateApiKeySummary(this, key)
                    true
                }
            }

            GET_KEY -> preference.setOnPreferenceClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(API_NINJAS_URL)))
                true
            }

            MODE -> (preference as ListPreference).apply {
                value = QuoteRepository.getMode(ctx)
                setOnPreferenceChangeListener { _, newValue ->
                    val mode = (newValue as? String) ?: QuoteRepository.MODE_DAILY
                    QuoteRepository.setMode(ctx, mode)
                    true
                }
            }

            CATEGORIES -> (preference as MultiSelectListPreference).apply {
                values = QuoteRepository.getCategories(ctx)
                updateCategoriesSummary(this, values)
                setOnPreferenceChangeListener { _, newValue ->
                    @Suppress("UNCHECKED_CAST")
                    val selected = (newValue as? Set<String>).orEmpty()
                    QuoteRepository.setCategories(ctx, selected)
                    updateCategoriesSummary(this, selected)
                    true
                }
            }

            AUTHOR -> (preference as EditTextPreference).apply {
                text = QuoteRepository.getAuthorFilter(ctx)
                updateAuthorSummary(this, text)
                setOnPreferenceChangeListener { _, newValue ->
                    val author = (newValue as? String).orEmpty().trim()
                    QuoteRepository.setAuthorFilter(ctx, author)
                    updateAuthorSummary(this, author)
                    true
                }
            }
        }
        return true
    }

    private fun updateApiKeySummary(pref: EditTextPreference, userKey: String?) {
        pref.summary = when {
            !userKey.isNullOrBlank() -> getString(R.string.pref_quote_api_key_set)
            QuoteRepository.hasApiKey(pref.context) -> getString(R.string.pref_quote_api_key_build_default)
            else -> getString(R.string.pref_quote_api_key_not_set)
        }
    }

    private fun updateCategoriesSummary(pref: MultiSelectListPreference, selected: Set<String>) {
        pref.summary = if (selected.isEmpty()) {
            getString(R.string.pref_quote_categories_all)
        } else {
            selected.sorted().joinToString(", ") { it.replaceFirstChar(Char::uppercase) }
        }
    }

    private fun updateAuthorSummary(pref: EditTextPreference, author: String?) {
        pref.summary = if (author.isNullOrBlank()) {
            getString(R.string.pref_quote_author_any)
        } else {
            author
        }
    }
}
