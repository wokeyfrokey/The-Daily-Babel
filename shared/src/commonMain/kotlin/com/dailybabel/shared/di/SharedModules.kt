package com.dailybabel.shared.di

import com.dailybabel.shared.data.CurriculumRepository
import com.dailybabel.shared.data.EditionGradingStore
import com.dailybabel.shared.data.EditionProgressStore
import com.dailybabel.shared.data.LexicalCatalogStore
import com.dailybabel.shared.data.LibraryCatalogStore
import com.dailybabel.shared.data.NewspaperContentStore
import com.dailybabel.shared.data.NewspaperRepository
import com.dailybabel.shared.data.ScriptCatalogStore
import com.dailybabel.shared.data.ScriptRepository
import com.dailybabel.shared.data.SrsQueueStore
import com.dailybabel.shared.data.SrsTelemetryRepository
import com.dailybabel.shared.data.TelemetryStore
import com.dailybabel.shared.data.model.MinigameJson
import com.dailybabel.shared.domain.grammar.GrammarValidator
import com.dailybabel.shared.domain.grammar.MorphophonemicValidator
import com.dailybabel.shared.domain.srs.DualTrackSm2Engine
import com.dailybabel.shared.domain.srs.SrsScheduler
import com.dailybabel.shared.domain.stroke.CircleDragValidator
import com.dailybabel.shared.domain.stroke.StrokeValidator
import com.dailybabel.shared.presentation.home.HomeStateHolder
import com.dailybabel.shared.presentation.library.LibraryStateHolder
import com.dailybabel.shared.presentation.newspaper.EditionStateHolder
import com.dailybabel.shared.presentation.script.ScriptStateHolder
import com.dailybabel.shared.presentation.therip.TheRipStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.datetime.Clock
import kotlinx.serialization.json.Json
import org.koin.dsl.module

/**
 * Koin graph for M5 (`:clients:android-app`), split exactly as spec 09 §3 asks:
 * core infra, swappable engines, data ports, presentation.
 *
 * ### Platform contract
 * The **only** binding shared code cannot provide is `SqlDriver`: it is created
 * by the platform `DatabaseDriverFactory(context).createDriver()`. M5 must add
 * it in `androidPlatformModule` before loading these modules:
 *
 * ```kotlin
 * val androidPlatformModule = module {
 *     single<SqlDriver> { DatabaseDriverFactory(androidContext()).createDriver() }
 *     single<SpeechEngine> { SpeechEngineFactory(androidContext()).create() }
 * }
 *
 * startKoin {
 *     androidContext(this@App)
 *     modules(androidPlatformModule, sharedCoreModule, sharedEngineModule, sharedDataModule, sharedPresentationModule)
 * }
 * ```
 *
 * Every engine is bound to its interface, so swapping SM-2 for FSRS or the
 * hitbox matcher for a freehand matcher is a one-line change here.
 */

val sharedCoreModule = module {
    single<Json> { MinigameJson }
    single<Clock> { Clock.System }

    /**
     * App-scoped holder dispatcher.
     *
     * StateHolders are `factory`-scoped but their coroutines must outlive a
     * single composition; M5 may override this binding with its own scope.
     */
    single<CoroutineScope> { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
}

val sharedEngineModule = module {
    single<SrsScheduler> { DualTrackSm2Engine }
    single<GrammarValidator> { MorphophonemicValidator() }
    single<StrokeValidator> { CircleDragValidator() }
}

val sharedDataModule = module {
    // Concrete singletons: one driver-backed instance each.
    single { ScriptRepository(get()) }
    single { NewspaperRepository(get()) }
    single { CurriculumRepository(get()) }
    single { SrsTelemetryRepository(get()) }

    // Narrow ports consumed by the StateHolders (spec 09 §3).
    single<ScriptCatalogStore> { get<ScriptRepository>() }
    single<EditionProgressStore> { get<NewspaperRepository>() }
    single<NewspaperContentStore> { get<NewspaperRepository>() }
    single<LibraryCatalogStore> { get<NewspaperRepository>() }
    single<SrsQueueStore> { get<CurriculumRepository>() }
    // THE RIP's real multi-option distractors come from `lexical_items`.
    single<LexicalCatalogStore> { get<CurriculumRepository>() }
    single<TelemetryStore> { get<SrsTelemetryRepository>() }
    single<EditionGradingStore> { get<SrsTelemetryRepository>() }
}

val sharedPresentationModule = module {
    factory {
        HomeStateHolder(
            srsQueue = get(),
            // M7: tier ladder + adaptive benchmark unlocks read the same
            // catalog the newspaper selector does.
            contentStore = getOrNull<NewspaperContentStore>(),
            scope = get(),
        )
    }
    factory {
        ScriptStateHolder(
            catalog = get(),
            strokeValidator = get(),
            scope = get(),
        )
    }
    // v5 hub-and-spoke is the only production newspaper holder. The legacy v4
    // `NewspaperStateHolder` is intentionally **not** bound here: nothing in the
    // client graph resolves it, and keeping a second divergent auto-save
    // implementation reachable from DI was the defect (audit HIGH-8). It remains
    // constructible directly for its unit tests.
    factory {
        EditionStateHolder(
            contentStore = get<NewspaperContentStore>(),
            progressStore = get<EditionProgressStore>(),
            gradingStore = get<EditionGradingStore>(),
            telemetryStore = get<TelemetryStore>(),
            srsQueue = get<SrsQueueStore>(),
            scope = get(),
        )
    }
    factory {
        TheRipStateHolder(
            srsQueue = get(),
            catalog = get<ScriptCatalogStore>(),
            lexicalStore = get<LexicalCatalogStore>(),
            scheduler = get(),
            scope = get(),
        )
    }
    factory {
        LibraryStateHolder(
            library = get(),
            // Optional: the Android platform module binds
            // AttributionAssetReader(androidContext()) as AttributionManifestReader
            // (M6 licenses.json). Without it the holder falls back to
            // data_sources_attribution rows.
            attributionReader = getOrNull(),
            scope = get(),
        )
    }
}

/** Convenience aggregate for `modules(sharedModules)`. */
val sharedModules = listOf(
    sharedCoreModule,
    sharedEngineModule,
    sharedDataModule,
    sharedPresentationModule,
)
