package com.usman.datamanager

import android.app.Application
import com.usman.datamanager.data.Store
import com.usman.datamanager.helper.HelperScript
import com.usman.datamanager.service.Notifs

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Notifs.ensureChannels(this)
        runCatching { HelperScript.write(this) }
    }
}
