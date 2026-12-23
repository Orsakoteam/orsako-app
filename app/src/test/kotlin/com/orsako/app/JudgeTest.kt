package com.orsako.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

fun resource(name: String) = object {}.javaClass.getResource("/$name")!!.readText()

/** The phone must say exactly what the website says, on the same numbers. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class JudgeTest {
    @Test
    fun saysTheSameAsTheWebsite() {
        val all = JSONObject(resource("judge.json"))
        val list = all.getJSONArray("sources")
        val sources = (0 until list.length()).map(list::getJSONObject).associate { it.getString("id") to readSource(it) }
        val cases = all.getJSONArray("cases")
        assertTrue(cases.length() > 400)
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val source = sources.getValue(c.getString("source"))
            val reason = readReason(c.getJSONObject("reason"))
            val v = judge(reason, source.periods, c.getString("today"))
            val name = "case $i, ${reason.statement}"
            assertEquals(name, c.getString("status"), v.status.name)
            assertEquals(name, c.getString("why"), v.why)
            assertEquals(name, if (c.isNull("next")) null else c.getString("next"), nextOn(source.evidence, source.periods))

            val above = reason.test.above
            val rule = if (reason.test.dollars) Rule.ABOVE else if (above < 0) Rule.FALL else Rule.GROW
            assertEquals(name, reason.statement, makeReason("X", source.evidence, rule, if (rule == Rule.FALL) -above else above, reason.since).statement)
        }
    }

    @Test
    fun keepsReasonsOnDisk() {
        val file = java.io.File.createTempFile("reasons", ".json")
        val e = Evidence("sec", "Tesla", "revenue", every = "quarter")
        val k = Kept(Asset("stock:TSLA", "TSLA", "Tesla"), "revenue", makeReason("TSLA", e, Rule.FALL, 2.5, "2026-12-24"), Status.WEAKENED)
        Shelf(file).write(listOf(k))
        assertEquals(listOf(k), Shelf(file).read())
    }
}
