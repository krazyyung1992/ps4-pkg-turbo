package com.ps4pkgturbo.app

import android.app.Application
import com.ps4pkgturbo.app.data.AppStateStore

class Ps4PkgTurboApp : Application() {
    lateinit var store: AppStateStore
        private set

    override fun onCreate() {
        super.onCreate()
        store = AppStateStore(this)
    }
}
