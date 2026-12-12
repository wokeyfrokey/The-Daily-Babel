package com.dailybabel.shared.data.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * M5: the authoritative `MinigamePayload` wire format.
 *
 * Every fixture below is a byte-for-byte sample of what
 * `laboratory/packs/ja/src/build_candidates.py::build_payload()` writes into
 * `newspaper_blocks.interactive_payload_json` (and what
 * `build_verified_db.py::validate_payload_contract()` gates on): discriminator
 * key `type`, `schema_version: 1`, camelCase payload fields.
 */
class MinigamePayloadTest {

    // ------------------------------------------------------------------
    // headline_press
    // ------------------------------------------------------------------

    @Test
    fun `real headline press payload decodes tiles order and distractors`() {
        val raw = """
            {"schema_version":1,"type":"headline_press",
             "tiles":[{"surface":"駅","reading":"","slotIndex":0},
                      {"surface":"で","reading":"","slotIndex":1},
                      {"surface":"待つ","reading":"","slotIndex":2}],
             "targetSlotIndex":2,
             "correctOrder":[0,1,2],
             "distractorTiles":[{"surface":"学校","reading":""},
                                {"surface":"先生","reading":""},
                                {"surface":"電車","reading":""}],
             "ruleId":"N5-GRAM-001"}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.HeadlinePress>(MinigamePayloadCodec.decode(raw))
        assertEquals(1, decoded.schemaVersion)
        assertEquals(3, decoded.tiles.size)
        assertEquals("駅", decoded.tiles.first().surface)
        assertEquals(2, decoded.tiles.last().slotIndex)
        assertEquals(2, decoded.targetSlotIndex)
        assertEquals(listOf(0, 1, 2), decoded.correctOrder)
        assertEquals(listOf("学校", "先生", "電車"), decoded.distractorTiles.map { it.surface })
        assertEquals("N5-GRAM-001", decoded.ruleId)

        val encoded = MinigamePayloadCodec.encode(decoded)
        assertTrue(encoded.contains("\"type\":\"headline_press\""), encoded)
        assertTrue(encoded.contains("\"schema_version\":1"), encoded)
        assertFalse(encoded.contains("\"minigame\""), encoded)
        assertEquals(decoded, MinigamePayloadCodec.decode(encoded))
    }

    // ------------------------------------------------------------------
    // kanji_magnifier
    // ------------------------------------------------------------------

    @Test
    fun `real kanji magnifier payload decodes span reading and distractors`() {
        val raw = """
            {"schema_version":1,"type":"kanji_magnifier",
             "targetSpan":{"start":0,"end":2,"surface":"朝市"},
             "reading":"あさいち",
             "distractors":["ちょうし","あさし","あさいちょう"],
             "reveal":"dict_form",
             "ruleId":"N5-GRAM-002"}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.KanjiMagnifier>(MinigamePayloadCodec.decode(raw))
        assertEquals(0, decoded.targetSpan.start)
        assertEquals(2, decoded.targetSpan.end)
        assertEquals("朝市", decoded.targetSpan.surface)
        assertEquals("あさいち", decoded.correctReading)
        assertEquals(3, decoded.distractors.size)
        assertEquals("dict_form", decoded.reveal)
        assertEquals("N5-GRAM-002", decoded.ruleId)
        assertEquals(decoded, MinigamePayloadCodec.decode(MinigamePayloadCodec.encode(decoded)))
    }

    // ------------------------------------------------------------------
    // red_pen
    // ------------------------------------------------------------------

    @Test
    fun `real red pen particle payload keeps the expected particle in options`() {
        val raw = """
            {"schema_version":1,"type":"red_pen","mode":"particle_choice",
             "errorSpan":{"start":4,"end":5,"surface":"は","expected":"は"},
             "options":["は","が","を","に"],
             "ruleId":"N5-GRAM-003"}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.RedPen>(MinigamePayloadCodec.decode(raw))
        assertEquals("particle_choice", decoded.mode)
        assertEquals("は", decoded.errorSpan.expected)
        assertEquals("は", decoded.errorSpan.surface)
        assertTrue(decoded.errorSpan.expected in decoded.options)
        assertEquals(listOf("は", "が", "を", "に"), decoded.options)
        assertEquals(decoded, MinigamePayloadCodec.decode(MinigamePayloadCodec.encode(decoded)))
    }

    // ------------------------------------------------------------------
    // quote_vs_column
    // ------------------------------------------------------------------

    @Test
    fun `real quote payload decodes quote and evidence spans`() {
        val raw = """
            {"schema_version":1,"type":"quote_vs_column",
             "quoteSpan":{"start":1,"end":6,"surface":"静かな朝"},
             "columnClaim":"A quiet morning at the market.",
             "evidenceSpan":{"start":0,"end":7,"surface":"「静かな朝」"},
             "answer":"quote",
             "ruleId":"N5-GRAM-004"}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.QuoteVsColumn>(MinigamePayloadCodec.decode(raw))
        assertEquals("quote", decoded.answer)
        assertEquals("静かな朝", decoded.quoteSpan?.surface)
        assertEquals("A quiet morning at the market.", decoded.columnClaim)
        assertEquals("「静かな朝」", decoded.evidenceSpan.surface)
        assertEquals(decoded, MinigamePayloadCodec.decode(MinigamePayloadCodec.encode(decoded)))
    }

    @Test
    fun `column answer without a quote span decodes and re-encodes safely`() {
        val raw = """
            {"schema_version":1,"type":"quote_vs_column","quoteSpan":null,
             "columnClaim":"The station is near.",
             "evidenceSpan":{"start":0,"end":5,"surface":"駅は近い"},
             "answer":"column","ruleId":"N5-GRAM-005"}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.QuoteVsColumn>(MinigamePayloadCodec.decode(raw))
        assertNull(decoded.quoteSpan)
        assertEquals("column", decoded.answer)
        assertEquals(decoded, MinigamePayloadCodec.decode(MinigamePayloadCodec.encode(decoded)))
    }

    // ------------------------------------------------------------------
    // anaphora
    // ------------------------------------------------------------------

    @Test
    fun `real anaphora payload decodes pronoun and antecedent spans`() {
        val raw = """
            {"schema_version":1,"type":"anaphora","pronoun":"彼",
             "pronounSpan":{"start":6,"end":7,"surface":"彼"},
             "antecedent":"駅員",
             "antecedentSpan":{"start":0,"end":2,"surface":"駅員"},
             "answer":"駅員","ruleId":"N5-GRAM-006"}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.Anaphora>(MinigamePayloadCodec.decode(raw))
        assertEquals("彼", decoded.pronoun)
        assertEquals("駅員", decoded.antecedent)
        assertEquals("駅員", decoded.answer)
        assertEquals(6, decoded.pronounSpan?.start)
        assertEquals(2, decoded.antecedentSpan?.end)
        assertEquals(decoded, MinigamePayloadCodec.decode(MinigamePayloadCodec.encode(decoded)))
    }

    // ------------------------------------------------------------------
    // morning_clipping (THE RIP)
    // ------------------------------------------------------------------

    @Test
    fun `real morning clipping payload decodes span gloss and summary slots`() {
        val raw = """
            {"schema_version":1,"type":"morning_clipping",
             "clippingSpan":{"start":0,"end":8,"surface":"首相は会見で述べた"},
             "headlineGloss":"The prime minister spoke at the conference.",
             "summarySlots":[{"surface":"首相","slotIndex":0},
                             {"surface":"会見","slotIndex":1}],
             "ruleId":"N5-GRAM-007"}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.TheRip>(MinigamePayloadCodec.decode(raw))
        assertEquals("morning_clipping", decoded.minigameType)
        assertEquals("首相は会見で述べた", decoded.clippingSpan.surface)
        assertEquals("The prime minister spoke at the conference.", decoded.headlineGloss)
        assertEquals(listOf("首相", "会見"), decoded.summarySlots.map { it.surface })
        assertEquals(decoded, MinigamePayloadCodec.decode(MinigamePayloadCodec.encode(decoded)))
    }

    @Test
    fun `legacy the rip discriminator still decodes`() {
        val raw = """
            {"schema_version":1,"type":"the_rip",
             "clippingSpan":{"start":0,"end":3,"surface":"首相は"},
             "headlineGloss":"The prime minister","ruleId":"N5-GRAM-008"}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.TheRip>(MinigamePayloadCodec.decode(raw))
        assertEquals("首相は", decoded.clippingSpan.surface)
    }

    @Test
    fun `pre m5 minigame discriminator key still decodes`() {
        val raw = """
            {"minigame":"morning_clipping","clipping":"首相は会見で述べた。",
             "target_word":"述べた"}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.TheRip>(MinigamePayloadCodec.decode(raw))
        assertEquals("", decoded.headlineGloss)
        val encoded = MinigamePayloadCodec.encode(decoded)
        assertTrue(encoded.contains("\"type\":\"morning_clipping\""), encoded)
        assertFalse(encoded.contains("\"minigame\""), encoded)
    }

    // ------------------------------------------------------------------
    // Forward compatibility
    // ------------------------------------------------------------------

    @Test
    fun `a seventh minigame degrades to unknown instead of crashing`() {
        val raw = """{"type":"radio_broadcast","frequency":82.5}"""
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
            MinigamePayloadCodec.decode("""{"type":{"nested":true}}"""),
        )
    }

    @Test
    fun `unknown keys are ignored`() {
        val payload = MinigamePayloadCodec.decode(
            """{"type":"anaphora","antecedent":"首相","pronounSpan":{"start":0,"end":2},
               "future_field":{"deep":true}}""",
        )
        val decoded = assertIs<MinigamePayload.Anaphora>(payload)
        assertEquals("首相", decoded.antecedent)
        assertEquals(2, decoded.pronounSpan?.end)
    }

    @Test
    fun `unknown payloads re-encode to their original json`() {
        val raw = """{"type":"radio_broadcast","frequency":82.5}"""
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
            assertTrue(encoded.contains("\"type\":\"$wireName\""), encoded)
            assertFalse(encoded.contains("\"minigame\""), encoded)
            assertEquals(payload, MinigamePayloadCodec.decode(encoded))
        }
    }
}
