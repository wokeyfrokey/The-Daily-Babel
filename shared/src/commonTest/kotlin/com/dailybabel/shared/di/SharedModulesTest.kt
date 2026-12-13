package com.dailybabel.shared.di

import com.dailybabel.shared.data.EditionGradingStore
import com.dailybabel.shared.data.EditionProgressStore
import com.dailybabel.shared.data.LexicalCatalogStore
import com.dailybabel.shared.data.LibraryCatalogStore
import com.dailybabel.shared.data.NewspaperContentStore
import com.dailybabel.shared.data.ScriptCatalogStore
import com.dailybabel.shared.data.SrsQueueStore
import com.dailybabel.shared.data.TelemetryStore
import com.dailybabel.shared.data.model.DataSourceAttribution
import com.dailybabel.shared.data.model.EditionProgressSnapshot
import com.dailybabel.shared.data.model.EditionSummary
import com.dailybabel.shared.data.model.LexicalItemSummary
import com.dailybabel.shared.data.model.MinigameJson
import com.dailybabel.shared.data.model.MistakeLogEntry
import com.dailybabel.shared.data.model.NewspaperBlockDto
import com.dailybabel.shared.data.model.ScriptCharacter
import com.dailybabel.shared.data.model.TelemetrySummary
import com.dailybabel.shared.domain.grammar.GrammarValidator
import com.dailybabel.shared.domain.grammar.MorphophonemicValidator
import com.dailybabel.shared.domain.srs.DualTrackSm2Engine
import com.dailybabel.shared.domain.srs.ItemType
import com.dailybabel.shared.domain.srs.SrsSchedule
import com.dailybabel.shared.domain.srs.SrsScheduler
import com.dailybabel.shared.domain.stroke.CircleDragValidator
import com.dailybabel.shared.domain.stroke.StrokeValidator
import com.dailybabel.shared.domain.telemetry.EditionGradingSummary
import com.dailybabel.shared.domain.telemetry.ReaderVerdictTier
import com.dailybabel.shared.presentation.home.HomeStateHolder
import com.dailybabel.shared.presentation.library.LibraryStateHolder
import com.dailybabel.shared.presentation.newspaper.EditionStateHolder
import com.dailybabel.shared.presentation.script.ScriptStateHolder
import com.dailybabel.shared.presentation.therip.TheRipStateHolder
import kotlinx.serialization.json.Json
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertSame

/**
 * M5 readiness: the Koin graph must resolve every swappable engine and all five
 * StateHolders without touching a real database.
 */
class SharedModulesTest {

    private val fakePorts = module {
        single<SrsQueueStore> { StubSrsQueue }
        single<ScriptCatalogStore> { StubScriptCatalog }
        single<LexicalCatalogStore> { StubLexicalCatalog }
        single<EditionProgressStore> { StubProgressStore }
        single<NewspaperContentStore> { StubNewspaperContent }
        single<LibraryCatalogStore> { StubLibraryCatalog }
        single<EditionGradingStore> { StubEditionGrading }
        single<TelemetryStore> { StubTelemetry }
    }

    @Test
    fun `engine module binds every swappable interface`() {
        val app = koinApplication { modules(sharedEngineModule) }
        try {
            assertSame(DualTrackSm2Engine, app.koin.get<SrsScheduler>())
            assertIs<MorphophonemicValidator>(app.koin.get<GrammarValidator>())
            assertIs<CircleDragValidator>(app.koin.get<StrokeValidator>())
        } finally {
            app.close()
        }
    }

    @Test
    fun `core module exposes the canonical json configuration`() {
        val app = koinApplication { modules(sharedCoreModule) }
        try {
            assertSame(MinigameJson, app.koin.get<Json>())
        } finally {
            app.close()
        }
    }

    @Test
    fun `presentation module resolves the five production state holders`() {
        val app = koinApplication {
            modules(
                sharedCoreModule,
                sharedEngineModule,
                sharedPresentationModule,
                fakePorts,
            )
        }
        try {
            assertIs<HomeStateHolder>(app.koin.get<HomeStateHolder>())
            assertIs<ScriptStateHolder>(app.koin.get<ScriptStateHolder>())
            assertIs<EditionStateHolder>(app.koin.get<EditionStateHolder>())
            assertIs<TheRipStateHolder>(app.koin.get<TheRipStateHolder>())
            assertIs<LibraryStateHolder>(app.koin.get<LibraryStateHolder>())
        } finally {
            app.close()
        }
    }

    @Test
    fun `shared modules aggregate all four layers`() {
        kotlin.test.assertEquals(4, sharedModules.size)
    }

    // ------------------------------------------------------------------
    // Minimal ports (only the shape matters for graph resolution)
    // ------------------------------------------------------------------

    private object StubSrsQueue : SrsQueueStore {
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

    private object StubScriptCatalog : ScriptCatalogStore {
        override suspend fun characters(
            scriptType: String,
            languageCode: String,
        ): List<ScriptCharacter> = emptyList()

        override suspend fun character(
            literal: String,
            languageCode: String,
        ): ScriptCharacter? = null
    }

    private object StubLexicalCatalog : LexicalCatalogStore {
        override suspend fun lexicalItem(lexId: Long): LexicalItemSummary? = null

        override suspend fun lexicalDistractors(
            correctReading: String,
            correctGloss: String,
            languageCode: String,
            limit: Int,
        ): List<LexicalItemSummary> = emptyList()
    }

    private object StubProgressStore : EditionProgressStore {
        override suspend fun loadProgress(editionId: Long): EditionProgressSnapshot? = null

        override suspend fun saveProgress(snapshot: EditionProgressSnapshot) = Unit

        override suspend fun setDistributed(editionId: Long, isDistributed: Boolean) = Unit
    }

    private object StubNewspaperContent : NewspaperContentStore {
        override suspend fun editions(languageCode: String): List<EditionSummary> = emptyList()

        override suspend fun blocks(editionId: Long): List<NewspaperBlockDto> = emptyList()
    }

    private object StubLibraryCatalog : LibraryCatalogStore {
        override suspend fun publishedEditions(languageCode: String): List<EditionSummary> =
            emptyList()

        override suspend fun attributions(): List<DataSourceAttribution> = emptyList()
    }

    private object StubEditionGrading : EditionGradingStore {
        override suspend fun editionGradingSummary(editionId: Long): EditionGradingSummary =
            EditionGradingSummary(
                editionId = editionId,
                totalBlocks = 0,
                firstTryCleanCount = 0,
                hintAssistedCount = 0,
                readerVerdictTier = ReaderVerdictTier.NEEDS_SECOND_PASS,
            )
    }

    private object StubTelemetry : TelemetryStore {
        override suspend fun record(entry: MistakeLogEntry) = Unit

        override suspend fun summary(languageCode: String): TelemetrySummary =
            TelemetrySummary(0, 0, 0)
    }
}
