package com.dailybabel.android.di

import com.dailybabel.db.BabelDatabase
import com.dailybabel.shared.platform.DatabaseDriverFactory
import com.dailybabel.shared.platform.SpeechEngine
import com.dailybabel.shared.platform.SpeechEngineFactory
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Android platform bindings (spec 09 §3).
 *
 * Everything here is lazy: resolving `BabelDatabase` is the only action that may
 * touch the filesystem, and Milestone 0 UI never requests it. Feature modules
 * (`kanaModule`, `theRipModule`, `newspaperModule`) are added in later milestones.
 */
val androidPlatformModule: Module = module {

    single { DatabaseDriverFactory(androidContext()) }

    single { SpeechEngineFactory(androidContext()) }

    single<SpeechEngine> { get<SpeechEngineFactory>().create() }

    single { BabelDatabase(get<DatabaseDriverFactory>().createDriver()) }
}
