package app.pixelhome.widget.quote

import android.content.Context
import android.net.Uri
import android.util.Log
import com.android.launcher3.BuildConfig
import com.android.launcher3.util.Executors.MAIN_EXECUTOR
import com.android.launcher3.util.Executors.THREAD_POOL_EXECUTOR
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

data class Quote(val text: String, val author: String)

object QuoteRepository {

    private const val TAG = "QuoteRepository"
    private const val PREFS_NAME = "pixelhome_quote_widget"
    private const val KEY_TEXT = "quote_text"
    private const val KEY_AUTHOR = "quote_author"
    private const val KEY_DATE = "quote_date"
    private const val KEY_USER_API_KEY = "user_api_key"
    private const val KEY_MODE = "quote_mode"
    private const val KEY_CATEGORIES = "quote_categories"
    private const val KEY_AUTHOR_FILTER = "quote_author_filter"

    const val MODE_DAILY = "daily"
    const val MODE_RANDOM = "random"

    private const val URL_DAILY = "https://api.api-ninjas.com/v2/quoteoftheday"
    private const val URL_RANDOM = "https://api.api-ninjas.com/v2/randomquotes"
    private const val TIMEOUT_MS = 10_000

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getUserApiKey(context: Context): String =
        prefs(context).getString(KEY_USER_API_KEY, "").orEmpty()

    fun setUserApiKey(context: Context, key: String) {
        prefs(context).edit()
            .putString(KEY_USER_API_KEY, key.trim())
            .remove(KEY_DATE)
            .apply()
    }

    fun getEffectiveApiKey(context: Context): String =
        getUserApiKey(context).ifBlank { BuildConfig.API_NINJAS_KEY }

    fun hasApiKey(context: Context): Boolean = getEffectiveApiKey(context).isNotBlank()

    fun getMode(context: Context): String =
        prefs(context).getString(KEY_MODE, MODE_DAILY) ?: MODE_DAILY

    fun setMode(context: Context, mode: String) {
        prefs(context).edit()
            .putString(KEY_MODE, mode)
            .remove(KEY_DATE)
            .apply()
    }

    fun getCategories(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_CATEGORIES, emptySet()).orEmpty()

    fun setCategories(context: Context, categories: Set<String>) {
        prefs(context).edit()
            .putStringSet(KEY_CATEGORIES, categories.toSet())
            .remove(KEY_DATE)
            .apply()
    }

    fun getAuthorFilter(context: Context): String =
        prefs(context).getString(KEY_AUTHOR_FILTER, "").orEmpty()

    fun setAuthorFilter(context: Context, author: String) {
        prefs(context).edit()
            .putString(KEY_AUTHOR_FILTER, author.trim())
            .remove(KEY_DATE)
            .apply()
    }

    fun getCached(context: Context): Quote? {
        val p = prefs(context)
        val text = p.getString(KEY_TEXT, null)?.takeIf { it.isNotBlank() } ?: return null
        val author = p.getString(KEY_AUTHOR, null).orEmpty()
        return Quote(text, author)
    }

    fun isStaleForToday(context: Context): Boolean =
        prefs(context).getString(KEY_DATE, null) != LocalDate.now().toString()

    fun fetchQuote(context: Context, forceRandom: Boolean, onResult: (Quote?) -> Unit) {
        val apiKey = getEffectiveApiKey(context)
        if (apiKey.isBlank()) {
            onResult(null)
            return
        }
        val appContext = context.applicationContext
        val endpoint = buildEndpointUrl(appContext, forceRandom)

        THREAD_POOL_EXECUTOR.execute {
            val quote = requestQuote(endpoint, apiKey)
            if (quote != null) {
                prefs(appContext).edit()
                    .putString(KEY_TEXT, quote.text)
                    .putString(KEY_AUTHOR, quote.author)
                    .putString(KEY_DATE, LocalDate.now().toString())
                    .apply()
            }
            MAIN_EXECUTOR.execute { onResult(quote) }
        }
    }

    private fun buildEndpointUrl(context: Context, forceRandom: Boolean): String {
        val categories = getCategories(context)
        val author = getAuthorFilter(context)
        val hasFilters = categories.isNotEmpty() || author.isNotBlank()
        val useRandom = forceRandom || getMode(context) == MODE_RANDOM || hasFilters
        if (!useRandom) return URL_DAILY

        val builder = Uri.parse(URL_RANDOM).buildUpon()
        if (categories.isNotEmpty()) {
            builder.appendQueryParameter("categories", categories.sorted().joinToString(","))
        }
        if (author.isNotBlank()) {
            builder.appendQueryParameter("author", author)
        }
        return builder.build().toString()
    }

    private fun requestQuote(endpoint: String, apiKey: String): Quote? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("X-Api-Key", apiKey)
                setRequestProperty("Accept", "application/json")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "Quotes API returned HTTP ${connection.responseCode}")
                return null
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            parseQuoteJson(body)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch quote", e)
            null
        } finally {
            connection?.disconnect()
        }
    }

    internal fun parseQuoteJson(json: String): Quote? {
        return try {
            val array = JSONArray(json)
            if (array.length() == 0) return null
            val obj = array.getJSONObject(0)
            val text = obj.optString("quote").trim()
            if (text.isEmpty()) return null
            val author = obj.optString("author").trim()
            Quote(text, author)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse quote JSON", e)
            null
        }
    }
}
