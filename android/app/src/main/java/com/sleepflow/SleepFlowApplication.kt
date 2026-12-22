package com.sleepflow

import android.app.Application
import com.sleepflow.core.common.AppContainer

class SleepFlowApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
