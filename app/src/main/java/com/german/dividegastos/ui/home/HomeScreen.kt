package com.german.dividegastos.ui.home

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.german.dividegastos.domain.formatter.WhatsAppSummaryFormatter
import com.german.dividegastos.ui.components.ConfirmRestoreBackupDialog
import com.german.dividegastos.ui.components.WhatsAppSummaryDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.german.dividegastos.data.local.dao.ExpenseWithSplits
import com.german.dividegastos.data.local.entity.CycleEntity
import com.german.dividegastos.data.local.entity.MemberEntity
import com.german.dividegastos.data.local.entity.SettlementEntity
import com.german.dividegastos.domain.model.Currency
import com.german.dividegastos.domain.model.CycleStatus
import com.german.dividegastos.domain.model.SplitType
import com.german.dividegastos.ui.components.AddSettlementDialog
import com.german.dividegastos.ui.components.CreateCycleDialog
import com.german.dividegastos.ui.components.EditExchangeRateDialog
import com.german.dividegastos.ui.components.ExchangeRateChip
import com.german.dividegastos.ui.components.ExpenseDatePickerDialog
import com.german.dividegastos.ui.components.MembersDialog
import com.german.dividegastos.ui.components.parseHexColor
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val QuickCategories = listOf(
    "Mercado", "Casa", "Restaurante", "Transporte", "Pet", "Farmácia", "Lazer", "Geral"
)

private val DateFmtBr: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

private fun formatBrl(cents: Long): String {
    return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR")).format(cents / 100.0)
}

private fun formatClp(units: Long): String {
    val nf = NumberFormat.getIntegerInstance(Locale.forLanguageTag("es-CL"))
    return "$${nf.format(units)} CLP"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(viewModel: HomeViewModel) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    var showRateDialog by remember { mutableStateOf(false) }
    var showMembersDialog by remember { mutableStateOf(false) }
    var showCreateCycleDialog by remember { mutableStateOf(false) }
    var settlementPrefill by remember { mutableStateOf<Triple<Long?, Long?, Long?>?>(null) }
    var showCompactFormSheet by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showWhatsAppDialog by remember { mutableStateOf(false) }
    var showRestoreConfirmDialog by remember { mutableStateOf(false) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                viewModel.buildBackupJson().mapCatching { json ->
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Não foi possível abrir o arquivo para escrita.")
                }
            }
            result
                .onSuccess { viewModel.notifyMessage("Backup JSON exportado!") }
                .onFailure { viewModel.notifyMessage("Erro ao exportar: ${it.message}") }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val readResult = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        ?: error("Não foi possível ler o arquivo selecionado.")
                }
            }
            readResult
                .onSuccess { rawJson -> viewModel.restoreBackupJson(rawJson) }
                .onFailure { viewModel.notifyMessage("Erro ao ler arquivo: ${it.message}") }
        }
    }

    LaunchedEffect(state.feedback?.id) {
        val feedback = state.feedback ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = feedback.text,
            actionLabel = if (feedback.canUndoExpenseDelete) "Desfazer" else null,
            withDismissAction = true,
            duration = if (feedback.canUndoExpenseDelete) {
                SnackbarDuration.Long
            } else {
                SnackbarDuration.Short
            }
        )
        if (result == SnackbarResult.ActionPerformed && feedback.canUndoExpenseDelete) {
            viewModel.undoDeleteExpense()
        } else {
            viewModel.clearFeedback()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTwoColumn = maxWidth >= 840.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                HomeTopBar(
                    cycles = state.cycles,
                    selectedCycle = state.selectedCycle,
                    currentRate = state.defaultRateClpPerBrl,
                    onSelectCycle = viewModel::selectCycle,
                    onNewCycleClick = { showCreateCycleDialog = true },
                    onToggleCycleStatus = viewModel::toggleSelectedCycleStatus,
                    onEditRateClick = { showRateDialog = true },
                    onMembersClick = { showMembersDialog = true },
                    onWhatsAppSummaryClick = { showWhatsAppDialog = true },
                    onExportBackupClick = {
                        val fileName = "dividegastos_backup_${LocalDate.now()}.json"
                        exportBackupLauncher.launch(fileName)
                    },
                    onImportBackupClick = { showRestoreConfirmDialog = true }
                )
            },
            floatingActionButton = {
                if (!isTwoColumn && state.isCycleOpen) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            viewModel.resetForm()
                            showCompactFormSheet = true
                        },
                        icon = { Icon(Icons.Default.Add, contentDescription = null) },
                        text = { Text("Nova despesa") }
                    )
                }
            }
        ) { innerPadding ->
            if (isTwoColumn) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    DashboardColumn(
                        state = state,
                        onSelectPayerFilter = viewModel::setPayerFilter,
                        onEditExpense = { viewModel.startEditingExpense(it) },
                        onDeleteExpense = viewModel::deleteExpense,
                        onDeleteSettlement = viewModel::deleteSettlement,
                        onOpenSettlement = { fromId, toId, cents ->
                            settlementPrefill = Triple(fromId, toId, cents)
                        },
                        modifier = Modifier
                            .weight(0.56f)
                            .fillMaxHeight()
                    )

                    Surface(
                        tonalElevation = 2.dp,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .weight(0.44f)
                            .fillMaxHeight()
                    ) {
                        ExpenseFormPanel(
                            state = state,
                            onUpdateForm = viewModel::updateForm,
                            onSave = { viewModel.saveExpense() },
                            onCancelEdit = viewModel::resetForm,
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp)
                        )
                    }
                }
            } else {
                DashboardColumn(
                    state = state,
                    onSelectPayerFilter = viewModel::setPayerFilter,
                    onEditExpense = {
                        viewModel.startEditingExpense(it)
                        showCompactFormSheet = true
                    },
                    onDeleteExpense = viewModel::deleteExpense,
                    onDeleteSettlement = viewModel::deleteSettlement,
                    onOpenSettlement = { fromId, toId, cents ->
                        settlementPrefill = Triple(fromId, toId, cents)
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        if (!isTwoColumn && showCompactFormSheet) {
            ModalBottomSheet(onDismissRequest = { showCompactFormSheet = false }) {
                ExpenseFormPanel(
                    state = state,
                    onUpdateForm = viewModel::updateForm,
                    onSave = {
                        viewModel.saveExpense(onSaved = { showCompactFormSheet = false })
                    },
                    onCancelEdit = {
                        viewModel.resetForm()
                        showCompactFormSheet = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showRateDialog) {
        EditExchangeRateDialog(
            currentRate = state.defaultRateClpPerBrl,
            onDismiss = { showRateDialog = false },
            onSave = viewModel::updateDefaultExchangeRate
        )
    }

    if (showMembersDialog) {
        MembersDialog(
            members = state.allMembers,
            onDismiss = { showMembersDialog = false },
            onAddMember = viewModel::addMember,
            onUpdateMember = viewModel::updateMember,
            onToggleActive = viewModel::setMemberActive
        )
    }

    if (showCreateCycleDialog) {
        CreateCycleDialog(
            onDismiss = { showCreateCycleDialog = false },
            onCreate = viewModel::createCycle
        )
    }

    settlementPrefill?.let { (fromId, toId, cents) ->
        AddSettlementDialog(
            members = state.activeMembers,
            initialFromId = fromId,
            initialToId = toId,
            initialAmountCents = cents,
            onDismiss = { settlementPrefill = null },
            onConfirm = { f, t, amount, note ->
                viewModel.addSettlement(f, t, amount, note)
            }
        )
    }

    if (showWhatsAppDialog && state.selectedCycle != null) {
        WhatsAppSummaryDialog(
            buildSummary = { includeDetails ->
                WhatsAppSummaryFormatter.formatCycleSummary(
                    cycle = state.selectedCycle!!,
                    membersById = state.membersById,
                    expenses = state.expenses,
                    settlements = state.settlements,
                    balances = state.balances,
                    instructions = state.instructions,
                    totalExpensesBrlCents = state.totalExpensesBrlCents,
                    includeExpenseDetails = includeDetails
                )
            },
            onCopied = { viewModel.notifyMessage("Resumo copiado! Cole no WhatsApp.") },
            onDismiss = { showWhatsAppDialog = false }
        )
    }

    if (showRestoreConfirmDialog) {
        ConfirmRestoreBackupDialog(
            onConfirm = {
                importBackupLauncher.launch(
                    arrayOf("application/json", "text/plain", "*/*")
                )
            },
            onDismiss = { showRestoreConfirmDialog = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeTopBar(
    cycles: List<CycleEntity>,
    selectedCycle: CycleEntity?,
    currentRate: java.math.BigDecimal,
    onSelectCycle: (Long) -> Unit,
    onNewCycleClick: () -> Unit,
    onToggleCycleStatus: () -> Unit,
    onEditRateClick: () -> Unit,
    onMembersClick: () -> Unit,
    onWhatsAppSummaryClick: () -> Unit,
    onExportBackupClick: () -> Unit,
    onImportBackupClick: () -> Unit
) {
    var cycleMenuExpanded by remember { mutableStateOf(false) }
    var moreMenuExpanded by remember { mutableStateOf(false) }

    TopAppBar(
        title = {
            Box {
                TextButton(onClick = { cycleMenuExpanded = true }) {
                    val label = buildString {
                        append(selectedCycle?.name ?: "DivideGastos")
                        if (selectedCycle?.status == CycleStatus.CLOSED) {
                            append(" (Fechado)")
                        }
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Trocar ciclo")
                }

                DropdownMenu(
                    expanded = cycleMenuExpanded,
                    onDismissRequest = { cycleMenuExpanded = false }
                ) {
                    cycles.forEach { cycle ->
                        DropdownMenuItem(
                            text = {
                                val suffix = if (cycle.status == CycleStatus.CLOSED) " • Fechado" else ""
                                Text("${cycle.name}$suffix")
                            },
                            leadingIcon = {
                                if (cycle.id == selectedCycle?.id) {
                                    Icon(Icons.Default.Check, contentDescription = null)
                                }
                            },
                            onClick = {
                                cycleMenuExpanded = false
                                onSelectCycle(cycle.id)
                            }
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("+ Novo ciclo") },
                        onClick = {
                            cycleMenuExpanded = false
                            onNewCycleClick()
                        }
                    )
                    if (selectedCycle != null) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (selectedCycle.status == CycleStatus.OPEN) {
                                        "Fechar ciclo atual"
                                    } else {
                                        "Reabrir ciclo atual"
                                    }
                                )
                            },
                            onClick = {
                                cycleMenuExpanded = false
                                onToggleCycleStatus()
                            }
                        )
                    }
                }
            }
        },
        actions = {
            ExchangeRateChip(
                currentRate = currentRate,
                onClick = onEditRateClick,
                modifier = Modifier.padding(end = 8.dp)
            )
            AssistChip(
                onClick = onMembersClick,
                label = { Text("Participantes") },
                leadingIcon = {
                    Icon(
                        Icons.Default.Person,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                modifier = Modifier.padding(end = 4.dp)
            )
            IconButton(onClick = onWhatsAppSummaryClick) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = "Resumo para WhatsApp"
                )
            }
            Box {
                IconButton(onClick = { moreMenuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Mais opções"
                    )
                }
                DropdownMenu(
                    expanded = moreMenuExpanded,
                    onDismissRequest = { moreMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Resumo para WhatsApp") },
                        onClick = {
                            moreMenuExpanded = false
                            onWhatsAppSummaryClick()
                        }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Exportar backup (.json)") },
                        onClick = {
                            moreMenuExpanded = false
                            onExportBackupClick()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Restaurar backup (.json)") },
                        onClick = {
                            moreMenuExpanded = false
                            onImportBackupClick()
                        }
                    )
                }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DashboardColumn(
    state: HomeUiState,
    onSelectPayerFilter: (Long?) -> Unit,
    onEditExpense: (ExpenseWithSplits) -> Unit,
    onDeleteExpense: (ExpenseWithSplits) -> Unit,
    onDeleteSettlement: (Long) -> Unit,
    onOpenSettlement: (fromId: Long?, toId: Long?, amountCents: Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    val membersById = state.membersById

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            BalanceSummaryCard(
                state = state,
                membersById = membersById,
                onOpenSettlement = onOpenSettlement
            )
        }

        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = state.selectedPayerFilterId == null,
                    onClick = { onSelectPayerFilter(null) },
                    label = { Text("Todos (${state.expenses.size})") }
                )
                state.activeMembers.forEach { member ->
                    FilterChip(
                        selected = state.selectedPayerFilterId == member.id,
                        onClick = {
                            onSelectPayerFilter(
                                if (state.selectedPayerFilterId == member.id) null else member.id
                            )
                        },
                        label = { Text("Pago por ${member.name}") }
                    )
                }
            }
        }

        if (state.filteredExpenses.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    )
                ) {
                    Text(
                        text = "Nenhuma despesa lançada neste filtro ainda.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            if (state.isCycleOpen) {
                item {
                    Text(
                        text = "Toque para editar • Arraste para a esquerda para excluir",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
            items(state.filteredExpenses, key = { "exp_${it.expense.id}" }) { item ->
                SwipeableExpenseRow(
                    item = item,
                    membersById = membersById,
                    isSelected = state.form.editingExpenseId == item.expense.id,
                    canEdit = state.isCycleOpen,
                    onClick = { onEditExpense(item) },
                    onDelete = { onDeleteExpense(item) }
                )
            }
        }

        if (state.settlements.isNotEmpty()) {
            item {
                Text(
                    text = "Acertos registrados",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            items(state.settlements, key = { "set_${it.id}" }) { settlement ->
                SettlementRowCard(
                    settlement = settlement,
                    membersById = membersById,
                    canEdit = state.isCycleOpen,
                    onDelete = { onDeleteSettlement(settlement.id) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableExpenseRow(
    item: ExpenseWithSplits,
    membersById: Map<Long, MemberEntity>,
    isSelected: Boolean,
    canEdit: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val dismissState = rememberSwipeToDismissBoxState()
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart && canEdit) {
            showDeleteConfirm = true
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = {
                showDeleteConfirm = false
                scope.launch { dismissState.reset() }
            },
            title = { Text("Excluir despesa?") },
            text = {
                Text(
                    "Deseja excluir \"${item.expense.description}\" (${formatBrl(item.expense.amountBrlCents)})?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Excluir")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch { dismissState.reset() }
                    }
                ) {
                    Text("Cancelar")
                }
            }
        )
    }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = canEdit,
        backgroundContent = {
            val isSwiping = dismissState.targetValue == SwipeToDismissBoxValue.EndToStart ||
                    dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CardDefaults.shape)
                    .background(
                        if (isSwiping) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                        }
                    )
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Excluir",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Excluir despesa",
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        },
        content = {
            ExpenseRowCard(
                item = item,
                membersById = membersById,
                isSelected = isSelected,
                canEdit = canEdit,
                onClick = onClick
            )
        }
    )
}

@Composable
private fun BalanceSummaryCard(
    state: HomeUiState,
    membersById: Map<Long, MemberEntity>,
    onOpenSettlement: (fromId: Long?, toId: Long?, amountCents: Long?) -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Total do ciclo",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Text(
                        text = formatBrl(state.totalExpensesBrlCents),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (state.isCycleOpen && state.activeMembers.size >= 2) {
                    val first = state.instructions.firstOrNull()
                    OutlinedButton(
                        onClick = {
                            if (first != null) {
                                val (fromId, toId, cents) = first
                                onOpenSettlement(fromId, toId, cents)
                            } else {
                                onOpenSettlement(null, null, null)
                            }
                        }
                    ) {
                        Text("Registrar acerto")
                    }
                }
            }

            HorizontalDivider()

            if (state.instructions.isEmpty()) {
                Text(
                    text = "Contas quitadas! Ninguém deve nada neste ciclo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            } else {
                state.instructions.forEach { instruction ->
                    val (fromId, toId, amountCents) = instruction
                    val fromName = membersById[fromId]?.name ?: "Participante #$fromId"
                    val toName = membersById[toId]?.name ?: "Participante #$toId"
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "$fromName deve ${formatBrl(amountCents)} para $toName",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                state.balances.forEach { bal ->
                    val member = membersById[bal.memberId]
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(member?.colorHex ?: "#1E6091"))
                            )
                            Text(
                                text = member?.name ?: "#${bal.memberId}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "Pagou: ${formatBrl(bal.totalPaidCents)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "Parte: ${formatBrl(bal.totalOwedCents)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpenseRowCard(
    item: ExpenseWithSplits,
    membersById: Map<Long, MemberEntity>,
    isSelected: Boolean,
    canEdit: Boolean,
    onClick: () -> Unit
) {
    val exp = item.expense
    val payer = membersById[exp.paidByMemberId]
    val splitLabel = when (exp.splitType) {
        SplitType.EQUAL -> "Divisão igual"
        SplitType.FULL_SINGLE -> {
            val targetName = item.splits.firstOrNull()?.let { membersById[it.memberId]?.name } ?: "?"
            "100% $targetName"
        }
        SplitType.CUSTOM -> "Personalizado"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = canEdit, onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(parseHexColor(payer?.colorHex ?: "#1E6091"))
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = exp.description,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${exp.expenseDate.format(DateFmtBr)} • ${exp.category} • Pago por ${payer?.name ?: "?"} • $splitLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                if (exp.currency == Currency.CLP) {
                    val rateStr = exp.exchangeRateClpPerBrl
                        ?.stripTrailingZeros()?.toPlainString()?.replace('.', ',') ?: "?"
                    val overrideTag = if (exp.isAmountManuallyOverridden) " (ajustado)" else ""
                    Text(
                        text = "${formatClp(exp.originalAmountUnits)} (taxa $rateStr)$overrideTag",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatBrl(exp.amountBrlCents),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SettlementRowCard(
    settlement: SettlementEntity,
    membersById: Map<Long, MemberEntity>,
    canEdit: Boolean,
    onDelete: () -> Unit
) {
    val fromName = membersById[settlement.fromMemberId]?.name ?: "?"
    val toName = membersById[settlement.toMemberId]?.name ?: "?"

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$fromName pagou para $toName",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium
                )
                val notePart = settlement.note?.let { " • $it" }.orEmpty()
                Text(
                    text = "${settlement.settlementDate.format(DateFmtBr)}$notePart",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            Text(
                text = formatBrl(settlement.amountBrlCents),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (canEdit) {
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Remover acerto",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ExpenseFormPanel(
    state: HomeUiState,
    onUpdateForm: ((ExpenseFormState) -> ExpenseFormState) -> Unit,
    onSave: () -> Unit,
    onCancelEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val form = state.form
    val enabled = state.isCycleOpen
    val previewCents = remember(form) { previewFormFinalBrlCents(form) }
    var showDatePicker by remember { mutableStateOf(false) }

    val today = LocalDate.now()
    val yesterday = today.minusDays(1)

    val suggestedCategories = remember(state.expenses) {
        (QuickCategories + state.expenses.map { it.expense.category.trim() }.filter { it.isNotEmpty() })
            .distinctBy { it.lowercase() }
    }

    if (showDatePicker) {
        ExpenseDatePickerDialog(
            initialDate = form.expenseDate,
            onDismiss = { showDatePicker = false },
            onDateSelected = { picked ->
                onUpdateForm { it.copy(expenseDate = picked) }
            }
        )
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (form.isEditing) "Editar despesa" else "Nova despesa",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            if (form.isEditing) {
                TextButton(onClick = onCancelEdit) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(" Cancelar")
                }
            }
        }

        if (!enabled) {
            Text(
                text = "Este ciclo está fechado. Reabra no menu do topo para lançar ou editar.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        OutlinedTextField(
            value = form.description,
            onValueChange = { v -> onUpdateForm { it.copy(description = v) } },
            label = { Text("Descrição") },
            placeholder = { Text("Ex.: Supermercado, Aluguel, Farmácia...") },
            singleLine = true,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth()
        )

        // Data com calendário + atalhos Hoje / Ontem
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { showDatePicker = true },
                enabled = enabled,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.DateRange,
                    contentDescription = "Escolher data",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(form.expenseDate.format(DateFmtBr))
            }

            FilterChip(
                selected = form.expenseDate == today,
                onClick = { onUpdateForm { it.copy(expenseDate = today) } },
                enabled = enabled,
                label = { Text("Hoje") }
            )

            FilterChip(
                selected = form.expenseDate == yesterday,
                onClick = { onUpdateForm { it.copy(expenseDate = yesterday) } },
                enabled = enabled,
                label = { Text("Ontem") }
            )
        }

        // Moeda + Valor
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            Currency.entries.forEachIndexed { index, curr ->
                SegmentedButton(
                    selected = form.currency == curr,
                    onClick = {
                        onUpdateForm {
                            it.copy(
                                currency = curr,
                                manualBrlText = if (curr == Currency.BRL) "" else it.manualBrlText
                            )
                        }
                    },
                    enabled = enabled,
                    shape = SegmentedButtonDefaults.itemShape(index, Currency.entries.size)
                ) {
                    Text(if (curr == Currency.BRL) "Real (R$)" else "Peso Chileno (CLP)")
                }
            }
        }

        OutlinedTextField(
            value = form.amountText,
            onValueChange = { v -> onUpdateForm { it.copy(amountText = v) } },
            label = { Text(if (form.currency == Currency.BRL) "Valor em Reais" else "Valor em Pesos (CLP)") },
            prefix = { Text(if (form.currency == Currency.BRL) "R$ " else "$ ") },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (form.currency == Currency.BRL) KeyboardType.Decimal else KeyboardType.Number
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (form.currency == Currency.CLP) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = form.exchangeRateText,
                    onValueChange = { v -> onUpdateForm { it.copy(exchangeRateText = v) } },
                    label = { Text("Cotação (CLP/R$)") },
                    singleLine = true,
                    enabled = enabled,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = form.manualBrlText,
                    onValueChange = { v -> onUpdateForm { it.copy(manualBrlText = v) } },
                    label = { Text("R$ manual (opcional)") },
                    prefix = { Text("R$ ") },
                    singleLine = true,
                    enabled = enabled,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }

            if (previewCents != null) {
                Text(
                    text = "Valor contabilizado: ${formatBrl(previewCents)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable(enabled = enabled) {
                    onUpdateForm { it.copy(saveRateAsDefault = !it.saveRateAsDefault) }
                }
            ) {
                Checkbox(
                    checked = form.saveRateAsDefault,
                    onCheckedChange = { checked ->
                        onUpdateForm { it.copy(saveRateAsDefault = checked) }
                    },
                    enabled = enabled
                )
                Text(
                    text = "Usar esta cotação como padrão",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        // Categoria livre + sugestões dinâmicas
        OutlinedTextField(
            value = form.category,
            onValueChange = { v -> onUpdateForm { it.copy(category = v) } },
            label = { Text("Categoria") },
            placeholder = { Text("Digite ou toque numa sugestão abaixo") },
            singleLine = true,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth()
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            suggestedCategories.forEach { cat ->
                FilterChip(
                    selected = form.category.trim().equals(cat, ignoreCase = true),
                    onClick = { onUpdateForm { it.copy(category = cat) } },
                    enabled = enabled,
                    label = { Text(cat) }
                )
            }
        }

        // Quem pagou
        Text("Quem pagou?", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.activeMembers.forEach { member ->
                FilterChip(
                    selected = form.paidByMemberId == member.id,
                    onClick = { onUpdateForm { it.copy(paidByMemberId = member.id) } },
                    enabled = enabled,
                    label = { Text(member.name) }
                )
            }
        }

        // Tipo de divisão
        Text("Como dividir?", style = MaterialTheme.typography.labelLarge)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val labels = listOf(
                SplitType.EQUAL to "Igual",
                SplitType.FULL_SINGLE to "100% um",
                SplitType.CUSTOM to "Personalizado"
            )
            labels.forEachIndexed { index, (type, label) ->
                SegmentedButton(
                    selected = form.splitType == type,
                    onClick = { onUpdateForm { it.copy(splitType = type) } },
                    enabled = enabled,
                    shape = SegmentedButtonDefaults.itemShape(index, labels.size)
                ) {
                    Text(label)
                }
            }
        }

        when (form.splitType) {
            SplitType.EQUAL -> {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.activeMembers.forEach { member ->
                        val checked = member.id in form.participantIds
                        FilterChip(
                            selected = checked,
                            onClick = {
                                onUpdateForm { current ->
                                    val next = if (checked) {
                                        current.participantIds - member.id
                                    } else {
                                        current.participantIds + member.id
                                    }
                                    if (next.isEmpty()) current else current.copy(participantIds = next)
                                }
                            },
                            enabled = enabled,
                            label = { Text(member.name) }
                        )
                    }
                }
            }

            SplitType.FULL_SINGLE -> {
                Text(
                    text = "Quem assume 100% desta despesa?",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.activeMembers.forEach { member ->
                        FilterChip(
                            selected = form.fullSingleTargetMemberId == member.id,
                            onClick = { onUpdateForm { it.copy(fullSingleTargetMemberId = member.id) } },
                            enabled = enabled,
                            label = { Text(member.name) }
                        )
                    }
                }
            }

            SplitType.CUSTOM -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.activeMembers.forEach { member ->
                        val textVal = form.customSplitTexts[member.id].orEmpty()
                        OutlinedTextField(
                            value = textVal,
                            onValueChange = { v ->
                                onUpdateForm { current ->
                                    current.copy(
                                        customSplitTexts = current.customSplitTexts + (member.id to v)
                                    )
                                }
                            },
                            label = { Text("Parte de ${member.name} (R$)") },
                            prefix = { Text("R$ ") },
                            singleLine = true,
                            enabled = enabled,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (previewCents != null) {
                        val allocated = state.activeMembers.sumOf { m ->
                            parseBrlToCents(form.customSplitTexts[m.id].orEmpty()) ?: 0L
                        }
                        val diff = previewCents - allocated
                        val statusText = when {
                            diff == 0L -> "Soma fechada: ${formatBrl(allocated)}"
                            diff > 0L -> "Faltam ${formatBrl(diff)} para fechar o total"
                            else -> "Excedeu em ${formatBrl(-diff)}"
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (diff == 0L) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = form.notes,
            onValueChange = { v -> onUpdateForm { it.copy(notes = v) } },
            label = { Text("Notas (opcional)") },
            singleLine = true,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = onSave,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text(if (form.isEditing) "Salvar alterações" else "Adicionar despesa")
        }
    }
}