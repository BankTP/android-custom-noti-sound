package th.`in`.banktp.ohnoti.ui

import th.`in`.banktp.ohnoti.R
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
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
enum class Perm(@StringRes val banner: Int, @StringRes val title: Int, @StringRes val why: Int) {
    NOTIFICATION_ACCESS(
        banner = R.string.perm_notif_banner,
        title = R.string.perm_notif_title,
        why = R.string.perm_notif_why,
    ),
    BATTERY(
        banner = R.string.perm_bat_banner,
        title = R.string.perm_bat_title,
        why = R.string.perm_bat_why,
    );

    fun steps(): List<Int> = when (this) {
        NOTIFICATION_ACCESS -> listOf(
            R.string.step_open_settings,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) R.string.step_allow_notif_access
            else R.string.step_find_in_list,
            R.string.step_allow_warning,
        )
        BATTERY -> listOf(
            R.string.step_open_settings,
            R.string.step_allow_popup,
            R.string.step_unrestricted,
        )
    }

    /** A second set of steps for a common snag, with its own button. */
    fun troubleshoot(): Troubleshoot? = when (this) {
        // Android 13+ greys out the switch for apps installed outside the Play Store.
        NOTIFICATION_ACCESS -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Troubleshoot(
            title = R.string.ts_title,
            steps = listOf(
                R.string.ts_1,
                R.string.ts_2,
                R.string.ts_3,
                R.string.ts_4,
            ),
            button = R.string.open_app_info,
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
    @StringRes val title: Int,
    val steps: List<Int>,
    @StringRes val button: Int,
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
                    Text(stringResource(perm.banner), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { onOpen(perm) }) { Text(stringResource(R.string.fix)) }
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
        title = { Text(stringResource(perm.title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(perm.why))
                StepList(perm.steps())
                if (extra != null) {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Text(stringResource(extra.title), fontWeight = FontWeight.SemiBold)
                    StepList(extra.steps)
                    OutlinedButton(onClick = { extra.open(context) }) { Text(stringResource(extra.button)) }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onDismiss(); perm.openSettings(context) }) { Text(stringResource(R.string.open_settings)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.not_now)) } },
    )
}

@Composable
private fun StepList(steps: List<Int>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        steps.forEachIndexed { i, step ->
            Row {
                Text("${i + 1}.", Modifier.width(22.dp), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(step), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
