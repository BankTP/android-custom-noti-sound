package th.`in`.banktp.ohnoti.ui

import th.`in`.banktp.ohnoti.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import th.`in`.banktp.ohnoti.data.ANY_APP
import kotlinx.coroutines.withContext

@Composable
fun AppPickerDialog(allowAnyApp: Boolean = false, onDismiss: () -> Unit, onPick: (AppEntry) -> Unit) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { SystemHelpers.launchableApps(context) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.choose_app)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.search)) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                val list = apps
                if (list == null) {
                    CircularProgressIndicator(Modifier.padding(24.dp))
                } else {
                    val filtered = list.filter { query.isBlank() || it.label.contains(query, true) || it.packageName.contains(query, true) }
                    LazyColumn(Modifier.heightIn(max = 400.dp)) {
                        if (allowAnyApp && query.isBlank()) item {
                            val any = SystemHelpers.appEntry(context, ANY_APP)
                            ListItem(
                                modifier = Modifier.clickable { onPick(any) },
                                leadingContent = { AppIcon(any) },
                                headlineContent = { Text(any.label) },
                                supportingContent = { Text(stringResource(R.string.any_app_checked), style = MaterialTheme.typography.bodySmall) },
                            )
                        }
                        items(filtered, key = { it.packageName }) { app ->
                            ListItem(
                                modifier = Modifier.clickable { onPick(app) },
                                leadingContent = { AppIcon(app) },
                                headlineContent = { Text(app.label) },
                                supportingContent = { Text(app.packageName, style = MaterialTheme.typography.bodySmall) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
