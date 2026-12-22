package pkwmmap.data.api

import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDefaults
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setValue
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val IOS_BACKEND_URL_KEY = "pkwmmap_backend_base_url"

private class IosHttpTransport : HttpTransport {
    override suspend fun get(
        url: String,
        headers: Map<String, String>,
    ): HttpResponse =
        suspendCancellableCoroutine { cont ->
            val nsUrl = NSURL.URLWithString(url)
            if (nsUrl == null) {
                cont.resumeWithException(IllegalArgumentException("Invalid URL: $url"))
                return@suspendCancellableCoroutine
            }
            val request =
                NSMutableURLRequest.requestWithURL(nsUrl).apply {
                    setHTTPMethod("GET")
                    setTimeoutInterval(6.0)
                    setValue("application/json", forHTTPHeaderField = "Accept")
                    setValue("pl", forHTTPHeaderField = "Accept-Language")
                    headers.forEach { (k, v) -> setValue(v, forHTTPHeaderField = k) }
                }
            val task =
                NSURLSession.sharedSession.dataTaskWithRequest(request) { data: NSData?, response, error: NSError? ->
                    if (error != null) {
                        if (cont.isActive) {
                            cont.resumeWithException(RuntimeException(error.localizedDescription))
                        }
                        return@dataTaskWithRequest
                    }
                    val code = (response as? NSHTTPURLResponse)?.statusCode?.toInt() ?: 0
                    val text = data?.let { NSString.create(data = it, encoding = NSUTF8StringEncoding)?.toString() }.orEmpty()
                    if (cont.isActive) {
                        cont.resume(HttpResponse(statusCode = code, body = text))
                    }
                }
            cont.invokeOnCancellation { task.cancel() }
            task.resume()
        }
}

actual fun createPlatformHttpTransport(): HttpTransport = IosHttpTransport()

actual fun loadSavedBackendBaseUrl(defaultUrl: String): String =
    NSUserDefaults.standardUserDefaults.stringForKey(IOS_BACKEND_URL_KEY)?.takeIf { it.isNotBlank() } ?: defaultUrl

actual fun saveBackendBaseUrl(url: String) {
    NSUserDefaults.standardUserDefaults.setObject(url.trim().trimEnd('/'), forKey = IOS_BACKEND_URL_KEY)
}
