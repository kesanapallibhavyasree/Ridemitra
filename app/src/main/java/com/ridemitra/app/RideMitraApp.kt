package com.ridemitra.app

import android.app.Application
import com.ridemitra.app.data.remote.NetworkModule

class RideMitraApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NetworkModule.init(this)
    }
}
