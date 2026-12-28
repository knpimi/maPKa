package pkwmmap.platform.navigation

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
@SuppressLint("RememberReturnType")
actual fun rememberExternalNavigationLauncher(): ExternalNavigationLauncher {
    val context = LocalContext.current
    return remember(context) {
        ExternalNavigationLauncher { url, preferBrowser ->
            val uri = Uri.parse(url)
            val browserPackage = if (preferBrowser) resolveDefaultBrowserPackage(context) else null
            val intent =
                Intent(Intent.ACTION_VIEW, uri).apply {
                    if (browserPackage != null) setPackage(browserPackage)
                    if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            val started = runCatching { context.startActivity(intent) }.isSuccess
            if (!started && browserPackage != null) {
                val fallback =
                    Intent(Intent.ACTION_VIEW, uri).apply {
                        if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                context.startActivity(fallback)
            }
        }
    }
}

private fun resolveDefaultBrowserPackage(context: Context): String? {
    val probeIntent =
        Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org")).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
    val pm = context.packageManager
    val defaultPackage =
        pm
            .resolveActivity(probeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo
            ?.packageName
            ?.takeIf { it != "android" && !it.contains("jakdojade", ignoreCase = true) }
    if (defaultPackage != null) return defaultPackage

    return pm
        .queryIntentActivities(probeIntent, PackageManager.MATCH_ALL)
        .firstOrNull { info ->
            val pkg = info.activityInfo?.packageName
            pkg != null && pkg != "android" && !pkg.contains("jakdojade", ignoreCase = true)
        }?.activityInfo
        ?.packageName
}
