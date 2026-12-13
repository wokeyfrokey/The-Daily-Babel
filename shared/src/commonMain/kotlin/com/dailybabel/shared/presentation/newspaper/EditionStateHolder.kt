package com.dailybabel.shared.presentation.newspaper

import com.dailybabel.shared.data.EditionGradingStore
import com.dailybabel.shared.data.EditionProgressStore
import com.dailybabel.shared.data.NewspaperContentStore
import com.dailybabel.shared.data.SrsQueueStore
import com.dailybabel.shared.data.TelemetryStore
import com.dailybabel.shared.data.model.EditionProgressSnapshot
import com.dailybabel.shared.data.model.EditionSummary
import com.dailybabel.shared.data.model.MistakeLogEntry
import com.dailybabel.shared.data.model.NewspaperBlockDto
import com.dailybabel.shared.domain.newspaper.NewsroomRole
import com.dailybabel.shared.domain.srs.ItemType
import com.dailybabel.shared.domain.srs.MasteryStage
import com.dailybabel.shared.domain.srs.SrsReviewResult
import com.dailybabel.shared.domain.telemetry.EditionGradingSummary
import com.dailybabel.shared.presentation.base.BaseStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlin.math.roundToInt

/**
 * v5.0.0 hub-and-spoke edition session (spec 02 §4.2).
 *
 * Replaces the single-feed completion model:
 *  * [openEdition] hydrates the six desk cards and the persisted progress;
 *  * [startBlock] opens one full-screen minigame;
 *  * [submitBlock] persists completion, writes edition-scoped telemetry and
 *    auto-advances to [EditionSessionState.DistributionGrading] at 100 %.
 *
 * Progress writes are serialised with a [Mutex] and always recomputed from the
 * block set, so a corrupted stored percent can never be displayed.
 */
class EditionStateHolder(
    private val contentStore: NewspaperContentStore,
    private val progressStore: EditionProgressStore,
    private val gradingStore: EditionGradingStore? = null,
    private val telemetryStore: TelemetryStore? = null,
    /** Read-only SRS access so an opened desk knows its kanji's mastery stage. */
    private val srsQueue: SrsQueueStore? = null,
    scope: CoroutineScope,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : BaseStateHolder<EditionSessionState, EditionEffect>(
    scope,
    EditionSessionState.Loading,
) {

    private val saveMutex = Mutex()

    private var edition: EditionSummary? = null
    private var blocks: List<NewspaperBlockDto> = emptyList()
    private var completedBlockIds: Set<Long> = emptySet()
    private var isDistributed: Boolean = false
    private var percentComplete: Int = 0
    private var gradingSummary: EditionGradingSummary? = null

    /** Load the dashboard for [editionId] (selector row or deep link). */
    fun openEdition(editionId: Long) {
        launch {
            runCatching {
                val catalog = contentStore.editions()
                val summary = catalog.firstOrNull { it.editionId == editionId }
                    ?: error("Edition $editionId is not in the catalog")
                val editionBlocks = contentStore.blocks(editionId)
                val progress = progressStore.loadProgress(editionId)
                Triple(summary, editionBlocks, progress)
            }.onSuccess { (summary, editionBlocks, progress) ->
                edition = summary
                blocks = editionBlocks
                completedBlockIds = progress?.completedBlockIds.orEmpty()
                isDistributed = progress?.isDistributed ?: false
                percentComplete = percentOf(editionBlocks, completedBlockIds)
                setState(dashboardState())
            }.onFailure { fail(it, "Unable to open the edition dashboard") }
        }
    }

    /** Dashboard -> ActiveMinigame. */
    fun startBlock(blockId: Long) {
        val current = currentState as? EditionSessionState.Dashboard ?: return
        val block = blocks.firstOrNull { it.blockId == blockId } ?: return
        val card = current.desks.firstOrNull { it.blockId == blockId } ?: return
        launch {
            // DEF-14: resolve the block's focus kanji mastery stage from the
            // persisted queue before opening the desk.
            val stage = resolveMasteryStage(block)
            setState(
                EditionSessionState.ActiveMinigame(
                    editionId = current.edition.editionId,
                    block = block,
                    role = card.role,
                    payload = block.payload,
                    masteryStage = stage,
                ),
            )
        }
    }

    /**
     * Mastery scaffolding for one desk.
     *
     * Empty-SM-2 safeguard (M7): Desk 1 (`morning_clipping`) must open even
     * when `player_srs_state` has no rows — a missing queue, an empty table or
     * a failed lookup all fall back to [MasteryStage.GUIDED]. Neither
     * [submitBlock] nor [goToPress] ever consults the queue, so edition
     * completion and distribution stay independent of SRS state.
     */
    private suspend fun resolveMasteryStage(block: NewspaperBlockDto): MasteryStage =
        runCatching {
            focusKanji(block)?.let { glyph ->
                srsQueue?.scheduleFor(ItemType.KANJI, glyph)?.masteryStage
            }
        }.getOrNull() ?: MasteryStage.GUIDED

    /** The first kanji the block's ruby markup highlights, mirroring the UI's
     *  `kanjiItemId` deep-link convention (audit DEF-14). */
    private fun focusKanji(block: NewspaperBlockDto): String? =
        (block.targetText + (block.phoneticMarkup ?: ""))
            .firstOrNull { it in '\u4E00'..'\u9FFF' }?.toString()

    /** ActiveMinigame -> Dashboard, without recording a completion. */
    fun closeMinigame() {
        val active = currentState as? EditionSessionState.ActiveMinigame ?: return
        if (edition?.editionId == active.editionId) {
            setState(dashboardState())
        }
    }

    /**
     * Persist one solved desk.
     *
     * Idempotent per block: replaying an already-stamped desk never writes a
     * duplicate telemetry row or regresses progress. A benchmark edition is
     * graded like any other — there are no hearts and no fail state.
     */
    fun submitBlock(blockId: Long, result: SrsReviewResult) {
        val active = currentState as? EditionSessionState.ActiveMinigame ?: return
        if (active.block.blockId != blockId) return
        val summary = edition ?: return
        if (blockId in completedBlockIds) {
            setState(dashboardState())
            return
        }

        val updated = completedBlockIds + blockId
        val percent = percentOf(blocks, updated)
        completedBlockIds = updated
        percentComplete = percent
        gradingSummary = null

        val snapshot = EditionProgressSnapshot(
            editionId = summary.editionId,
            completedBlockIds = updated,
            percentComplete = percent,
            lastUpdatedAtMillis = nowMillis(),
            isDistributed = isDistributed,
        )

        launch {
            saveMutex.withLock {
                runCatching {
                    progressStore.saveProgress(snapshot)
                    telemetryStore?.record(
                        telemetryFor(summary.editionId, active, result),
                    )
                }.onSuccess {
                    emitEffect(
                        EditionEffect.AutoSaved(summary.editionId, percent),
                    )
                    emitEffect(EditionEffect.BlockCompleted(summary.editionId, blockId))
                    if (blocks.isNotEmpty() && blocks.all { it.blockId in updated }) {
                        onEditionCompleted(summary)
                    } else {
                        setState(dashboardState())
                    }
                }.onFailure { fail(it, "Unable to save edition progress") }
            }
        }
    }

    /**
     * "Go to Press": stamp `is_distributed = 1` and open Reader Grading.
     *
     * Works from the dashboard (re-opened edition) and from the grading screen
     * (idempotent), never from a partially stamped edition.
     */
    fun goToPress() {
        val summary = when (val state = currentState) {
            is EditionSessionState.Dashboard -> state.edition
            is EditionSessionState.DistributionGrading -> state.edition
            else -> edition
        } ?: return
        if (percentComplete < 100) return
        launch {
            saveMutex.withLock {
                runCatching {
                    progressStore.setDistributed(summary.editionId, true)
                    isDistributed = true
                    emitEffect(EditionEffect.Published(summary.editionId))
                    openGrading(summary)
                }.onFailure { fail(it, "Unable to publish the edition") }
            }
        }
    }

    /** DistributionGrading -> Dashboard (back to the desk hub). */
    fun returnToDashboard() {
        val summary = edition ?: return
        launch {
            runCatching { progressStore.loadProgress(summary.editionId) }
                .onSuccess { progress ->
                    if (progress != null) {
                        completedBlockIds = progress.completedBlockIds
                        isDistributed = progress.isDistributed
                        percentComplete = percentOf(blocks, completedBlockIds)
                    }
                    setState(dashboardState())
                }
                .onFailure { setState(dashboardState()) }
        }
    }

    /** Recompute the Reader Grading recap for the current edition. */
    fun refreshGradingSummary() {
        val summary = edition ?: return
        launch {
            runCatching { loadGrading(summary) }
                .onSuccess { grading ->
                    gradingSummary = grading
                    setState(
                        EditionSessionState.DistributionGrading(
                            edition = summary,
                            summary = grading,
                            isDistributed = isDistributed,
                        ),
                    )
                }
                .onFailure { fail(it, "Unable to load Reader Grading") }
        }
    }

    private suspend fun onEditionCompleted(summary: EditionSummary) {
        emitEffect(EditionEffect.EditionCompleted(summary.editionId))
        openGrading(summary)
    }

    private suspend fun openGrading(summary: EditionSummary) {
        val grading = loadGrading(summary)
        gradingSummary = grading
        setState(
            EditionSessionState.DistributionGrading(
                edition = summary,
                summary = grading,
                isDistributed = isDistributed,
            ),
        )
    }

    private suspend fun loadGrading(summary: EditionSummary): EditionGradingSummary =
        gradingStore?.editionGradingSummary(summary.editionId)
            ?: EditionGradingSummary.of(
                editionId = summary.editionId,
                totalBlocks = blocks.size,
                firstTryCleanCount = 0,
                hintAssistedCount = 0,
                mistakeBreakdowns = emptyList(),
                dueRipKanjiCount = 0,
            )

    private fun dashboardState(): EditionSessionState.Dashboard {
        val summary = edition
            ?: error("Dashboard requested before an edition was loaded")
        val cards = blocks.map { block ->
            DeskTaskCard(
                role = NewsroomRole.fromMinigameType(block.minigameType)
                    ?: NewsroomRole.NEWS_LIBRARIAN,
                blockId = block.blockId,
                blockOrder = block.blockOrder,
                completed = block.blockId in completedBlockIds,
                minigameType = block.minigameType,
            )
        }.sortedBy { it.blockOrder }
        return EditionSessionState.Dashboard(
            edition = summary,
            desks = cards,
            percentComplete = percentComplete,
            isReadyForPress = percentComplete >= 100,
        )
    }

    private fun telemetryFor(
        editionId: Long,
        active: EditionSessionState.ActiveMinigame,
        result: SrsReviewResult,
    ): MistakeLogEntry {
        val role = active.role
        val itemType = when (role) {
            NewsroomRole.NEWS_LIBRARIAN -> ItemType.LEX
            NewsroomRole.GALLEY_PROOFREADER -> ItemType.KANJI
            else -> ItemType.GRAMMAR
        }
        val errorCategory = when (role) {
            NewsroomRole.NEWS_LIBRARIAN, NewsroomRole.GALLEY_PROOFREADER -> "hiraganization"
            NewsroomRole.COPY_EDITOR, NewsroomRole.COMPOSITOR -> "attachment"
            NewsroomRole.BEAT_REPORTER -> "register"
            NewsroomRole.MANAGING_EDITOR -> "attachment"
        }
        return MistakeLogEntry(
            languageCode = edition?.languageCode ?: "ja",
            itemType = itemType,
            itemRefId = active.block.targetGrammarId
                ?: active.block.blockId.toString(),
            errorCategory = errorCategory,
            // A hint reveal is recorded even on a success: that is exactly what
            // caps the SM-2 quality at q = 3 without any punitive hearts.
            usedHint = result.usedHint,
            firstTrySuccess = result.firstTrySuccess && result.wrongOrderCount == 0,
            occurredAtMillis = nowMillis(),
            editionId = editionId,
            blockId = active.block.blockId,
        )
    }

    private fun percentOf(entities: List<NewspaperBlockDto>, completed: Set<Long>): Int {
        if (entities.isEmpty()) return 0
        val solved = entities.count { it.blockId in completed }
        return ((solved.toFloat() / entities.size) * 100f).roundToInt().coerceIn(0, 100)
    }

    private fun fail(error: Throwable, fallback: String) {
        val message = error.message ?: fallback
        emitEffect(EditionEffect.ShowError(message))
    }
}
