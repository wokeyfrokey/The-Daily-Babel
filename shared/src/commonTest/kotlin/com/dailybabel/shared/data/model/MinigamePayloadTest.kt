package com.dailybabel.shared.data.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * M4A: polymorphic `MinigamePayload` contract (spec 09 §2.1).
 */
class MinigamePayloadTest {

    @Test
    fun `headline press round trips through the discriminator`() {
        val payload = MinigamePayload.HeadlinePress(
            tiles = listOf(
                WordTile("大", posTag = "noun", reading = "だい"),
                WordTile("雨", posTag = "noun", reading = "あめ"),
            ),
            targetSlotIndex = 0,
        )

        val encoded = MinigamePayloadCodec.encode(payload)
        assertTrue(encoded.contains("\"type\":\"headline_press\""))

        val decoded = MinigamePayloadCodec.decode(encoded)
        assertEquals(payload, decoded)
    }

    @Test
    fun `the rip clipping round trips`() {
        val payload = MinigamePayload.TheRip(
            clipping = "首相は会見で述べた。",
            targetWord = "述べた",
            readingOptions = listOf("のべた", "べった"),
            meaningOptions = listOf("stated", "tasted"),
        )
        val decoded = MinigamePayloadCodec.decode(MinigamePayloadCodec.encode(payload))
        assertIs<MinigamePayload.TheRip>(decoded)
        assertEquals("のべた", decoded.readingOptions.first())
    }

    @Test
    fun `every minigame payload is serializable without a schema change`() {
        val payloads = listOf(
            MinigamePayload.HeadlinePress(emptyList(), 0),
            MinigamePayload.KanjiMagnifier(TextSpan(0, 1), listOf("あ")),
            MinigamePayload.RedPen(TextSpan(0, 1), listOf("だ"), "N5-GRAM-001"),
            MinigamePayload.QuoteVsColumn("quote", "column", emptyList()),
            MinigamePayload.Anaphora("首相", TextSpan(0, 2)),
            MinigamePayload.TheRip("clip", "word", emptyList(), emptyList()),
        )

        payloads.forEach { payload ->
            val decoded = MinigamePayloadCodec.decode(MinigamePayloadCodec.encode(payload))
            assertEquals(payload, decoded)
        }
    }
}
