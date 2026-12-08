package com.cuppa.coffee

import android.app.Application
import com.cuppa.coffee.data.sync.AccountStore

class CuppaApplication : Application() {

    lateinit var container: AppContainer
        private set

    /**
     * The account token file, one instance per process. DataStore refuses a
     * second live instance on the same file, so every container that is built
     * for a test reuses this one instead of creating its own.
     */
    val account: AccountStore by lazy { AccountStore.create(this) }

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
