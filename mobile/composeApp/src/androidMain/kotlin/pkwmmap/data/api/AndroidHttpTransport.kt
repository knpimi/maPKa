@file:Suppress("MatchingDeclarationName")

package pkwmmap.data.api

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

object AndroidBackendStorage {
    private const val PREFS_NAME = "pkwmmap_backend_prefs"
    private const val KEY_BASE_URL = "backend_base_url"

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var fallbackUrl: String? = null

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun load(defaultUrl: String): String =
        prefs?.getString(KEY_BASE_URL, null)?.takeIf { it.isNotBlank() }
            ?: fallbackUrl
            ?: defaultUrl

    fun save(url: String) {
        val cleaned = url.trim().trimEnd('/')
        fallbackUrl = cleaned
        prefs?.edit()?.putString(KEY_BASE_URL, cleaned)?.apply()
    }
}

private class AndroidHttpTransport : HttpTransport {
    override suspend fun get(
        url: String,
        headers: Map<String, String>,
    ): HttpResponse =
        withContext(Dispatchers.IO) {
            val conn =
                (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 4_000
                    readTimeout = 6_000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Accept-Language", "pl")
                    headers.forEach { (k, v) -> setRequestProperty(k, v) }
                }
            try {
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body =
                    stream
                        ?.use { input ->
                            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
                        }.orEmpty()
                HttpResponse(statusCode = code, body = body)
            } finally {
                conn.disconnect()
            }
        }
}

actual fun createPlatformHttpTransport(): HttpTransport = AndroidHttpTransport()

actual fun loadSavedBackendBaseUrl(defaultUrl: String): String = AndroidBackendStorage.load(defaultUrl)

actual fun saveBackendBaseUrl(url: String) = AndroidBackendStorage.save(url)
