package com.german.dividegastos.domain.formatter

import com.german.dividegastos.data.local.dao.ExpenseWithSplits
import com.german.dividegastos.data.local.entity.CycleEntity
import com.german.dividegastos.data.local.entity.MemberEntity
import com.german.dividegastos.data.local.entity.SettlementEntity
import com.german.dividegastos.domain.model.Currency
import com.german.dividegastos.domain.model.CycleStatus
import com.german.dividegastos.domain.model.MemberBalance
import com.german.dividegastos.domain.model.SettlementInstruction
import com.german.dividegastos.domain.model.SplitType
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.util.Locale

object WhatsAppSummaryFormatter {

    private val dateFmt = DateTimeFormatter.ofPattern("dd/MM")

    private fun formatBrl(cents: Long): String {
        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR"))
            .format(cents / 100.0)
    }

    private fun formatClp(units: Long): String {
        val nf = NumberFormat.getIntegerInstance(Locale.forLanguageTag("es-CL"))
        return "$${nf.format(units)} CLP"
    }

    fun formatCycleSummary(
        cycle: CycleEntity,
        membersById: Map<Long, MemberEntity>,
        expenses: List<ExpenseWithSplits>,
        settlements: List<SettlementEntity>,
        balances: List<MemberBalance>,
        instructions: List<SettlementInstruction>,
        totalExpensesBrlCents: Long,
        includeExpenseDetails: Boolean = true
    ): String {
        val sb = StringBuilder()
        val statusTag = if (cycle.status == CycleStatus.CLOSED) " (Fechado)" else ""

        sb.appendLine("📊 *Resumo — ${cycle.name}$statusTag*")
        sb.appendLine(
            "Total gasto: *${formatBrl(totalExpensesBrlCents)}* (${expenses.size} ${if (expenses.size == 1) "despesa" else "despesas"})"
        )
        sb.appendLine()

        sb.appendLine("⚖️ *Fechamento:*")
        if (instructions.isEmpty()) {
            sb.appendLine("• Contas quitadas! Ninguém deve nada.")
        } else {
            instructions.forEach { instruction ->
                val (fromId, toId, amountCents) = instruction
                val fromName = membersById[fromId]?.name ?: "#$fromId"
                val toName = membersById[toId]?.name ?: "#$toId"
                sb.appendLine("• *$fromName* deve *${formatBrl(amountCents)}* para *$toName*")
            }
        }

        if (balances.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("👥 *Resumo por participante:*")
            balances.forEach { bal ->
                val name = membersById[bal.memberId]?.name ?: "#${bal.memberId}"
                sb.appendLine(
                    "• *$name*: pagou ${formatBrl(bal.totalPaidCents)} | parte ${formatBrl(bal.totalOwedCents)}"
                )
            }
        }

        if (settlements.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("✅ *Acertos registrados:*")
            settlements.forEach { s ->
                val fromName = membersById[s.fromMemberId]?.name ?: "?"
                val toName = membersById[s.toMemberId]?.name ?: "?"
                val notePart = s.note?.let { " _($it)_" }.orEmpty()
                sb.appendLine(
                    "• ${s.settlementDate.format(dateFmt)} — $fromName → $toName: *${formatBrl(s.amountBrlCents)}*$notePart"
                )
            }
        }

        if (includeExpenseDetails && expenses.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("🧾 *Despesas:*")
            expenses.forEach { item ->
                val exp = item.expense
                val payer = membersById[exp.paidByMemberId]?.name ?: "?"
                val clpNote = if (exp.currency == Currency.CLP) {
                    " _(${formatClp(exp.originalAmountUnits)})_"
                } else {
                    ""
                }
                val splitTag = when (exp.splitType) {
                    SplitType.EQUAL -> ""
                    SplitType.FULL_SINGLE -> {
                        val target = item.splits.firstOrNull()?.let { membersById[it.memberId]?.name }
                        if (target != null) " [100% $target]" else ""
                    }
                    SplitType.CUSTOM -> " [personalizado]"
                }
                sb.appendLine(
                    "• ${exp.expenseDate.format(dateFmt)} — ${exp.description} ($payer)$splitTag: *${formatBrl(exp.amountBrlCents)}*$clpNote"
                )
            }
        }

        return sb.toString().trimEnd()
    }
}