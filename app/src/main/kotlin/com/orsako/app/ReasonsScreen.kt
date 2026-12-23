package com.orsako.app

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.flow.first

/** A tag on the rope. It is a pendulum: scrolling and touching set it in motion, and it comes to rest by itself. */
private class Swing {
    var angle by mutableFloatStateOf(0f)
    var speed = 0f
    val moving get() = abs(angle) > 0.05f || abs(speed) > 0.6f

    fun step(seconds: Float) {
        speed += (-90f * angle - 3.4f * speed) * seconds
        angle = (angle + speed * seconds).coerceIn(-16f, 16f)
        if (!moving) {
            angle = 0f
            speed = 0f
        }
    }
}

private val EDGE = 15.dp
private val PEG = 16.dp
/** From the knot on the rope down to the hole of the tag. */
private val CORD = 30.dp
private val HOLE = 16.dp

private val Status.sag get() = when (this) {
    Status.WEAKENED -> 58.dp
    Status.DEAD -> 82.dp
    else -> 20.dp
}

@Composable
fun ReasonsScreen(home: Home) {
    val scroll = rememberScrollState()
    val kept = home.kept.toList()
    val swings = remember(kept.size) { List(kept.size + 1) { Swing() } }
    var kick by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val still = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }

    LaunchedEffect(swings) {
        if (still) return@LaunchedEffect
        // Whatever was hung up last is still swinging when the page opens.
        swings.first().speed = 60f
        var place = scroll.value
        var kicks = kick
        var before = 0L
        while (true) {
            if (swings.none { it.moving }) {
                snapshotFlow { scroll.value to kick }.first { (at, k) -> at != place || k != kicks }
                before = 0L
            }
            kicks = kick
            withFrameNanos { now ->
                val seconds = if (before == 0L) 0.016f else ((now - before) / 1e9f).coerceAtMost(0.033f)
                before = now
                val moved = (scroll.value - place) / context.resources.displayMetrics.density
                place = scroll.value
                swings.forEachIndexed { i, s ->
                    s.speed += (moved * if (i % 2 == 0) 1.5f else -1.5f).coerceIn(-26f, 26f)
                    s.step(seconds)
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        Top(home, kept)
        kept.forEachIndexed { i, k ->
            val v = home.verdict(k)
            Hanging(i, v.status, swings[i], { kick++ }) { ReasonTag(k, v) { home.open(k.asset, k) } }
        }
        Hanging(kept.size, Status.ALIVE, swings[kept.size], { kick++ }, last = true) {
            EmptyTag(if (kept.isEmpty()) "Finish the sentence “I hold it because”. We check it against published numbers." else "Hang up another one.") { home.tab = Tab.MARKET }
        }
        if (kept.isEmpty()) Starters(home)
        Spacer(Modifier.height(28.dp))
    }
}

private fun headline(all: List<Status>): String {
    val broke = all.count { it == Status.DEAD }
    val weak = all.count { it == Status.WEAKENED }
    fun some(n: Int, does: String) = if (all.size == 1) "Your reason $does." else "$n of your ${all.size} reasons $does."
    return when {
        all.isEmpty() -> "Why do you hold it?"
        broke > 0 -> some(broke, "broke")
        weak > 0 -> some(weak, "got weaker")
        all.all { it == Status.ALIVE } -> if (all.size == 1) "Your reason holds." else "All ${all.size} reasons hold."
        else -> "Checking your reasons."
    }
}

@Composable
private fun Top(home: Home, kept: List<Kept>) {
    Column(
        Modifier.fillMaxWidth().drawBehind {
            // The rope comes out of our mark and runs down the page from there.
            val x = EDGE.toPx()
            rope(Path().apply {
                moveTo(36.dp.toPx(), 48.dp.toPx())
                cubicTo(20.dp.toPx(), 56.dp.toPx(), x, 70.dp.toPx(), x, 98.dp.toPx())
                lineTo(x, size.height)
            })
        }.padding(start = 36.dp, end = 20.dp),
    ) {
        Image(painterResource(R.drawable.mark_light), "Orsako", Modifier.padding(top = 2.dp).offset(x = (-14).dp).size(72.dp))
        Words(headline(kept.map { home.verdict(it).status }), type(46, 780, 112f), Modifier.padding(top = 4.dp, bottom = 24.dp))
        home.trouble?.let { Words("$it Tap to try again.", type(15, 500, color = Soft), Modifier.press(onClick = home::load).padding(bottom = 20.dp)) }
    }
}

/** One stretch of the rope with what hangs on it. Even rows run to the right, odd rows back to the left. */
@Composable
private fun Hanging(row: Int, status: Status, swing: Swing, onTouch: () -> Unit, last: Boolean = false, content: @Composable () -> Unit) {
    val right = row % 2 == 0
    Box(
        Modifier.fillMaxWidth().drawBehind { stretch(right, status, last) }
            .padding(start = 36.dp, end = 36.dp, top = PEG + status.sag, bottom = 24.dp),
    ) {
        Box(
            Modifier.pointerInput(swing) {
                awaitEachGesture {
                    val x = awaitFirstDown(requireUnconsumed = false).position.x
                    swing.speed += (x / size.width - 0.5f) * -70f
                    onTouch()
                }
            }.graphicsLayer {
                transformOrigin = TransformOrigin(0.5f, 0f)
                rotationZ = swing.angle + if (status == Status.DEAD) (if (right) -4f else 4f) else 0f
            }.drawWithContent {
                drawContent()
                val x = size.width / 2
                val hole = Offset(x, CORD.toPx())
                // A tag that fell still has its cord, but nothing holds the other end.
                val top = if (status == Status.DEAD) Offset(x + 26.dp.toPx(), 4.dp.toPx()) else Offset(x, 0f)
                drawPath(Path().apply { moveTo(hole.x, hole.y); quadraticTo(x, CORD.toPx() * 0.4f, top.x, top.y) }, Snow, style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round))
                if (status != Status.DEAD) knot(top)
            }.padding(top = CORD - HOLE),
        ) { content() }
    }
}

private fun DrawScope.stretch(right: Boolean, status: Status, last: Boolean) {
    val from = if (right) EDGE.toPx() else size.width - EDGE.toPx()
    val to = size.width - from
    val way = if (right) 1f else -1f
    val y = PEG.toPx()
    val sag = status.sag.toPx()

    rope(Path().apply { moveTo(from, 0f); lineTo(from, y) })
    if (!last) rope(Path().apply { moveTo(to, y); lineTo(to, size.height) })

    if (status == Status.DEAD) {
        for ((x, side) in listOf(from to way, to to -way)) {
            val end = Offset(x + side * 40.dp.toPx(), y + 56.dp.toPx())
            rope(Path().apply { moveTo(x, y); quadraticTo(x + side * 34.dp.toPx(), y + 4.dp.toPx(), end.x, end.y) })
            frayed(end, 15.dp.toPx())
        }
    } else {
        // Two halves that meet in the hole of the tag.
        val near = size.width * 0.2f
        rope(Path().apply {
            moveTo(from, y)
            quadraticTo(from + way * near, y + sag * 0.55f, size.width / 2, y + sag)
            quadraticTo(to - way * near, y + sag * 0.55f, to, y)
        }, unsure = status == Status.UNKNOWN || status == Status.EXPIRED)
    }
    for (x in listOf(from, to)) knot(Offset(x, y))
}

private fun DrawScope.knot(at: Offset) {
    drawCircle(Snow, 8.dp.toPx(), at)
    drawCircle(Night, 3.5.dp.toPx(), at)
}

@Composable
private fun ReasonTag(k: Kept, v: Verdict, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().press(label = "Open", onClick = onOpen).clip(Tag()).background(v.status.color).padding(start = 22.dp, end = 22.dp, top = 34.dp, bottom = 20.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
            Words(k.asset.ticker, type(40, 840, v.status.width, Ink), Modifier.weight(1f), 1)
            Words(v.status.label, type(20, 700, v.status.width, Ink), Modifier.padding(bottom = 5.dp))
        }
        Words(k.reason.statement, type(17, 520, color = Ink), Modifier.padding(top = 8.dp))
        v.measured?.let {
            val now = if (k.reason.test.dollars) amount(k.reason.evidence, it) else change(it)
            // A dead reason stays with the number that broke it, whatever came later.
            val label = if (v.status == Status.DEAD && v.period != null) "Broke in ${v.period.end.nice(MONTH)}" else "Newest number"
            Words("$label: $now", type(15, 660, color = Ink), Modifier.padding(top = 12.dp))
        }
    }
}

/** For someone who has nothing on the rope yet: real assets to try it with. */
@Composable
private fun Starters(home: Home) {
    val some = remember(home.market) { listOf("BTC", "ETH", "AAVE", "NVDA").mapNotNull { t -> home.market.firstOrNull { it.asset.ticker == t } } }
    if (some.isEmpty()) return
    Words("Or start with one of these", type(17, 560, color = Soft), Modifier.padding(start = 20.dp, top = 6.dp, bottom = 12.dp))
    for (pair in some.chunked(2)) Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp), Arrangement.spacedBy(10.dp)) {
        for (q in pair) {
            val g = q.source.periods.last().growth ?: 0.0
            val color = if (g > 0) Status.ALIVE.color else Status.DEAD.color
            Column(Modifier.weight(1f).press(label = "Check") { home.open(q.asset) }.background(Raised, RoundedCornerShape(24.dp)).padding(18.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Words(q.asset.ticker, type(22, 780, 112f))
                    Words(change(g), type(16, 680, color = color))
                }
                Thread(q.source.periods.map { it.usd }, color, Modifier.padding(top = 10.dp).fillMaxWidth().height(40.dp))
            }
        }
    }
}

@Composable
private fun EmptyTag(text: String, onAdd: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().press(onClick = onAdd).clip(Tag()).background(Night).drawBehind {
            drawOutline(Tag(hole = false).createOutline(size, layoutDirection, this), Snow, style = Stroke(4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 8.dp.toPx()))))
            drawCircle(Snow, 7.dp.toPx(), Offset(size.width / 2, HOLE.toPx()), style = Stroke(2.dp.toPx()))
        }.padding(start = 22.dp, end = 22.dp, top = 40.dp, bottom = 24.dp),
    ) {
        Words(text, type(18, 520))
        Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Canvas(Modifier.size(44.dp)) {
                drawCircle(Snow)
                val arm = 9.dp.toPx()
                drawLine(Ink, center - Offset(arm, 0f), center + Offset(arm, 0f), 3.dp.toPx(), StrokeCap.Round)
                drawLine(Ink, center - Offset(0f, arm), center + Offset(0f, arm), 3.dp.toPx(), StrokeCap.Round)
            }
            Words("Check a reason", type(20, 700, 108f))
        }
    }
}
