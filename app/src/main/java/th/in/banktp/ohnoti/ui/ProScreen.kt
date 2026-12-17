package th.`in`.banktp.ohnoti.ui

import th.`in`.banktp.ohnoti.R
import androidx.compose.ui.res.stringResource
import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import th.`in`.banktp.ohnoti.pro.FreeLimits
import th.`in`.banktp.ohnoti.pro.Pro

val ProPink = Color(0xFFC2378F)
private val ProGradient = Brush.linearGradient(listOf(Color(0xFFFF5C8A), ProPink))

private val FEATURES = listOf(
    R.string.pf_1_t to R.string.pf_1_s,
    R.string.pf_2_t to R.string.pf_2_s,
    R.string.pf_3_t to R.string.pf_3_s,
    R.string.pf_4_t to R.string.pf_4_s,
)

/** Small "PRO" tag shown next to locked features. */
@Composable
fun ProBadge() {
    Text(
        "PRO",
        color = Color.White,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.background(ProPink, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Full-screen Pro unlock screen. */
@Composable
fun ProScreen(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val pro = remember { Pro.get(context) }
    val isPro by pro.isPro.collectAsStateWithLifecycle()
    val price by pro.price.collectAsStateWithLifecycle()
    val message by pro.message.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { pro.refresh() }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Box(Modifier.fillMaxWidth().background(ProGradient).statusBarsPadding()) {
                    IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopStart)) {
                        Icon(Icons.Default.Close, stringResource(R.string.close), tint = Color.White)
                    }
                    Column(
                        Modifier.fillMaxWidth().padding(top = 40.dp, bottom = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("Oh!Noti", color = Color.White.copy(alpha = 0.9f))
                        Text("Pro", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
                        Text(stringResource(R.string.pro_tagline), color = Color.White)
                    }
                }
                Spacer(Modifier.height(12.dp))
                FEATURES.forEach { (titleId, subId) ->
                    val title = stringResource(titleId)
                    val sub = if (subId == R.string.pf_1_s) stringResource(subId, FreeLimits.APPS, FreeLimits.RULES_PER_APP) else stringResource(subId)
                    Row(Modifier.padding(horizontal = 24.dp, vertical = 10.dp)) {
                        Icon(Icons.Default.Check, null, tint = ProPink)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(title, fontWeight = FontWeight.SemiBold)
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (isPro) {
                    Text(
                        stringResource(R.string.pro_unlocked),
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        textAlign = TextAlign.Center,
                        color = ProPink, fontWeight = FontWeight.Bold,
                    )
                } else {
                    Button(
                        onClick = { (context as? Activity)?.let(pro::buy) ?: pro.buy(context.findActivity()) },
                        colors = ButtonDefaults.buttonColors(containerColor = ProPink),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(52.dp),
                    ) { Text(if (price != null) stringResource(R.string.unlock_pro_price, price!!) else stringResource(R.string.unlock_pro), fontWeight = FontWeight.Bold) }
                    Text(
                        stringResource(R.string.one_time),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = pro::restore, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text(stringResource(R.string.restore), color = ProPink)
                    }
                    message?.let {
                        Text(
                            it,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text(stringResource(R.string.not_now), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    DisposableEffect(Unit) { onDispose { pro.clearMessage() } }
}

internal tailrec fun android.content.Context.findActivity(): Activity = when (this) {
    is Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> error("No activity")
}
