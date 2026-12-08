package com.concertx.app

import android.app.Application
import com.concertx.app.di.AppContainer

/**
 * Application entry point for ConcertX hosting the manual [AppContainer].
 */
class ConcertXApplication : Application() {

    lateinit var appContainer: AppContainer

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(this)
    }
}
