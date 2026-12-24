package com.carled.app

import com.carled.app.data.local.TechnicalTextStore
import android.app.Application
import com.carled.app.core.di.ServiceLocator

class CarLedApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        TechnicalTextStore.load(this)
        ServiceLocator.initialize(this)
    }
}