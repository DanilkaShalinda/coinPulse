package app.coinpulse.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import app.coinpulse.notifications.AndroidAlertNotifier

/**
 * Returns a function that asks for the notification permission on Android 13+ if needed, then
 * calls back with whether notifications can be shown.
 */
@Composable
fun rememberNotificationPermission(): ((Boolean) -> Unit) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pending?.invoke(AndroidAlertNotifier.canNotify(context))
        pending = null
    }
    return { onResult ->
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || AndroidAlertNotifier.canNotify(context)) {
            onResult(AndroidAlertNotifier.canNotify(context))
        } else {
            pending = onResult
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
