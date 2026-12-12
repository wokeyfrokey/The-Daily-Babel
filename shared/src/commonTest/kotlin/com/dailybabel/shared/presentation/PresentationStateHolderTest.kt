package com.dailybabel.shared.presentation

import com.dailybabel.shared.data.EditionProgressStore
import com.dailybabel.shared.data.LibraryCatalogStore
import com.dailybabel.shared.data.ScriptCatalogStore
import com.dailybabel.shared.data.SrsQueueStore
import com.dailybabel.shared.data.model.DataSourceAttribution
import com.dailybabel.shared.data.model.EditionProgressSnapshot
import com.dailybabel.shared.data.model.EditionSummary
import com.dailybabel.shared.data.model.ScriptCharacter
import com.dailybabel.shared.domain.srs.ItemType
import com.dailybabel.shared.domain.srs.KumonStage
import com.dailybabel.shared.domain.srs.SrsSchedule
import com.dailybabel.shared.presentation.home.HomeEffect
import com.dailybabel.shared.presentation.home.HomeStateHolder
import com.dailybabel.shared.presentation.library.LibraryStateHolder
import com.dailybabel.shared.presentation.newspaper.NewspaperBlockState
import com.dailybabel.shared.presentation.newspaper.NewspaperEffect
import com.dailybabel.shared.presentation.newspaper.NewspaperStateHolder
import com.dailybabel.shared.presentation.script.ScriptStateHolder
import com.dailybabel.shared.presentation.therip.TheRipStateHolder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * M3A/M4A: StateHolder auto-save, deep-linking and one-shot effects.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PresentationStateHolderTest {

    // ------------------------------------------------------------------
    // Fakes (ports kept intentionally small — spec 09 §3)
    // ------------------------------------------------------------------

    private class FakeProgressStore : EditionProgressStore {
        val saved = mutableListOf<EditionProgressSnapshot>()
        var stored: EditionProgressSnapshot? = null

        override suspend fun loadProgress(editionId: Long): EditionProgressSnapshot? =
            stored?.takeIf { it.editionId == editionId }

        override suspend fun saveProgress(snapshot: EditionProgressSnapshot) {
            saved += snapshot
            stored = snapshot
        }
    }

    private class FakeSrsQueue(
        private val due: List<SrsSchedule> = emptyList(),
        private val dueTotal: Int = due.size,
    ) : SrsQueueStore {
        val upserted = mutableListOf<SrsSchedule>()

        override suspend fun dueSchedules(
            nowMillis: Long,
            languageCode: String,
            limit: Int,
        ): List<SrsSchedule> = due.take(limit)

        override suspend fun dueCount(nowMillis: Long, languageCode: String): Int = dueTotal

        override suspend fun upsert(schedule: SrsSchedule) {
            upserted += schedule
        }
    }

    private class FakeScriptCatalog(
        private val characters: List<ScriptCharacter>,
    ) : ScriptCatalogStore {
        override suspend fun characters(scriptType: String, languageCode: String): List<ScriptCharacter> =
            characters.filter { it.scriptType == scriptType }

        override suspend fun character(literal: String, languageCode: String): ScriptCharacter? =
            characters.firstOrNull { it.literal == literal }
    }

    private class FakeLibrary(
        private val editions: List<EditionSummary> = emptyList(),
        private val attributions: List<DataSourceAttribution> = emptyList(),
    ) : LibraryCatalogStore {
        override suspend fun publishedEditions(languageCode: String): List<EditionSummary> =
            editions.filter { it.isPublished }

        override suspend fun attributions(): List<DataSourceAttribution> = attributions
    }

    private fun blocks(vararg ids: Long): List<NewspaperBlockState> = ids.mapIndexed { index, id ->
        NewspaperBlockState(
            blockId = id,
            order = index,
            minigameType = "headline_press",
        )
    }

    private fun scriptCharacter(
        literal: String,
        scriptType: String = "hiragana",
        strokePathsJson: String = "[\"M0,0 L109,109\"]",
    ) = ScriptCharacter(
        languageCode = "ja",
        literal = literal,
        scriptType = scriptType,
        grade = null,
        acceptedStrokeCount = 1,
        classicalRadical = null,
        targetLevel = "kana",
        strokePathsJson = strokePathsJson,
    )

    private fun edition(percent: Int, id: Long = 1L) = EditionSummary(
        editionId = id,
        languageCode = "ja",
        jlptLevel = "N5",
        editionNumber = 1,
        sectionType = "bulletin",
        titleTarget = "N5 第1号",
        titleGloss = "N5 Issue 1",
        isBenchmarkTest = false,
        percentComplete = percent,
    )

    // ------------------------------------------------------------------
    // Newspaper: task-driven 0%–100% auto-save
    // ------------------------------------------------------------------

    @Test
    fun `newspaper opens at zero percent`() = runTest {
        val holder = NewspaperStateHolder(FakeProgressStore(), scope = this)
        holder.showEdition(1L, "N5 第1号", blocks(10L, 11L, 12L, 13L))

        assertEquals(0, holder.currentState.percentComplete)
        assertEquals(0, holder.currentState.completedCount)
        assertEquals(4, holder.currentState.totalBlocks)
        assertFalse(holder.currentState.isPublished)
    }

    @Test
    fun `solving one block auto-saves 25 percent`() = runTest {
        val store = FakeProgressStore()
        val holder = NewspaperStateHolder(store, scope = this)
        holder.showEdition(1L, "N5 第1号", blocks(10L, 11L, 12L, 13L))

        holder.completeBlock(10L)
        advanceUntilIdle()

        assertEquals(25, holder.currentState.percentComplete)
        assertEquals(1, store.saved.size)
        assertEquals(setOf(10L), store.saved.single().completedBlockIds)
        assertEquals(25, store.saved.single().percentComplete)
        assertFalse(holder.currentState.isSaving)
        assertNotNull(holder.currentState.lastSavedAtMillis)
    }

    @Test
    fun `every solved block writes a new progress row`() = runTest {
        val store = FakeProgressStore()
        val holder = NewspaperStateHolder(store, scope = this)
        holder.showEdition(1L, "N5 第1号", blocks(10L, 11L, 12L, 13L))

        val percents = mutableListOf<Int>()
        for (id in listOf(10L, 11L, 12L, 13L)) {
            holder.completeBlock(id)
            advanceUntilIdle()
            percents += holder.currentState.percentComplete
        }

        assertEquals(listOf(25, 50, 75, 100), percents)
        assertEquals(listOf(25, 50, 75, 100), store.saved.map { it.percentComplete })
        assertTrue(holder.currentState.isPublished)
    }

    @Test
    fun `completion effect fires once the last block is solved`() = runTest {
        val holder = NewspaperStateHolder(FakeProgressStore(), scope = this)
        val effects = mutableListOf<NewspaperEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            holder.effects.collect { effects += it }
        }
        holder.showEdition(1L, "N5 第1号", blocks(10L, 11L))

        holder.completeBlock(10L)
        advanceUntilIdle()
        assertTrue(effects.none { it is NewspaperEffect.EditionCompleted })

        holder.completeBlock(11L)
        advanceUntilIdle()
        assertTrue(effects.any { it is NewspaperEffect.EditionCompleted })
        assertEquals(2, effects.filterIsInstance<NewspaperEffect.AutoSaved>().size)
    }

    @Test
    fun `solving the same block twice does not re-save`() = runTest {
        val store = FakeProgressStore()
        val holder = NewspaperStateHolder(store, scope = this)
        holder.showEdition(1L, "N5 第1号", blocks(10L, 11L))

        holder.completeBlock(10L)
        advanceUntilIdle()
        holder.completeBlock(10L)
        advanceUntilIdle()

        assertEquals(1, store.saved.size)
        assertEquals(50, holder.currentState.percentComplete)
    }

    @Test
    fun `restored progress recomputes a truthful percent`() = runTest {
        val holder = NewspaperStateHolder(FakeProgressStore(), scope = this)
        holder.showEdition(
            editionId = 1L,
            title = "N5 第1号",
            blocks = blocks(10L, 11L, 12L, 13L),
            completedBlockIds = setOf(10L, 11L),
        )
        assertEquals(50, holder.currentState.percentComplete)
        assertEquals(2, holder.currentState.completedCount)
    }

    @Test
    fun `unknown block id is ignored`() = runTest {
        val store = FakeProgressStore()
        val holder = NewspaperStateHolder(store, scope = this)
        holder.showEdition(1L, null, blocks(10L))

        holder.completeBlock(999L)
        advanceUntilIdle()

        assertTrue(store.saved.isEmpty())
        assertEquals(0, holder.currentState.percentComplete)
    }

    // ------------------------------------------------------------------
    // THE RIP: itemId deep-linking
    // ------------------------------------------------------------------

    @Test
    fun `deep link sets the qualified item id and literal`() = runTest {
        val holder = TheRipStateHolder(FakeSrsQueue(), scope = this)

        holder.openItem("kanji:食")
        advanceUntilIdle()

        assertEquals("kanji:食", holder.currentState.selectedItemId)
        assertEquals("食", holder.currentState.selectedItem?.literal)
        assertTrue(holder.currentState.hasSelection)
    }

    @Test
    fun `deep link prefers the loaded due queue`() = runTest {
        val schedule = SrsSchedule(
            itemType = ItemType.KANJI,
            itemRefId = "食",
            kumonStage = KumonStage.SEMI_SCAFFOLDED,
        )
        val holder = TheRipStateHolder(FakeSrsQueue(due = listOf(schedule)), scope = this)

        holder.refreshQueue()
        advanceUntilIdle()
        assertEquals(1, holder.currentState.dueCount)

        holder.openItem("kanji:食")
        advanceUntilIdle()

        val item = assertNotNull(holder.currentState.selectedItem)
        assertEquals("kanji:食", item.itemId)
        assertEquals(KumonStage.SEMI_SCAFFOLDED, item.kumonStage)
    }

    @Test
    fun `deep link hydrates stroke paths from the script catalog`() = runTest {
        val catalog = FakeScriptCatalog(listOf(scriptCharacter("食", scriptType = "kanji")))
        val holder = TheRipStateHolder(FakeSrsQueue(), catalog = catalog, scope = this)

        holder.openItem("kanji:食")
        advanceUntilIdle()

        assertEquals(1, holder.currentState.totalStrokes)
        assertEquals(0, holder.currentState.strokeProgressPercent)
    }

    @Test
    fun `missing item id is a no-op`() = runTest {
        val holder = TheRipStateHolder(FakeSrsQueue(), scope = this)
        holder.completeReview(firstTrySuccess = true)
        advanceUntilIdle()
        assertNull(holder.currentState.selectedItemId)
    }

    // ------------------------------------------------------------------
    // Home / Library / Script
    // ------------------------------------------------------------------

    @Test
    fun `home refresh reads the due count`() = runTest {
        val holder = HomeStateHolder(FakeSrsQueue(dueTotal = 7), scope = this)
        holder.refresh()
        advanceUntilIdle()

        assertEquals(7, holder.currentState.dueReviewCount)
        assertFalse(holder.currentState.isLoading)
    }

    @Test
    fun `home navigation emits one-shot effects`() = runTest {
        val holder = HomeStateHolder(FakeSrsQueue(), scope = this)
        val effects = mutableListOf<HomeEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            holder.effects.collect { effects += it }
        }

        holder.openTheRip()
        advanceUntilIdle()

        assertEquals(listOf<HomeEffect>(HomeEffect.OpenTheRip), effects)
    }

    @Test
    fun `library archive only exposes published editions`() = runTest {
        val holder = LibraryStateHolder(
            FakeLibrary(editions = listOf(edition(100, 1L), edition(40, 2L))),
            scope = this,
        )
        holder.loadArchive()
        advanceUntilIdle()

        assertEquals(1, holder.currentState.archiveCount)
        assertEquals(1L, holder.currentState.publishedEditions.single().editionId)
    }

    @Test
    fun `library licenses load lazily`() = runTest {
        val attribution = DataSourceAttribution(
            sourceId = "jmdict",
            datasetName = "JMdict",
            licenseSpdx = "CC-BY-SA-4.0",
            attributionText = "JMdict © Electronic Dictionary Research and Development Group",
            sourceUrl = "https://www.edrdg.org/jmdict/",
            retrievedDate = "2026-01-01",
        )
        val holder = LibraryStateHolder(FakeLibrary(attributions = listOf(attribution)), scope = this)

        holder.selectTab(com.dailybabel.shared.presentation.library.LibraryTab.LICENSES)
        advanceUntilIdle()

        assertEquals(1, holder.currentState.attributions.size)

        holder.selectAttribution("jmdict")
        advanceUntilIdle()
        assertTrue(holder.currentState.showAttributionSheet)
        assertEquals("JMdict", holder.currentState.selectedAttribution?.datasetName)
    }

    @Test
    fun `script lab groups kana by gojuon row`() = runTest {
        val holder = ScriptStateHolder(
            FakeScriptCatalog(listOf(scriptCharacter("あ"), scriptCharacter("い"))),
            scope = this,
        )
        holder.load()
        advanceUntilIdle()

        val rows = holder.currentState.rows
        assertEquals(2, rows["あ行"]?.size)
        assertEquals("あ", holder.currentState.rows.getValue("あ行").first().literal)
    }

    @Test
    fun `selecting a character prepares a stroke session`() = runTest {
        val holder = ScriptStateHolder(
            FakeScriptCatalog(listOf(scriptCharacter("あ"))),
            scope = this,
        )
        holder.load()
        advanceUntilIdle()

        holder.selectCharacter("あ")
        advanceUntilIdle()

        assertEquals("あ", holder.currentState.selectedLiteral)
        assertEquals(1, holder.currentState.totalStrokes)
        assertNotNull(holder.strokeSession())
    }
}
