package com.orsako.app

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp

private enum class Show(val label: String) { ALL("All"), CRYPTO("Crypto"), STOCKS("Stocks"), ROBINHOOD("On Robinhood"), GROWING("Growing"), SHRINKING("Shrinking") }

private fun growth(q: Quote) = q.source.periods.lastOrNull()?.growth

@Composable
fun MarketScreen(home: Home) {
    var text by rememberSaveable { mutableStateOf("") }
    var show by rememberSaveable { mutableStateOf(Show.ALL) }
    val found = remember(text, home.assets) { rank(home.assets, text) }
    val quotes = remember(home.market) { home.market.associateBy { it.asset.id } }
    val rows = remember(show, home.market) {
        home.market.filter { q ->
            when (show) {
                Show.ALL -> true
                Show.CRYPTO -> q.asset.kind == Kind.CRYPTO
                Show.STOCKS -> q.asset.kind == Kind.STOCK
                Show.ROBINHOOD -> q.asset.onRobinhood
                Show.GROWING -> (growth(q) ?: 0.0) > 0
                Show.SHRINKING -> (growth(q) ?: 0.0) < 0
            }
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Words("What do you hold?", type(46, 780, 112f), Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp))
            Search(text) { text = it }
        }
        if (text.isBlank()) {
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                    for (s in Show.entries) Choice(s.label, s == show) { show = s }
                }
                val up = home.market.count { (growth(it) ?: 0.0) > 0 }
                val line = if (home.market.isEmpty()) home.trouble ?: "Reading the newest numbers." else "$up of ${home.market.size} are growing."
                Words(line, type(16, 520, color = Soft), Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp))
            }
            items(rows, key = { it.asset.id }) { q -> AssetRow(q.asset, q) { home.open(q.asset) } }
        } else {
            if (found.isEmpty()) item {
                val line = if (home.assets.isEmpty()) home.trouble ?: "Reading the list of coins and stocks." else "Nothing is called “${text.trim()}”. Try a ticker, like AAVE or NVDA."
                Words(line, type(18, 520, color = Soft), Modifier.padding(20.dp))
            }
            items(found, key = { it.id }) { a -> AssetRow(a, quotes[a.id]) { home.open(a) } }
        }
    }
}

@Composable
private fun Search(text: String, onText: (String) -> Unit) {
    BasicTextField(
        text, onText,
        Modifier.padding(horizontal = 16.dp, vertical = 18.dp).fillMaxWidth().semantics { contentDescription = "Search a coin or a stock" },
        singleLine = true,
        textStyle = type(20, 560),
        cursorBrush = SolidColor(Status.ALIVE.color),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Search),
        decorationBox = { field ->
            Box(Modifier.background(Raised, RoundedCornerShape(20.dp)).padding(horizontal = 20.dp, vertical = 18.dp)) {
                if (text.isEmpty()) Words("Search 8,000 coins and stocks", type(20, 480, color = Soft), lines = 1)
                field()
            }
        },
    )
}

@Composable
private fun AssetRow(a: Asset, q: Quote?, onOpen: () -> Unit) {
    val g = q?.let(::growth)
    val color = if (g == null) Soft else if (g > 0) Status.ALIVE.color else Status.DEAD.color
    Row(Modifier.fillMaxWidth().press(onClick = onOpen).padding(horizontal = 20.dp, vertical = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Words(a.ticker, type(22, 760, 112f), lines = 1)
            Words(q?.let { "${a.name}, ${it.source.evidence.measure.substringBefore(" paid")}" } ?: a.name, type(15, color = Soft), Modifier.padding(top = 1.dp), 1)
        }
        if (q != null) {
            Thread(q.source.periods.map { it.usd }, color, Modifier.width(76.dp).height(38.dp))
            Box(Modifier.widthIn(min = 78.dp), Alignment.CenterEnd) { Words(g?.let(::change) ?: "New", type(18, 680, color = color), lines = 1) }
        }
    }
}
