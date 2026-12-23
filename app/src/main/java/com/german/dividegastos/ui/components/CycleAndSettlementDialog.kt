package com.german.dividegastos.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.german.dividegastos.data.local.entity.MemberEntity
import com.german.dividegastos.ui.home.formatCentsForInput
import com.german.dividegastos.ui.home.parseBrlToCents

@Composable
fun CreateCycleDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Novo ciclo") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nome do ciclo") },
                placeholder = { Text("Ex.: Janeiro 2027 ou Viagem Chile") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onCreate(name)
                    onDismiss()
                },
                enabled = name.isNotBlank()
            ) {
                Text("Criar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddSettlementDialog(
    members: List<MemberEntity>,
    initialFromId: Long?,
    initialToId: Long?,
    initialAmountCents: Long?,
    onDismiss: () -> Unit,
    onConfirm: (fromId: Long, toId: Long, amountCents: Long, note: String?) -> Unit
) {
    var fromId by remember { mutableStateOf(initialFromId ?: members.firstOrNull()?.id) }
    var toId by remember {
        mutableStateOf(
            initialToId ?: members.firstOrNull { it.id != fromId }?.id
        )
    }
    var amountText by remember {
        mutableStateOf(
            initialAmountCents?.takeIf { it > 0L }?.let(::formatCentsForInput).orEmpty()
        )
    }
    var note by remember { mutableStateOf("") }

    val parsedCents = remember(amountText) { parseBrlToCents(amountText) }
    val isValid = fromId != null && toId != null && fromId != toId && (parsedCents ?: 0L) > 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar acerto de contas") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Quem pagou:", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    members.forEach { member ->
                        FilterChip(
                            selected = fromId == member.id,
                            onClick = {
                                fromId = member.id
                                if (toId == member.id) {
                                    toId = members.firstOrNull { it.id != member.id }?.id
                                }
                            },
                            label = { Text(member.name) }
                        )
                    }
                }

                Text("Para quem:", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    members.filter { it.id != fromId }.forEach { member ->
                        FilterChip(
                            selected = toId == member.id,
                            onClick = { toId = member.id },
                            label = { Text(member.name) }
                        )
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Valor em R$") },
                    prefix = { Text("R$ ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Observação (opcional)") },
                    placeholder = { Text("Ex.: Pix / Transferência") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isValid) {
                        onConfirm(fromId!!, toId!!, parsedCents!!, note)
                        onDismiss()
                    }
                },
                enabled = isValid
            ) {
                Text("Salvar acerto")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}