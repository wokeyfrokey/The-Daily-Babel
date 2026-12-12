package com.dailybabel.shared.data.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * M4A: polymorphic `MinigamePayload` contract (spec 09 §2.1).
 *
 * The authoritative wire format is what the M2 Python pipeline writes into
 * `newspaper_blocks.interactive_payload_json`: discriminator key `minigame` and
 * the canonical six-type taxonomy from `BabelDatabase.sq`.
 */
class MinigamePayloadTest {

    // ------------------------------------------------------------------
    // Canonical / spec-09 shape
    // ------------------------------------------------------------------

    @Test
    fun `headline press round trips through the minigame discriminator`() {
        val payload = MinigamePayload.HeadlinePress(
            tiles = listOf(
                WordTile("大", posTag = "noun", reading = "だい"),
                WordTile("雨", posTag = "noun", reading = "あめ"),
            ),
            targetSlotIndex = 0,
            slotCount = 2,
        )

        val encoded = MinigamePayloadCodec.encode(payload)
        assertTrue(
            encoded.contains("\"minigame\":\"headline_press\""),
            "Discriminator must match the M2 payload key, was: $encoded",
        )

        assertEquals(payload, MinigamePayloadCodec.decode(encoded))
    }

    @Test
    fun `snake case aliases are accepted on decode`() {
        val payload = MinigamePayloadCodec.decode(
            """{"minigame":"headline_press","tiles":[{"text":"大","pos_tag":"noun"}],
               "target_slot_index":1,"slot_count":3}""",
        )
        val decoded = assertIs<MinigamePayload.HeadlinePress>(payload)
        assertEquals(1, decoded.targetSlotIndex)
        assertEquals(3, decoded.slotCount)
        assertEquals("noun", decoded.tiles.single().posTag)
    }

    // ------------------------------------------------------------------
    // Real M2 output (laboratory/packs/ja/src/build_candidates.py)
    // ------------------------------------------------------------------

    @Test
    fun `real red pen payload decodes choices and answer text`() {
        val raw = """
            {"minigame":"red_pen","mode":"meaning_choice",
             "choices":["The station is near.","I ate bread."],
             "answer_text":"The station is near.",
             "distractor_provenance":"other real Tatoeba translations"}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.RedPen>(MinigamePayloadCodec.decode(raw))
        assertEquals("meaning_choice", decoded.mode)
        assertEquals("The station is near.", decoded.answerText)
        assertEquals(2, decoded.options.size)
        assertEquals("other real Tatoeba translations", decoded.distractorProvenance)
        assertTrue(decoded.errorSpan == TextSpan())
    }

    @Test
    fun `real kanji magnifier payload decodes focus and provenance`() {
        val raw = """
            {"minigame":"kanji_magnifier",
             "focus":[{"character":"食","context_reading_prefix":"た"}],
             "reveal":"dict_form","source_sentence_id":"tatoeba:1234"}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.KanjiMagnifier>(MinigamePayloadCodec.decode(raw))
        assertEquals("dict_form", decoded.reveal)
        assertEquals("tatoeba:1234", decoded.sourceSentenceId)
        assertEquals("食", decoded.focus.single().character)
        assertEquals("た", decoded.focus.single().contextReadingPrefix)
    }

    // ------------------------------------------------------------------
    // THE RIP / morning_clipping
    // ------------------------------------------------------------------

    @Test
    fun `morning clipping is the persisted name for the rip`() {
        val payload = MinigamePayload.TheRip(
            clipping = "首相は会見で述べた。",
            targetWord = "述べた",
            readingOptions = listOf("のべた", "べった"),
            meaningOptions = listOf("stated", "tasted"),
        )

        val encoded = MinigamePayloadCodec.encode(payload)
        assertTrue(encoded.contains("\"minigame\":\"morning_clipping\""), encoded)
        assertEquals("morning_clipping", payload.minigameType)
        assertEquals(payload, MinigamePayloadCodec.decode(encoded))
    }

    @Test
    fun `legacy the rip discriminator still decodes`() {
        val raw = """
            {"minigame":"the_rip","clipping":"首相は会見で述べた。","target_word":"述べた",
             "reading_options":["のべた"],"meaning_options":["stated"]}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.TheRip>(MinigamePayloadCodec.decode(raw))
        assertEquals("述べた", decoded.targetWord)
        assertEquals(listOf("のべた"), decoded.readingOptions)
    }

    // ------------------------------------------------------------------
    // Forward compatibility
    // ------------------------------------------------------------------

    @Test
    fun `a seventh minigame degrades to unknown instead of crashing`() {
        val raw = """{"minigame":"radio_broadcast","frequency":82.5}"""
        val decoded = assertIs<MinigamePayload.Unknown>(MinigamePayloadCodec.decode(raw))
        assertEquals("radio_broadcast", decoded.declaredType)
        assertEquals(raw, decoded.raw)
        assertNull(MinigamePayloadCodec.decodeOrNull(raw))
    }

    @Test
    fun `malformed json degrades to unknown and never throws`() {
        val decoded = assertIs<MinigamePayload.Unknown>(MinigamePayloadCodec.decode("{not json"))
        assertEquals("", decoded.declaredType)
        assertEquals("{not json", decoded.raw)
    }

    @Test
    fun `missing discriminator degrades to unknown`() {
        assertIs<MinigamePayload.Unknown>(MinigamePayloadCodec.decode("""{"tiles":[]}"""))
    }

    @Test
    fun `non string discriminator degrades to unknown`() {
        assertIs<MinigamePayload.Unknown>(
            MinigamePayloadCodec.decode("""{"minigame":{"nested":true}}"""),
        )
    }

    @Test
    fun `unknown keys are ignored`() {
        val payload = MinigamePayloadCodec.decode(
            """{"minigame":"anaphora","antecedent":"首相","verb_span":{"start":0,"end":2},
               "future_field":{"deep":true}}""",
        )
        val decoded = assertIs<MinigamePayload.Anaphora>(payload)
        assertEquals("首相", decoded.antecedent)
        assertEquals(2, decoded.verbSpan.end)
    }

    @Test
    fun `unknown payloads re-encode to their original json`() {
        val raw = """{"minigame":"radio_broadcast","frequency":82.5}"""
        assertEquals(raw, MinigamePayloadCodec.encode(MinigamePayloadCodec.decode(raw)))
    }

    @Test
    fun `every canonical payload type has a stable wire name`() {
        val payloads = listOf(
            MinigamePayload.HeadlinePress() to "headline_press",
            MinigamePayload.KanjiMagnifier() to "kanji_magnifier",
            MinigamePayload.RedPen() to "red_pen",
            MinigamePayload.QuoteVsColumn() to "quote_vs_column",
            MinigamePayload.Anaphora() to "anaphora",
            MinigamePayload.TheRip() to "morning_clipping",
        )

        payloads.forEach { (payload, wireName) ->
            assertEquals(wireName, payload.minigameType)
            val encoded = MinigamePayloadCodec.encode(payload)
            assertTrue(encoded.contains("\"minigame\":\"$wireName\""), encoded)
            assertEquals(payload, MinigamePayloadCodec.decode(encoded))
        }
    }
}
