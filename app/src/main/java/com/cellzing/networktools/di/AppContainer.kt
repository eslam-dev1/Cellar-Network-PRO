package com.cellzing.networktools.di

import android.app.Application
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.cellzing.networktools.data.local.NetworkDatabase
import com.cellzing.networktools.data.local.UserPreferencesRepository
import com.cellzing.networktools.data.network.NetworkExportManager
import com.cellzing.networktools.data.repository.DiagnosticsRepository
import com.cellzing.networktools.data.repository.SignalCoverageRepository
import com.cellzing.networktools.data.repository.TelemetryRepository
import com.cellzing.networktools.ui.NetworkViewModel
import kotlinx.coroutines.CoroutineScope

/**
 * Lightweight application-scoped dependency container following Android's manual DI pattern.
 * Centralizes Room database, DataStore preferences, export manager, and repositories so
 * ViewModels and services avoid redundant instantiation and remain straightforward to unit-test.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: NetworkDatabase by lazy {
        NetworkDatabase.getInstance(appContext)
    }

    val userPreferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(appContext)
    }

    val exportManager: NetworkExportManager by lazy {
        NetworkExportManager(appContext)
    }

    val diagnosticsRepository: DiagnosticsRepository by lazy {
        DiagnosticsRepository(
            context = appContext,
            logDao = database.diagnosticLogDao(),
            exportManager = exportManager
        )
    }

    val signalCoverageRepository: SignalCoverageRepository by lazy {
        SignalCoverageRepository(database.signalSpotDao())
    }

    fun createTelemetryRepository(scope: CoroutineScope): TelemetryRepository =
        TelemetryRepository(appContext, scope)

    companion object {
        @Volatile
        private var instance: AppContainer? = null

        fun getInstance(context: Context): AppContainer {
            return instance ?: synchronized(this) {
                instance ?: AppContainer(context.applicationContext).also { instance = it }
            }
        }
    }
}

class NetworkViewModelFactory(
    private val application: Application,
    private val container: AppContainer = AppContainer.getInstance(application)
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(NetworkViewModel::class.java)) {
            return NetworkViewModel(application, container) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
