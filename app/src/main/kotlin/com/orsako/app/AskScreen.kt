package com.orsako.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

private val STARTERS = listOf("Is Aave earning more than last month?", "Are people still paying to use Ethereum?", "I hold NVDA because of data centers. Is that still true?")

@Composable
fun AskScreen(home: Home) {
    val list = rememberLazyListState()
    LaunchedEffect(home.said.size, home.waiting) { if (home.said.isNotEmpty()) list.animateScrollToItem(home.said.size + 1) }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, PaddingValues(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Words("Ask about a number.", type(46, 780, 112f), Modifier.padding(horizontal = 4.dp))
                Words("The AI reads the published numbers, and our rule checks what it says.", type(17, color = Soft), Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 8.dp))
            }
            if (home.said.isEmpty()) itemsIndexed(STARTERS) { _, s ->
                Box(Modifier.fillMaxWidth().press { home.ask(s) }.background(Raised, RoundedCornerShape(22.dp)).padding(20.dp)) { Words(s, type(19, 580)) }
            }
            itemsIndexed(home.said) { i, s -> Message(s) { home.report(i) } }
            if (home.waiting) item { Words("${home.model?.name ?: "The AI"} is reading the numbers.", type(16, color = Soft), Modifier.padding(4.dp).semantics { liveRegion = LiveRegionMode.Polite }) }
        }
        if (home.models.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            for (m in home.models) Choice(m.name, m == home.model) { home.model = m }
        }
        Write(home)
    }
}

@Composable
private fun Message(s: Said, onReport: () -> Unit) {
    if (s.me) {
        Box(Modifier.fillMaxWidth().padding(start = 48.dp), Alignment.CenterEnd) {
            Box(Modifier.background(Snow, RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp)).padding(horizontal = 18.dp, vertical = 13.dp)) { Words(s.text, type(17, 540, color = Ink)) }
        }
        return
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
        SelectionContainer { Words(s.text, type(18, 460, color = if (s.failed) Status.WEAKENED.color else Snow)) }
        for ((statement, status) in s.reply?.checks.orEmpty()) {
            Column(Modifier.padding(top = 14.dp).fillMaxWidth().clip(Tag(20f)).background(status.color).padding(start = 18.dp, end = 18.dp, top = 30.dp, bottom = 16.dp)) {
                Words(status.label, type(28, 840, status.width, Ink))
                Words(statement, type(16, 540, color = Ink), Modifier.padding(top = 4.dp))
            }
        }
        val ours = s.reply?.notOurs.orEmpty()
        if (ours.isNotEmpty()) Words("Not in our numbers, so check it yourself: ${ours.joinToString(", ")}", type(15, color = Status.WEAKENED.color), Modifier.padding(top = 12.dp))
        if (!s.failed) {
            if (s.reported) Words("Reported. We will read this answer.", type(14, color = Soft), Modifier.padding(vertical = 14.dp))
            else Words("Report this answer", type(14, 520, color = Soft).copy(textDecoration = TextDecoration.Underline), Modifier.press(onClick = onReport).padding(vertical = 14.dp))
        }
    }
}

@Composable
private fun Write(home: Home) {
    var text by rememberSaveable { mutableStateOf("") }
    val ready = text.isNotBlank() && !home.waiting && home.model != null
    Row(Modifier.fillMaxWidth().padding(16.dp).background(Raised, RoundedCornerShape(26.dp)).padding(6.dp), Arrangement.spacedBy(6.dp), Alignment.Bottom) {
        BasicTextField(
            text, { text = it.take(2000) },
            Modifier.weight(1f).heightIn(min = 48.dp).padding(start = 14.dp, top = 12.dp, bottom = 10.dp).semantics { contentDescription = "Your question" },
            textStyle = type(18, 500),
            maxLines = 5,
            cursorBrush = SolidColor(Status.ALIVE.color),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
            decorationBox = { field ->
                if (text.isEmpty()) Words("Ask in any language", type(18, 460, color = Soft), lines = 1)
                field()
            },
        )
        Canvas(Modifier.press(label = "Send", enabled = ready) { home.ask(text); text = "" }.size(48.dp).background(if (ready) Snow else Edge, CircleShape).semantics { contentDescription = "Send" }) {
            val a = 8.dp.toPx()
            val color = if (ready) Ink else Soft
            val arrow = Path().apply { moveTo(center.x - a, center.y - a * 0.1f); lineTo(center.x, center.y - a); lineTo(center.x + a, center.y - a * 0.1f) }
            drawPath(arrow, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawLine(color, Offset(center.x, center.y - a), Offset(center.x, center.y + a), 3.dp.toPx(), StrokeCap.Round)
        }
    }
}
