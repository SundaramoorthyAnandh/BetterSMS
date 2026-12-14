package com.bettersms.app

import android.app.Application
import android.content.Context
import androidx.lifecycle.ProcessLifecycleOwner
import com.bettersms.app.bills.BillReminders
import com.bettersms.app.data.SecureStore
import com.bettersms.app.data.SmsRepository
import com.bettersms.app.notify.Notifier
import com.bettersms.app.security.AppLockManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class AppContainer(app: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val store = SecureStore(app)
    val repo = SmsRepository(app, store, appScope)
    val lock = AppLockManager(store)
}

class BetterSmsApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifier.createChannels(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(container.lock)
        container.repo.start()
        // Keep the daily bill check armed, and re-arm it when its time or on/off setting changes.
        container.appScope.launch {
            container.store.data
                .map { it.settings.billReminders to it.settings.billReminderHour }
                .distinctUntilChanged()
                .collect { BillReminders.schedule(this@BetterSmsApp) }
        }
    }
}

fun Context.container(): AppContainer = (applicationContext as BetterSmsApp).container
