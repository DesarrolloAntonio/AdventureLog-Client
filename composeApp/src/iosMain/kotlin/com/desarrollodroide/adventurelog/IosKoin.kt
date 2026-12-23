package com.desarrollodroide.adventurelog

import com.desarrollodroide.adventurelog.core.common.keepUserDataOutOfLogs
import com.desarrollodroide.adventurelog.di.appModule
import org.koin.core.context.startKoin
import org.koin.mp.KoinPlatform
import kotlin.experimental.ExperimentalNativeApi

/**
 * Starts Koin for the iOS app with the shared [appModule]. Swift calls it once at launch; a second
 * call is a no-op, so it is safe wherever it ends up being called from.
 */
@OptIn(ExperimentalNativeApi::class)
fun doInitKoin() {
    if (KoinPlatform.getKoinOrNull() != null) return
    if (!Platform.isDebugBinary) keepUserDataOutOfLogs()
    startKoin { modules(appModule) }
}
