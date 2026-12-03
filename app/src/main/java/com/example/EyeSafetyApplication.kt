package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.preferences.SafetyPreferences
import com.example.data.preferences.SafetyPreferencesRepository
import com.example.data.repository.EyeSafetyRepository
import com.example.data.usage.DeviceUsageRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class EyeSafetyApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var database: AppDatabase
        private set
    lateinit var repository: EyeSafetyRepository
        private set

    @Volatile
    var latestPreferences: SafetyPreferences = SafetyPreferences()
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        val prefsRepo = SafetyPreferencesRepository(this)
        val usageRepo = DeviceUsageRepository(this)
        repository = EyeSafetyRepository(
            dao = database.eyeSafetyDao(),
            preferences = prefsRepo,
            usageRepository = usageRepo
        )
        appScope.launch {
            repository.preferencesFlow.collectLatest { prefs ->
                latestPreferences = prefs
            }
        }
    }
}
