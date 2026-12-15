package com.example.vrjumpjump.p7a3c9e1b.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.example.vrjumpjump.p7a3c9e1b.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        launch(::mainApp)
    }
}
