package com.dailybabel.shared.data.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * M7 Contract A: flat, additive payload fields that let one client render the
 * N5-N1 corpus without a schema migration.
 *
 * Backward compatibility is the point: a pre-M7 pack omits every Contract A
 * key and still decodes to version 1 defaults, while a multi-tier pack can
 * carry article/sentence provenance, pitch accent and reserved variants.
 */
class ContractADecodeTest {

    @Test
    fun `morning clipping decodes the full contract a shape`() {
        val raw = """
            {"schema_version":1,"type":"morning_clipping",
             "context_sentence":"首相は会見で新方針を述べた。",
             "cards":[{"surface":"首相","reading":"しゅしょう",
                       "contextSentence":"首相は会見で新方針を述べた。",
                       "start":0,"end":2,"syntacticRole":"TOPIC"}],
             "clipping_span":{"start":0,"end":2,"surface":"首相"},
             "headline_gloss":"The prime minister announced the new policy.",
             "summary_slots":[{"surface":"首相","slotIndex":0}],
             "ruleId":"N2-GRAM-011",
             "payload_version":1,
             "article_id":"art-042",
             "sentence_id":"s-7",
             "sentence_references":[
               {"article_id":"art-041","sentence_id":"s-2",
                "context_sentence":"前日の会見で予告されていた。"}],
             "pitch_accent_mora":3,
             "variant_challenges":[{"variant":"keigo","scale":2}]}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.TheRip>(MinigamePayloadCodec.decode(raw))
        assertEquals(1, decoded.payloadVersion)
        assertEquals("art-042", decoded.articleId)
        assertEquals("s-7", decoded.sentenceId)
        assertEquals(3, decoded.pitchAccentMora)
        val reference = decoded.sentenceReferences.single()
        assertEquals("art-041", reference.articleId)
        assertEquals("s-2", reference.sentenceId)
        assertEquals("前日の会見で予告されていた。", reference.contextSentence)
        // Reserved for M8+: decoded and preserved, never interpreted in M7.
        assertEquals(1, decoded.variantChallenges?.size)
        assertEquals("N2-GRAM-011", decoded.ruleId)
        assertEquals("首相", decoded.cards.single().surface)
    }

    @Test
    fun `camel case aliases decode identically`() {
        val raw = """
            {"type":"red_pen","mode":"particle_choice",
             "options":["は","が"],"correct_token":"は",
             "payloadVersion":2,"articleId":"art-9","sentenceId":"s-1",
             "sentenceReferences":[{"articleId":"art-8","sentenceId":"s-4"}],
             "pitchAccentMora":1,
             "variantChallenges":[{"variant":"casual"}]}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.RedPen>(MinigamePayloadCodec.decode(raw))
        assertEquals(2, decoded.payloadVersion)
        assertEquals("art-9", decoded.articleId)
        assertEquals("s-1", decoded.sentenceId)
        assertEquals("art-8", decoded.sentenceReferences.single().articleId)
        assertEquals("s-4", decoded.sentenceReferences.single().sentenceId)
        assertEquals(1, decoded.pitchAccentMora)
        assertEquals(1, decoded.variantChallenges?.size)
    }

    @Test
    fun `pre m7 payloads default to contract a version one`() {
        val payloads = listOf(
            """{"type":"headline_press","tiles":[]}""",
            """{"type":"kanji_magnifier","correct_reading":"あさ"}""",
            """{"type":"red_pen","options":["は"]}""",
            """{"type":"quote_vs_column","answer":"column"}""",
            """{"type":"anaphora","answer":"駅員"}""",
            """{"type":"morning_clipping","headline_gloss":"x"}""",
        )

        payloads.forEach { raw ->
            val decoded = MinigamePayloadCodec.decode(raw)
            assertTrue(
                decoded !is MinigamePayload.Unknown,
                "pre-M7 payload regressed to Unknown: $raw",
            )
            assertEquals(1, decoded.payloadVersion, raw)
            assertNull(decoded.articleId, raw)
            assertNull(decoded.sentenceId, raw)
            assertTrue(decoded.sentenceReferences.isEmpty(), raw)
            assertNull(decoded.pitchAccentMora, raw)
            assertNull(decoded.variantChallenges, raw)
        }
    }

    @Test
    fun `contract a fields survive an encode decode round trip`() {
        val raw = """
            {"type":"kanji_magnifier","correct_reading":"しゅしょう",
             "payload_version":1,"article_id":"art-1","sentence_id":"s-3",
             "sentence_references":[{"article_id":"art-1","sentence_id":"s-1"}],
             "pitch_accent_mora":0,
             "variant_challenges":[{"variant":"journalistic"}]}
        """.trimIndent()

        val decoded = MinigamePayloadCodec.decode(raw)
        val encoded = MinigamePayloadCodec.encode(decoded)
        assertTrue(encoded.contains("\"payloadVersion\":1"), encoded)
        assertTrue(encoded.contains("\"articleId\":\"art-1\""), encoded)

        val roundTripped = MinigamePayloadCodec.decode(encoded)
        assertEquals(decoded.payloadVersion, roundTripped.payloadVersion)
        assertEquals(decoded.articleId, roundTripped.articleId)
        assertEquals(decoded.sentenceId, roundTripped.sentenceId)
        assertEquals(decoded.sentenceReferences, roundTripped.sentenceReferences)
        assertEquals(decoded.pitchAccentMora, roundTripped.pitchAccentMora)
        assertEquals(decoded.variantChallenges, roundTripped.variantChallenges)
        assertEquals(decoded, roundTripped)
    }
}
