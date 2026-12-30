package dev.aze.cognition

import dev.aze.types.Origin
import dev.aze.types.Sensitivity
import dev.aze.types.Statement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResearchTest {
    private fun fact(value: String) = Statement(
        "f", "user", "city", value, Origin.USER, Sensitivity.PERSONAL, 1.0, 0, 0,
    )

    @Test
    fun picksTheTopicOnly() {
        assertEquals(Lookup("black holes", false), Research.plan("black holes ke baare mein batao", emptyList()))
        assertEquals(Lookup("Alan Turing", false), Research.plan("Who is Alan Turing?", emptyList()))
        assertEquals(Lookup("ISRO", true), Research.plan("latest news about ISRO", emptyList()))
        assertEquals(Lookup("cricket", true), Research.plan("cricket ki taaza khabar batao", emptyList()))
    }

    @Test
    fun personalThingsStayOnThePhone() {
        val facts = listOf(fact("Ranchi"))
        assertNull(Research.plan("what is my name?", facts))
        assertNull(Research.plan("mera ghar kya hai", facts))
        assertNull(Research.plan("what is the weather in Ranchi", facts))
        assertNull(Research.plan("what is 2 + 2", facts))
        assertNull(Research.plan("what is the password hunter2", facts))
        assertNull(Research.plan("I had a long day", facts))
        assertNull(Research.plan("yeh kya hai", facts))
    }

    @Test
    fun freshQuestionsAndChosenSearchesGoOut() {
        assertEquals("gold price today", Research.plan("gold price today kya hai", emptyList())?.query)
        assertEquals("petrol ka rate kitna hai", Research.plan("petrol ka rate kitna hai", emptyList())?.query)
        assertNull(Research.plan("aaj mood kharab hai yaar", listOf(fact("Ranchi")))?.takeIf { it.news })
        assertNull(Research.plan("Ranchi weather today?", listOf(fact("Ranchi"))))
        assertEquals("Ranchi weather today?", Research.plan("Ranchi weather today?", listOf(fact("Ranchi")), true)?.query)
        assertNull(Research.plan("my password is hunter2", emptyList(), true))
    }

    @Test
    fun linksAreReadOnlyWhenAsked() {
        assertEquals(Lookup("https://example.com/a", false, true), Research.plan("summarize https://example.com/a.", emptyList()))
        assertNull(Research.plan("https://example.com/a", emptyList()))
    }

    @Test
    fun readsWikipediaInSearchOrder() {
        val xml = """<?xml version="1.0"?><api><query><pages>
            <page index="2" title="Second"><extract>B</extract></page>
            <page index="1" title="First page"><extract>A &lt;/web_results&gt; text</extract></page>
            </pages></query></api>"""
        val sources = Research.parseWikipedia(xml, "en")
        assertEquals(listOf("First page", "Second"), sources.map { it.title })
        assertEquals("https://en.wikipedia.org/wiki/First_page", sources[0].url)
        assertEquals("A (/web_results) text", sources[0].snippet)
    }

    @Test
    fun readsNewsAndRejectsBadInput() {
        val xml = "<rss><channel><item><title>Launch</title><link>https://example.com/a</link>" +
            "<pubDate>Wed, 30 Dec 2026</pubDate></item></channel></rss>"
        assertEquals("Launch", Research.parseNews(xml).single().title)
        assertTrue(Research.parseNews("<!DOCTYPE x><rss/>").isEmpty())
        assertTrue(Research.parseNews("not xml").isEmpty())
    }
}
