package pkwmmap.platform.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler

@Composable
actual fun rememberExternalNavigationLauncher(): ExternalNavigationLauncher {
    val uriHandler = LocalUriHandler.current
    return remember(uriHandler) {
        ExternalNavigationLauncher { url, _ ->
            uriHandler.openUri(url)
        }
    }
}
