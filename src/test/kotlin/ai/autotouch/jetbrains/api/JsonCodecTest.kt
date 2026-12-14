package ai.autotouch.jetbrains.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonCodecTest {

    @Test
    fun `round trips nested objects arrays numbers booleans and nulls`() {
        val input = linkedMapOf<String, Any?>(
            "name" to "Acme \"Corp\"\nLine2",
            "count" to 42L,
            "score" to 9.5,
            "active" to true,
            "archived" to false,
            "notes" to null,
            "tags" to listOf("b2b", "outbound", "unicode:\u00e9"),
            "meta" to mapOf("nested" to "ok"),
        )

        val compact = JsonCodec.stringify(input, pretty = false)
        val parsed = JsonCodec.parseObject(compact)

        assertEquals("Acme \"Corp\"\nLine2", parsed["name"])
        assertEquals(42L, parsed["count"])
        assertEquals(9.5, parsed["score"])
        assertEquals(true, parsed["active"])
        assertEquals(false, parsed["archived"])
        assertNull(parsed["notes"])
        assertEquals(listOf("b2b", "outbound", "unicode:\u00e9"), parsed["tags"])
        assertEquals(mapOf("nested" to "ok"), parsed["meta"])
    }

    @Test
    fun `pretty prints readable indented JSON`() {
        val pretty = JsonCodec.stringify(linkedMapOf("a" to 1, "b" to listOf("x", "y")), pretty = true)
        assertTrue(pretty.contains("\n  \"a\": 1,"))
        assertTrue(pretty.contains("\n    \"x\","))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects malformed JSON`() {
        JsonCodec.parse("{\"unterminated\": [1, 2")
    }
}
