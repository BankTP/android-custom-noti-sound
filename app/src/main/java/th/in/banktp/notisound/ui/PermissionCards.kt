package th.`in`.banktp.notisound.ui

import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Shows one card for each permission that is still missing. Shows nothing when all are granted. */
@Composable
fun MissingPermissionCards(hasAccess: Boolean, batteryOk: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!hasAccess) NotificationAccessCard()
        if (!batteryOk) BatteryCard()
    }
}

@Composable
fun NotificationAccessCard() {
    val context = LocalContext.current
    val steps = buildList {
        add("Tap Open settings below.")
        add(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "Turn on \"Allow notification access\"."
            else "Find KnowThatNoti in the list and turn it on."
        )
        add("Tap Allow on the warning, then come back here.")
    }
    PermissionCard(
        title = "Let KnowThatNoti read notifications",
        why = "Needed so the app can see new notifications and play your sounds.",
        steps = steps,
        button = "Open settings",
        onClick = { SystemHelpers.openNotificationAccessSettings(context) },
        // Android 13+ greys out the switch for apps installed outside the Play Store.
        extraTitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "Switch greyed out or \"Restricted setting\"?" else null,
        extraSteps = listOf(
            "Tap Open App info below.",
            "Tap ⋮ in the top right corner.",
            "Tap \"Allow restricted settings\" and confirm.",
            "Come back and tap Open settings again.",
        ),
        extraButton = "Open App info",
        onExtraClick = { SystemHelpers.openOwnAppInfo(context) },
    )
}

@Composable
fun BatteryCard() {
    val context = LocalContext.current
    PermissionCard(
        title = "Let KnowThatNoti run in the background",
        why = "Some phones stop background apps to save battery, and then sounds are missed.",
        steps = listOf(
            "Tap Open settings below.",
            "Tap Allow on the popup, then come back here.",
            "On Xiaomi, Oppo, Vivo or Samsung, also set Battery to \"Unrestricted\" in App info.",
        ),
        button = "Open settings",
        onClick = { SystemHelpers.requestIgnoreBatteryOptimizations(context) },
        extraTitle = null, extraSteps = emptyList(), extraButton = null, onExtraClick = {},
    )
}

@Composable
private fun PermissionCard(
    title: String,
    why: String,
    steps: List<String>,
    button: String,
    onClick: () -> Unit,
    extraTitle: String?,
    extraSteps: List<String>,
    extraButton: String?,
    onExtraClick: () -> Unit,
) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            Text(why, style = MaterialTheme.typography.bodyMedium)
            StepList(steps)
            Button(onClick = onClick) { Text(button) }
            if (extraTitle != null && extraButton != null) {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text(extraTitle, style = MaterialTheme.typography.titleSmall)
                StepList(extraSteps)
                OutlinedButton(onClick = onExtraClick) { Text(extraButton) }
            }
        }
    }
}

@Composable
private fun StepList(steps: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        steps.forEachIndexed { i, step ->
            Row {
                Text("${i + 1}.", Modifier.width(20.dp), style = MaterialTheme.typography.bodyMedium)
                Text(step, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
