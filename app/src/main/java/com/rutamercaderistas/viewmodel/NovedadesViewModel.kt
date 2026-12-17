package com.rutamercaderistas.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rutamercaderistas.data.novedades.Novedad
import com.rutamercaderistas.data.novedades.NovedadesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import javax.inject.Inject

data class NovedadesUiState(
    val vigentes: List<Novedad> = emptyList(),
    val anteriores: List<Novedad> = emptyList(),
    val pendientes: Int = 0,
    val cargando: Boolean = false,
    val cargandoAnteriores: Boolean = false,
    val error: String? = null,
    val sinAcceso: Boolean = false,
)

@HiltViewModel
class NovedadesViewModel @Inject constructor(
    private val repo: NovedadesRepository,
) : ViewModel() {

    val ui: StateFlow<NovedadesUiState> = combine(
        repo.vigentes, repo.anteriores, repo.pendientes, repo.cargando, repo.cargandoAnteriores,
    ) { v, a, p, c, ca -> NovedadesUiState(v, a, p, c, ca) }
        .combine(repo.error) { s, e -> s.copy(error = e) }
        .combine(repo.sinAcceso) { s, x -> s.copy(sinAcceso = x) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NovedadesUiState())

    /** Para el punto del menú ⋯ del header. */
    val pendientes: StateFlow<Int> = repo.pendientes

    val urlBase: String get() = repo.urlBase

    fun alAbrir() {
        repo.cargarLocal()
        viewModelScope.launch { repo.refrescarSiCorresponde() }
    }

    fun actualizar() {
        viewModelScope.launch { repo.actualizar(avisar = false) }
    }

    fun cargarAnteriores() {
        viewModelScope.launch { repo.cargarAnteriores() }
    }

    suspend fun datosAdjunto(url: String): ByteArray = repo.datosAdjunto(url)

    fun limpiarError() = repo.limpiarError()
}
