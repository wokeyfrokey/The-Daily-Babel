package com.dailybabel.shared.data

import com.dailybabel.shared.config.DatabaseConfig
import com.dailybabel.shared.data.model.MinigamePayload
import com.dailybabel.shared.data.model.MinigamePayloadCodec
import com.dailybabel.shared.platform.BundledDatabasePolicy
import java.io.File
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Audit DEF-16: the *shipped* `daily_babel.db` asset must satisfy every
 * pedagogical data invariant the hardened lab gates check. JVM-only source set
 * (`androidUnitTest`) with sqlite-jdbc, so CI fails when the asset regresses.
 */
class BundledDatabaseInvariantsTest {

    private val dbFile: File by lazy {
        val path = System.getProperty("dailybabel.bundledDb")
        val file = File(path ?: "clients/android-app/src/main/assets/daily_babel.db")
        check(file.isFile) { "bundled asset database not found at ${file.absolutePath}" }
        file
    }

    private fun <T> query(statement: String, mapper: (java.sql.ResultSet) -> T): List<T> =
        DriverManager.getConnection("jdbc:sqlite:" + dbFile.absolutePath).use { connection ->
            connection.createStatement().use { ps ->
                ps.executeQuery(statement).use { rs ->
                    generateSequence { if (rs.next()) rs else null }.map(mapper).toList()
                }
            }
        }

    /** All block payloads, keyed by minigame type, decoded through the real client codec. */
    private data class Row(val blockId: Long, val type: String, val payload: MinigamePayload)

    private fun payloadRows(): List<Row> =
        query(
            "SELECT block_id, minigame_type, interactive_payload_json FROM newspaper_blocks",
        ) { rs ->
            val payload = MinigamePayloadCodec.decode(rs.getString(3))
            assertTrue(
                payload !is MinigamePayload.Unknown,
                "block ${rs.getLong(1)} carries an undecodable payload",
            )
            Row(rs.getLong(1), rs.getString(2), payload)
        }

    private fun isAllKana(text: String): Boolean = text.all {
        it.code in 0x3041..0x3096 || it.code in 0x30A1..0x30FA ||
            it == 'ー' || it == '々' || it == '・' || it == 'ヽ'
    }

    @Test
    fun schemaMatchesBundledPolicy() {
        val userVersion = query("PRAGMA user_version") { rs -> rs.getLong(1) }.single()
        assertEquals(DatabaseConfig.SCHEMA_VERSION, userVersion)
        // DEF-01: the boot path re-copies the asset unless *every* additive
        // M5.1 column is present, so the shipped bundle must satisfy exactly
        // the same policy the driver applies at runtime.
        val present = BundledDatabasePolicy.requiredTables.flatMap { table ->
            query("PRAGMA table_info($table)") { rs -> "$table." + rs.getString(2) }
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
        val types = payloadRows().map { it.type }.toSet()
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
        val magnifiers = payloadRows()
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
        val pens = payloadRows()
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
        val presses = payloadRows()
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
        val quotes = payloadRows()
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
        val anaphoras = payloadRows()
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
        val clippings = payloadRows()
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
        // DEF-10: `[人|じん]` must never appear and 人/ひと must be in the lexicon.
        val markups = query(
            "SELECT phonetic_markup FROM newspaper_blocks WHERE phonetic_markup IS NOT NULL",
        ) { rs -> rs.getString(1) }
        markups.forEach { markup -> assertFalse("[人|じん]" in markup, "jin ruby leaked: $markup") }
        val hit = query(
            "SELECT COUNT(*) FROM lexical_items WHERE headword_script = '人' AND primary_reading = 'ひと'",
        ) { rs -> rs.getInt(1) }.single()
        assertTrue(hit >= 1, "人/ひと headword missing from lexical_items")
    }

    private companion object {
        const val MIN_DISTRACTORS = 3
    }
}

/** Local shim so both tray lists share one reading check. */
private data class TileShim(val surface: String, val reading: String)
