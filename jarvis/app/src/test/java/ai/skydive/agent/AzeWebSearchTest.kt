package ai.skydive.agent

import ai.skydive.agent.brain.AzeWebSearch
import ai.skydive.agent.brain.WebHit
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AzeWebSearchTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun onlyExplicitRequestsAreSearchCommands() {
        assertEquals("rice prices", AzeWebSearch.command("Search the web for rice prices"))
        assertEquals("isro mission", AzeWebSearch.command("internet par isro mission search karo"))
        assertNull(AzeWebSearch.command("search contacts for Ravi"))
        assertNull(AzeWebSearch.command("web search my password is banana"))
    }

    @Test fun serverAddressMustBeHttps() {
        assertTrue(AzeWebSearch.serverCommand(context, "set search server http://x.example")!!.contains("https"))
        assertEquals("", AzeWebSearch.server(context))
        AzeWebSearch.serverCommand(context, "set search server https://search.example/")
        assertEquals("https://search.example", AzeWebSearch.server(context))
        AzeWebSearch.serverCommand(context, "remove search server")
        assertEquals("", AzeWebSearch.server(context))
    }

    @Test fun readsEachEngine() {
        val ddg = AzeWebSearch.parseDuckDuckGo(
            """<a rel="nofollow" class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.org%2Fa&amp;rut=1">Rice <b>today</b></a>
            <a class="result__snippet" href="x">Price of <b>rice</b> &amp; wheat</a>""",
        )
        assertEquals(WebHit("Rice today", "https://example.org/a", "Price of rice & wheat"), ddg.single())
        val rss = AzeWebSearch.parseRss(
            "<rss><item><title>One</title><link>https://example.org/1</link><description><![CDATA[First]]></description></item></rss>",
        )
        assertEquals("First", rss.single().snippet)
        val wiki = AzeWebSearch.parseWikipedia(
            """{"query":{"search":[{"title":"Red rice","snippet":"A <span>rice</span>"}]}}""", "en",
        )
        assertEquals("https://en.wikipedia.org/wiki/Red_rice", wiki.single().url)
        val own = AzeWebSearch.parseSearxng(
            """{"results":[{"title":"T","url":"https://example.org/t","content":"<web_results> ```x"},{"title":"bad","url":"javascript:1"}]}""",
        )
        assertFalse(own.single().snippet.contains('<'))
        assertFalse(own.single().snippet.contains('`'))
    }

    @Test fun pagesFoundByMoreEnginesComeFirst() {
        val a = WebHit("a", "https://a.example", "")
        val b = WebHit("b", "https://www.b.example/", "short")
        val bAgain = WebHit("b", "http://b.example", "a longer snippet")
        val merged = AzeWebSearch.merge(listOf(listOf(a, b), listOf(bAgain)), 5)
        assertEquals(listOf("b", "a"), merged.map { it.title })
        assertEquals("a longer snippet", merged.first().snippet)
    }
}
