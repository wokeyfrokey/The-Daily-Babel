package com.dailybabel.shared.data

import com.dailybabel.shared.config.DatabaseConfig
import com.dailybabel.shared.data.model.MinigamePayload
import com.dailybabel.shared.data.model.MinigamePayloadCodec
import com.dailybabel.shared.domain.model.CommercialLicensePolicy
import com.dailybabel.shared.domain.model.JlptLevel
import com.dailybabel.shared.platform.BundledDatabasePolicy
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Audit DEF-16: the *shipped* `daily_babel.db` asset must satisfy every
 * pedagogical data invariant the hardened lab gates check. JVM-only source set
 * (`androidUnitTest`) with sqlite-jdbc, so CI fails when the asset regresses.
 *
 * M6 adds the commercial-release invariants from spec 06 §3 (licensing,
 * attribution completeness, ruby completeness, deterministic answer order).
 *
 * The asset lives in the `main` worktree
 * (`clients/android-app/src/main/assets/daily_babel.db`) and may be absent in
 * worker worktrees; when it cannot be found every test logs a `[SKIP]` line and
 * returns instead of failing. Point `DAILYBABEL_BUNDLED_DB` (or the
 * `dailybabel.bundledDb` system property) at a bundle to exercise them locally.
 */
class BundledDatabaseInvariantsTest {

    private val dbFile: File? by lazy { resolveBundledDb() }

    private fun dbOrSkip(): File? {
        val file = dbFile
        if (file == null) {
            println(
                "[SKIP] bundled daily_babel.db not found; set DAILYBABEL_BUNDLED_DB " +
                    "to run the M6 commercial invariants.",
            )
        }
        return file
    }

    private fun resolveBundledDb(): File? {
        val candidates = listOfNotNull(
            System.getenv("DAILYBABEL_BUNDLED_DB"),
            System.getProperty("dailybabel.bundledDb"),
            "clients/android-app/src/main/assets/daily_babel.db",
        )
        return candidates.map { File(it) }.firstOrNull { it.isFile }
    }

    private fun <T> query(
        db: File,
        statement: String,
        mapper: (java.sql.ResultSet) -> T,
    ): List<T> =
        DriverManager.getConnection("jdbc:sqlite:" + db.absolutePath).use { connection ->
            connection.createStatement().use { ps ->
                ps.executeQuery(statement).use { rs ->
                    generateSequence { if (rs.next()) rs else null }.map(mapper).toList()
                }
            }
        }

    /** All block payloads, keyed by minigame type, decoded through the real client codec. */
    private data class Row(val blockId: Long, val type: String, val payload: MinigamePayload)

    private fun payloadRows(db: File): List<Row> {
        val raw = query(
            db,
            "SELECT block_id, minigame_type, interactive_payload_json FROM newspaper_blocks",
        ) { rs -> Triple(rs.getLong(1), rs.getString(2), rs.getString(3)) }
        return raw.map { (blockId, type, json) ->
            val payload = MinigamePayloadCodec.decode(json)
            assertTrue(
                payload !is MinigamePayload.Unknown,
                "block $blockId carries an undecodable payload",
            )
            Row(blockId, type, payload)
        }
    }

    private fun isAllKana(text: String): Boolean = text.all {
        it.code in 0x3041..0x3096 || it.code in 0x30A1..0x30FA ||
            it == 'ー' || it == '々' || it == '・' || it == 'ヽ'
    }

    private fun isKanji(char: Char): Boolean = char.code in 0x4E00..0x9FFF

    private fun count(db: File, table: String): Int =
        query(db, "SELECT COUNT(*) FROM $table") { rs -> rs.getInt(1) }.single()

    // ------------------------------------------------------------------
    // M6: commercial release invariants
    // ------------------------------------------------------------------

    @Test
    fun commercialEditionAndCurriculumCountsMatchSpec() {
        val db = dbOrSkip() ?: return

        assertEquals(
            N5_BASELINE_EDITIONS,
            query(
                db,
                "SELECT COUNT(*) FROM newspaper_editions WHERE jlpt_level = 'N5'",
            ) { rs -> rs.getInt(1) }.single(),
            "M6 baseline: 6 N5 editions (M7 adds harder tiers, never removes N5)",
        )
        assertEquals(
            N5_BASELINE_BLOCKS,
            query(
                db,
                "SELECT COUNT(*) FROM newspaper_blocks b " +
                    "JOIN newspaper_editions e ON e.edition_id = b.edition_id " +
                    "WHERE e.jlpt_level = 'N5'",
            ) { rs -> rs.getInt(1) }.single(),
            "M6 baseline: 36 N5 newspaper blocks",
        )
        assertEquals(
            21,
            query(
                db,
                "SELECT COUNT(*) FROM grammar_patterns WHERE jlpt_level = 'N5'",
            ) { rs -> rs.getInt(1) }.single(),
            "M6 baseline: 21 N5 grammar patterns",
        )
        assertEquals(
            40,
            query(
                db,
                "SELECT COUNT(*) FROM grammar_attachment_rules r " +
                    "JOIN grammar_patterns p ON p.grammar_id = r.grammar_id " +
                    "WHERE p.jlpt_level = 'N5'",
            ) { rs -> rs.getInt(1) }.single(),
            "M6 baseline: 40 N5 attachment rules",
        )
        assertEquals(149, count(db, "grammar_patterns"), "M7 ships 149 N5-N1 grammar patterns")
        assertEquals(387, count(db, "grammar_attachment_rules"), "M7 ships 387 attachment rules")
        assertEquals(
            92,
            query(
                db,
                "SELECT COUNT(*) FROM script_characters WHERE script_type IN ('kana', 'hiragana', 'katakana')",
            ) { rs -> rs.getInt(1) }.single(),
            "M6 ships 92 kana",
        )
        assertEquals(
            240,
            query(
                db,
                "SELECT COUNT(*) FROM script_characters " +
                    "WHERE script_type = 'kanji' AND grade IN (1, 2)",
            ) { rs -> rs.getInt(1) }.single(),
            "M6 ships 240 G1-G2 kanji",
        )
    }

    @Test
    fun m7WholeDatabaseCountsMatchSpec() {
        val db = dbOrSkip() ?: return

        assertEquals(
            M7_EDITIONS,
            count(db, "newspaper_editions"),
            "M7 ships 78 editions (6 frozen N5 editions + 18 per N4-N1 tier)",
        )
        assertEquals(
            M7_BLOCKS,
            count(db, "newspaper_blocks"),
            "M7 ships 468 blocks (78 editions x 6 schema-legal minigames)",
        )
    }

    @Test
    fun m7DictionaryDepthCoversFullJoyoLadder() {
        val db = dbOrSkip() ?: return

        // M7 ships the complete jōyō ladder instead of the M6 G1-G2 slice: 92 kana
        // plus every teachable jōyō glyph (2,136 minus 𠮟, because KanjiVG
        // publishes no stroke paths for it and stroke_paths_json is NOT NULL).
        // 2,227 is a floor, not a target: a regression here means the full parse
        // never reached the shipped asset.
        val characters = count(db, "script_characters")
        assertTrue(
            characters >= M7_SCRIPT_CHARACTERS_FLOOR,
            "script_characters regressed to $characters < $M7_SCRIPT_CHARACTERS_FLOOR " +
                "(92 kana + 2,135 jōyō kanji)",
        )

        val kanjiByTier = query(
            db,
            "SELECT target_level, COUNT(*) FROM script_characters " +
                "WHERE script_type = 'kanji' GROUP BY target_level",
        ) { rs -> rs.getString(1) to rs.getInt(2) }.toMap()
        JLPT_TIERS.forEach { tier ->
            val shipped = kanjiByTier[tier] ?: 0
            val expected = M7_KANJI_BY_TIER[tier]
            assertTrue(shipped > 0, "script_characters has no $tier kanji")
            assertEquals(
                expected,
                shipped,
                "script_characters $tier kanji drifted: the full KANJIDIC2 grade slice " +
                    "did not reach the shipped asset",
            )
        }

        // Every shipped kanji must be teachable: no geometry-free rows may slip in
        // behind the inventory floor.
        val withoutGeometry = query(
            db,
            "SELECT COUNT(*) FROM script_characters WHERE script_type = 'kanji' " +
                "AND (stroke_paths_json IS NULL OR stroke_paths_json = '')",
        ) { rs -> rs.getInt(1) }.single()
        assertEquals(0, withoutGeometry, "kanji rows shipped without stroke geometry")

        val lexical = count(db, "lexical_items")
        assertTrue(
            lexical >= M7_LEXICAL_FLOOR,
            "lexical_items regressed to $lexical < $M7_LEXICAL_FLOOR: the full JMdict " +
                "hand-off did not reach the shipped asset",
        )
        val lexicalByTier = query(
            db,
            "SELECT jlpt_tag, COUNT(*) FROM lexical_items GROUP BY jlpt_tag",
        ) { rs -> rs.getString(1) to rs.getInt(2) }.toMap()
        JLPT_TIERS.forEach { tier ->
            val shipped = lexicalByTier[tier] ?: 0
            assertTrue(shipped > 0, "lexical_items has no $tier rows")
        }
    }

    @Test
    fun everyBlockKanjiIsTaughtWithUsableGeometry() {
        val db = dbOrSkip() ?: return

        // A block that prints a kanji the player was never taught is a dead end;
        // the same goes for a character row whose stroke_paths_json cannot be
        // drawn (the Circle-Drag canvas would render an empty glyph).
        val characters = query(
            db,
            "SELECT character_literal, stroke_paths_json FROM script_characters " +
                "WHERE script_type = 'kanji'",
        ) { rs -> rs.getString(1) to rs.getString(2) }.toMap()

        val blocks = query(db, "SELECT block_id, target_text FROM newspaper_blocks") { rs ->
            rs.getLong(1) to (rs.getString(2) ?: "")
        }
        val missing = sortedSetOf<String>()
        blocks.forEach { (_, text) ->
            text.forEach { char ->
                if (isKanji(char) && char.toString() !in characters) missing += char.toString()
            }
        }
        assertTrue(missing.isEmpty(), "block kanji missing from script_characters: $missing")

        val unlearned = mutableMapOf<String, String>()
        characters.forEach { (literal, json) ->
            val shape = runCatching { Json.parseToJsonElement(json ?: "").jsonObject }.getOrNull()
            val canvas = (shape?.get("canvas") as? JsonPrimitive)?.contentOrNull
            val paths = shape?.get("paths") as? JsonArray
            val problem = when {
                shape == null -> "stroke_paths_json is not a JSON object"
                canvas.isNullOrBlank() -> "missing canvas extent"
                paths == null || paths.isEmpty() -> "no stroke paths"
                paths.any { it.jsonObject["d"]?.jsonPrimitive?.contentOrNull.isNullOrBlank() } ->
                    "a stroke path has no 'd' geometry"
                else -> null
            }
            if (problem != null) unlearned[literal] = problem
        }
        assertTrue(
            unlearned.isEmpty(),
            "script_characters shipped without usable geometry: $unlearned",
        )
    }

    @Test
    fun clippingAndHeadlineTilesNeverShipTruncatedReadings() {
        val db = dbOrSkip() ?: return

        // DEF-05 regression guard: `_token_reading` used to return one kanji's
        // reading for a tile that covered a whole `[base|reading]` ruby tag, so
        // 一人 shipped ひと instead of ひとり and 明日天気 shipped あした instead
        // of あしたてんき. Every kanji tile must now equal the kana its own span
        // covers exactly.
        val rows = query(
            db,
            "SELECT block_id, minigame_type, target_text, phonetic_markup, " +
                "interactive_payload_json FROM newspaper_blocks " +
                "WHERE minigame_type IN ('morning_clipping', 'headline_press')",
        ) { rs ->
            BlockRow(
                blockId = rs.getLong(1),
                minigameType = rs.getString(2),
                targetText = rs.getString(3) ?: "",
                markup = rs.getString(4),
                payloadJson = rs.getString(5),
            )
        }
        assertTrue(rows.isNotEmpty(), "no clipping/headline blocks")

        var clippingChecked = 0
        var headlineChecked = 0
        rows.forEach row@{ row ->
            val markup = row.markup ?: return@row
            val (plain, spans) = rubySpanMap(markup)
            if (plain != row.targetText) return@row
            when (val payload = MinigamePayloadCodec.decode(row.payloadJson)) {
                is MinigamePayload.TheRip -> payload.cards.forEach card@{ card ->
                    if (card.surface.none { isKanji(it) }) return@card
                    val expected = assertNotNull(
                        composeSpanReading(row.targetText, spans, card.surface, card.start),
                        "block ${row.blockId} card '${card.surface}' does not align to target_text",
                    )
                    assertEquals(
                        expected,
                        card.reading,
                        "block ${row.blockId} card '${card.surface}' ships a truncated reading " +
                            "'${card.reading}' (want '$expected')",
                    )
                    clippingChecked++
                }
                is MinigamePayload.HeadlinePress -> {
                    var offset = 0
                    payload.tiles.sortedBy { it.slotIndex }.forEach { tile ->
                        if (tile.surface.any { isKanji(it) }) {
                            val expected = assertNotNull(
                                composeSpanReading(row.targetText, spans, tile.surface, offset),
                                "block ${row.blockId} tile '${tile.surface}' does not align at $offset",
                            )
                            assertEquals(
                                expected,
                                tile.reading,
                                "block ${row.blockId} tile '${tile.surface}' ships a truncated " +
                                    "reading '${tile.reading}' (want '$expected')",
                            )
                            headlineChecked++
                        }
                        offset += tile.surface.length
                    }
                }
                else -> Unit
            }
        }
        // Coverage floors: a build that drops `phonetic_markup` (or ships no kanji
        // cards at all) would pass a "zero mismatches" check vacuously.
        assertTrue(
            clippingChecked >= 190,
            "expected >=190 morning_clipping kanji cards, checked $clippingChecked",
        )
        assertTrue(
            headlineChecked >= 140,
            "expected >=140 headline_press kanji tiles, checked $headlineChecked",
        )
    }

    @Test
    fun magnifierReadingsSpanTheWholeTargetRuby() {
        val db = dbOrSkip() ?: return

        // The Kanji Magnifier asks for the reading of a highlighted span. If the
        // span covers a whole `[base|reading]` tag, the answer must be the whole
        // reading; a single-kanji on-yomi is a truncated (and often wrong) answer.
        val rows = query(
            db,
            "SELECT block_id, target_text, phonetic_markup, interactive_payload_json " +
                "FROM newspaper_blocks WHERE minigame_type = 'kanji_magnifier'",
        ) { rs ->
            BlockRow(
                blockId = rs.getLong(1),
                minigameType = "kanji_magnifier",
                targetText = rs.getString(2) ?: "",
                markup = rs.getString(3),
                payloadJson = rs.getString(4),
            )
        }

        assertTrue(rows.isNotEmpty(), "no kanji_magnifier blocks")
        var checked = 0
        rows.forEach { row ->
            val markup = row.markup ?: return@forEach
            val (plain, spans) = rubySpanMap(markup)
            val payload = MinigamePayloadCodec.decode(row.payloadJson)
                as? MinigamePayload.KanjiMagnifier ?: return@forEach
            val host = payload.contextSentence.ifBlank { row.targetText }
            if (plain != host) return@forEach
            val surface = payload.targetSpan.surface ?: ""
            if (surface.isEmpty()) return@forEach
            val expected = composeSpanReading(host, spans, surface, payload.targetSpan.start)
                ?: return@forEach
            assertEquals(
                expected,
                payload.correctReading,
                "block ${row.blockId} magnifier ships reading '${payload.correctReading}' " +
                    "for '$surface' (want '$expected')",
            )
            checked++
        }
        assertEquals(
            78,
            checked,
            "every kanji_magnifier block must carry a full answer reading",
        )
    }

    @Test
    fun acceptedStrokeCountMatchesShippedPathCount() {
        val db = dbOrSkip() ?: return

        // KANJIDIC2's first stroke_count is often the Chinese variant (牙 5 vs 4,
        // 餌 14 vs 15), so the shipped count must equal the KanjiVG geometry the
        // Circle-Drag canvas actually draws, not a second dictionary's opinion.
        val rows = query(
            db,
            "SELECT character_literal, accepted_stroke_count, stroke_paths_json " +
                "FROM script_characters WHERE script_type = 'kanji'",
        ) { rs -> Triple(rs.getString(1), rs.getInt(2), rs.getString(3)) }
        assertTrue(rows.isNotEmpty(), "no kanji rows")
        rows.forEach { (literal, accepted, json) ->
            val paths = runCatching {
                Json.parseToJsonElement(json ?: "").jsonObject["paths"]!!.jsonArray
            }.getOrElse { emptyList() }
            assertEquals(
                paths.size,
                accepted,
                "kanji '$literal' accepted_stroke_count=$accepted but ships " +
                    "${paths.size} stroke paths",
            )
        }

        // The glyphs whose KANJIDIC2 first count disagreed with KanjiVG.
        val named = mapOf(
            "僅" to 13, "牙" to 4, "葛" to 12, "謎" to 17, "賭" to 16,
            "遜" to 14, "遡" to 14, "餅" to 15, "餌" to 15,
        )
        val shipped = rows.associate { it.first to it.second }
        named.forEach { (literal, expected) ->
            assertEquals(
                expected,
                shipped[literal],
                "kanji '$literal' stroke count must match the shipped KanjiVG paths",
            )
        }
    }

    @Test
    fun attributionManifestIsCommercialSafe() {
        val db = dbOrSkip() ?: return

        val rows = query(
            db,
            "SELECT source_id, dataset_name, license_spdx, attribution_text, source_url " +
                "FROM data_sources_attribution",
        ) { rs ->
            AttributionRow(
                sourceId = rs.getString(1),
                datasetName = rs.getString(2),
                licenseSpdx = rs.getString(3),
                attributionText = rs.getString(4),
                sourceUrl = rs.getString(5),
            )
        }

        assertTrue(rows.isNotEmpty(), "data_sources_attribution is empty")
        rows.forEach { row ->
            assertTrue(
                CommercialLicensePolicy.isCommercialSafe(row.licenseSpdx),
                "non-commercial license ${row.licenseSpdx} on ${row.sourceId} " +
                    "(commercial release blocked)",
            )
            assertTrue(row.datasetName.isNotBlank(), "blank dataset name: ${row.sourceId}")
            assertTrue(row.attributionText.isNotBlank(), "blank attribution: ${row.sourceId}")
            assertTrue(row.sourceUrl.isNotBlank(), "blank source url: ${row.sourceId}")
        }
    }

    @Test
    fun rubyMarkupCoversEveryKanjiInEveryBlock() {
        val db = dbOrSkip() ?: return

        val blocks = query(
            db,
            "SELECT block_id, target_text, phonetic_markup FROM newspaper_blocks",
        ) { rs -> Triple(rs.getLong(1), rs.getString(2), rs.getString(3)) }

        blocks.forEach { (blockId, targetText, markup) ->
            if (targetText.none { isKanji(it) }) return@forEach
            assertTrue(
                !markup.isNullOrBlank(),
                "block $blockId contains kanji but has no phonetic_markup: $targetText",
            )
            val scan = scanRuby(markup!!)
            assertEquals(
                targetText,
                scan.plain,
                "block $blockId ruby strips diverge from target_text",
            )
            targetText.forEachIndexed { index, char ->
                if (isKanji(char)) {
                    assertTrue(
                        scan.inRuby[index],
                        "block $blockId kanji '$char' (#$index) lacks [kanji|kana] ruby: $markup",
                    )
                }
            }
            scan.readings.forEach { reading ->
                assertTrue(reading.isNotBlank(), "block $blockId has a blank ruby reading")
                assertTrue(
                    isAllKana(reading.trim()),
                    "block $blockId ruby reading is not kana: '$reading'",
                )
            }
        }
    }

    @Test
    fun answerOrderingIsBakedAndDeterministic() {
        val db = dbOrSkip() ?: return

        val raws = query(
            db,
            "SELECT block_id, interactive_payload_json FROM newspaper_blocks",
        ) { rs -> rs.getLong(1) to rs.getString(2) }

        raws.forEach { (blockId, raw) ->
            val first = MinigamePayloadCodec.decode(raw)
            val second = MinigamePayloadCodec.decode(raw)
            assertEquals(
                orderSignature(first),
                orderSignature(second),
                "block $blockId shuffles non-deterministically between decodes",
            )
            when (first) {
                is MinigamePayload.KanjiMagnifier -> assertTrue(
                    first.readingOptions.isNotEmpty() &&
                        first.readingOptions.first() != first.correctReading,
                    "block $blockId magnifier order is not a baked shuffle",
                )
                is MinigamePayload.RedPen -> assertTrue(
                    first.options.isNotEmpty() &&
                        first.options.first() != first.correctToken,
                    "block $blockId red pen order is not a baked shuffle",
                )
                else -> Unit
            }
        }
    }

    private data class AttributionRow(
        val sourceId: String,
        val datasetName: String,
        val licenseSpdx: String,
        val attributionText: String,
        val sourceUrl: String,
    )

    private data class RubyScan(
        val plain: String,
        val inRuby: BooleanArray,
        val readings: List<String>,
    )

    /** One `[base|reading]` tag, mapped to its offsets in the plain text. */
    private data class RubySpan(val start: Int, val end: Int, val reading: String)

    private data class BlockRow(
        val blockId: Long,
        val minigameType: String,
        val targetText: String,
        val markup: String?,
        val payloadJson: String,
    )

    /**
     * Mirrors the verifier's `ruby_span_map`: expands `[kanji|kana]` markup into
     * the plain text plus each ruby base's `[start, end)` offsets, so a tile can
     * be asked for the kana its span actually covers.
     */
    private fun rubySpanMap(markup: String): Pair<String, List<RubySpan>> {
        val plain = StringBuilder()
        val spans = mutableListOf<RubySpan>()
        var index = 0
        while (index < markup.length) {
            val open = markup.indexOf('[', index)
            if (open < 0) {
                plain.append(markup, index, markup.length)
                break
            }
            plain.append(markup, index, open)
            val bar = markup.indexOf('|', open + 1)
            val close = markup.indexOf(']', open + 1)
            if (close < 0 || bar !in (open + 1) until close) {
                plain.append(markup[open])
                index = open + 1
                continue
            }
            val base = markup.substring(open + 1, bar)
            val reading = markup.substring(bar + 1, close)
            val start = plain.length
            plain.append(base)
            spans += RubySpan(start, plain.length, reading)
            index = close + 1
        }
        return plain.toString() to spans
    }

    /**
     * Mirrors the verifier's `compose_span_reading`: the kana a surface covers,
     * or null when the span cuts through a ruby tag (the truncation defect).
     * A tile that spans a whole `[base|reading]` tag must report the whole
     * reading, never a single kanji's on-yomi stolen from a multi-kanji tag.
     */
    private fun composeSpanReading(
        text: String,
        spans: List<RubySpan>,
        surface: String,
        start: Int,
    ): String? {
        if (surface.isEmpty() || start < 0 || start + surface.length > text.length) return null
        if (text.substring(start, start + surface.length) != surface) return null
        val end = start + surface.length
        val out = StringBuilder()
        var index = start
        while (index < end) {
            val hit = spans.firstOrNull { index >= it.start && index < it.end }
            if (hit == null) {
                out.append(text[index])
                index += 1
                continue
            }
            if (hit.start < start || hit.end > end) return null
            out.append(hit.reading)
            index = hit.end
        }
        return out.toString()
    }

    /**
     * Expands `[kanji|kana]` segments into plain text plus a per-character mask
     * recording which characters belong to a ruby base.
     */
    private fun scanRuby(markup: String): RubyScan {
        val plain = StringBuilder()
        val mask = mutableListOf<Boolean>()
        val readings = mutableListOf<String>()
        var index = 0
        while (index < markup.length) {
            val open = markup.indexOf('[', index)
            if (open < 0) {
                markup.substring(index).forEach { plain.append(it); mask.add(false) }
                break
            }
            markup.substring(index, open).forEach { plain.append(it); mask.add(false) }
            val bar = markup.indexOf('|', open + 1)
            val close = markup.indexOf(']', open + 1)
            val wellFormed = bar in (open + 1) until close && close > open
            if (!wellFormed) {
                plain.append(markup[open])
                mask.add(false)
                index = open + 1
                continue
            }
            val base = markup.substring(open + 1, bar)
            readings += markup.substring(bar + 1, close)
            base.forEach { plain.append(it); mask.add(true) }
            index = close + 1
        }
        return RubyScan(plain.toString(), mask.toBooleanArray(), readings)
    }

    private fun orderSignature(payload: MinigamePayload): String = when (payload) {
        is MinigamePayload.KanjiMagnifier -> payload.readingOptions.joinToString("|")
        is MinigamePayload.RedPen -> payload.options.joinToString("|")
        is MinigamePayload.HeadlinePress -> payload.trayOrder.joinToString(",")
        else -> payload.minigameType
    }

    // ------------------------------------------------------------------
    // M7: multi-tier dispatch, N5 baseline and query budget
    // ------------------------------------------------------------------

    @Test
    fun n5BaselineSurvivesMultiTierExpansion() {
        val db = dbOrSkip() ?: return

        val n5Editions = query(
            db,
            "SELECT COUNT(*) FROM newspaper_editions WHERE jlpt_level = 'N5'",
        ) { rs -> rs.getInt(1) }.single()
        assertTrue(
            n5Editions >= N5_BASELINE_EDITIONS,
            "N5 editions regressed: $n5Editions < $N5_BASELINE_EDITIONS",
        )

        val n5Blocks = query(
            db,
            "SELECT COUNT(*) FROM newspaper_blocks b " +
                "JOIN newspaper_editions e ON e.edition_id = b.edition_id " +
                "WHERE e.jlpt_level = 'N5'",
        ) { rs -> rs.getInt(1) }.single()
        assertTrue(
            n5Blocks >= N5_BASELINE_BLOCKS,
            "N5 blocks regressed: $n5Blocks < $N5_BASELINE_BLOCKS",
        )

        // Adding tiers must not drop a floor: every edition keeps six desks.
        val offShape = query(
            db,
            "SELECT e.edition_id, COUNT(b.block_id) FROM newspaper_editions e " +
                "LEFT JOIN newspaper_blocks b ON b.edition_id = e.edition_id " +
                "GROUP BY e.edition_id HAVING COUNT(b.block_id) != $BLOCKS_PER_EDITION",
        ) { rs -> rs.getLong(1) to rs.getInt(2) }
        assertTrue(offShape.isEmpty(), "editions without six desks: $offShape")
    }

    @Test
    fun everyEditionDeclaresAKnownJlptTier() {
        val db = dbOrSkip() ?: return
        val levels = query(db, "SELECT DISTINCT jlpt_level FROM newspaper_editions") { rs ->
            rs.getString(1)
        }
        assertTrue(levels.isNotEmpty(), "no editions")
        levels.forEach { level ->
            assertTrue(
                JlptLevel.normalize(level) != null,
                "unknown JLPT tier in newspaper_editions: $level",
            )
        }
    }

    @Test
    fun multiTierSelectorQueriesStayUnderFifteenMillis() {
        val db = dbOrSkip() ?: return
        DriverManager.getConnection("jdbc:sqlite:" + db.absolutePath).use { connection ->
            val editionsSql = """
                SELECT e.edition_id, e.language_code, e.jlpt_level, e.edition_number,
                       e.section_type, e.title_target, e.title_gloss, e.is_benchmark_test,
                       COALESCE(p.percent_complete, 0), e.scene_badge_id
                FROM newspaper_editions e
                LEFT JOIN edition_progress p ON p.edition_id = e.edition_id
                WHERE e.language_code = ?
                ORDER BY e.jlpt_level, e.edition_number
            """.trimIndent()
            val tierSql = """
                SELECT e.edition_id, e.jlpt_level, e.edition_number, e.title_target
                FROM newspaper_editions e
                LEFT JOIN edition_progress p ON p.edition_id = e.edition_id
                WHERE e.language_code = ? AND e.jlpt_level = ?
                ORDER BY e.edition_number
            """.trimIndent()
            val blocksSql = """
                SELECT block_id, edition_id, block_order, minigame_type, target_text,
                       phonetic_markup, english_translation, target_grammar_id,
                       source_id, external_sentence_id, interactive_payload_json
                FROM newspaper_blocks
                WHERE edition_id = ?
                ORDER BY block_order
            """.trimIndent()
            // Empty-SM-2 safeguard: the Home due counter must not scan forever.
            val dueSql = """
                SELECT item_type, item_ref_id
                FROM player_srs_state
                WHERE language_code = ? AND next_due_at <= ?
                ORDER BY next_due_at
                LIMIT 50
            """.trimIndent()

            val firstEdition = connection.createStatement().use { statement ->
                statement.executeQuery("SELECT MIN(edition_id) FROM newspaper_editions").use { rs ->
                    if (rs.next()) rs.getLong(1) else 0L
                }
            }

            val measurements = mapOf(
                "edition catalog" to bestMicros(connection, editionsSql) { it.setString(1, "ja") },
                "tier filter" to bestMicros(connection, tierSql) {
                    it.setString(1, "ja")
                    it.setString(2, "N5")
                },
                "edition blocks" to bestMicros(connection, blocksSql) {
                    it.setLong(1, firstEdition)
                },
                "empty due queue" to bestMicros(connection, dueSql) {
                    it.setString(1, "ja")
                    it.setLong(2, Long.MAX_VALUE)
                },
            )

            measurements.forEach { (label, micros) ->
                println("[PERF] $label: best=${micros}us (budget ${QUERY_BUDGET_MICROS}us)")
                assertTrue(
                    micros < QUERY_BUDGET_MICROS,
                    "$label took ${micros}us, budget is ${QUERY_BUDGET_MICROS}us",
                )
            }
        }
    }

    /** Best-of-[QUERY_SAMPLES] wall time for one full query execution. */
    private fun bestMicros(
        connection: Connection,
        sql: String,
        bind: (PreparedStatement) -> Unit,
    ): Long {
        repeat(QUERY_WARMUP_RUNS) { timedMicros(connection, sql, bind) }
        return (1..QUERY_SAMPLES).minOf { timedMicros(connection, sql, bind) }
    }

    private fun timedMicros(
        connection: Connection,
        sql: String,
        bind: (PreparedStatement) -> Unit,
    ): Long {
        val start = System.nanoTime()
        connection.prepareStatement(sql).use { statement ->
            bind(statement)
            statement.executeQuery().use { rs ->
                while (rs.next()) {
                    rs.getLong(1)
                }
            }
        }
        return (System.nanoTime() - start) / 1_000L
    }

    // ------------------------------------------------------------------
    // Existing M5.1 pedagogical invariants
    // ------------------------------------------------------------------

    @Test
    fun schemaMatchesBundledPolicy() {
        val db = dbOrSkip() ?: return
        val userVersion = query(db, "PRAGMA user_version") { rs -> rs.getLong(1) }.single()
        assertEquals(DatabaseConfig.SCHEMA_VERSION, userVersion)
        // DEF-01: the boot path re-copies the asset unless *every* additive
        // M5.1 column is present, so the shipped bundle must satisfy exactly
        // the same policy the driver applies at runtime.
        val present = BundledDatabasePolicy.requiredTables.flatMap { table ->
            query(db, "PRAGMA table_info($table)") { rs -> "$table." + rs.getString(2) }
        }.toSet()
        assertTrue(
            BundledDatabasePolicy.isCompatible(
                userVersion = userVersion,
                requiredVersion = DatabaseConfig.SCHEMA_VERSION,
                presentColumns = present,
            ),
            "bundled DB fails the boot policy; missing " +
                (BundledDatabasePolicy.requiredColumns - present),
        )
    }

    @Test
    fun allSixMinigameTypesArePresent() {
        val db = dbOrSkip() ?: return
        val types = payloadRows(db).map { it.type }.toSet()
        assertEquals(
            setOf(
                MinigamePayload.HeadlinePress.TYPE,
                MinigamePayload.KanjiMagnifier.TYPE,
                MinigamePayload.RedPen.TYPE,
                MinigamePayload.QuoteVsColumn.TYPE,
                MinigamePayload.Anaphora.TYPE,
                MinigamePayload.TheRip.TYPE,
            ),
            types,
        )
    }

    @Test
    fun magnifierOptionsBakeCorrectAnswerOffFirst() {
        val db = dbOrSkip() ?: return
        val magnifiers = payloadRows(db)
            .mapNotNull { it.payload as? MinigamePayload.KanjiMagnifier }
            .filter { it.readingOptions.isNotEmpty() }
        assertTrue(magnifiers.isNotEmpty(), "no v5.1 magnifier payloads baked")
        magnifiers.forEach { payload ->
            val options = payload.readingOptions
            val correct = payload.correctReading
            assertTrue(options.isNotEmpty(), "empty readingOptions")
            assertTrue(correct in options, "correct reading excluded from options")
            assertFalse(options.first() == correct, "answer sits at index 0")
            val distractors = options.filter { it != correct }
            assertTrue(
                payload.distractors.size >= MIN_DISTRACTORS && distractors.size >= MIN_DISTRACTORS,
                "fewer than $MIN_DISTRACTORS distractors",
            )
            assertEquals(distractors.size, distractors.toSet().size, "duplicate distractors")
            assertTrue(
                options.all { isAllKana(it.trim()) },
                "reading options must be pure kana: $options",
            )
        }
    }

    @Test
    fun redPenOptionsNeverLeadWithAnswer() {
        val db = dbOrSkip() ?: return
        val pens = payloadRows(db)
            .mapNotNull { it.payload as? MinigamePayload.RedPen }
            .filter { it.options.isNotEmpty() }
        assertTrue(pens.isNotEmpty(), "no red_pen payloads")
        pens.forEach { payload ->
            assertFalse(
                payload.options.first() == payload.correctToken,
                "correct token leads the option list",
            )
            assertTrue(
                payload.options.all { it.isNotBlank() },
                "blank correction option: ${payload.options}",
            )
            assertTrue(payload.diagnosticJa.isNotBlank(), "missing Japanese diagnostic")
        }
    }

    @Test
    fun headlineTraysAreBakedNonIdentityPermutations() {
        val db = dbOrSkip() ?: return
        val presses = payloadRows(db)
            .mapNotNull { it.payload as? MinigamePayload.HeadlinePress }
        assertTrue(presses.isNotEmpty(), "no headline_press payloads")
        presses.forEach { payload ->
            val traySize = payload.tiles.size + payload.distractorTiles.size
            assertTrue(payload.trayOrder.isNotEmpty(), "trayOrder not baked")
            assertEquals(traySize, payload.trayOrder.size, "trayOrder does not cover the tray")
            assertEquals(
                traySize,
                payload.trayOrder.toSet().size,
                "trayOrder repeats or drops tiles",
            )
            assertFalse(
                payload.trayOrder.withIndex().all { (index, value) -> index == value },
                "trayOrder is identity (solution printed in order)",
            )
            (payload.tiles.map { TileShim(it.surface, it.reading) } +
                payload.distractorTiles.map { TileShim(it.surface, it.reading) })
                .filter { tile -> tile.surface.any { it.code in 0x4E00..0x9FFF } }
                .forEach { tile ->
                    assertTrue(
                        tile.reading.isNotBlank() && isAllKana(tile.reading.trim()),
                        "kanji tray tile lacks a kana reading: $tile",
                    )
                }
        }
    }

    @Test
    fun quoteBlocksContrastTwoRegistersAndCarryAClaim() {
        val db = dbOrSkip() ?: return
        val quotes = payloadRows(db)
            .mapNotNull { it.payload as? MinigamePayload.QuoteVsColumn }
        assertTrue(quotes.isNotEmpty(), "no quote_vs_column payloads")
        quotes.forEach { payload ->
            assertTrue(payload.strips.size >= 2, "fewer than two register strips")
            val registers = payload.strips.map { it.register }.toSet()
            assertEquals(setOf("spoken", "written"), registers, "strips must contrast registers")
            assertTrue(payload.columnClaim.isNotBlank(), "column claim is empty")
        }
    }

    @Test
    fun anaphoraParagraphsAreMultiClauseWithValidSpans() {
        val db = dbOrSkip() ?: return
        val anaphoras = payloadRows(db)
            .mapNotNull { it.payload as? MinigamePayload.Anaphora }
        assertTrue(anaphoras.isNotEmpty(), "no anaphora payloads")
        anaphoras.forEach { payload ->
            val paragraph = payload.paragraphText
            assertTrue(paragraph.isNotBlank(), "empty paragraph")
            val locative = payload.pronoun in setOf("ここ", "そこ", "あそこ")
            if (locative) {
                assertTrue(
                    paragraph.count { it == '。' } >= 2,
                    "locative pronoun needs >= 2 sentences: $paragraph",
                )
            } else {
                assertTrue(
                    '。' in paragraph || '、' in paragraph,
                    "paragraphText needs multi-clause context: $paragraph",
                )
            }
            assertTrue(payload.candidateSpans.size >= 2, "fewer than two candidates")
            payload.candidateSpans.forEach { span ->
                assertTrue(
                    span.start in 0 until paragraph.length &&
                        span.end <= paragraph.length &&
                        span.start < span.end,
                    "candidate span out of paragraph bounds: $span / ${paragraph.length}",
                )
            }
            val answer = payload.answer.ifBlank { payload.antecedent ?: "" }
            val surfaces = payload.candidateSpans.mapNotNull { it.surface }
            assertTrue(answer in surfaces, "answer $answer missing from candidates $surfaces")
            assertFalse(
                payload.candidateSpans.firstOrNull()?.surface == answer &&
                    payload.candidateSpans.size > 1,
                "antecedent sits in candidate position 0",
            )
            val target = payload.targetSpan
            val pronoun = payload.pronoun
            assertTrue(pronoun != null && pronoun.isNotBlank(), "missing pronoun")
            if (target != null && target.start in 0 until paragraph.length) {
                assertEquals(
                    paragraph.substring(target.start, target.end),
                    pronoun,
                    "pronoun span does not match paragraph",
                )
            }
        }
    }

    @Test
    fun clippingCardsCarryKanaReadingsAndWholeWords() {
        val db = dbOrSkip() ?: return
        val clippings = payloadRows(db)
            .mapNotNull { it.payload as? MinigamePayload.TheRip }
        assertTrue(clippings.isNotEmpty(), "no morning_clipping payloads")
        clippings.forEach { payload ->
            payload.cards.forEach { card ->
                val hasKanji = card.surface.any { it.code in 0x4E00..0x9FFF }
                if (hasKanji) {
                    assertTrue(
                        card.reading.isNotBlank() && isAllKana(card.reading.trim()),
                        "kanji clipping card lacks a kana reading: $card",
                    )
                } else {
                    assertTrue(
                        card.reading.isBlank() || isAllKana(card.reading.trim()),
                        "clipping card reading is not kana: $card",
                    )
                }
                // DEF-11 guard: copula fragments must never ship as tiles.
                assertFalse(
                    card.surface == "で" || card.surface == "す",
                    "split copula tile leaked into cards: $card",
                )
            }
        }
    }

    @Test
    fun personNounCarriesHitReadingNotJinRuby() {
        val db = dbOrSkip() ?: return
        // DEF-10: `[人|じん]` must never appear and 人/ひと must be in the lexicon.
        val markups = query(
            db,
            "SELECT phonetic_markup FROM newspaper_blocks WHERE phonetic_markup IS NOT NULL",
        ) { rs -> rs.getString(1) }
        markups.forEach { markup -> assertFalse("[人|じん]" in markup, "jin ruby leaked: $markup") }
        val hit = query(
            db,
            "SELECT COUNT(*) FROM lexical_items WHERE headword_script = '人' AND primary_reading = 'ひと'",
        ) { rs -> rs.getInt(1) }.single()
        assertTrue(hit >= 1, "人/ひと headword missing from lexical_items")
    }

    private companion object {
        const val MIN_DISTRACTORS = 3
        const val N5_BASELINE_EDITIONS = 6
        const val N5_BASELINE_BLOCKS = 36
        const val BLOCKS_PER_EDITION = 6
        const val QUERY_BUDGET_MICROS = 15_000L
        const val QUERY_WARMUP_RUNS = 8
        const val QUERY_SAMPLES = 24
        // M7 floors: 92 kana + 2,135 jōyō kanji (2,136 minus the one glyph KanjiVG
        // cannot draw), and a dictionary deep enough to cover every tier.
        const val M7_SCRIPT_CHARACTERS_FLOOR = 2_227
        const val M7_LEXICAL_FLOOR = 10_000
        const val M7_EDITIONS = 78
        const val M7_BLOCKS = 468
        // Exact per-tier slices of the 2,135-glyph jōyō ladder the full KANJIDIC2
        // parse assigns to each JLPT band (N5 240 = G1-G2 ... N1 635).
        val M7_KANJI_BY_TIER = mapOf(
            "N5" to 240,
            "N4" to 402,
            "N3" to 384,
            "N2" to 474,
            "N1" to 635,
        )
        val JLPT_TIERS = listOf("N5", "N4", "N3", "N2", "N1")
    }
}

/** Local shim so both tray lists share one reading check. */
private data class TileShim(val surface: String, val reading: String)
