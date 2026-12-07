package org.example.project.di

import org.koin.core.context.startKoin
import org.koin.mp.KoinPlatformTools

fun ensureKoinInitialized() {
    if (KoinPlatformTools.defaultContext().getOrNull() == null) {
        startKoin {
            modules(appModule)
        }
    }
}
