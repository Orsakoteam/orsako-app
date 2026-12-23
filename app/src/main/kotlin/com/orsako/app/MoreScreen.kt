package com.orsako.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private const val AGENTS = "https://orsako.com/mcp"
private const val TOKEN = "0x379d675b159a1f31E4bc430B1c9243BF664d40F1"

@Composable
fun MoreScreen() {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 28.dp), Arrangement.spacedBy(12.dp)) {
        Words("Your phone does the checking.", type(46, 780, 112f), Modifier.padding(start = 4.dp, end = 4.dp, bottom = 10.dp))
        AlertSwitch()
        Card {
            Words("Let your own AI use it", type(22, 720, 108f))
            Words("Give this address to any AI agent that speaks MCP. It can then check reasons with our numbers. It is free and needs no key.", type(16, color = Soft), Modifier.padding(top = 6.dp))
            Copy(AGENTS)
        }
        if (BuildConfig.FULL) {
            Card {
                Words("Rent a GPU", type(22, 720, 108f))
                Words("Rent a machine by the hour and pay from your wallet. This opens our website.", type(16, color = Soft), Modifier.padding(top = 6.dp))
                Action("Open GPU rental", Modifier.padding(top = 16.dp).fillMaxWidth()) { context.visit("https://app.orsako.com/#rent-gpu") }
            }
            Card {
                Words("\$ORS", type(22, 720, 108f))
                Words("Our token on Robinhood Chain. Compare the address before you do anything with it.", type(16, color = Soft), Modifier.padding(top = 6.dp))
                Copy(TOKEN)
            }
        }
        Card {
            Link("How the rule works", "https://orsako.com/docs")
            Link("Privacy", "https://orsako.com/privacy")
            Link("The code of this app", "https://github.com/Orsakoteam/orsako-app")
            Link("Orsako on X", "https://x.com/orsakoRH")
        }
        Words("Version ${BuildConfig.VERSION_NAME}. Orsako shows published numbers. It does not tell you to buy or sell.", type(14, color = Soft), Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().background(Raised, RoundedCornerShape(28.dp)).padding(22.dp), content = content)

@Composable
private fun Link(text: String, address: String) {
    val context = LocalContext.current
    Words(text, type(19, 600), Modifier.fillMaxWidth().press { context.visit(address) }.padding(vertical = 13.dp))
}

@Composable
private fun Copy(text: String) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (!copied) return@LaunchedEffect
        delay(2000)
        copied = false
    }
    Words(text, type(16, 600), Modifier.padding(top = 14.dp))
    Action(if (copied) "Copied" else "Copy address", Modifier.padding(top = 14.dp).fillMaxWidth(), Edge, Snow) {
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Orsako", text))
        copied = true
    }
}

@Composable
private fun AlertSwitch() {
    val context = LocalContext.current
    var on by remember { mutableStateOf(Alerts.isOn(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { given ->
        if (given) {
            Alerts.turn(context, true)
            on = Alerts.isOn(context)
        } else {
            // Once it was refused for good, only the settings of the phone can bring it back.
            runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
        }
    }
    val color = Status.ALIVE.color
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch) { want ->
            if (want && !Alerts.allowed(context) && Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else {
                Alerts.turn(context, want)
                on = Alerts.isOn(context)
            }
        }.background(if (on) color else Raised, RoundedCornerShape(28.dp)).padding(22.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Words("Tell me when a reason breaks", type(22, 720, 108f, if (on) Ink else Snow))
            Words("Checked twice a day on this phone. Nobody else sees your reasons.", type(16, color = if (on) Ink else Soft), Modifier.padding(top = 6.dp))
        }
        val at by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 500f), label = "switch")
        Canvas(Modifier.width(60.dp).height(34.dp)) {
            drawRoundRect(if (on) Ink else Edge, cornerRadius = CornerRadius(size.height / 2))
            val r = size.height / 2
            drawCircle(if (on) color else Soft, r - 5.dp.toPx(), Offset(r + (size.width - 2 * r) * at, r))
        }
    }
}
