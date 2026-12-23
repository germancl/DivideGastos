package com.german.dividegastos.domain.calculator

import com.german.dividegastos.domain.model.CalculatedExpense
import com.german.dividegastos.domain.model.MemberBalance
import com.german.dividegastos.domain.model.SettlementInstruction
import com.german.dividegastos.domain.model.SettlementTransfer
import com.german.dividegastos.domain.model.SplitAllocation

object BalanceCalculator {

    fun calculateEqualSplits(
        amountBrlCents: Long,
        paidByMemberId: Long,
        participantIds: List<Long>
    ): List<SplitAllocation> {
        require(amountBrlCents >= 0L) { "Valor não pode ser negativo." }
        val distinct = participantIds.distinct()
        require(distinct.isNotEmpty()) { "Informe ao menos um participante." }

        val count = distinct.size.toLong()
        val baseShare = amountBrlCents / count
        val remainder = (amountBrlCents % count).toInt()

        // Não-pagadores vêm primeiro para receber o centavo restante; pagador vai por último.
        val ordered = distinct.sortedWith(
            compareBy<Long> { it == paidByMemberId }.thenBy { it }
        )

        return ordered.mapIndexed { index, memberId ->
            val extra = if (index < remainder) 1L else 0L
            SplitAllocation(
                memberId = memberId,
                owedBrlCents = baseShare + extra
            )
        }
    }

    fun calculateFullSingleSplit(
        amountBrlCents: Long,
        targetMemberId: Long
    ): List<SplitAllocation> {
        require(amountBrlCents >= 0L) { "Valor não pode ser negativo." }
        return listOf(SplitAllocation(memberId = targetMemberId, owedBrlCents = amountBrlCents))
    }

    fun validateCustomSplits(
        amountBrlCents: Long,
        splits: List<SplitAllocation>
    ): List<SplitAllocation> {
        require(amountBrlCents >= 0L) { "Valor não pode ser negativo." }
        require(splits.isNotEmpty()) { "Informe ao menos uma divisão." }
        require(splits.none { it.owedBrlCents < 0L }) { "Valores individuais não podem ser negativos." }
        require(splits.map { it.memberId }.distinct().size == splits.size) {
            "Participante duplicado nas divisões."
        }
        val total = splits.sumOf { it.owedBrlCents }
        require(total == amountBrlCents) {
            "Soma das divisões ($total) difere do total da despesa ($amountBrlCents)."
        }
        return splits
    }

    fun calculateCycleBalances(
        memberIds: List<Long>,
        expenses: List<CalculatedExpense>,
        settlements: List<SettlementTransfer>
    ): List<MemberBalance> {
        val allIds = (memberIds +
                expenses.map { it.paidByMemberId } +
                expenses.flatMap { it.splits.map(SplitAllocation::memberId) } +
                settlements.flatMap { listOf(it.fromMemberId, it.toMemberId) }
                ).distinct().sorted()

        val paid = mutableMapOf<Long, Long>().withDefault { 0L }
        val owed = mutableMapOf<Long, Long>().withDefault { 0L }
        val sent = mutableMapOf<Long, Long>().withDefault { 0L }
        val received = mutableMapOf<Long, Long>().withDefault { 0L }

        expenses.forEach { expense ->
            val splitSum = expense.splits.sumOf { it.owedBrlCents }
            require(splitSum == expense.amountBrlCents) {
                "Despesa ${expense.id} inconsistente: splits=$splitSum, total=${expense.amountBrlCents}."
            }
            paid[expense.paidByMemberId] = paid.getValue(expense.paidByMemberId) + expense.amountBrlCents
            expense.splits.forEach { split ->
                owed[split.memberId] = owed.getValue(split.memberId) + split.owedBrlCents
            }
        }

        settlements.forEach { transfer ->
            require(transfer.amountBrlCents >= 0L) { "Acerto não pode ser negativo." }
            sent[transfer.fromMemberId] = sent.getValue(transfer.fromMemberId) + transfer.amountBrlCents
            received[transfer.toMemberId] = received.getValue(transfer.toMemberId) + transfer.amountBrlCents
        }

        return allIds.map { id ->
            val totalPaid = paid.getValue(id)
            val totalOwed = owed.getValue(id)
            val totalSent = sent.getValue(id)
            val totalReceived = received.getValue(id)
            val net = (totalPaid - totalOwed) + totalSent - totalReceived

            MemberBalance(
                memberId = id,
                totalPaidCents = totalPaid,
                totalOwedCents = totalOwed,
                settlementsSentCents = totalSent,
                settlementsReceivedCents = totalReceived,
                netBalanceCents = net
            )
        }
    }

    /**
     * Resume quem deve pagar quanto a quem (funciona para 2 ou mais participantes).
     */
    fun simplifyDebts(balances: List<MemberBalance>): List<SettlementInstruction> {
        val debtors = balances
            .filter { it.netBalanceCents < 0L }
            .sortedWith(compareBy<MemberBalance> { it.netBalanceCents }.thenBy { it.memberId })
            .map { it.memberId to -it.netBalanceCents }
            .toMutableList()

        val creditors = balances
            .filter { it.netBalanceCents > 0L }
            .sortedWith(compareByDescending<MemberBalance> { it.netBalanceCents }.thenBy { it.memberId })
            .map { it.memberId to it.netBalanceCents }
            .toMutableList()

        val result = mutableListOf<SettlementInstruction>()
        var i = 0
        var j = 0

        while (i < debtors.size && j < creditors.size) {
            val (debtorId, debtAmount) = debtors[i]
            val (creditorId, creditAmount) = creditors[j]
            val transfer = minOf(debtAmount, creditAmount)

            if (transfer > 0L) {
                result.add(SettlementInstruction(debtorId, creditorId, transfer))
            }

            val remainingDebt = debtAmount - transfer
            val remainingCredit = creditAmount - transfer

            debtors[i] = debtorId to remainingDebt
            creditors[j] = creditorId to remainingCredit

            if (remainingDebt == 0L) i++
            if (remainingCredit == 0L) j++
        }

        return result
    }
}