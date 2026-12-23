package com.german.dividegastos.data.repository

import com.german.dividegastos.data.backup.BackupImportSummary
import com.german.dividegastos.data.backup.BackupPayload
import com.german.dividegastos.data.backup.BackupSerializer
import com.german.dividegastos.data.local.AppDatabase
import com.german.dividegastos.data.local.dao.ExpenseWithSplits
import com.german.dividegastos.data.local.dao.FinanceDao
import com.german.dividegastos.data.local.entity.CycleEntity
import com.german.dividegastos.data.local.entity.ExpenseEntity
import com.german.dividegastos.data.local.entity.ExpenseSplitEntity
import com.german.dividegastos.data.local.entity.MemberEntity
import com.german.dividegastos.data.local.entity.SettlementEntity
import com.german.dividegastos.data.prefs.FinancePreferences
import com.german.dividegastos.data.prefs.FinancePrefsState
import com.german.dividegastos.domain.calculator.BalanceCalculator
import com.german.dividegastos.domain.calculator.MoneyConverter
import com.german.dividegastos.domain.model.CalculatedExpense
import com.german.dividegastos.domain.model.Currency
import com.german.dividegastos.domain.model.CycleStatus
import com.german.dividegastos.domain.model.MemberBalance
import com.german.dividegastos.domain.model.SettlementInstruction
import com.german.dividegastos.domain.model.SettlementTransfer
import com.german.dividegastos.domain.model.SplitAllocation
import com.german.dividegastos.domain.model.SplitType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class CycleDashboardData(
    val members: List<MemberEntity>,
    val expenses: List<ExpenseWithSplits>,
    val settlements: List<SettlementEntity>,
    val balances: List<MemberBalance>,
    val instructions: List<SettlementInstruction>,
    val totalExpensesBrlCents: Long
)

data class SaveExpenseInput(
    val expenseId: Long = 0L,
    val cycleId: Long,
    val paidByMemberId: Long,
    val description: String,
    val category: String,
    val expenseDate: LocalDate,
    val currency: Currency,
    /** BRL em centavos; CLP em pesos inteiros. */
    val originalAmountUnits: Long,
    /** Usada apenas quando currency == Currency.CLP; se null, usa a cotação padrão do DataStore. */
    val exchangeRateClpPerBrl: BigDecimal? = null,
    /** Permite sobrescrever manualmente o valor final em centavos de BRL. */
    val manualBrlCentsOverride: Long? = null,
    val splitType: SplitType,
    /** Usado em SplitType.EQUAL. */
    val participantIds: List<Long> = emptyList(),
    /** Usado em SplitType.FULL_SINGLE (quem arca com 100% da despesa). */
    val fullSingleTargetMemberId: Long? = null,
    /** Usado em SplitType.CUSTOM. */
    val customSplits: List<SplitAllocation> = emptyList(),
    val notes: String? = null,
    /** Se true em uma despesa CLP, também atualiza a cotação padrão salva no DataStore. */
    val saveRateAsDefault: Boolean = false
)

class FinanceRepository(
    @Suppress("unused") private val database: AppDatabase,
    private val dao: FinanceDao,
    private val preferences: FinancePreferences
) {
    private val seedMutex = Mutex()

    val prefsFlow: Flow<FinancePrefsState> = preferences.prefsFlow

    fun observeCycles(): Flow<List<CycleEntity>> = dao.observeCycles()

    fun observeActiveMembers(): Flow<List<MemberEntity>> = dao.observeActiveMembers()

    /**
     * Combina membros, despesas (com rateios) e acertos de um ciclo,
     * entregando o saldo líquido e o resumo de quem paga quem prontos para a UI.
     */
    fun observeCycleDashboard(cycleId: Long): Flow<CycleDashboardData> {
        return combine(
            dao.observeActiveMembers(),
            dao.observeExpensesWithSplits(cycleId),
            dao.observeSettlements(cycleId)
        ) { members, expensesWithSplits, settlements ->
            val calculatedExpenses = expensesWithSplits.map { item ->
                CalculatedExpense(
                    id = item.expense.id,
                    paidByMemberId = item.expense.paidByMemberId,
                    amountBrlCents = item.expense.amountBrlCents,
                    splits = item.splits.map { split ->
                        SplitAllocation(
                            memberId = split.memberId,
                            owedBrlCents = split.owedBrlCents
                        )
                    }
                )
            }

            val transfers = settlements.map { s ->
                SettlementTransfer(
                    fromMemberId = s.fromMemberId,
                    toMemberId = s.toMemberId,
                    amountBrlCents = s.amountBrlCents
                )
            }

            val balances = BalanceCalculator.calculateCycleBalances(
                memberIds = members.map { it.id },
                expenses = calculatedExpenses,
                settlements = transfers
            )

            val instructions = BalanceCalculator.simplifyDebts(balances)

            CycleDashboardData(
                members = members,
                expenses = expensesWithSplits,
                settlements = settlements,
                balances = balances,
                instructions = instructions,
                totalExpensesBrlCents = expensesWithSplits.sumOf { it.expense.amountBrlCents }
            )
        }
    }

    /**
     * Garante que o app abra com os 2 participantes padrão e ao menos um ciclo aberto.
     * Seguro para chamar no início do ViewModel (idempotente).
     */
    suspend fun ensureInitialDataSeeded() = seedMutex.withLock {
        if (dao.countMembers() == 0) {
            dao.insertMember(MemberEntity(name = "Person1", colorHex = "#1E6091"))
            dao.insertMember(MemberEntity(name = "Person2", colorHex = "#9B5DE5"))
        }

        val currentCycleId = if (dao.countCycles() == 0) {
            dao.insertCycle(CycleEntity(name = buildDefaultCycleName()))
        } else {
            dao.getLatestCycleId()
        }

        val prefs = preferences.prefsFlow.first()
        if (prefs.selectedCycleId == null && currentCycleId != null) {
            preferences.saveSelectedCycleId(currentCycleId)
        }
    }

    suspend fun createCycle(name: String, selectAfterCreate: Boolean = true): Long {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "O nome do ciclo não pode ficar vazio." }
        val id = dao.insertCycle(CycleEntity(name = cleanName, status = CycleStatus.OPEN))
        if (selectAfterCreate) {
            preferences.saveSelectedCycleId(id)
        }
        return id
    }

    suspend fun setCycleStatus(cycleId: Long, status: CycleStatus) {
        dao.updateCycleStatus(cycleId, status)
    }

    suspend fun saveExpense(input: SaveExpenseInput): Long {
        val cleanDescription = input.description.trim()
        require(cleanDescription.isNotEmpty()) { "Informe uma descrição para a despesa." }
        require(input.originalAmountUnits > 0L) { "O valor deve ser maior que zero." }

        val cleanCategory = input.category.trim().ifEmpty { "Geral" }

        val effectiveRate: BigDecimal?
        val calculatedBrlCents: Long

        when (input.currency) {
            Currency.BRL -> {
                effectiveRate = null
                calculatedBrlCents = input.originalAmountUnits
            }

            Currency.CLP -> {
                val rate = input.exchangeRateClpPerBrl
                    ?: preferences.prefsFlow.first().clpPerBrlRate
                require(rate > BigDecimal.ZERO) { "A cotação CLP/BRL deve ser maior que zero." }
                effectiveRate = rate
                calculatedBrlCents = MoneyConverter.clpToBrlCents(input.originalAmountUnits, rate)
            }
        }

        val finalBrlCents = input.manualBrlCentsOverride ?: calculatedBrlCents
        require(finalBrlCents > 0L) { "O valor final em BRL deve ser maior que zero." }

        val isOverridden = input.manualBrlCentsOverride != null &&
                input.manualBrlCentsOverride != calculatedBrlCents

        val allocations = when (input.splitType) {
            SplitType.EQUAL -> BalanceCalculator.calculateEqualSplits(
                amountBrlCents = finalBrlCents,
                paidByMemberId = input.paidByMemberId,
                participantIds = input.participantIds
            )

            SplitType.FULL_SINGLE -> {
                val targetId = requireNotNull(input.fullSingleTargetMemberId) {
                    "Selecione o responsável pela despesa individual."
                }
                BalanceCalculator.calculateFullSingleSplit(
                    amountBrlCents = finalBrlCents,
                    targetMemberId = targetId
                )
            }

            SplitType.CUSTOM -> BalanceCalculator.validateCustomSplits(
                amountBrlCents = finalBrlCents,
                splits = input.customSplits
            )
        }

        val entity = ExpenseEntity(
            id = input.expenseId,
            cycleId = input.cycleId,
            paidByMemberId = input.paidByMemberId,
            description = cleanDescription,
            category = cleanCategory,
            expenseDate = input.expenseDate,
            currency = input.currency,
            originalAmountUnits = input.originalAmountUnits,
            exchangeRateClpPerBrl = effectiveRate,
            amountBrlCents = finalBrlCents,
            isAmountManuallyOverridden = isOverridden,
            splitType = input.splitType,
            notes = input.notes?.trim()?.ifEmpty { null },
            updatedAtEpochMs = System.currentTimeMillis()
        )

        val splitEntities = allocations.map { allocation ->
            ExpenseSplitEntity(
                expenseId = input.expenseId,
                memberId = allocation.memberId,
                owedBrlCents = allocation.owedBrlCents
            )
        }

        val savedId = if (input.expenseId == 0L) {
            dao.insertExpenseWithSplits(entity, splitEntities)
        } else {
            dao.replaceExpenseWithSplits(entity, splitEntities)
            input.expenseId
        }

        if (input.saveRateAsDefault && effectiveRate != null) {
            preferences.saveClpPerBrlRate(effectiveRate)
        }

        return savedId
    }

    suspend fun deleteExpense(expenseId: Long) {
        dao.deleteExpenseById(expenseId)
    }

    suspend fun restoreExpense(item: ExpenseWithSplits): Long {
        return dao.insertExpenseWithSplits(
            expense = item.expense.copy(id = 0L),
            splits = item.splits
        )
    }

    suspend fun addSettlement(
        cycleId: Long,
        fromMemberId: Long,
        toMemberId: Long,
        amountBrlCents: Long,
        settlementDate: LocalDate = LocalDate.now(),
        note: String? = null
    ): Long {
        require(fromMemberId != toMemberId) { "Pagador e recebedor do acerto devem ser diferentes." }
        require(amountBrlCents > 0L) { "O valor do acerto deve ser maior que zero." }

        return dao.insertSettlement(
            SettlementEntity(
                cycleId = cycleId,
                fromMemberId = fromMemberId,
                toMemberId = toMemberId,
                amountBrlCents = amountBrlCents,
                settlementDate = settlementDate,
                note = note?.trim()?.ifEmpty { null }
            )
        )
    }

    suspend fun deleteSettlement(settlementId: Long) {
        dao.deleteSettlementById(settlementId)
    }

    suspend fun updateExchangeRate(rate: BigDecimal) {
        preferences.saveClpPerBrlRate(rate)
    }

    suspend fun selectCycle(cycleId: Long) {
        preferences.saveSelectedCycleId(cycleId)
    }

    suspend fun clearSelectedCycle() {
        preferences.clearSelectedCycleId()
    }

    private fun buildDefaultCycleName(date: LocalDate = LocalDate.now()): String {
        val localePtBr = Locale.forLanguageTag("pt-BR")
        val formatted = date.format(DateTimeFormatter.ofPattern("MMMM yyyy", localePtBr))
        return formatted.replaceFirstChar { it.titlecase(localePtBr) }
    }

    fun observeAllMembers(): Flow<List<MemberEntity>> = dao.observeAllMembers()

    suspend fun addMember(name: String, colorHex: String = "#2A9D8F"): Long {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "O nome do participante não pode ficar vazio." }
        return dao.insertMember(
            MemberEntity(
                name = cleanName,
                colorHex = colorHex.trim().ifEmpty { "#2A9D8F" },
                isActive = true
            )
        )
    }

    suspend fun updateMember(memberId: Long, name: String, colorHex: String) {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "O nome do participante não pode ficar vazio." }
        dao.updateMemberDetails(
            memberId = memberId,
            name = cleanName,
            colorHex = colorHex.trim().ifEmpty { "#1E6091" }
        )
    }

    suspend fun setMemberActive(memberId: Long, isActive: Boolean) {
        dao.updateMemberActive(memberId, isActive)
    }

    suspend fun exportBackupJson(): String {
        val prefs = preferences.prefsFlow.first()
        val payload = BackupPayload(
            clpPerBrlRate = prefs.clpPerBrlRate,
            selectedCycleId = prefs.selectedCycleId,
            members = dao.getAllMembersOnce(),
            cycles = dao.getAllCyclesOnce(),
            expenses = dao.getAllExpensesOnce(),
            splits = dao.getAllSplitsOnce(),
            settlements = dao.getAllSettlementsOnce()
        )
        return BackupSerializer.toJson(payload)
    }

    suspend fun importBackupJson(rawJson: String): BackupImportSummary {
        val payload = BackupSerializer.fromJson(rawJson)

        dao.replaceAllData(
            members = payload.members,
            cycles = payload.cycles,
            expenses = payload.expenses,
            splits = payload.splits,
            settlements = payload.settlements
        )

        preferences.saveClpPerBrlRate(payload.clpPerBrlRate)

        val cycleToSelect = payload.selectedCycleId
            ?.takeIf { id -> payload.cycles.any { it.id == id } }
            ?: payload.cycles.maxByOrNull { it.createdAtEpochMs }?.id

        if (cycleToSelect != null) {
            preferences.saveSelectedCycleId(cycleToSelect)
        } else {
            preferences.clearSelectedCycleId()
            ensureInitialDataSeeded()
        }

        return BackupImportSummary(
            membersCount = payload.members.size,
            cyclesCount = payload.cycles.size,
            expensesCount = payload.expenses.size,
            settlementsCount = payload.settlements.size
        )
    }
}