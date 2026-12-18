package com.rutamercaderistas.domain.usecase

import com.rutamercaderistas.domain.model.Promotion
import com.rutamercaderistas.util.cleanBrand
import javax.inject.Inject

data class GroupedPromotions(
    val promotionsByBrand: Map<String, List<Promotion>>,
    val marcasConPromo: Int,
    val totalPromosActivas: Int,
    val promosExpiringToday: Int,
    val promosExpiringTomorrow: Int,
    val promosExpiringSoon: List<Promotion>,
)

class GroupPromotionsUseCase @Inject constructor(
    private val countExpiring: CountExpiringPromotionsUseCase,
) {
    operator fun invoke(promos: List<Promotion>): GroupedPromotions {
        val byBrand = promos.groupBy { it.brand.cleanBrand() }
        return GroupedPromotions(
            promotionsByBrand = byBrand,
            marcasConPromo = byBrand.count { it.value.isNotEmpty() },
            totalPromosActivas = byBrand.values.sumOf { it.size },
            promosExpiringToday = countExpiring.countToday(promos),
            promosExpiringTomorrow = countExpiring.countTomorrow(promos),
            promosExpiringSoon = countExpiring.getExpiringSoon(promos),
        )
    }
}
