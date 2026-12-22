package pkwmmap.data.api

data class HttpResponse(
    val statusCode: Int,
    val body: String,
) {
    val isSuccess: Boolean get() = statusCode in 200..299
}

interface HttpTransport {
    suspend fun get(
        url: String,
        headers: Map<String, String> = emptyMap(),
    ): HttpResponse
}

expect fun createPlatformHttpTransport(): HttpTransport

expect fun loadSavedBackendBaseUrl(defaultUrl: String): String

expect fun saveBackendBaseUrl(url: String)
