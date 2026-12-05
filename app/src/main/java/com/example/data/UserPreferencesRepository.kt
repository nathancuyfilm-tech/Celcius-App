package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.celciusDataStore by preferencesDataStore(name = "celcius_prefs")

class UserPreferencesRepository(private val context: Context) {
    private val defaultIuranKey = longPreferencesKey("default_iuran_amount")

    val defaultIuranAmount: Flow<Long> = context.celciusDataStore.data.map { prefs ->
        prefs[defaultIuranKey] ?: 20000L
    }

    suspend fun setDefaultIuranAmount(amount: Long) {
        if (amount <= 0L) return
        context.celciusDataStore.edit { prefs ->
            prefs[defaultIuranKey] = amount
        }
    }
}
