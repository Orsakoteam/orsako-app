package com.orsako.app

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Tests set this to the day their numbers are from. */
internal var today: () -> String = { LocalDate.now(ZoneOffset.UTC).toString() }

enum class Kind(val label: String, val measures: Map<String, String>, val first: List<String>) {
    CRYPTO("Crypto", linkedMapOf("revenue" to "revenue", "fees" to "fees paid by users", "holdersRevenue" to "revenue paid to token holders"), listOf("revenue", "fees")),
    STOCK(
        "Stock",
        linkedMapOf(
            "revenue" to "revenue", "netIncome" to "net income", "operatingIncome" to "operating income", "grossProfit" to "gross profit",
            "operatingCashFlow" to "operating cash flow", "infrastructureSpending" to "infrastructure spending", "research" to "research spending", "buybacks" to "share buybacks",
        ),
        listOf("revenue", "netIncome"),
    ),
    GPU("GPU", linkedMapOf("gpusRented" to "GPUs rented on Akash", "rentPrice" to "rent on Akash"), listOf("gpusRented")),
}

data class Asset(val id: String, val ticker: String, val name: String, val onRobinhood: Boolean = false) {
    val kind get() = if (id.startsWith("crypto:")) Kind.CRYPTO else if (id.startsWith("gpu:")) Kind.GPU else Kind.STOCK
    /** Nobody keeps a GPU in a portfolio, but people do depend on what it costs. */
    val verb get() = if (kind == Kind.GPU) "I count on" else "I hold"
}

data class Quote(val asset: Asset, val source: Source)

/** Bitcoin has no revenue of its own, but people pay fees to use it. So: the first number that can be judged. */
fun best(kind: Kind, found: Map<String, Source>): String? {
    val order = kind.first + kind.measures.keys
    return order.firstOrNull { found[it]?.periods?.last()?.growth != null } ?: order.firstOrNull { it in found }
}
data class Ai(val id: String, val name: String, val maker: String)
data class Kept(val asset: Asset, val key: String, val reason: Reason, val seen: Status? = null)
data class Reply(val text: String, val checks: List<Pair<String, Status>>, val notOurs: List<String>)

class Trouble(message: String) : Exception(message)

private fun <T> JSONArray.list(read: (JSONObject) -> T): List<T> = (0 until length()).map { read(getJSONObject(it)) }
private fun JSONObject.text(key: String): String? = if (isNull(key)) null else getString(key)

fun readEvidence(o: JSONObject) = Evidence(o.getString("source"), o.getString("name"), o.getString("measure"), o.text("every"), o.text("unit"), o.text("gpu"), o.text("currency"))
fun readSource(o: JSONObject) = Source(
    readEvidence(o.getJSONObject("evidence")),
    o.getJSONArray("periods").list { Period(it.getString("end"), it.getString("knownOn"), it.getDouble("usd"), if (it.isNull("growthPct")) null else it.getDouble("growthPct"), it.getString("proofUrl")) },
)
fun readReason(o: JSONObject): Reason {
    val test = o.getJSONObject("test")
    return Reason(
        o.getString("id"), o.getString("asset"), o.getString("statement"), readEvidence(o.getJSONObject("evidence")),
        Test(test.getString("metric") == "usd", test.getDouble("above")), o.getString("registeredOn"), o.getString("expiresOn"), o.getInt("failuresToKill"),
    )
}
private fun writeReason(r: Reason) = JSONObject()
    .put("id", r.id).put("asset", r.asset).put("statement", r.statement).put("failuresToKill", r.failuresToKill).put("registeredOn", r.since).put("expiresOn", r.until)
    .put("test", JSONObject().put("metric", if (r.test.dollars) "usd" else "growthPct").put("above", r.test.above))
    .put("evidence", r.evidence.run { JSONObject().put("source", source).put("name", name).put("measure", measure).putOpt("every", every).putOpt("unit", unit).putOpt("gpu", gpu).putOpt("currency", currency) })

fun readMarket(text: String): List<Quote> {
    val o = JSONObject(text)
    val sources = o.getJSONArray("sources").list { it.getString("id").substringBefore("|") to readSource(it) }.toMap()
    return o.getJSONArray("rows").list { Asset(it.getString("id"), it.getString("ticker"), it.getString("name"), it.optBoolean("onRobinhood")) }
        .mapNotNull { a -> sources[a.id]?.let { Quote(a, it) } }
}

/** Reads from orsako.com. What was read last stays on the phone, so the app also opens without a connection. */
class Orsako(private val files: File) {
    constructor(context: Context) : this(context.filesDir)

    private suspend fun send(path: String, body: JSONObject? = null): String = withContext(Dispatchers.IO) {
        val c = URL("https://app.orsako.com$path").openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 12_000
            c.readTimeout = if (path == "/api/chat") 120_000 else 40_000
            if (body != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.setRequestProperty("Sec-Fetch-Site", "same-origin")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val text = (if (c.responseCode < 400) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (c.responseCode >= 400) throw Trouble(runCatching { JSONObject(text).getString("error") }.getOrDefault("Orsako did not answer. Try again in a minute."))
            text
        } catch (e: java.io.IOException) {
            throw Trouble("The numbers did not load. Check your connection and try again.")
        } finally {
            c.disconnect()
        }
    }

    /** An answer in a shape we do not know must not close the app. */
    private suspend fun <T> understand(work: suspend () -> T): T = try {
        work()
    } catch (e: JSONException) {
        throw Trouble("Orsako answered in a way this version does not understand. Look for an update.")
    }

    private suspend fun <T> kept(name: String, read: (String) -> T, show: (T) -> Unit) {
        val file = File(files, name)
        val old = withContext(Dispatchers.IO) { runCatching { read(file.readText()) }.getOrNull() }
        if (old != null) show(old)
        try {
            val text = send("/$name")
            show(understand { withContext(Dispatchers.Default) { read(text) } })
            withContext(Dispatchers.IO) { file.writeText(text) }
        } catch (e: Trouble) {
            if (old == null) throw e
        }
    }

    suspend fun market(show: (List<Quote>) -> Unit) = kept("market.json", ::readMarket, show)

    suspend fun assets(show: (List<Asset>) -> Unit) = kept("assets.json", { text ->
        val all = JSONArray(text)
        (0 until all.length()).map { i -> all.getJSONArray(i).run { Asset(getString(0), getString(1), getString(2), getInt(3) == 1) } }
    }, show)

    suspend fun models(show: (List<Ai>) -> Unit) = kept("data.json", { JSONObject(it).getJSONArray("models").list { m -> Ai(m.getString("id"), m.getString("name"), m.getString("maker")) } }, show)

    /** Everything published about this asset, by the name of the measure. */
    suspend fun numbers(asset: Asset, keys: Collection<String> = asset.kind.measures.keys): Map<String, Source> = understand {
        val body = JSONObject().put("ids", JSONArray(keys.map { "${asset.id}|$it" }))
        val got = JSONObject(send("/api/numbers", body)).getJSONArray("sources").list(::readSource).filter { it.periods.isNotEmpty() }.associateBy { it.evidence.measure }
        keys.mapNotNull { key -> got[asset.kind.measures[key]]?.let { key to it } }.toMap()
    }

    /** Tells us that an answer was wrong or harmful. Sent only when someone asks for it. */
    suspend fun report(model: String, question: String, answer: String) {
        send("/api/report", JSONObject().put("model", model).put("question", question.take(2000)).put("answer", answer.take(8000)))
    }

    suspend fun ask(model: String, said: List<Pair<Boolean, String>>): Reply = understand {
        val messages = JSONArray(said.map { (me, text) -> JSONObject().put("role", if (me) "user" else "assistant").put("content", text.take(2000)) })
        val o = JSONObject(send("/api/chat", JSONObject().put("model", model).put("messages", messages)))
        val sources = o.optJSONArray("sources")?.list { it.getString("id") to readSource(it) }.orEmpty().toMap()
        val checks = o.optJSONArray("checks")?.list { it }.orEmpty().filter { it.getString("kind") == "rule" }.mapNotNull { c ->
            val s = sources[c.getString("sourceId")] ?: return@mapNotNull null
            val test = c.getJSONObject("test")
            val dollars = test.getString("metric") == "usd"
            val above = test.getDouble("above")
            val rule = if (dollars) Rule.ABOVE else if (above < 0) Rule.FALL else Rule.GROW
            val r = makeReason(c.text("asset") ?: s.evidence.name, s.evidence, rule, if (rule == Rule.FALL) -above else above, today())
            r.statement to judge(r, s.periods, today()).status
        }
        Reply(o.getString("text"), checks, o.optJSONArray("notOurs")?.let { a -> (0 until a.length()).map(a::getString) }.orEmpty())
    }
}

/** The reasons of this phone. They are only ever saved here. */
class Shelf(private val file: File) {
    constructor(context: Context) : this(File(context.filesDir, "reasons.json"))

    fun read(): List<Kept> = runCatching {
        JSONArray(file.readText()).list { o ->
            val a = o.getJSONObject("asset")
            Kept(Asset(a.getString("id"), a.getString("ticker"), a.getString("name")), o.getString("key"), readReason(o.getJSONObject("reason")), o.text("seen")?.let(Status::valueOf))
        }
    }.getOrDefault(emptyList())

    fun write(all: List<Kept>) {
        val text = JSONArray(all.map { k ->
            JSONObject().put("asset", JSONObject().put("id", k.asset.id).put("ticker", k.asset.ticker).put("name", k.asset.name)).put("key", k.key).put("reason", writeReason(k.reason)).putOpt("seen", k.seen?.name)
        }).toString()
        // Written next to it first, so a phone that stops halfway keeps the old list.
        val next = File(file.path + ".new")
        next.writeText(text)
        next.renameTo(file)
    }
}

/** Best matches first. With the same ticker the coin comes before a fund that only holds it. */
fun rank(all: List<Asset>, text: String, most: Int = 40): List<Asset> {
    fun simple(s: String) = s.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
    val q = simple(text)
    val ticker = text.trim().removePrefix("$").uppercase()
    if (q.isEmpty()) return emptyList()
    return all.mapNotNull { a ->
        val name = simple(a.name)
        val n = when {
            a.ticker == ticker -> 0
            name == q -> 1
            name.startsWith(q) -> 2
            a.ticker.startsWith(ticker) -> 3
            q.length > 2 && name.contains(" $q") -> 4
            else -> return@mapNotNull null
        }
        n to a
    }.sortedWith(compareBy({ it.first }, { !it.second.onRobinhood }, { it.second.kind != Kind.CRYPTO }, { it.second.ticker.length })).take(most).map { it.second }
}
