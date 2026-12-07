package com.msai

import android.app.Application
import android.content.Context

class MsaiApp : Application() {
    companion object {
        lateinit var ctx: Context
        @Volatile var fg = false
    }

    override fun onCreate() {
        super.onCreate()
        ctx = applicationContext
    }
}
