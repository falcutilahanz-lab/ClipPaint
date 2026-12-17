package com.clippaint.studio

import android.app.Application

class ClipPaintApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    companion object {
        lateinit var instance: ClipPaintApplication
            private set
    }
}
