package com.dailybabel.android.di

import app.cash.sqldelight.db.SqlDriver
import com.dailybabel.android.ui.home.HomeViewModel
import com.dailybabel.android.ui.library.LibraryViewModel
import com.dailybabel.android.ui.newspaper.NewspaperViewModel
import com.dailybabel.android.ui.script.ScriptViewModel
import com.dailybabel.android.ui.therip.TheRipViewModel
import com.dailybabel.shared.platform.AttributionAssetReader
import com.dailybabel.shared.platform.AttributionManifestReader
import com.dailybabel.shared.platform.DatabaseDriverFactory
import com.dailybabel.shared.platform.SpeechEngine
import com.dailybabel.shared.platform.SpeechEngineFactory
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * Android platform bindings (spec 09 §3).
 *
 * The **only** binding shared code cannot provide is [SqlDriver]: it is created
 * once here from the bundled `assets/daily_babel.db`, so all four repositories
 * (`ScriptRepository`, `NewspaperRepository`, `CurriculumRepository`,
 * `SrsTelemetryRepository`) share one connection instead of four handles.
 */
val androidPlatformModule: Module = module {

    single<SqlDriver> { DatabaseDriverFactory(androidContext()).createDriver() }

    // M6: structured licenses.json manifest for the Library licenses sheet.
    single<AttributionManifestReader> { AttributionAssetReader(androidContext()) }

    single { SpeechEngineFactory(androidContext()) }

    single<SpeechEngine> { get<SpeechEngineFactory>().create() }
}

/**
 * Thin ViewModel adapters over the shared StateHolders.
 *
 * Each ViewModel is a `viewModel {}` factory so `koinViewModel()` inside a
 * NavHost destination scopes it to the back-stack entry.
 */
val androidViewModelModule: Module = module {

    viewModel { HomeViewModel(get()) }

    viewModel { ScriptViewModel(get()) }

    viewModel { NewspaperViewModel(get(), get()) }

    viewModel { TheRipViewModel(get()) }

    viewModel { LibraryViewModel(get()) }
}
