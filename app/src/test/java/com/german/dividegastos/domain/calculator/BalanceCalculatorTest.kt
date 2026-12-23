package com.german.dividegastos.domain.calculator

import com.german.dividegastos.domain.model.CalculatedExpense
import com.german.dividegastos.domain.model.SettlementInstruction
import com.german.dividegastos.domain.model.SettlementTransfer
import com.german.dividegastos.domain.model.SplitAllocation
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal

class BalanceCalculatorTest {

    private val pessoa1Id = 1L
    private val pessoa2Id = 2L

    private val rateClpPerBrl = BigDecimal("180.8")

    @Test
    fun `converte CLP para BRL com cotacao 180_8`() {
        // Berlin Happy: $19.990 CLP -> R$ 110,56 total (R$ 55,28 cada)
        assertEquals(11056L, MoneyConverter.clpToBrlCents(19990L, rateClpPerBrl))

        // Registro Civil: $4.270 CLP -> R$ 23,62
        assertEquals(2362L, MoneyConverter.clpToBrlCents(4270L, rateClpPerBrl))

        // Supermercado Tottus: $27.980 CLP -> R$ 154,76 total (R$ 77,38 cada)
        assertEquals(15476L, MoneyConverter.clpToBrlCents(27980L, rateClpPerBrl))
    }

    @Test
    fun `divide valor impar sem perder centavo`() {
        // Supermercado Atacadão: R$ 323,29 pago por Pessoa1
        val splits = BalanceCalculator.calculateEqualSplits(
            amountBrlCents = 32329L,
            paidByMemberId = pessoa1Id,
            participantIds = listOf(pessoa1Id, pessoa2Id)
        )

        assertEquals(
            listOf(
                SplitAllocation(memberId = pessoa2Id, owedBrlCents = 16165L),
                SplitAllocation(memberId = pessoa1Id, owedBrlCents = 16164L)
            ),
            splits
        )
        assertEquals(32329L, splits.sumOf { it.owedBrlCents })
    }

    @Test
    fun `atribui 100 por cento a uma unica pessoa em FULL_SINGLE`() {
        // Ajustes computador escritório: R$ 180,00
        val splits = BalanceCalculator.calculateFullSingleSplit(
            amountBrlCents = 18000L,
            targetMemberId = pessoa2Id
        )

        assertEquals(listOf(SplitAllocation(pessoa2Id, 18000L)), splits)
    }

    @Test
    fun `calcula saldo liquido com despesas dos dois lados e pagamento em especie`() {
        val berlinTotal = MoneyConverter.clpToBrlCents(19990L, rateClpPerBrl) // 11056L

        val expenses = listOf(
            // Bloco principal (pago por Pessoa1) -> Pessoa2 deve 16165 + 18000 + 5528 = 39693
            CalculatedExpense(
                id = 1L,
                paidByMemberId = pessoa1Id,
                amountBrlCents = 32329L,
                splits = BalanceCalculator.calculateEqualSplits(32329L, pessoa1Id, listOf(pessoa1Id, pessoa2Id))
            ),
            CalculatedExpense(
                id = 2L,
                paidByMemberId = pessoa1Id,
                amountBrlCents = 18000L,
                splits = BalanceCalculator.calculateFullSingleSplit(18000L, pessoa2Id)
            ),
            CalculatedExpense(
                id = 3L,
                paidByMemberId = pessoa1Id,
                amountBrlCents = berlinTotal,
                splits = BalanceCalculator.calculateEqualSplits(berlinTotal, pessoa1Id, listOf(pessoa1Id, pessoa2Id))
            ),
            // Bloco laranja (pago por Pessoa2) -> abate 47500 + 8388 + 31000 + 30528 + 1500 = 118916
            CalculatedExpense(
                id = 4L,
                paidByMemberId = pessoa2Id,
                amountBrlCents = 47500L, // Limpeza Dentista (100% Pessoa1)
                splits = BalanceCalculator.calculateFullSingleSplit(47500L, pessoa1Id)
            ),
            CalculatedExpense(
                id = 5L,
                paidByMemberId = pessoa2Id,
                amountBrlCents = 16776L, // Cemig Outubro
                splits = BalanceCalculator.calculateEqualSplits(16776L, pessoa2Id, listOf(pessoa1Id, pessoa2Id))
            ),
            CalculatedExpense(
                id = 6L,
                paidByMemberId = pessoa2Id,
                amountBrlCents = 62000L, // Condomínio Novembro
                splits = BalanceCalculator.calculateEqualSplits(62000L, pessoa2Id, listOf(pessoa1Id, pessoa2Id))
            ),
            CalculatedExpense(
                id = 7L,
                paidByMemberId = pessoa2Id,
                amountBrlCents = 61056L, // Show
                splits = BalanceCalculator.calculateEqualSplits(61056L, pessoa2Id, listOf(pessoa1Id, pessoa2Id))
            ),
            CalculatedExpense(
                id = 8L,
                paidByMemberId = pessoa2Id,
                amountBrlCents = 3000L, // Marmita
                splits = BalanceCalculator.calculateEqualSplits(3000L, pessoa2Id, listOf(pessoa1Id, pessoa2Id))
            )
        )

        // Dinheiro em espécie (R$ 60,00) entregue por Pessoa2 a Pessoa1
        val settlements = listOf(
            SettlementTransfer(
                fromMemberId = pessoa2Id,
                toMemberId = pessoa1Id,
                amountBrlCents = 6000L
            )
        )

        val balances = BalanceCalculator.calculateCycleBalances(
            memberIds = listOf(pessoa1Id, pessoa2Id),
            expenses = expenses,
            settlements = settlements
        )

        val pessoa1 = balances.first { it.memberId == pessoa1Id }
        val pessoa2 = balances.first { it.memberId == pessoa2Id }

        // 39693 - (118916 + 6000) = -85223 (Pessoa1 deve R$ 852,23 para Pessoa2 neste recorte)
        assertEquals(-85223L, pessoa1.netBalanceCents)
        assertEquals(85223L, pessoa2.netBalanceCents)

        val instructions = BalanceCalculator.simplifyDebts(balances)
        assertEquals(
            listOf(SettlementInstruction(fromMemberId = pessoa1Id, toMemberId = pessoa2Id, amountBrlCents = 85223L)),
            instructions
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejeita divisao customizada cuja soma difere do total`() {
        BalanceCalculator.validateCustomSplits(
            amountBrlCents = 10000L,
            splits = listOf(
                SplitAllocation(pessoa1Id, 6000L),
                SplitAllocation(pessoa2Id, 3999L)
            )
        )
    }
}