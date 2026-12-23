package com.orsako.app

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.MainScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Rule as TestRule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xxhdpi", application = Application::class)
class ScreensTest {
    @get:TestRule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private lateinit var home: Home

    @Before
    fun fill() {
        today = { "2026-12-24" }
        val folder = File(ApplicationProvider.getApplicationContext<Application>().filesDir, System.nanoTime().toString()).apply { mkdirs() }
        home = Home(Orsako(folder), Shelf(File(folder, "reasons.json")), MainScope())
        home.market = readMarket(resource("market.json"))
        home.assets = home.market.map { it.asset }
        home.models = listOf(Ai("anthropic/claude-haiku-5.5", "Claude Haiku 5.5", "Anthropic"), Ai("deepseek/deepseek-v4.1-flash", "DeepSeek V4.1 Flash", "DeepSeek"), Ai("openai/gpt-6.1-terra", "GPT-6.1 Terra", "OpenAI"), Ai("google/gemini-4-hydrogen", "Gemini 4 Hydrogen", "Google"), Ai("x-ai/grok-4.7", "Grok 4.7", "xAI"))
        home.model = home.models.first()
    }

    private fun shoot(name: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screens/${if (BuildConfig.FULL) "solana" else "play"}-$name.png")
    }

    private fun quote(ticker: String) = home.market.first { it.asset.ticker == ticker }

    private fun draft(q: Quote) = Draft(q.asset).apply { show(mapOf(q.asset.kind.measures.entries.first { it.value == q.source.evidence.measure }.key to q.source)) }

    /** Keeps a reason that has the wanted status on the real numbers. */
    private fun keep(want: Status, taken: MutableSet<String>, kind: Kind) {
        for (q in home.market) {
            if (q.asset.kind != kind || q.asset.id in taken) continue
            for ((rule, n) in listOf(Rule.GROW to 0.0, Rule.FALL to 10.0, Rule.GROW to 25.0)) {
                val since = LocalDate.parse(today()).minusDays(if (want == Status.DEAD) 200 else 2).toString()
                val reason = makeReason(q.asset.ticker, q.source.evidence, rule, n, since)
                if (judge(reason, q.source.periods, today()).status != want) continue
                taken += q.asset.id
                val key = q.asset.kind.measures.entries.first { it.value == q.source.evidence.measure }.key
                home.kept += Kept(q.asset, key, reason, want)
                home.numbers[reason.id] = q.source
                return
            }
        }
        error("No $kind is $want")
    }

    @Test
    fun emptyRope() {
        compose.setContent { Main(home) }
        shoot("1-empty")
    }

    @Test
    fun fullRope() {
        val taken = mutableSetOf<String>()
        keep(Status.ALIVE, taken, Kind.CRYPTO)
        keep(Status.WEAKENED, taken, Kind.STOCK)
        keep(Status.DEAD, taken, Kind.CRYPTO)
        compose.setContent { Main(home) }
        shoot("2-rope")
        compose.onNodeWithText("Check a reason", useUnmergedTree = true).performScrollTo()
        shoot("2-rope-end")
    }

    @Test
    fun check() {
        home.draft = draft(quote("AAVE"))
        compose.setContent { Main(home) }
        shoot("3-check")
        home.draft!!.rule(Rule.GROW)
        home.draft!!.amount = 40.0
        shoot("4-check-weak")
    }

    @Test
    fun slidingTheLineChangesTheSentence() {
        val d = draft(quote("AAVE"))
        home.draft = d
        compose.setContent { Main(home) }
        val before = d.reason!!.statement
        compose.onNode(hasContentDescription("published numbers", substring = true)).performTouchInput {
            val text = d.source!!.periods.takeLast(10).mapNotNull { it.growth }
            val low = minOf(-15.0, text.min())
            val high = maxOf(15.0, text.max())
            val pad = (high - low) * 0.1
            val y = ((high + pad) / (high - low + 2 * pad)).toFloat() * height
            down(androidx.compose.ui.geometry.Offset(width / 2f, y))
            moveBy(androidx.compose.ui.geometry.Offset(0f, 60f))
            moveBy(androidx.compose.ui.geometry.Offset(0f, 60f))
            up()
        }
        compose.waitForIdle()
        assertNotEquals(before, d.reason!!.statement)
        assertEquals(Rule.FALL, d.rule)
    }

    @Test
    fun keepingHangsItOnTheRope() {
        home.draft = draft(quote("AAVE"))
        compose.setContent { Main(home) }
        compose.onNodeWithText("Keep this reason").performClick()
        compose.waitForIdle()
        assertEquals("AAVE", home.kept.single().asset.ticker)
        shoot("5-kept")
    }

    @Test
    fun market() {
        home.tab = Tab.MARKET
        compose.setContent { Main(home) }
        shoot("6-market")
    }

    @Test
    fun ask() {
        home.tab = Tab.ASK
        compose.setContent { Main(home) }
        shoot("7-ask")
        val q = quote("AAVE")
        val r = makeReason("AAVE", q.source.evidence, Rule.GROW, 0.0, today())
        home.said += Said(true, "Is Aave revenue growing?")
        // A real answer from 24 December 2026, cut to its first two sentences.
        val text = "Our rule says the reason holds. Aave's revenue grew 38.3% in the month ending 2026-11-30, compared with the daily average of the three months before."
        home.said += Said(false, text, Reply(text, listOf(r.statement to judge(r, q.source.periods, today()).status), emptyList()))
        shoot("8-answer")
    }

    @Test
    fun more() {
        home.tab = Tab.MORE
        compose.setContent { Main(home) }
        shoot("9-more")
    }
}
