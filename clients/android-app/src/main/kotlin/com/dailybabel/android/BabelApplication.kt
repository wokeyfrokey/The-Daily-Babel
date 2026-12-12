package com.dailybabel.android

import android.app.Application
import com.dailybabel.android.di.androidPlatformModule
import com.dailybabel.android.di.androidViewModelModule
import com.dailybabel.shared.di.sharedCoreModule
import com.dailybabel.shared.di.sharedDataModule
import com.dailybabel.shared.di.sharedEngineModule
import com.dailybabel.shared.di.sharedPresentationModule
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin
import org.koin.core.logger.Level

class BabelApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        startKoin {
            androidLogger(Level.ERROR)
            androidContext(this@BabelApplication)
            modules(
                androidPlatformModule,
                androidViewModelModule,
                sharedCoreModule,
                sharedEngineModule,
                sharedDataModule,
                sharedPresentationModule,
            )
        }
    }
}
