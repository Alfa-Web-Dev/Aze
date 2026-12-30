package dev.aze.cognition

import dev.aze.types.Element
import dev.aze.types.Screen
import dev.aze.types.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenPlannerTest {
    @Test
    fun understandsSpokenScreenCommands() {
        assertEquals(Direct.Tap("search"), ScreenPlanner.direct("search pe dabao"))
        assertEquals(Direct.Type("hello ji"), ScreenPlanner.direct("likho hello ji"))
        assertEquals(Direct.Move(Step.Scroll(true)), ScreenPlanner.direct("neeche scroll karo"))
        assertEquals(Direct.Move(Step.Back), ScreenPlanner.direct("peeche jao"))
        assertNull(ScreenPlanner.direct("mausam kaisa hai"))
    }

    @Test
    fun knowsWhatIsATask() {
        assertEquals("lofi chalao", ScreenPlanner.goal("phone pe lofi chalao", false))
        assertEquals("youtube me lofi chalao", ScreenPlanner.goal("youtube me lofi chalao", true))
        assertNull(ScreenPlanner.goal("youtube me lofi chalao", false))
        assertNull(ScreenPlanner.goal("kya tum gaana chalao?", true))
    }

    @Test
    fun acceptsOnlyExactCommands() {
        assertEquals(Step.Tap(3), ScreenPlanner.parse("TAP 3"))
        assertEquals(Step.Type(2, "hi there"), ScreenPlanner.parse("type 2 \"hi there\""))
        assertEquals(Step.Open("YouTube"), ScreenPlanner.parse("\nOPEN YouTube\nTAP 1"))
        assertNull(ScreenPlanner.parse("I will tap 3"))
        assertNull(ScreenPlanner.parse("TAP the button"))
    }

    @Test
    fun findsTheNamedButton() {
        val screen = Screen("x", listOf(Element(0, "Search settings", clickable = true), Element(1, "Search", clickable = true)))
        assertEquals(1, ScreenPlanner.find(screen, "search")?.index)
        assertNull(ScreenPlanner.find(screen, "camera"))
    }
}
