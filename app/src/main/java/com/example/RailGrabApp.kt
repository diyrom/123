package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPrefsRepository
import com.example.data.remote.Rail12306Api
import com.example.data.remote.RailCookieJar
import com.example.data.repository.RailRepository
import com.example.service.NotificationHelper

class AppContainer(app: Application) {
    val cookieJar = RailCookieJar()
    val api = Rail12306Api(cookieJar)
    val database = AppDatabase.getInstance(app)
    val prefsRepo = UserPrefsRepository(app)
    val repository = RailRepository(database, api, prefsRepo)
}

class RailGrabApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.ensureChannels(this)
    }
}
