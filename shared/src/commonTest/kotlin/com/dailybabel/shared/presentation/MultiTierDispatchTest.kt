package com.dailybabel.shared.presentation

import com.dailybabel.shared.data.EditionProgressStore
import com.dailybabel.shared.data.NewspaperContentStore
import com.dailybabel.shared.data.SrsQueueStore
import com.dailybabel.shared.data.model.EditionProgressSnapshot
import com.dailybabel.shared.data.model.EditionSummary
import com.dailybabel.shared.data.model.MinigamePayload
import com.dailybabel.shared.data.model.NewspaperBlockDto
import com.dailybabel.shared.domain.model.JlptLevel
import com.dailybabel.shared.domain.srs.ItemType
import com.dailybabel.shared.domain.srs.SrsReviewResult
import com.dailybabel.shared.domain.srs.SrsSchedule
import com.dailybabel.shared.presentation.home.HomeStateHolder
import com.dailybabel.shared.presentation.newspaper.EditionEffect
import com.dailybabel.shared.presentation.newspaper.EditionSessionState
import com.dailybabel.shared.presentation.newspaper.EditionStateHolder
import com.dailybabel.shared.presentation.newspaper.NewspaperBlockState
import com.dailybabel.shared.presentation.newspaper.NewspaperStateHolder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * M7 multi-tier dispatch: JLPT N5-N1 filtering, adaptive placement unlocks and
 * the empty-SM-2 safeguard that keeps Desk 1 completable and publishable.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MultiTierDispatchTest {

    // ------------------------------------------------------------------
    // Fakes
    // ------------------------------------------------------------------

    private class FakeContent(
        private val editions: List<EditionSummary>,
        private val blocksByEdition: Map<Long, List<NewspaperBlockDto>> = emptyMap(),
    ) : NewspaperContentStore {
        override suspend fun editions(languageCode: String): List<EditionSummary> = editions

        override suspend fun blocks(editionId: Long): List<NewspaperBlockDto> =
            blocksByEdition[editionId].orEmpty()
    }

    private class FakeProgress : EditionProgressStore {
        val saved = mutableListOf<EditionProgressSnapshot>()
        var distributed = false

        override suspend fun loadProgress(editionId: Long): EditionProgressSnapshot? =
            saved.lastOrNull()

        override suspend fun saveProgress(snapshot: EditionProgressSnapshot) {
            saved += snapshot
        }

        override suspend fun setDistributed(editionId: Long, isDistributed: Boolean) {
            distributed = isDistributed
        }
    }

    /** An SRS port with no `player_srs_state` rows at all. */
    private object EmptySrsQueue : SrsQueueStore {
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
        ): SrsSchedule? = null
    }

    // ------------------------------------------------------------------
    // Fixtures
    // ------------------------------------------------------------------

    private fun edition(
        id: Long,
        level: String,
        number: Int,
        percent: Int = 0,
        isBenchmark: Boolean = false,
    ) = EditionSummary(
        editionId = id,
        languageCode = "ja",
        jlptLevel = level,
        editionNumber = number,
        sectionType = "bulletin",
        titleTarget = "$level 第${number}号",
        titleGloss = "$level Issue $number",
        isBenchmarkTest = isBenchmark,
        percentComplete = percent,
    )

    private fun block(
        id: Long,
        editionId: Long,
        order: Int,
        minigameType: String,
    ) = NewspaperBlockDto(
        blockId = id,
        editionId = editionId,
        blockOrder = order,
        minigameType = minigameType,
        targetText = "首相は会見で述べた。",
        phoneticMarkup = "[首相|しゅしょう]は[会見|かいけん]で[述|の]べた。",
        englishTranslation = "The prime minister spoke at the conference.",
        targetGrammarId = "N2-GRAM-001",
        payload = MinigamePayload.TheRip(),
    )

    private fun newspaperBlock(id: Long, order: Int) = NewspaperBlockState(
        blockId = id,
        order = order,
        minigameType = "morning_clipping",
    )

    // ------------------------------------------------------------------
    // Newspaper tier selector
    // ------------------------------------------------------------------

    @Test
    fun `newspaper selector defaults to all unlocked tiers`() = runTest {
        val holder = NewspaperStateHolder(
            progressStore = FakeProgress(),
            contentStore = FakeContent(
                editions = listOf(
                    edition(1L, "N5", 1),
                    edition(2L, "N4", 1),
                    edition(3L, "N3", 1),
                ),
            ),
            scope = this,
        )
        holder.loadEditions()
        advanceUntilIdle()

        assertNull(holder.currentState.selectedJlptFilter)
        assertEquals(1, holder.currentState.visibleEditions.size)
        assertEquals(setOf("N5"), holder.currentState.unlockedTiers)
    }

    @Test
    fun `selecting an unlocked tier narrows the visible editions`() = runTest {
        val holder = NewspaperStateHolder(
            progressStore = FakeProgress(),
            contentStore = FakeContent(
                editions = listOf(
                    edition(1L, "N5", 1),
                    edition(2L, "N4", 1),
                    edition(3L, "N4", 2),
                ),
            ),
            scope = this,
        )
        holder.setUnlockedTiers(setOf("N5", "N4"))
        holder.loadEditions()
        advanceUntilIdle()

        holder.selectJlptFilter("n4")
        advanceUntilIdle()

        assertEquals("N4", holder.currentState.selectedJlptFilter)
        assertEquals(listOf(2L, 3L), holder.currentState.visibleEditions.map { it.editionId })

        holder.selectJlptFilter(null)
        assertEquals(3, holder.currentState.visibleEditions.size)
    }

    @Test
    fun `locked and unknown tiers are refused by the selector`() = runTest {
        val holder = NewspaperStateHolder(
            progressStore = FakeProgress(),
            contentStore = FakeContent(editions = listOf(edition(1L, "N2", 1))),
            scope = this,
        )
        holder.loadEditions()
        advanceUntilIdle()

        holder.selectJlptFilter("N2")
        assertNull(holder.currentState.selectedJlptFilter)

        holder.selectJlptFilter("N9")
        assertNull(holder.currentState.selectedJlptFilter)

        holder.setUnlockedTiers(setOf("N5", "N2"))
        holder.selectJlptFilter("N2")
        assertEquals("N2", holder.currentState.selectedJlptFilter)

        // Reloading progress must not silently drop the selected tier.
        holder.loadEditions()
        advanceUntilIdle()
        assertEquals("N2", holder.currentState.selectedJlptFilter)
    }

    // ------------------------------------------------------------------
    // Home tier ladder + adaptive placement
    // ------------------------------------------------------------------

    @Test
    fun `home aggregates completed editions per tier`() = runTest {
        val holder = HomeStateHolder(
            srsQueue = EmptySrsQueue,
            contentStore = FakeContent(
                editions = listOf(
                    edition(1L, "N5", 1, percent = 100),
                    edition(2L, "N5", 2, percent = 50),
                    edition(3L, "N4", 1, percent = 100),
                ),
            ),
            scope = this,
        )
        holder.refresh()
        advanceUntilIdle()

        val n5 = holder.currentState.tierProgress.getValue("N5")
        assertEquals(2, n5.totalEditions)
        assertEquals(1, n5.completedEditions)
        assertEquals(50, n5.progressPercent)
        assertFalse(n5.isBenchmarkPassed)

        val n4 = holder.currentState.tierProgress.getValue("N4")
        assertEquals(1, n4.completedEditions)
        assertEquals(listOf("N5", "N4"), holder.currentState.orderedTierProgress.map { it.jlptLevel })
    }

    @Test
    fun `a passing benchmark unlocks that tier and a one-step placement skip`() = runTest {
        val holder = HomeStateHolder(
            srsQueue = EmptySrsQueue,
            contentStore = FakeContent(
                editions = listOf(
                    edition(1L, "N5", 1, percent = 100, isBenchmark = true),
                    edition(2L, "N4", 1),
                    edition(3L, "N3", 1),
                ),
            ),
            scope = this,
        )
        holder.refresh()
        advanceUntilIdle()

        assertTrue(holder.currentState.tierProgress.getValue("N5").isBenchmarkPassed)
        assertEquals(setOf("N5", "N4"), holder.currentState.unlockedTiers)
        assertEquals("N3", holder.currentState.nextLockedTier)

        // Adaptive placement for N3 opens N3 and lets the learner place into N2.
        holder.recordBenchmarkResult("N3", passed = true)
        assertEquals(setOf("N5", "N4", "N3", "N2"), holder.currentState.unlockedTiers)
        assertEquals("N1", holder.currentState.nextLockedTier)
    }

    @Test
    fun `failing a benchmark unlocks nothing`() = runTest {
        val holder = HomeStateHolder(
            srsQueue = EmptySrsQueue,
            contentStore = FakeContent(editions = listOf(edition(1L, "N5", 1))),
            scope = this,
        )
        holder.refresh()
        advanceUntilIdle()

        holder.recordBenchmarkResult("N5", passed = false)
        assertEquals(JlptLevel.DEFAULT_UNLOCKED, holder.currentState.unlockedTiers)
        assertFalse(holder.currentState.tierProgress.getValue("N5").isBenchmarkPassed)
    }

    // ------------------------------------------------------------------
    // Empty SM-2 safeguard
    // ------------------------------------------------------------------

    @Test
    fun `desk one completes every edition with an empty srs queue`() = runTest {
        val progress = FakeProgress()
        val holder = EditionStateHolder(
            contentStore = FakeContent(
                editions = listOf(edition(7L, "N5", 1)),
                blocksByEdition = mapOf(
                    7L to listOf(
                        block(10L, 7L, 1, "morning_clipping"),
                        block(11L, 7L, 2, "morning_clipping"),
                    ),
                ),
            ),
            progressStore = progress,
            // No `player_srs_state` rows: Desk 1 must still open and complete.
            srsQueue = EmptySrsQueue,
            scope = this,
        )
        val effects = mutableListOf<EditionEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            holder.effects.collect { effects += it }
        }

        holder.openEdition(7L)
        advanceUntilIdle()

        for (blockId in listOf(10L, 11L)) {
            holder.startBlock(blockId)
            advanceUntilIdle()
            val active = assertIs<EditionSessionState.ActiveMinigame>(holder.currentState)
            holder.submitBlock(
                blockId,
                SrsReviewResult(firstTrySuccess = true, usedHint = false),
            )
            advanceUntilIdle()
            assertEquals(blockId, active.block.blockId)
        }

        assertEquals(100, progress.saved.last().percentComplete)
        assertTrue(effects.any { it is EditionEffect.EditionCompleted })

        val grading = assertIs<EditionSessionState.DistributionGrading>(holder.currentState)
        assertEquals(2, grading.summary.totalBlocks)
        holder.goToPress()
        advanceUntilIdle()

        assertTrue(progress.distributed)
        assertTrue(effects.any { it is EditionEffect.Published })
    }

    @Test
    fun `no bound srs queue never blocks the newspaper auto save`() = runTest {
        val progress = FakeProgress()
        val holder = NewspaperStateHolder(
            progressStore = progress,
            contentStore = FakeContent(editions = listOf(edition(7L, "N5", 1))),
            scope = this,
        )
        holder.showEdition(
            editionId = 7L,
            title = "N5 第1号",
            blocks = (0 until 4).map { newspaperBlock(20L + it, it) },
        )

        for (id in listOf(20L, 21L, 22L, 23L)) {
            holder.completeBlock(id)
            advanceUntilIdle()
        }

        assertEquals(100, holder.currentState.percentComplete)
        assertTrue(holder.currentState.isPublished)
        assertEquals(4, progress.saved.size)
    }
}
