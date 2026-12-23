package com.german.dividegastos.domain.model

enum class CycleStatus { OPEN, CLOSED }

enum class Currency { BRL, CLP }

enum class SplitType {
    /** Divide igualmente em centavos entre os participantes selecionados. */
    EQUAL,
    /** 100% atribuído a uma pessoa (ex.: Spotify, Bluefit, ajuste PC). */
    FULL_SINGLE,
    /** Valores customizados em centavos por participante. */
    CUSTOM
}

data class SplitAllocation(
    val memberId: Long,
    val owedBrlCents: Long
)

data class CalculatedExpense(
    val id: Long = 0L,
    val paidByMemberId: Long,
    val amountBrlCents: Long,
    val splits: List<SplitAllocation>
)

data class SettlementTransfer(
    val fromMemberId: Long,
    val toMemberId: Long,
    val amountBrlCents: Long
)

/**
 * netBalanceCents > 0: tem a receber (credor)
 * netBalanceCents < 0: tem a pagar (devedor)
 */
data class MemberBalance(
    val memberId: Long,
    val totalPaidCents: Long,
    val totalOwedCents: Long,
    val settlementsSentCents: Long,
    val settlementsReceivedCents: Long,
    val netBalanceCents: Long
)

data class SettlementInstruction(
    val fromMemberId: Long,
    val toMemberId: Long,
    val amountBrlCents: Long
)