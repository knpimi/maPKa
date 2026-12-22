package pkwmmap

import android.Manifest
import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import pkwmmap.data.api.AndroidBackendStorage
import pkwmmap.data.repository.ComposeResourceOsmMapSource
import pkwmmap.platform.location.AndroidGpsLocationTracker
import pkwmmap.ui.map.CampusMapController
import pkwmmap.ui.map.CampusMapScreen
import pkwmmap.ui.theme.AppTheme

class MainActivity : ComponentActivity() {
    @SuppressLint("RememberReturnType", "OpaqueUnitKey")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidBackendStorage.init(applicationContext)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val appContext = applicationContext
        setContent {
            AppTheme {
                val scope = rememberCoroutineScope()
                val controller =
                    remember(appContext, scope) {
                        CampusMapController(
                            mapSource = ComposeResourceOsmMapSource(),
                            locationTracker = AndroidGpsLocationTracker(appContext),
                            scope = scope,
                        )
                    }
                LaunchedEffect(controller) {
                    controller.initialize()
                }

                val permissionLauncher =
                    rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.RequestMultiplePermissions(),
                    ) { grants ->
                        val granted =
                            grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                                grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                        controller.onLocationPermissionResult(granted)
                    }

                val uiState by controller.uiState.collectAsState()
                CampusMapScreen(
                    uiState = uiState,
                    onMapTap = controller::updateSimulatedLocation,
                    onLocationSourceSelect = controller::setLocationSource,
                    onRequestLocationPermission = {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            ),
                        )
                    },
                    onEnterBuildingPreview = controller::enterBuildingForPreview,
                    onStepOutsideBuilding = controller::stepOutsideActiveBuilding,
                    onDismissOutOfBoundsDialog = controller::dismissOutOfBoundsDialog,
                    onOpenOutOfBoundsDialog = controller::openOutOfBoundsDialog,
                )
            }
        }
    }
}
