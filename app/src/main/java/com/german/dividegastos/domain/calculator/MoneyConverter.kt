package com.german.dividegastos.domain.calculator

import java.math.BigDecimal
import java.math.RoundingMode

object MoneyConverter {

    /**
     * Converte pesos chilenos inteiros para centavos de real.
     * Ex.: clpAmount = 19990, clpPerBrl = 180.8 -> 11056L (R$ 110,56)
     */
    fun clpToBrlCents(
        clpAmount: Long,
        clpPerBrl: BigDecimal
    ): Long {
        require(clpAmount >= 0L) { "Valor em CLP não pode ser negativo." }
        require(clpPerBrl > BigDecimal.ZERO) { "Cotação CLP/BRL deve ser maior que zero." }

        return BigDecimal.valueOf(clpAmount)
            .multiply(BigDecimal.valueOf(100))
            .divide(clpPerBrl, 0, RoundingMode.HALF_UP)
            .longValueExact()
    }
}