package com.orsako.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class Tab(val label: String) { REASONS("My reasons"), MARKET("Market"), ASK("Ask AI"), MORE("More") }

/** One reason while it is being written. */
class Draft(val asset: Asset, val kept: Kept? = null) {
    var found by mutableStateOf<Map<String, Source>>(emptyMap())
    var trouble by mutableStateOf<String?>(null)
    var key by mutableStateOf(kept?.key)
    var rule by mutableStateOf(Rule.GROW)
    var amount by mutableStateOf(0.0)

    val source get() = key?.let(found::get)
    val reason get() = kept?.reason ?: source?.let { makeReason(asset.ticker, it.evidence, rule, amount, today(), verb = asset.verb) }

    fun show(all: Map<String, Source>) {
        found = all
        if (key == null) key = best(asset.kind, all)
        trouble = if (source == null) "Nobody publishes numbers for ${asset.name} that we can check. A reason without a number is only a feeling." else null
    }

    fun measure(next: String) {
        key = next
        if (rule == Rule.ABOVE && source?.evidence?.currency != null) rule = Rule.GROW
        source?.let { amount = firstLimit(it, rule) }
    }

    fun rule(next: Rule) {
        rule = next
        source?.let { amount = firstLimit(it, next) }
    }
}

data class Said(val me: Boolean, val text: String, val reply: Reply? = null, val failed: Boolean = false, val reported: Boolean = false)

class Home(private val orsako: Orsako, private val shelf: Shelf, private val scope: CoroutineScope) {
    var tab by mutableStateOf(Tab.REASONS)
    var draft by mutableStateOf<Draft?>(null)
    var market by mutableStateOf<List<Quote>>(emptyList())
    var assets by mutableStateOf<List<Asset>>(emptyList())
    var models by mutableStateOf<List<Ai>>(emptyList())
    var model by mutableStateOf<Ai?>(null)
    var trouble by mutableStateOf<String?>(null)
    val kept = mutableStateListOf<Kept>()
    val numbers = mutableStateMapOf<String, Source>()
    val said = mutableStateListOf<Said>()
    var waiting by mutableStateOf(false)
    private var loading: Job? = null

    init { kept += shelf.read() }

    fun verdict(k: Kept): Verdict = numbers[k.reason.id]?.let { judge(k.reason, it.periods, today()) } ?: Verdict(k.seen ?: Status.UNKNOWN, "Reading the newest numbers.")

    fun load() {
        if (loading?.isActive == true) return
        trouble = null
        loading = scope.launch {
            launch { attempt { orsako.market { market = it } } }
            launch { attempt { orsako.assets { assets = it } } }
            launch { attempt { orsako.models { models = it; if (model == null) model = it.firstOrNull() } } }
            for (k in kept.toList()) launch { attempt { orsako.numbers(k.asset, listOf(k.key))[k.key]?.let { settle(k, it) } } }
        }
    }

    private suspend fun attempt(work: suspend () -> Unit) = try { work() } catch (e: Trouble) { trouble = e.message }

    private fun settle(k: Kept, source: Source) {
        numbers[k.reason.id] = source
        val status = judge(k.reason, source.periods, today()).status
        change { all -> all.map { if (it.reason.id == k.reason.id) it.copy(seen = status) else it } }
    }

    private fun change(how: (List<Kept>) -> List<Kept>) {
        val next = how(shelf.read())
        if (next == kept.toList()) return
        shelf.write(next)
        kept.clear()
        kept += next
    }

    fun open(asset: Asset, k: Kept? = null) {
        val d = Draft(asset, k)
        market.firstOrNull { it.asset.id == asset.id }?.takeIf { k == null }?.let { q ->
            asset.kind.measures.entries.firstOrNull { it.value == q.source.evidence.measure }?.let { d.show(mapOf(it.key to q.source)) }
        }
        if (k != null) numbers[k.reason.id]?.let { d.show(mapOf(k.key to it)) }
        draft = d
        find(d)
    }

    fun find(d: Draft) {
        d.trouble = null
        scope.launch {
            try {
                d.show(if (d.kept != null) orsako.numbers(d.asset, listOf(d.kept.key)) else orsako.numbers(d.asset))
            } catch (e: Trouble) {
                if (d.source == null) d.trouble = e.message
            }
        }
    }

    fun keep(d: Draft) {
        val source = d.source ?: return
        val reason = d.reason ?: return
        val k = Kept(d.asset, d.key!!, reason)
        numbers[reason.id] = source
        change { listOf(k.copy(seen = judge(reason, source.periods, today()).status)) + it }
        draft = null
        tab = Tab.REASONS
    }

    fun drop(k: Kept) {
        change { all -> all.filter { it.reason.id != k.reason.id } }
        numbers.remove(k.reason.id)
        draft = null
    }

    fun ask(text: String) {
        val m = model ?: return
        if (waiting || text.isBlank()) return
        said += Said(true, text.trim())
        waiting = true
        scope.launch {
            try {
                // A question that got no answer is not part of the talk.
                val talk = said.filterIndexed { i, s -> !s.failed && said.getOrNull(i + 1)?.failed != true }.map { it.me to it.text }
                val reply = orsako.ask(m.id, talk.takeLast(11).dropWhile { !it.first })
                said += Said(false, reply.text, reply)
            } catch (e: Trouble) {
                said += Said(false, e.message!!, failed = true)
            } finally {
                waiting = false
            }
        }
    }

    fun report(at: Int) {
        val s = said[at]
        scope.launch {
            val sent = runCatching { orsako.report(model?.id.orEmpty(), said.take(at).lastOrNull { it.me }?.text.orEmpty(), s.text) }.isSuccess
            if (sent) said[at] = s.copy(reported = true) else trouble = "The report did not go out. Try again in a minute."
        }
    }
}

fun Context.visit(address: String) { runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address))) } }
