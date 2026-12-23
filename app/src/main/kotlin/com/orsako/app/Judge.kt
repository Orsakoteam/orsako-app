package com.orsako.app

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate
import java.util.UUID
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.round

// The same rule as src/reasons/judge.ts, written again so that a reason never leaves the phone.
// JudgeTest compares the two on more than 400 real cases.

enum class Status(val label: String) { ALIVE("Alive"), WEAKENED("Weakened"), DEAD("Dead"), EXPIRED("Expired"), UNKNOWN("Unknown") }

data class Evidence(
    val source: String,
    val name: String,
    val measure: String,
    val every: String? = null,
    val unit: String? = null,
    val gpu: String? = null,
    private val money: String? = null,
) {
    /** Set only when the numbers are not in dollars. */
    val currency get() = if (source == "llama" || source == "akash") null else money
    val per get() = when (source) { "sec" -> every ?: "quarter"; "akash" -> "week"; else -> "month" }
    val about get() = if (source == "akash" && gpu == "all") measure else "$name $measure"
    val many get() = MANY.containsMatchIn(measure)
}

data class Period(val end: String, val knownOn: String, val usd: Double, val growth: Double?, val proof: String)
data class Source(val evidence: Evidence, val periods: List<Period>)
data class Test(val dollars: Boolean, val above: Double)
data class Reason(val id: String, val asset: String, val statement: String, val evidence: Evidence, val test: Test, val since: String, val until: String, val failuresToKill: Int = 2)
data class Verdict(val status: Status, val why: String, val measured: Double? = null, val period: Period? = null)

enum class Rule(val one: String, val more: String) {
    GROW("grows by more than", "grow by more than"),
    FALL("does not fall by more than", "do not fall by more than"),
    ABOVE("stays above", "stay above"),
}

private val MANY = Regex("^(fees|share buybacks|GPUs)")
private val STALE = mapOf("sec" to 200, "llama" to 45, "twse" to 50, "akash" to 21)
private fun day(text: String) = LocalDate.parse(text).toEpochDay()

fun fixed(n: Double, digits: Int): String = BigDecimal(n).setScale(digits, RoundingMode.HALF_UP).toPlainString()

/** 25 and not 25.0, but 2.5 stays 2.5. */
fun plain(n: Double): String = BigDecimal.valueOf(n).stripTrailingZeros().toPlainString().let { if (it == "-0") "0" else it }

fun money(n: Double, currency: String? = null): String {
    val sign = (if (n < 0) "-" else "") + (if (currency != null) "$currency " else "$")
    for ((size, unit) in listOf(1e12 to "T", 1e9 to "B", 1e6 to "M", 1e3 to "K")) if (abs(n) >= size) return sign + fixed(abs(n) / size, 2) + unit
    return sign + fixed(abs(n), 0)
}

fun amount(e: Evidence, n: Double): String = when {
    e.source != "akash" -> money(n, e.currency)
    e.unit == "hour" -> "$${fixed(n, 2)} an hour"
    else -> "${plain(fixed(n, 1).toDouble())} GPUs"
}

fun change(n: Double) = (if (n > 0) "+" else "") + fixed(n, 1) + "%"

fun judge(reason: Reason, periods: List<Period>, today: String): Verdict {
    val known = periods.filter { it.knownOn <= today }
    val latest = known.lastOrNull() ?: return Verdict(Status.UNKNOWN, "No usable data yet.")
    val e = reason.evidence
    if (e.currency != null && reason.test.dollars) return Verdict(Status.UNKNOWN, "${e.name} reports in ${e.currency}, so an amount in dollars cannot be checked. Growth can.")

    val first = max(known.indexOfLast { it.knownOn <= reason.since }, 0)
    var misses = 0
    var verdict: Verdict? = null
    for (p in known.drop(first)) {
        if (p.knownOn > reason.until) break
        val measured = (if (reason.test.dollars) p.usd else p.growth) ?: return Verdict(Status.UNKNOWN, "Nothing to compare ${p.end} with.", period = p)
        val holds = measured > reason.test.above
        misses = if (holds) 0 else misses + 1
        val why = describe(reason, measured, p)
        if (misses >= reason.failuresToKill) return Verdict(Status.DEAD, why, measured, p)
        verdict = Verdict(if (holds) Status.ALIVE else Status.WEAKENED, why, measured, p)
    }
    if (today > reason.until) return Verdict(Status.EXPIRED, "Expired on ${reason.until}.", verdict?.measured, verdict?.period)
    val stale = if (e.source == "sec" && e.every == "year") 500 else STALE.getValue(e.source)
    if (day(today) - day(latest.end) > stale) return Verdict(Status.UNKNOWN, "The latest data ends ${latest.end}, which is too old to judge.")
    return verdict ?: Verdict(Status.UNKNOWN, "No period to judge yet.")
}

private fun describe(reason: Reason, measured: Double, p: Period): String {
    val e = reason.evidence
    val above = reason.test.above
    val start = "${e.name} ${e.measure} in the ${e.per} ending ${p.end} ${if (e.many) "were" else "was"}"
    fun short(n: Double) = amount(e, n).replace(" GPUs", "")
    if (reason.test.dollars) return "$start ${short(measured)}. The reason needs more than ${short(above)}."
    val against = when (e.source) {
        "sec" -> "a year earlier"
        "twse" -> "the same month a year earlier"
        "llama" -> "its daily average for the three months before"
        else -> "the average of the 13 weeks before"
    }
    val needs = if (above < 0) "a fall of less than ${plain(-above)}%" else if (above == 0.0) "growth" else "growth above ${plain(above)}%"
    return "$start ${if (measured < 0) "down" else "up"} ${fixed(abs(measured), 1)}% on $against. The reason needs $needs."
}

/** About when the next number comes out: one period later, with the delay this source had before. */
fun nextOn(e: Evidence, periods: List<Period>): String? {
    if (periods.size < 2) return null
    val last = periods.last()
    fun delay(p: Period) = day(p.knownOn) - day(p.end)
    val year = if (e.per == "quarter") periods.getOrNull(periods.size - 4) else null
    val usual = year?.let(::delay)?.takeIf { it in 1..119 } ?: delay(last)
    val length = when (e.per) { "quarter" -> 91; "year" -> 365; "month" -> 30; else -> 7 }
    return LocalDate.ofEpochDay(day(last.end) + length + usual).toString()
}

/** The rule and its limit in words. Without a limit the rule says it all. */
fun words(e: Evidence, rule: Rule, n: Double): Pair<String, String> {
    val said = when {
        rule == Rule.ABOVE || n != 0.0 -> if (e.many) rule.more else rule.one
        rule == Rule.GROW -> if (e.many) "keep growing" else "keeps growing"
        else -> if (e.many) "do not fall" else "does not fall"
    }
    return said to if (rule == Rule.ABOVE) amount(e, n) else if (n == 0.0) "" else "${plain(n)}%"
}

/** Builds the sentence and the condition together, so they always say the same. */
fun makeReason(ticker: String, e: Evidence, rule: Rule, n: Double, since: String, today: String = since, verb: String = "I hold"): Reason {
    val said = words(e, rule, n).toList().filter { it.isNotEmpty() }.joinToString(" ")
    val above = if (rule == Rule.FALL && n != 0.0) -n else n
    return Reason(UUID.randomUUID().toString(), ticker, "$verb $ticker because ${e.about} $said.", e, Test(rule == Rule.ABOVE, above), since, LocalDate.parse(today).plusYears(1).toString())
}

/** Starts with a limit that means something for this number: growth, or half of the newest amount. */
fun firstLimit(s: Source, rule: Rule): Double {
    if (rule != Rule.ABOVE) return if (rule == Rule.FALL) 10.0 else 0.0
    val last = s.periods.lastOrNull()?.usd
    if (s.evidence.source == "akash") return BigDecimal((last ?: 2.0) * 0.75).round(MathContext(2)).toDouble()
    val half = (last ?: 0.0) / 2
    if (half <= 0) return 1e6
    val step = 10.0.pow(floor(log10(half)))
    return max(round(half / step) * step, 1.0)
}
