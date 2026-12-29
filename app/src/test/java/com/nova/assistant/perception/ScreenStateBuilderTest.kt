package com.nova.assistant.perception

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenStateBuilderTest {

    private val box = Bounds(0, 0, 100, 50)

    @Test fun clickableRowTakesItsLabelFromChildrenOnce() {
        val row = RawNode(
            bounds = box, clickable = true,
            children = listOf(RawNode(text = "Wi-Fi", bounds = box), RawNode(text = "Connected", bounds = box))
        )
        val state = ScreenStateBuilder.build("app", RawNode(bounds = box, children = listOf(row)))
        assertEquals(listOf("Wi-Fi, Connected"), state.nodes.map { it.label })
        assertFalse(state.hasPasswordField)
    }

    @Test fun passwordTextIsNeverCopied() {
        val field = RawNode(text = "secret123", description = "secret123", bounds = box, password = true)
        val state = ScreenStateBuilder.build("app", RawNode(bounds = box, clickable = true, children = listOf(field)))
        assertTrue(state.hasPasswordField)
        assertFalse(state.toString().contains("secret123"))
    }

    @Test fun hiddenNodesAreSkippedAndPathsPointAtTheNode() {
        val root = RawNode(
            bounds = box,
            children = listOf(
                RawNode(text = "Hidden", bounds = box, visible = false),
                RawNode(text = "Shown", bounds = box)
            )
        )
        val paths = mutableMapOf<String, List<Int>>()
        val state = ScreenStateBuilder.build("app", root) { id, path -> paths[id] = path }
        assertEquals(listOf("Shown"), state.nodes.map { it.label })
        assertEquals(listOf(1), paths["n1"])
    }
}
