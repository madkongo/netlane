package com.babapps.netlane

import android.app.Application
import com.babapps.netlane.data.AppGraph

class NetlaneApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppGraph.init(this)
    }
}
