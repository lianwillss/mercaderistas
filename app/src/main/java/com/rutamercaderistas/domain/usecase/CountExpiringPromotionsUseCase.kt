package com.rutamercaderistas.domain.usecase

import com.rutamercaderistas.domain.model.Promotion
import java.time.LocalDate
import javax.inject.Inject
import timber.log.Timber

class CountExpiringPromotionsUseCase @Inject constructor() {

    fun countToday(promos: List<Promotion>): Int =
        getExpiringOn(promos, LocalDate.now()).size

    fun countTomorrow(promos: List<Promotion>): Int =
        getExpiringOn(promos, LocalDate.now().plusDays(1)).size

    fun getExpiringToday(promos: List<Promotion>): List<Promotion> =
        getExpiringOn(promos, LocalDate.now())

    fun getExpiringTomorrow(promos: List<Promotion>): List<Promotion> =
        getExpiringOn(promos, LocalDate.now().plusDays(1))

    private fun getExpiringOn(
        promos: List<Promotion>,
        date: LocalDate,
    ): List<Promotion> = promos.filter { promo ->
        try { promo.endDate.isNotBlank() && LocalDate.parse(promo.endDate) == date }
        catch (_: Exception) {
            Timber.w("Error parseando endDate '%s'", promo.endDate)
            false
        }
    }

    fun getExpiringSoon(promos: List<Promotion>, withinDays: Long = 7): List<Promotion> {
        val today = LocalDate.now()
        val limit = today.plusDays(withinDays)
        return promos
            .filter { promo ->
                try {
                    promo.endDate.isNotBlank() && LocalDate.parse(promo.endDate).let { end ->
                        end >= today && end <= limit
                    }
                } catch (_: Exception) {
                    Timber.w("Error parseando endDate '%s' en getExpiringSoon filter", promo.endDate)
                    false
                }
            }
            .sortedBy { promo ->
                try { LocalDate.parse(promo.endDate) }
                catch (_: Exception) {
                    Timber.w("Error parseando endDate '%s' en getExpiringSoon sort", promo.endDate)
                    LocalDate.MAX
                }
            }
    }
}
