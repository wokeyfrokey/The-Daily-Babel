package com.dailybabel.shared.data.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * v5.0.0 additive payload fields (spec 02 §4).
 *
 * Fixtures mirror `build_candidates.build_payload()`: the discriminator `type`
 * plus the snake_case keys the Python writer emits.
 */
class V5PayloadDecodeTest {

    @Test
    fun `headline press decodes slot roles and the scene badge`() {
        val raw = """
            {"schema_version":1,"type":"headline_press",
             "tiles":[{"surface":"市場","reading":"いちば","slotIndex":0}],
             "slotRoles":["TOPIC"],
             "scene_badge_id":"bulletin",
             "targetSlotIndex":0,
             "correctOrder":[0],
             "ruleId":"N5-GRAM-001"}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.HeadlinePress>(MinigamePayloadCodec.decode(raw))
        assertEquals(listOf(SyntacticRole.TOPIC), decoded.slotRoles)
        assertEquals("bulletin", decoded.sceneBadgeId)
    }

    @Test
    fun `red pen decodes the v5 mutation contract`() {
        val raw = """
            {"schema_version":1,"type":"red_pen","mode":"particle_choice",
             "draft_sentence":"私は毎朝新聞を読むだ。",
             "error_span":{"start":8,"end":9,"surface":"を"},
             "mutated_token":"だ","correct_token":"",
             "options":["だ","た","の"],
             "diagnostic_ja":"辞書形に「だ」はつきません。",
             "ruleId":"N5-GRAM-004"}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.RedPen>(MinigamePayloadCodec.decode(raw))
        assertEquals("私は毎朝新聞を読むだ。", decoded.draftSentence)
        assertEquals("だ", decoded.mutatedToken)
        assertEquals("", decoded.correctToken)
        assertEquals("辞書形に「だ」はつきません。", decoded.diagnosticJa)
    }

    @Test
    fun `quote vs column decodes register strips`() {
        val raw = """
            {"schema_version":1,"type":"quote_vs_column",
             "strips":[
               {"text":"「始めます」","register":"spoken"},
               {"text":"開始する。","register":"written"}],
             "answer":"column","ruleId":"N5-GRAM-005"}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.QuoteVsColumn>(MinigamePayloadCodec.decode(raw))
        assertEquals(2, decoded.strips.size)
        assertEquals("spoken", decoded.strips.first().register)
        assertEquals("開始する。", decoded.strips.last().text)
    }

    @Test
    fun `anaphora decodes the multi clause paragraph`() {
        val raw = """
            {"schema_version":1,"type":"anaphora",
             "paragraph_text":"駅員は傘を拾った。彼は棚に置いた。",
             "target_span":{"start":0,"end":1,"surface":"彼"},
             "antecedent":"駅員","answer":"駅員","ruleId":"N5-GRAM-006"}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.Anaphora>(MinigamePayloadCodec.decode(raw))
        assertEquals("駅員は傘を拾った。彼は棚に置いた。", decoded.paragraphText)
        assertEquals("駅員", decoded.antecedent)
    }

    @Test
    fun `the rip decodes intact clipping cards`() {
        val raw = """
            {"schema_version":1,"type":"the_rip",
             "context_sentence":"朝市は五時に始まる。",
             "cards":[
               {"surface":"朝市","reading":"あさいち","contextSentence":"朝市は五時に始まる。",
                "start":0,"end":2,"syntacticRole":"TOPIC"}],
             "clipping_span":{"start":0,"end":2,"surface":"朝市"},
             "headline_gloss":"The morning market starts at five.",
             "summary_slots":[],"ruleId":"N5-GRAM-007"}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.TheRip>(MinigamePayloadCodec.decode(raw))
        assertEquals("朝市は五時に始まる。", decoded.contextSentence)
        val card = decoded.cards.single()
        assertEquals("朝市", card.surface)
        assertEquals("あさいち", card.reading)
        assertEquals(SyntacticRole.TOPIC, card.syntacticRole)

        val encoded = MinigamePayloadCodec.encode(decoded)
        assertTrue(encoded.contains("\"contextSentence\""), encoded)
        assertEquals(decoded, MinigamePayloadCodec.decode(encoded))
    }

    @Test
    fun `headline press tiles default english gloss to empty when key is absent`() {
        val raw = """
            {"schema_version":1,"type":"headline_press",
             "tiles":[{"surface":"市場","reading":"いちば","slotIndex":0}],
             "distractor_tiles":[{"surface":"朝","reading":"あさ"}]}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.HeadlinePress>(MinigamePayloadCodec.decode(raw))
        assertEquals("", decoded.tiles.single().english)
        assertEquals("", decoded.distractorTiles.single().english)
    }

    @Test
    fun `headline press tiles decode per tile english gloss`() {
        val raw = """
            {"schema_version":1,"type":"headline_press",
             "tiles":[{"surface":"電話","reading":"でんわ","slotIndex":0,"english":"telephone"}],
             "distractor_tiles":[{"surface":"朝","reading":"あさ","english":"morning"}]}
        """.trimIndent()

        val decoded = assertIs<MinigamePayload.HeadlinePress>(MinigamePayloadCodec.decode(raw))
        assertEquals("telephone", decoded.tiles.single().english)
        assertEquals("morning", decoded.distractorTiles.single().english)
    }
}
