package com.german.dividegastos.di

import android.content.Context
import com.german.dividegastos.data.local.AppDatabase
import com.german.dividegastos.data.prefs.FinancePreferences
import com.german.dividegastos.data.repository.FinanceRepository

class AppContainer(context: Context) {

    private val database: AppDatabase by lazy {
        AppDatabase.getInstance(context)
    }

    private val preferences: FinancePreferences by lazy {
        FinancePreferences(context)
    }

    val financeRepository: FinanceRepository by lazy {
        FinanceRepository(
            database = database,
            dao = database.financeDao(),
            preferences = preferences
        )
    }
}