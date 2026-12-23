package com.orsako.app

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(AndroidColor.TRANSPARENT), SystemBarStyle.dark(AndroidColor.TRANSPARENT))
        setContent {
            val context = LocalContext.current.applicationContext
            val scope = rememberCoroutineScope()
            val home = remember { Home(Orsako(context), Shelf(context), scope) }
            LaunchedEffect(home) { home.load() }
            Main(home)
        }
    }
}

@Composable
fun Main(home: Home) {
    BackHandler(home.draft != null || home.tab != Tab.REASONS) { if (home.draft != null) home.draft = null else home.tab = Tab.REASONS }
    AnimatedContent(
        home.draft, Modifier.fillMaxSize().background(Night), label = "check",
        transitionSpec = {
            if (targetState != null) slideInVertically(spring(dampingRatio = 0.85f, stiffness = 420f)) { it } togetherWith fadeOut(tween(200))
            else fadeIn(tween(160)) togetherWith slideOutVertically(tween(240)) { it }
        },
    ) { draft ->
        if (draft != null) CheckScreen(home, draft)
        else Column(Modifier.fillMaxSize().background(Night).systemBarsPadding().imePadding()) {
            Box(Modifier.weight(1f)) {
                when (home.tab) {
                    Tab.REASONS -> ReasonsScreen(home)
                    Tab.MARKET -> MarketScreen(home)
                    Tab.ASK -> AskScreen(home)
                    Tab.MORE -> MoreScreen()
                }
            }
            // The keyboard needs the room more than the tabs do.
            if (WindowInsets.ime.getBottom(LocalDensity.current) == 0) Tabs(home.tab) { home.tab = it }
        }
    }
}

@Composable
private fun Tabs(now: Tab, onPick: (Tab) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 10.dp).background(Raised, RoundedCornerShape(32.dp)).padding(6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        for (t in Tab.entries) {
            val on = t == now
            Row(
                Modifier.press(Role.Tab) { onPick(t) }.background(if (on) Snow else Color.Transparent, RoundedCornerShape(26.dp)).heightIn(min = 52.dp).padding(horizontal = if (on) 18.dp else 20.dp)
                    .semantics { selected = on; contentDescription = t.label },
                Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
            ) {
                Canvas(Modifier.size(24.dp)) { icon(t, if (on) Ink else Snow) }
                if (on) Words(t.label, type(16, 680, color = Ink), lines = 1)
            }
        }
    }
}

private fun DrawScope.icon(t: Tab, color: Color) {
    val u = size.width / 24
    val line = Stroke(2.4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun at(x: Float, y: Float) = Offset(x * u, y * u)
    fun shape(vararg p: Float, close: Boolean = false) = Path().apply {
        moveTo(p[0] * u, p[1] * u)
        for (i in 2 until p.size step 2) lineTo(p[i] * u, p[i + 1] * u)
        if (close) close()
    }
    when (t) {
        Tab.REASONS -> {
            drawPath(shape(8f, 3f, 16f, 3f, 20f, 7f, 20f, 21f, 4f, 21f, 4f, 7f, close = true), color, style = line)
            drawCircle(color, 1.9f * u, at(12f, 8.2f))
        }
        Tab.MARKET -> {
            drawPath(shape(3f, 17f, 9f, 10f, 14f, 14f, 21f, 5f), color, style = line)
            for (p in listOf(at(9f, 10f), at(14f, 14f))) drawCircle(color, 2.7f * u, p)
        }
        Tab.ASK -> drawPath(shape(3f, 4f, 21f, 4f, 21f, 17f, 12f, 17f, 7f, 21f, 7f, 17f, 3f, 17f, close = true), color, style = line)
        Tab.MORE -> for (y in listOf(6f, 12f, 18f)) {
            drawCircle(color, 1.7f * u, at(5f, y))
            drawRoundRect(color, at(10f, y - 1.2f), Size(11f * u, 2.4f * u), androidx.compose.ui.geometry.CornerRadius(1.2f * u))
        }
    }
}
