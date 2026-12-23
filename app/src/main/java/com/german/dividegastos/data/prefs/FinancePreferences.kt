package com.german.dividegastos.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.math.BigDecimal

private val Context.financeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "finance_preferences"
)

data class FinancePrefsState(
    val clpPerBrlRate: BigDecimal = FinancePreferences.DEFAULT_CLP_PER_BRL,
    val rateUpdatedAtEpochMs: Long? = null,
    val selectedCycleId: Long? = null
)

class FinancePreferences(private val context: Context) {

    companion object {
        val DEFAULT_CLP_PER_BRL: BigDecimal = BigDecimal("180.8")

        private val KEY_CLP_PER_BRL = stringPreferencesKey("clp_per_brl_rate")
        private val KEY_RATE_UPDATED_AT = longPreferencesKey("rate_updated_at_epoch_ms")
        private val KEY_SELECTED_CYCLE_ID = longPreferencesKey("selected_cycle_id")
    }

    val prefsFlow: Flow<FinancePrefsState> = context.financeDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val savedRate = prefs[KEY_CLP_PER_BRL]
                ?.toBigDecimalOrNull()
                ?.takeIf { it > BigDecimal.ZERO }
                ?: DEFAULT_CLP_PER_BRL

            FinancePrefsState(
                clpPerBrlRate = savedRate,
                rateUpdatedAtEpochMs = prefs[KEY_RATE_UPDATED_AT],
                selectedCycleId = prefs[KEY_SELECTED_CYCLE_ID]
            )
        }

    suspend fun saveClpPerBrlRate(
        rate: BigDecimal,
        updatedAtEpochMs: Long = System.currentTimeMillis()
    ) {
        require(rate > BigDecimal.ZERO) { "Cotação CLP/BRL deve ser maior que zero." }
        context.financeDataStore.edit { prefs ->
            prefs[KEY_CLP_PER_BRL] = rate.stripTrailingZeros().toPlainString()
            prefs[KEY_RATE_UPDATED_AT] = updatedAtEpochMs
        }
    }

    suspend fun saveSelectedCycleId(cycleId: Long) {
        context.financeDataStore.edit { prefs ->
            prefs[KEY_SELECTED_CYCLE_ID] = cycleId
        }
    }

    suspend fun clearSelectedCycleId() {
        context.financeDataStore.edit { prefs ->
            prefs.remove(KEY_SELECTED_CYCLE_ID)
        }
    }
}