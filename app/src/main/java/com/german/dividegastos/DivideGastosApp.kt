package com.german.dividegastos

import android.app.Application
import com.german.dividegastos.di.AppContainer

class DivideGastosApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}