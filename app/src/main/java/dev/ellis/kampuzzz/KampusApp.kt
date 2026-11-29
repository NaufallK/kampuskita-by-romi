package dev.ellis.kampuzzz

import android.app.Application
import dev.ellis.kampuzzz.data.Api
import dev.ellis.kampuzzz.ui.AuthRouter

class KampusApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Api.onAuthFailure = { AuthRouter.toLogin(this) }
    }
}
