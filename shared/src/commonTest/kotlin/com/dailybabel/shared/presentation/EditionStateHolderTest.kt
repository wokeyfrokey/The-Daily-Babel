package com.dailybabel.shared.presentation

import com.dailybabel.shared.data.EditionGradingStore
import com.dailybabel.shared.data.EditionProgressStore
import com.dailybabel.shared.data.NewspaperContentStore
import com.dailybabel.shared.data.SrsQueueStore
import com.dailybabel.shared.data.TelemetryStore
import com.dailybabel.shared.data.model.EditionProgressSnapshot
import com.dailybabel.shared.data.model.EditionSummary
import com.dailybabel.shared.data.model.MinigamePayload
import com.dailybabel.shared.data.model.MistakeLogEntry
import com.dailybabel.shared.data.model.NewspaperBlockDto
import com.dailybabel.shared.data.model.TelemetrySummary
import com.dailybabel.shared.domain.models.KanjiHintState
import com.dailybabel.shared.domain.srs.DualTrackSm2Engine
import com.dailybabel.shared.domain.srs.ItemType
import com.dailybabel.shared.domain.srs.MasteryStage
import com.dailybabel.shared.domain.srs.SrsReviewResult
import com.dailybabel.shared.domain.srs.SrsSchedule
import com.dailybabel.shared.domain.telemetry.EditionGradingSummary
import com.dailybabel.shared.domain.telemetry.ReaderVerdictTier
import com.dailybabel.shared.presentation.newspaper.EditionSessionState
import com.dailybabel.shared.presentation.newspaper.EditionStateHolder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** v5.0.0 hub-and-spoke session: dashboard -> minigame -> reader grading. */
@OptIn(ExperimentalCoroutinesApi::class)
class EditionStateHolderTest {

    private class FakeContent(
        private val edition: EditionSummary,
        private val blocks: List<NewspaperBlockDto>,
    ) : NewspaperContentStore {
        override suspend fun editions(languageCode: String): List<EditionSummary> =
            listOf(edition)

        override suspend fun blocks(editionId: Long): List<NewspaperBlockDto> = blocks
    }

    private class FakeProgress : EditionProgressStore {
        val saved = mutableListOf<EditionProgressSnapshot>()
        var distributed: Boolean = false

        override suspend fun loadProgress(editionId: Long): EditionProgressSnapshot? =
            saved.lastOrNull()?.copy(isDistributed = distributed)

        override suspend fun saveProgress(snapshot: EditionProgressSnapshot) {
            saved += snapshot
        }

        override suspend fun setDistributed(editionId: Long, isDistributed: Boolean) {
            distributed = isDistributed
        }
    }

    private class FakeGrading : EditionGradingStore {
        override suspend fun editionGradingSummary(editionId: Long): EditionGradingSummary =
            EditionGradingSummary.of(
                editionId = editionId,
                totalBlocks = 2,
                firstTryCleanCount = 2,
                hintAssistedCount = 0,
                mistakeBreakdowns = emptyList(),
                dueRipKanjiCount = 0,
            )
    }

    private class FakeTelemetry : TelemetryStore {
        val rows = mutableListOf<MistakeLogEntry>()

        override suspend fun record(entry: MistakeLogEntry) {
            rows += entry
        }

        override suspend fun summary(languageCode: String): TelemetrySummary =
            TelemetrySummary(rows.size, rows.count { it.firstTrySuccess }, 0)
    }

    /** One persisted KANJI schedule (DEF-14: the mastery stage must reach the desk). */
    private class FakeSrs(private val stage: MasteryStage) : SrsQueueStore {
        override suspend fun dueSchedules(
            nowMillis: Long,
            languageCode: String,
            limit: Int,
        ): List<SrsSchedule> = emptyList()

        override suspend fun dueCount(nowMillis: Long, languageCode: String): Int = 0

        override suspend fun upsert(schedule: SrsSchedule) = Unit

        override suspend fun scheduleFor(
            itemType: ItemType,
            itemRefId: String,
            languageCode: String,
        ): SrsSchedule? = SrsSchedule(
            itemType = itemType,
            itemRefId = itemRefId,
            masteryStage = stage,
            nextDueAtMillis = 0L,
        )
    }

    private fun edition() = EditionSummary(
        editionId = 7L,
        languageCode = "ja",
        jlptLevel = "N5",
        editionNumber = 1,
        sectionType = "bulletin",
        titleTarget = "N5 第1号",
        titleGloss = "N5 Issue 1",
        isBenchmarkTest = false,
        sceneBadgeId = "bulletin",
    )

    private fun block(
        id: Long,
        order: Int,
        minigame: String,
        ruleId: String = "N5-GRAM-001",
    ) = NewspaperBlockDto(
        blockId = id,
        editionId = 7L,
        blockOrder = order,
        minigameType = minigame,
        targetText = "明日は学校が休みです。",
        phoneticMarkup = "[明日|あした]は[学校|がっこう]が[休|やす]みです。",
        englishTranslation = "Tomorrow is a school holiday.",
        targetGrammarId = ruleId,
        payload = MinigamePayload.HeadlinePress(),
    )

    private fun holder(
        scope: kotlinx.coroutines.CoroutineScope,
        progress: FakeProgress = FakeProgress(),
        telemetry: FakeTelemetry = FakeTelemetry(),
        srs: SrsQueueStore? = null,
    ) = EditionStateHolder(
        contentStore = FakeContent(
            edition = edition(),
            blocks = listOf(
                block(10L, 1, "morning_clipping"),
                block(11L, 2, "red_pen"),
            ),
        ),
        progressStore = progress,
        gradingStore = FakeGrading(),
        telemetryStore = telemetry,
        scope = scope,
        srsQueue = srs,
    )

    @Test
    fun `dashboard lists one desk per block with newsroom roles`() = runTest {
        val holder = holder(this)
        holder.openEdition(7L)
        advanceUntilIdle()

        val dashboard = assertIs<EditionSessionState.Dashboard>(holder.currentState)
        assertEquals(2, dashboard.desks.size)
        assertEquals("The News Librarian", dashboard.desks[0].role.titleEn)
        assertEquals("The Copy Editor", dashboard.desks[1].role.titleEn)
        assertEquals(0, dashboard.percentComplete)
        assertTrue(!dashboard.isReadyForPress)
    }

    @Test
    fun `starting a block opens the full screen minigame with its desk`() = runTest {
        val holder = holder(this)
        holder.openEdition(7L)
        advanceUntilIdle()

        holder.startBlock(11L)
        advanceUntilIdle()

        val active = assertIs<EditionSessionState.ActiveMinigame>(holder.currentState)
        assertEquals(7L, active.editionId)
        assertEquals(11L, active.block.blockId)
        assertEquals("red_pen", active.role.minigameType)
    }

    @Test
    fun `submitting a block persists progress and edition scoped telemetry`() = runTest {
        val progress = FakeProgress()
        val telemetry = FakeTelemetry()
        val holder = holder(this, progress, telemetry)
        holder.openEdition(7L)
        advanceUntilIdle()
        holder.startBlock(10L)
        advanceUntilIdle()

        holder.submitBlock(10L, SrsReviewResult(requiredSteps = 1, solvedSteps = 1, usedHint = true))
        advanceUntilIdle()

        val dashboard = assertIs<EditionSessionState.Dashboard>(holder.currentState)
        assertEquals(50, dashboard.percentComplete)
        assertEquals(1, progress.saved.size)
        val row = assertNotNull(telemetry.rows.singleOrNull())
        assertEquals(7L, row.editionId)
        assertEquals(10L, row.blockId)
        assertTrue(row.usedHint)
        assertTrue(row.firstTrySuccess)
        assertEquals("hiraganization", row.errorCategory)
    }

    @Test
    fun `last desk auto advances to reader grading`() = runTest {
        val holder = holder(this)
        holder.openEdition(7L)
        advanceUntilIdle()

        holder.startBlock(10L)
        advanceUntilIdle()
        holder.submitBlock(10L, SrsReviewResult.clean())
        advanceUntilIdle()
        holder.startBlock(11L)
        advanceUntilIdle()
        holder.submitBlock(11L, SrsReviewResult.clean())
        advanceUntilIdle()

        val grading = assertIs<EditionSessionState.DistributionGrading>(holder.currentState)
        assertEquals(7L, grading.edition.editionId)
        assertEquals(ReaderVerdictTier.FRONT_PAGE_HIT, grading.summary.readerVerdictTier)
        assertTrue(!grading.isDistributed)
    }

    @Test
    fun `go to press stamps is distributed`() = runTest {
        val progress = FakeProgress()
        val holder = holder(this, progress)
        holder.openEdition(7L)
        advanceUntilIdle()
        holder.startBlock(10L)
        advanceUntilIdle()
        holder.submitBlock(10L, SrsReviewResult.clean())
        advanceUntilIdle()
        holder.startBlock(11L)
        advanceUntilIdle()
        holder.submitBlock(11L, SrsReviewResult.clean())
        advanceUntilIdle()

        holder.goToPress()
        advanceUntilIdle()

        assertTrue(progress.distributed)
        val grading = assertIs<EditionSessionState.DistributionGrading>(holder.currentState)
        assertTrue(grading.isDistributed)
    }

    @Test
    fun `replaying a solved desk never writes a second telemetry row`() = runTest {
        val telemetry = FakeTelemetry()
        val holder = holder(this, telemetry = telemetry)
        holder.openEdition(7L)
        advanceUntilIdle()
        holder.startBlock(10L)
        advanceUntilIdle()
        holder.submitBlock(10L, SrsReviewResult.clean())
        advanceUntilIdle()
        holder.startBlock(10L)
        advanceUntilIdle()
        holder.submitBlock(10L, SrsReviewResult.lapse())
        advanceUntilIdle()

        assertEquals(1, telemetry.rows.size)
    }

    @Test
    fun `faded desk with the kanji reveal records a hint and caps quality at three`() = runTest {
        val telemetry = FakeTelemetry()
        val holder = holder(
            this,
            telemetry = telemetry,
            srs = FakeSrs(MasteryStage.SEMI_SCAFFOLDED),
        )
        holder.openEdition(7L)
        advanceUntilIdle()
        holder.startBlock(10L)
        advanceUntilIdle()

        // DEF-14: the persisted mastery stage reaches the opened desk.
        val active = assertIs<EditionSessionState.ActiveMinigame>(holder.currentState)
        assertEquals(MasteryStage.SEMI_SCAFFOLDED, active.masteryStage)

        // Mirrors MinigamePageRoute (DEF-13): faded page + `あ` reveal = hint.
        val hint = KanjiHintState.forBlock(active.masteryStage).withHintActive(true)
        assertTrue(hint.countsAsHint)
        val result = SrsReviewResult(requiredSteps = 1, solvedSteps = 1, usedHint = hint.countsAsHint)
        holder.submitBlock(10L, result)
        advanceUntilIdle()

        val row = assertNotNull(telemetry.rows.singleOrNull())
        assertTrue(row.usedHint)
        assertTrue(DualTrackSm2Engine.quality(result) <= 3, "hint run must never score q>3")
    }

    @Test
    fun `english drawer open alone still counts as a hint`() = runTest {
        val telemetry = FakeTelemetry()
        val holder = holder(this, telemetry = telemetry)
        holder.openEdition(7L)
        advanceUntilIdle()
        holder.startBlock(11L)
        advanceUntilIdle()

        // The client computes usedHint = countsAsHint || englishOpen (DEF-13);
        // here the drawer was open when the block was solved.
        val result = SrsReviewResult(requiredSteps = 1, solvedSteps = 1, usedHint = true)
        holder.submitBlock(11L, result)
        advanceUntilIdle()

        val row = assertNotNull(telemetry.rows.singleOrNull())
        assertTrue(row.usedHint)
        assertTrue(DualTrackSm2Engine.quality(result) <= 3)
    }

    @Test
    fun `a skipped required step can never record a truthful first try`() = runTest {
        val telemetry = FakeTelemetry()
        val holder = holder(this, telemetry = telemetry)
        holder.openEdition(7L)
        advanceUntilIdle()
        holder.startBlock(10L)
        advanceUntilIdle()

        // Meaning solved, reading check never attempted.
        val result = SrsReviewResult(requiredSteps = 2, solvedSteps = 1)
        holder.submitBlock(10L, result)
        advanceUntilIdle()

        val row = assertNotNull(telemetry.rows.singleOrNull())
        assertFalse(row.firstTrySuccess)
        assertTrue(DualTrackSm2Engine.quality(result) <= 2)
    }

    @Test
    fun `guided desk without reveal or drawer stays a clean five`() = runTest {
        val telemetry = FakeTelemetry()
        val holder = holder(
            this,
            telemetry = telemetry,
            srs = FakeSrs(MasteryStage.GUIDED),
        )
        holder.openEdition(7L)
        advanceUntilIdle()
        holder.startBlock(10L)
        advanceUntilIdle()

        val active = assertIs<EditionSessionState.ActiveMinigame>(holder.currentState)
        val hint = KanjiHintState.forBlock(active.masteryStage)
        assertTrue(!hint.countsAsHint)
        val result = SrsReviewResult.clean()
        holder.submitBlock(10L, result)
        advanceUntilIdle()

        val row = assertNotNull(telemetry.rows.singleOrNull())
        assertTrue(!row.usedHint)
        assertEquals(5, DualTrackSm2Engine.quality(result))
    }
}
