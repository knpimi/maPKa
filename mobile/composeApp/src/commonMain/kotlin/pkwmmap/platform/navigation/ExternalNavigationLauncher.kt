package pkwmmap.platform.navigation

import androidx.compose.runtime.Composable

/**
 * Platform launcher for external navigation URLs.
 * When [preferBrowser] is true, Android resolves a web browser directly so web-only
 * route query parameters are not stripped by native App Link handlers.
 */
fun interface ExternalNavigationLauncher {
    fun open(
        url: String,
        preferBrowser: Boolean
    )
}

@Composable
expect fun rememberExternalNavigationLauncher(): ExternalNavigationLauncher
