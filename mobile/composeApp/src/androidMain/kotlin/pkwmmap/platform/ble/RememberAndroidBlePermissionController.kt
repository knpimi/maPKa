package pkwmmap.platform.ble

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Remembers an [AndroidBlePermissionController] wired into Compose's activity-result launcher
 * and lifecycle resume events so returning from system settings updates permission state.
 */
@Composable
fun rememberAndroidBlePermissionController(
    scanner: RealBleEddystoneScanner? = null,
    onPermissionResult: (Boolean) -> Unit = {}
): AndroidBlePermissionController {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val controller = remember(context, scanner) { AndroidBlePermissionController(context, scanner) }

    val launcher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions()
        ) { results ->
            controller.onPermissionResults(results)
            onPermissionResult(controller.hasAllPermissions())
        }

    DisposableEffect(controller, launcher) {
        controller.bindLauncher { permissions -> launcher.launch(permissions) }
        onDispose {
            controller.unbindLauncher()
        }
    }

    DisposableEffect(controller, lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    controller.refreshPermissions()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    return controller
}
