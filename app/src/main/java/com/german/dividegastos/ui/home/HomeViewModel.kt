package com.german.dividegastos.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.german.dividegastos.data.local.dao.ExpenseWithSplits
import com.german.dividegastos.data.local.entity.CycleEntity
import com.german.dividegastos.data.local.entity.MemberEntity
import com.german.dividegastos.data.local.entity.SettlementEntity
import com.german.dividegastos.data.prefs.FinancePreferences
import com.german.dividegastos.data.repository.CycleDashboardData
import com.german.dividegastos.data.repository.FinanceRepository
import com.german.dividegastos.data.repository.SaveExpenseInput
import com.german.dividegastos.domain.calculator.MoneyConverter
import com.german.dividegastos.domain.model.Currency
import com.german.dividegastos.domain.model.CycleStatus
import com.german.dividegastos.domain.model.MemberBalance
import com.german.dividegastos.domain.model.SettlementInstruction
import com.german.dividegastos.domain.model.SplitAllocation
import com.german.dividegastos.domain.model.SplitType
import com.german.dividegastos.ui.components.parseExchangeRate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.Locale

data class UiFeedback(
    val text: String,
    val canUndoExpenseDelete: Boolean = false,
    val id: Long = System.nanoTime()
)

data class ExpenseFormState(
    val editingExpenseId: Long? = null,
    val description: String = "",
    val category: String = "Mercado",
    val expenseDate: LocalDate = LocalDate.now(),
    val currency: Currency = Currency.BRL,
    val amountText: String = "",
    val exchangeRateText: String = "",
    val saveRateAsDefault: Boolean = false,
    val manualBrlText: String = "",
    val paidByMemberId: Long? = null,
    val splitType: SplitType = SplitType.EQUAL,
    val participantIds: Set<Long> = emptySet(),
    val fullSingleTargetMemberId: Long? = null,
    val customSplitTexts: Map<Long, String> = emptyMap(),
    val notes: String = ""
) {
    val isEditing: Boolean get() = editingExpenseId != null
}

data class HomeUiState(
    val isLoading: Boolean = true,
    val cycles: List<CycleEntity> = emptyList(),
    val selectedCycle: CycleEntity? = null,
    val allMembers: List<MemberEntity> = emptyList(),
    val activeMembers: List<MemberEntity> = emptyList(),
    val defaultRateClpPerBrl: BigDecimal = FinancePreferences.DEFAULT_CLP_PER_BRL,
    val expenses: List<ExpenseWithSplits> = emptyList(),
    val settlements: List<SettlementEntity> = emptyList(),
    val balances: List<MemberBalance> = emptyList(),
    val instructions: List<SettlementInstruction> = emptyList(),
    val totalExpensesBrlCents: Long = 0L,
    val selectedPayerFilterId: Long? = null,
    val form: ExpenseFormState = ExpenseFormState(),
    val feedback: UiFeedback? = null
) {
    val membersById: Map<Long, MemberEntity> get() = allMembers.associateBy { it.id }

    val filteredExpenses: List<ExpenseWithSplits>
        get() = if (selectedPayerFilterId == null) {
            expenses
        } else {
            expenses.filter { it.expense.paidByMemberId == selectedPayerFilterId }
        }

    val isCycleOpen: Boolean get() = selectedCycle?.status == CycleStatus.OPEN
}

private data class BaseData(
    val cycles: List<CycleEntity>,
    val selectedCycle: CycleEntity?,
    val allMembers: List<MemberEntity>,
    val activeMembers: List<MemberEntity>,
    val defaultRate: BigDecimal
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val repository: FinanceRepository
) : ViewModel() {

    private val formState = MutableStateFlow(ExpenseFormState())
    private val payerFilterId = MutableStateFlow<Long?>(null)
    private val uiFeedback = MutableStateFlow<UiFeedback?>(null)
    private var lastDeletedExpense: ExpenseWithSplits? = null

    private val baseDataFlow = combine(
        repository.prefsFlow,
        repository.observeCycles(),
        repository.observeAllMembers(),
        repository.observeActiveMembers()
    ) { prefs, cycles, allMembers, activeMembers ->
        val selectedCycle = cycles.firstOrNull { it.id == prefs.selectedCycleId }
            ?: cycles.firstOrNull()
        BaseData(
            cycles = cycles,
            selectedCycle = selectedCycle,
            allMembers = allMembers,
            activeMembers = activeMembers,
            defaultRate = prefs.clpPerBrlRate
        )
    }

    private val dashboardFlow = baseDataFlow.flatMapLatest { base ->
        val cycleId = base.selectedCycle?.id
        if (cycleId == null) {
            flowOf(
                CycleDashboardData(
                    members = base.activeMembers,
                    expenses = emptyList(),
                    settlements = emptyList(),
                    balances = emptyList(),
                    instructions = emptyList(),
                    totalExpensesBrlCents = 0L
                )
            )
        } else {
            repository.observeCycleDashboard(cycleId)
        }
    }

    val uiState: StateFlow<HomeUiState> = combine(
        baseDataFlow,
        dashboardFlow,
        formState,
        payerFilterId,
        uiFeedback
    ) { base, dashboard, rawForm, filterId, feedback ->
        val syncedForm = ensureFormDefaults(rawForm, base.activeMembers, base.defaultRate)
        HomeUiState(
            isLoading = false,
            cycles = base.cycles,
            selectedCycle = base.selectedCycle,
            allMembers = base.allMembers,
            activeMembers = base.activeMembers,
            defaultRateClpPerBrl = base.defaultRate,
            expenses = dashboard.expenses,
            settlements = dashboard.settlements,
            balances = dashboard.balances,
            instructions = dashboard.instructions,
            totalExpensesBrlCents = dashboard.totalExpensesBrlCents,
            selectedPayerFilterId = filterId,
            form = syncedForm,
            feedback = feedback
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureInitialDataSeeded()
        }
    }

    private fun showMessage(text: String, canUndoExpenseDelete: Boolean = false) {
        uiFeedback.value = UiFeedback(
            text = text,
            canUndoExpenseDelete = canUndoExpenseDelete
        )
    }

    fun clearFeedback() {
        uiFeedback.value = null
    }

    private fun ensureFormDefaults(
        form: ExpenseFormState,
        activeMembers: List<MemberEntity>,
        defaultRate: BigDecimal
    ): ExpenseFormState {
        if (activeMembers.isEmpty()) return form
        val activeIds = activeMembers.map { it.id }
        val paidBy = form.paidByMemberId?.takeIf { it in activeIds } ?: activeIds.first()
        val participants = form.participantIds.filter { it in activeIds }.toSet()
            .ifEmpty { activeIds.toSet() }
        val singleTarget = form.fullSingleTargetMemberId?.takeIf { it in activeIds }
            ?: activeIds.firstOrNull { it != paidBy }
            ?: activeIds.first()
        val rateText = form.exchangeRateText.ifBlank {
            defaultRate.stripTrailingZeros().toPlainString().replace('.', ',')
        }
        return form.copy(
            paidByMemberId = paidBy,
            participantIds = participants,
            fullSingleTargetMemberId = singleTarget,
            exchangeRateText = rateText
        )
    }

    fun setPayerFilter(memberId: Long?) {
        payerFilterId.value = memberId
    }

    fun selectCycle(cycleId: Long) {
        viewModelScope.launch {
            repository.selectCycle(cycleId)
            payerFilterId.value = null
            lastDeletedExpense = null
            resetForm()
        }
    }

    fun createCycle(name: String) {
        viewModelScope.launch {
            runCatching { repository.createCycle(name, selectAfterCreate = true) }
                .onSuccess {
                    payerFilterId.value = null
                    lastDeletedExpense = null
                    resetForm()
                    showMessage("Ciclo criado!")
                }
                .onFailure { showMessage(it.message ?: "Erro ao criar ciclo.") }
        }
    }

    fun toggleSelectedCycleStatus() {
        val cycle = uiState.value.selectedCycle ?: return
        val nextStatus = if (cycle.status == CycleStatus.OPEN) {
            CycleStatus.CLOSED
        } else {
            CycleStatus.OPEN
        }
        viewModelScope.launch {
            repository.setCycleStatus(cycle.id, nextStatus)
            showMessage(
                if (nextStatus == CycleStatus.CLOSED) "Ciclo fechado." else "Ciclo reaberto."
            )
        }
    }

    fun updateDefaultExchangeRate(newRate: BigDecimal) {
        viewModelScope.launch {
            runCatching { repository.updateExchangeRate(newRate) }
                .onSuccess {
                    val formatted = newRate.stripTrailingZeros().toPlainString().replace('.', ',')
                    formState.update { current ->
                        if (!current.isEditing) current.copy(exchangeRateText = formatted) else current
                    }
                    showMessage("Cotação atualizada para $formatted CLP.")
                }
                .onFailure { showMessage(it.message ?: "Erro ao salvar cotação.") }
        }
    }

    fun addMember(name: String, colorHex: String) {
        viewModelScope.launch {
            runCatching { repository.addMember(name, colorHex) }
                .onSuccess { showMessage("Participante adicionado!") }
                .onFailure { showMessage(it.message ?: "Erro ao adicionar participante.") }
        }
    }

    fun updateMember(memberId: Long, name: String, colorHex: String) {
        viewModelScope.launch {
            runCatching { repository.updateMember(memberId, name, colorHex) }
                .onSuccess { showMessage("Participante atualizado!") }
                .onFailure { showMessage(it.message ?: "Erro ao atualizar participante.") }
        }
    }

    fun setMemberActive(memberId: Long, isActive: Boolean) {
        val activeCount = uiState.value.activeMembers.size
        if (!isActive && activeCount <= 1) {
            showMessage("Mantenha ao menos um participante ativo.")
            return
        }
        viewModelScope.launch {
            repository.setMemberActive(memberId, isActive)
        }
    }

    // --- Ações do formulário de despesa ---

    fun updateForm(transform: (ExpenseFormState) -> ExpenseFormState) {
        formState.update(transform)
    }

    fun resetForm() {
        val state = uiState.value
        val activeIds = state.activeMembers.map { it.id }
        val defaultRate = state.defaultRateClpPerBrl
            .stripTrailingZeros().toPlainString().replace('.', ',')

        formState.value = ExpenseFormState(
            expenseDate = LocalDate.now(),
            exchangeRateText = defaultRate,
            paidByMemberId = activeIds.firstOrNull(),
            participantIds = activeIds.toSet(),
            fullSingleTargetMemberId = activeIds.getOrNull(1) ?: activeIds.firstOrNull()
        )
    }

    fun startEditingExpense(item: ExpenseWithSplits) {
        val exp = item.expense
        val amountText = when (exp.currency) {
            Currency.BRL -> formatCentsForInput(exp.amountBrlCents)
            Currency.CLP -> exp.originalAmountUnits.toString()
        }
        val rateText = exp.exchangeRateClpPerBrl
            ?.stripTrailingZeros()?.toPlainString()?.replace('.', ',')
            ?: uiState.value.defaultRateClpPerBrl
                .stripTrailingZeros().toPlainString().replace('.', ',')

        val customTexts = if (exp.splitType == SplitType.CUSTOM) {
            item.splits.associate { it.memberId to formatCentsForInput(it.owedBrlCents) }
        } else {
            emptyMap()
        }

        formState.value = ExpenseFormState(
            editingExpenseId = exp.id,
            description = exp.description,
            category = exp.category,
            expenseDate = exp.expenseDate,
            currency = exp.currency,
            amountText = amountText,
            exchangeRateText = rateText,
            saveRateAsDefault = false,
            manualBrlText = if (exp.isAmountManuallyOverridden) {
                formatCentsForInput(exp.amountBrlCents)
            } else {
                ""
            },
            paidByMemberId = exp.paidByMemberId,
            splitType = exp.splitType,
            participantIds = item.splits.map { it.memberId }.toSet(),
            fullSingleTargetMemberId = item.splits.firstOrNull()?.memberId,
            customSplitTexts = customTexts,
            notes = exp.notes.orEmpty()
        )
    }

    fun saveExpense(onSaved: () -> Unit = {}) {
        val state = uiState.value
        val cycle = state.selectedCycle ?: run {
            showMessage("Nenhum ciclo selecionado.")
            return
        }
        if (cycle.status != CycleStatus.OPEN) {
            showMessage("Reabra o ciclo para lançar ou editar despesas.")
            return
        }

        val form = state.form
        val paidBy = form.paidByMemberId ?: run {
            showMessage("Selecione quem pagou.")
            return
        }

        val originalUnits = when (form.currency) {
            Currency.BRL -> parseBrlToCents(form.amountText)
            Currency.CLP -> parseClpToUnits(form.amountText)
        }
        if (originalUnits == null || originalUnits <= 0L) {
            showMessage("Informe um valor válido maior que zero.")
            return
        }

        val rate = if (form.currency == Currency.CLP) {
            parseExchangeRate(form.exchangeRateText) ?: run {
                showMessage("Informe uma cotação CLP/BRL válida.")
                return
            }
        } else {
            null
        }

        val manualOverride = if (form.currency == Currency.CLP && form.manualBrlText.isNotBlank()) {
            val parsed = parseBrlToCents(form.manualBrlText)
            if (parsed == null || parsed <= 0L) {
                showMessage("Valor manual em R$ inválido.")
                return
            }
            parsed
        } else {
            null
        }

        val customSplits = if (form.splitType == SplitType.CUSTOM) {
            state.activeMembers.map { member ->
                val raw = form.customSplitTexts[member.id].orEmpty()
                val cents = if (raw.isBlank()) 0L else parseBrlToCents(raw) ?: run {
                    showMessage("Valor personalizado inválido para ${member.name}.")
                    return
                }
                SplitAllocation(memberId = member.id, owedBrlCents = cents)
            }.filter { it.owedBrlCents > 0L }
        } else {
            emptyList()
        }

        viewModelScope.launch {
            runCatching {
                repository.saveExpense(
                    SaveExpenseInput(
                        expenseId = form.editingExpenseId ?: 0L,
                        cycleId = cycle.id,
                        paidByMemberId = paidBy,
                        description = form.description,
                        category = form.category,
                        expenseDate = form.expenseDate,
                        currency = form.currency,
                        originalAmountUnits = originalUnits,
                        exchangeRateClpPerBrl = rate,
                        manualBrlCentsOverride = manualOverride,
                        splitType = form.splitType,
                        participantIds = form.participantIds.toList(),
                        fullSingleTargetMemberId = form.fullSingleTargetMemberId,
                        customSplits = customSplits,
                        notes = form.notes,
                        saveRateAsDefault = form.saveRateAsDefault
                    )
                )
            }.onSuccess {
                val wasEditing = form.isEditing
                resetForm()
                showMessage(if (wasEditing) "Despesa atualizada!" else "Despesa salva!")
                onSaved()
            }.onFailure { error ->
                showMessage(error.message ?: "Não foi possível salvar a despesa.")
            }
        }
    }

    fun deleteExpense(item: ExpenseWithSplits) {
        if (!uiState.value.isCycleOpen) {
            showMessage("Reabra o ciclo para excluir lançamentos.")
            return
        }
        viewModelScope.launch {
            lastDeletedExpense = item
            repository.deleteExpense(item.expense.id)
            if (formState.value.editingExpenseId == item.expense.id) {
                resetForm()
            }
            showMessage(
                text = "\"${item.expense.description}\" excluída.",
                canUndoExpenseDelete = true
            )
        }
    }

    fun undoDeleteExpense() {
        val item = lastDeletedExpense ?: return
        lastDeletedExpense = null
        viewModelScope.launch {
            runCatching { repository.restoreExpense(item) }
                .onSuccess { showMessage("Despesa restaurada.") }
                .onFailure { showMessage("Não foi possível restaurar a despesa.") }
        }
    }

    fun addSettlement(
        fromMemberId: Long,
        toMemberId: Long,
        amountBrlCents: Long,
        note: String?
    ) {
        val cycle = uiState.value.selectedCycle ?: return
        if (cycle.status != CycleStatus.OPEN) {
            showMessage("Reabra o ciclo para registrar acertos.")
            return
        }
        viewModelScope.launch {
            runCatching {
                repository.addSettlement(
                    cycleId = cycle.id,
                    fromMemberId = fromMemberId,
                    toMemberId = toMemberId,
                    amountBrlCents = amountBrlCents,
                    settlementDate = LocalDate.now(),
                    note = note
                )
            }.onSuccess {
                showMessage("Acerto registrado!")
            }.onFailure {
                showMessage(it.message ?: "Erro ao registrar acerto.")
            }
        }
    }

    fun deleteSettlement(settlementId: Long) {
        if (!uiState.value.isCycleOpen) {
            showMessage("Reabra o ciclo para excluir acertos.")
            return
        }
        viewModelScope.launch {
            repository.deleteSettlement(settlementId)
            showMessage("Acerto removido.")
        }
    }

    suspend fun buildBackupJson(): Result<String> {
        return runCatching { repository.exportBackupJson() }
    }

    fun restoreBackupJson(rawJson: String) {
        viewModelScope.launch {
            runCatching { repository.importBackupJson(rawJson) }
                .onSuccess { summary ->
                    payerFilterId.value = null
                    lastDeletedExpense = null
                    resetForm()
                    showMessage(
                        "Backup restaurado: ${summary.cyclesCount} ciclo(s), ${summary.expensesCount} despesa(s)."
                    )
                }
                .onFailure { error ->
                    showMessage("Erro ao restaurar backup: ${error.message ?: "arquivo inválido"}")
                }
        }
    }

    fun notifyMessage(text: String) {
        showMessage(text)
    }

    companion object {
        fun provideFactory(repository: FinanceRepository): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HomeViewModel(repository) as T
                }
            }
        }
    }
}

// --- Utilitários de parsing/prévia compartilhados com a UI ---

fun parseBrlToCents(input: String): Long? {
    val clean = input.trim().replace("R$", "").replace(" ", "")
    if (clean.isEmpty()) return null
    val normalized = if (clean.contains(",") && clean.contains(".")) {
        clean.replace(".", "").replace(",", ".")
    } else {
        clean.replace(",", ".")
    }
    val bd = normalized.toBigDecimalOrNull() ?: return null
    if (bd < BigDecimal.ZERO) return null
    return bd.multiply(BigDecimal(100))
        .setScale(0, RoundingMode.HALF_UP)
        .longValueExact()
}

fun parseClpToUnits(input: String): Long? {
    val digitsOnly = input.filter { it.isDigit() }
    return digitsOnly.toLongOrNull()?.takeIf { it >= 0L }
}

fun formatCentsForInput(cents: Long): String {
    return String.format(Locale.forLanguageTag("pt-BR"), "%.2f", cents / 100.0)
}

fun previewFormFinalBrlCents(form: ExpenseFormState): Long? {
    return when (form.currency) {
        Currency.BRL -> parseBrlToCents(form.amountText)?.takeIf { it > 0L }
        Currency.CLP -> {
            if (form.manualBrlText.isNotBlank()) {
                parseBrlToCents(form.manualBrlText)?.takeIf { it > 0L }
            } else {
                val clp = parseClpToUnits(form.amountText)?.takeIf { it > 0L } ?: return null
                val rate = parseExchangeRate(form.exchangeRateText) ?: return null
                MoneyConverter.clpToBrlCents(clp, rate)
            }
        }
    }
}