@file:OptIn(ExperimentalLayoutApi::class)

package com.orsako.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.math.MathContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

private val DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
val MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)
fun String.nice(how: DateTimeFormatter = DAY) = LocalDate.parse(this).format(how)
private fun round2(n: Double) = BigDecimal(n).round(MathContext(2)).toDouble()

private val ISO = Regex("\\d{4}-\\d{2}-\\d{2}")

private const val SHOWN = 10

private enum class Part { MEASURE, RULE, LIMIT }

/** The answer is a block of color that follows the reason while it changes. */
@Composable
fun CheckScreen(home: Home, d: Draft) {
    val source = d.source
    val reason = d.reason
    val verdict = if (source != null && reason != null) judge(reason, source.periods, today()) else null
    val color by animateColorAsState(verdict?.status?.color ?: Edge, tween(260), label = "answer")
    val touch = LocalHapticFeedback.current
    val context = LocalContext.current
    val side = Modifier.padding(horizontal = 26.dp)

    Column(Modifier.fillMaxSize().background(Night).systemBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
            Column(Modifier.padding(horizontal = 8.dp).fillMaxWidth().background(color, RoundedCornerShape(34.dp)).padding(bottom = 16.dp)) {
                val front = if (verdict == null) Snow else Ink
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Words(d.asset.name, type(17, 640, color = front), Modifier.weight(1f), 1)
                    Close(front) { home.draft = null }
                }
                if (source == null || reason == null || verdict == null) {
                    Words(d.trouble ?: "Reading what ${d.asset.name} published.", type(30, 700, 108f), Modifier.padding(start = 20.dp, end = 20.dp, top = 40.dp, bottom = 24.dp))
                } else {
                    Sentence(d, reason, source)
                    Answer(verdict.status)
                }
            }
            if (source == null || reason == null || verdict == null) {
                if (d.trouble != null) Row(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp)) {
                    Action("Try again") { home.find(d) }
                    Action("Pick another", back = Raised, front = Snow) { home.draft = null; home.tab = Tab.MARKET }
                }
            } else {
                Chart(d, reason, source, color)
                val held = source.periods.takeLast(SHOWN).mapNotNull { if (reason.test.dollars) it.usd else it.growth }
                Words(verdict.why.replace(ISO) { it.value.nice() }, type(18, 520), side.padding(top = 22.dp))
                Words("It held in ${held.count { it > reason.test.above }} of the last ${held.size} ${source.evidence.per}s. Two misses in a row break it.", type(16, color = Soft), side.padding(top = 10.dp))
                nextOn(source.evidence, source.periods)?.let { Words("The next number comes around ${it.nice()}.", type(16, color = Soft), side.padding(top = 10.dp)) }
                Words(
                    "See the source", type(16, 640).copy(textDecoration = TextDecoration.Underline),
                    Modifier.padding(start = 14.dp, top = 2.dp).press { context.visit((verdict.period ?: source.periods.last()).proof) }.padding(horizontal = 12.dp, vertical = 13.dp),
                )
            }
        }
        if (source != null && verdict != null) Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp)) {
            if (d.kept == null) Action("Keep this reason", Modifier.fillMaxWidth()) { touch.performHapticFeedback(HapticFeedbackType.Confirm); home.keep(d) }
            else Action("Take it off the rope", Modifier.fillMaxWidth(), Raised, Snow) { home.drop(d.kept) }
        }
    }
}

@Composable
private fun Close(color: Color, onClick: () -> Unit) = Canvas(Modifier.press(label = "Close", onClick = onClick).size(48.dp).semantics { contentDescription = "Close" }) {
    val arm = 8.dp.toPx()
    for (s in listOf(1f, -1f)) drawLine(color, center + Offset(-arm, -arm * s), center + Offset(arm, arm * s), 3.dp.toPx(), StrokeCap.Round)
}

/** The reason as a sentence. The parts you can change are the parts you can touch. */
@Composable
private fun Sentence(d: Draft, reason: Reason, source: Source) {
    val style = type(25, 600, 104f, Ink).copy(lineHeight = 34.sp)
    val room = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)
    val e = source.evidence
    if (d.kept != null) {
        Words(reason.statement, style, room)
        Words("Kept since ${reason.since.nice()}", type(15, 560, color = Ink), Modifier.padding(start = 20.dp, top = 8.dp))
        return
    }
    var open by remember { mutableStateOf<Part?>(null) }
    val (rule, limit) = words(e, d.rule, d.amount)
    val look = TextLinkStyles(SpanStyle(background = Color.White.copy(alpha = 0.42f), textDecoration = TextDecoration.Underline))
    val text = buildAnnotatedString {
        fun part(p: Part, said: String) = withLink(LinkAnnotation.Clickable(p.name, look) { open = if (open == p) null else p }) { append(said) }
        append("${d.asset.verb} ${d.asset.ticker} because ")
        part(Part.MEASURE, e.about)
        append(" ")
        part(Part.RULE, rule)
        if (limit.isNotEmpty()) {
            append(" ")
            part(Part.LIMIT, limit)
        }
        append(".")
    }
    BasicText(text, room, style)
    AnimatedVisibility(open != null) {
        FlowRow(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            when (open) {
                Part.MEASURE -> for (key in d.found.keys) Choice(d.asset.kind.measures.getValue(key), key == d.key) { d.measure(key) }
                Part.RULE -> for (r in Rule.entries) if (r != Rule.ABOVE || e.currency == null) Choice(if (e.many) r.more else r.one, r == d.rule) { d.rule(r) }
                Part.LIMIT -> for (n in choices(source, d.rule)) Choice(if (d.rule == Rule.ABOVE) amount(e, n) else "${plain(n)}%", n == d.amount) { d.amount = n }
                null -> {}
            }
        }
    }
}

private fun choices(s: Source, rule: Rule): List<Double> {
    if (rule != Rule.ABOVE) return listOf(0.0, 5.0, 10.0, 25.0, 50.0, 100.0)
    val last = s.periods.last().usd
    return listOf(0.25, 0.5, 0.75, 0.9, 1.0).map { round2(last * it) }.distinct()
}

/** Stretches or shrinks into its new width when the status changes. */
@Composable
private fun Answer(status: Status) {
    val stretch = remember { Animatable(1f) }
    var before by remember { mutableFloatStateOf(status.width) }
    LaunchedEffect(status) {
        if (before == status.width) return@LaunchedEffect
        stretch.snapTo(before / status.width)
        before = status.width
        stretch.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 320f))
    }
    BasicText(
        status.label,
        Modifier.padding(start = 17.dp, end = 17.dp, top = 12.dp).fillMaxWidth().semantics { heading() }.graphicsLayer {
            transformOrigin = TransformOrigin(0f, 0.5f)
            scaleX = stretch.value
        },
        type(108, 880, status.width, Ink).copy(letterSpacing = (-3).sp),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(40.sp, 108.sp, 1.sp),
    )
}

/** The published numbers as knots in a rope, and the limit as a line that the finger moves. */
@Composable
private fun Chart(d: Draft, reason: Reason, source: Source, color: Color) {
    val dollars = reason.test.dollars
    val periods = source.periods.takeLast(SHOWN).filter { dollars || it.growth != null }
    if (periods.size < 2) return
    val values = periods.map { if (dollars) it.usd else it.growth!! }
    val low = if (dollars) minOf(0.0, values.min()) else minOf(-15.0, values.min())
    val high = if (dollars) values.max() else maxOf(15.0, values.max())
    val pad = (high - low) * 0.1
    val limit = reason.test.above
    val now by rememberUpdatedState(limit)
    val measurer = rememberTextMeasurer()
    val touch = LocalHapticFeedback.current
    val label = if (dollars) amount(source.evidence, limit) else change(limit).replace(".0%", "%")
    val spoken = "${values.size} published numbers, from ${periods.first().end.nice(MONTH)} to ${periods.last().end.nice(MONTH)}. The limit is $label."
    fun part(v: Double) = ((high + pad - v) / (high - low + 2 * pad)).toFloat().coerceIn(0.08f, 0.92f)

    fun move(to: Double) {
        val passed = values.count { it > now }
        if (dollars) {
            d.amount = round2(to.coerceAtLeast(0.0))
        } else {
            val step = if (high - low > 200) 5.0 else 1.0
            val n = round(to.coerceIn(low - pad, high + pad) / step) * step
            // Below zero the sentence turns around: from "grows by" to "does not fall by".
            d.rule = if (n < 0) Rule.FALL else Rule.GROW
            d.amount = abs(n)
        }
        val above = d.reason?.test?.above ?: return
        if (values.count { it > above } != passed) touch.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }

    Canvas(
        Modifier.padding(top = 18.dp).fillMaxWidth().height(230.dp).semantics { contentDescription = spoken }.then(
            if (d.kept != null) Modifier else Modifier.pointerInput(source, dollars) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val off = down.position.y - part(now) * size.height
                    // Only the line itself moves. Anywhere else the finger scrolls the page.
                    if (abs(off) > 34.dp.toPx()) return@awaitEachGesture
                    down.consume()
                    touch.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    verticalDrag(down.id) {
                        it.consume()
                        move(high + pad - (it.position.y - off) / size.height * (high - low + 2 * pad))
                    }
                }
            },
        ),
    ) {
        val left = 32.dp.toPx()
        val right = size.width - 104.dp.toPx()
        val points = values.mapIndexed { i, v -> Offset(left + (right - left) * i / (values.size - 1), part(v) * size.height) }
        val at = part(limit) * size.height
        if (!dollars && limit != 0.0) drawLine(Edge, Offset(0f, part(0.0) * size.height), Offset(size.width, part(0.0) * size.height), 1.5.dp.toPx())
        drawRect(color.copy(alpha = 0.13f), Offset.Zero, Size(size.width, at))
        drawLine(color, Offset(0f, at), Offset(size.width, at), 3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 7.dp.toPx())))
        rope(smooth(points))
        points.forEachIndexed { i, p ->
            val r = (if (i == points.lastIndex) 13f else 8.5f).dp.toPx()
            drawCircle(Snow, r, p)
            // A knot that slipped below the line is empty.
            drawCircle(if (values[i] > limit) color else Night, r * 0.6f, p)
        }
        val said = measurer.measure(label, type(17, 720, color = Ink), maxLines = 1)
        val box = Size(said.size.width + 28.dp.toPx(), 44.dp.toPx())
        val corner = Offset(size.width - box.width - 12.dp.toPx(), (at - box.height / 2).coerceIn(0f, size.height - box.height))
        drawRoundRect(color, corner, box, CornerRadius(15.dp.toPx()))
        drawText(said, topLeft = corner + Offset(14.dp.toPx(), (box.height - said.size.height) / 2))
    }
    Row(Modifier.fillMaxWidth().padding(start = 26.dp, end = 80.dp, top = 8.dp), Arrangement.SpaceBetween) {
        Words(periods.first().end.nice(MONTH), type(14, 520, color = Soft))
        Words(periods.last().end.nice(MONTH), type(14, 520, color = Soft))
    }
    if (d.kept == null) Words("Slide the line to move your limit.", type(16, 560), Modifier.padding(start = 26.dp, top = 12.dp))
}
