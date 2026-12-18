package com.rutamercaderistas.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rutamercaderistas.data.preferences.PreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Preferencias de UI que las pantallas leen y escriben: historial de búsqueda de locales y onboarding. */
@HiltViewModel
class UiPrefsViewModel @Inject constructor(
    private val prefs: PreferencesRepository,
) : ViewModel() {

    val searchHistory: StateFlow<List<String>> = prefs.getLocalesSearchHistoryFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun addSearch(query: String) {
        viewModelScope.launch { prefs.addLocalesSearchQuery(query) }
    }

    fun clearSearchHistory() {
        viewModelScope.launch { prefs.clearLocalesSearchHistory() }
    }

    suspend fun isOnboardingDone(): Boolean = prefs.isOnboardingDone()

    fun setOnboardingDone() {
        viewModelScope.launch { prefs.setOnboardingDone() }
    }
}
