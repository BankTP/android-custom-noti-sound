package th.`in`.banktp.notisound.ui

import android.content.Context
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Every permission the app needs, with its how-to steps in one place.
 * Banners on the tabs and rows in Settings all open the same [PermissionGuideDialog].
 */
enum class Perm(val banner: String, val title: String, val why: String) {
    NOTIFICATION_ACCESS(
        banner = "Notification access needed",
        title = "Let KnowThatNoti read notifications",
        why = "Needed so the app can see new notifications and play your sounds.",
    ),
    BATTERY(
        banner = "Background running not allowed",
        title = "Let KnowThatNoti run in the background",
        why = "Some phones stop background apps to save battery, and then sounds are missed.",
    );

    fun steps(): List<String> = when (this) {
        NOTIFICATION_ACCESS -> listOf(
            "Tap Open settings.",
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "Turn on \"Allow notification access\"."
            else "Find KnowThatNoti in the list and turn it on.",
            "Tap Allow on the warning, then come back here.",
        )
        BATTERY -> listOf(
            "Tap Open settings.",
            "Tap Allow on the popup, then come back here.",
            "On Xiaomi, Oppo, Vivo or Samsung, also set Battery to \"Unrestricted\" in App info.",
        )
    }

    /** A second set of steps for a common snag, with its own button. */
    fun troubleshoot(): Troubleshoot? = when (this) {
        // Android 13+ greys out the switch for apps installed outside the Play Store.
        NOTIFICATION_ACCESS -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Troubleshoot(
            title = "Switch greyed out or says \"Restricted setting\"?",
            steps = listOf(
                "Tap Open App info.",
                "Tap ⋮ in the top right corner.",
                "Tap \"Allow restricted settings\" and confirm.",
                "Come back and tap Open settings again.",
            ),
            button = "Open App info",
            open = SystemHelpers::openOwnAppInfo,
        ) else null
        BATTERY -> null
    }

    fun openSettings(context: Context) = when (this) {
        NOTIFICATION_ACCESS -> SystemHelpers.openNotificationAccessSettings(context)
        BATTERY -> SystemHelpers.requestIgnoreBatteryOptimizations(context)
    }

    companion object {
        fun missing(hasAccess: Boolean, batteryOk: Boolean): List<Perm> = buildList {
            if (!hasAccess) add(NOTIFICATION_ACCESS)
            if (!batteryOk) add(BATTERY)
        }
    }
}

data class Troubleshoot(
    val title: String,
    val steps: List<String>,
    val button: String,
    val open: (Context) -> Unit,
)

/** Slim warning strips, one per missing permission. Tap one to see how to fix it. */
@Composable
fun PermissionBanners(missing: List<Perm>, onOpen: (Perm) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        missing.forEach { perm ->
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().clickable { onOpen(perm) },
            ) {
                Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(10.dp))
                    Text(perm.banner, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { onOpen(perm) }) { Text("Fix") }
                }
            }
        }
    }
}

/** Popup with the steps for one permission and a button straight into the Android settings page. */
@Composable
fun PermissionGuideDialog(perm: Perm, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val extra = perm.troubleshoot()
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Warning, null) },
        title = { Text(perm.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(perm.why)
                StepList(perm.steps())
                if (extra != null) {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Text(extra.title, fontWeight = FontWeight.SemiBold)
                    StepList(extra.steps)
                    OutlinedButton(onClick = { extra.open(context) }) { Text(extra.button) }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onDismiss(); perm.openSettings(context) }) { Text("Open settings") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } },
    )
}

@Composable
private fun StepList(steps: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        steps.forEachIndexed { i, step ->
            Row {
                Text("${i + 1}.", Modifier.width(22.dp), style = MaterialTheme.typography.bodyMedium)
                Text(step, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
