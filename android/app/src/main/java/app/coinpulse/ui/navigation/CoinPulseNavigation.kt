package app.coinpulse.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.coinpulse.R
import app.coinpulse.ui.alerts.AlertsRoute
import app.coinpulse.ui.settings.SettingsRoute
import app.coinpulse.ui.theme.CoinPulseColors
import app.coinpulse.ui.watchlist.WatchlistRoute
import kotlin.reflect.KClass
import kotlinx.serialization.Serializable

@Serializable data object WatchlistDestination

@Serializable data object AlertsDestination

@Serializable data object SettingsDestination

private enum class TopLevel(val route: Any, val routeClass: KClass<*>, @param:StringRes val label: Int, val icon: ImageVector) {
    Watchlist(WatchlistDestination, WatchlistDestination::class, R.string.tab_watchlist, Icons.AutoMirrored.Filled.ShowChart),
    Alerts(AlertsDestination, AlertsDestination::class, R.string.tab_alerts, Icons.Filled.NotificationsActive),
    Settings(SettingsDestination, SettingsDestination::class, R.string.tab_settings, Icons.Filled.Settings)
}

@Composable
fun CoinPulseApp() {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val snackbar = remember { SnackbarHostState() }

    Scaffold(
        containerColor = CoinPulseColors.Background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = CoinPulseColors.Surface) {
                TopLevel.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = backStack?.destination?.hasRoute(tab.routeClass) == true,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(stringResource(tab.label)) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = CoinPulseColors.Accent.copy(alpha = 0.25f))
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding)) {
            NavHost(navController, startDestination = WatchlistDestination) {
                composable<WatchlistDestination> { WatchlistRoute(snackbar) }
                composable<AlertsDestination> { AlertsRoute() }
                composable<SettingsDestination> { SettingsRoute() }
            }
        }
    }
}
