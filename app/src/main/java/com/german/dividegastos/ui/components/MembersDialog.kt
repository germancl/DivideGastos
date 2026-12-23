package com.german.dividegastos.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.german.dividegastos.data.local.entity.MemberEntity

val MemberColorPalette = listOf(
    "#1E6091",
    "#9B5DE5",
    "#2A9D8F",
    "#E76F51",
    "#E9C46A",
    "#D62828",
    "#3A86FF",
    "#588157"
)

fun parseHexColor(hex: String, fallback: Color = Color(0xFF1E6091)): Color {
    return runCatching { Color(android.graphics.Color.parseColor(hex)) }
        .getOrDefault(fallback)
}

@Composable
fun MembersDialog(
    members: List<MemberEntity>,
    onDismiss: () -> Unit,
    onAddMember: (name: String, colorHex: String) -> Unit,
    onUpdateMember: (memberId: Long, name: String, colorHex: String) -> Unit,
    onToggleActive: (memberId: Long, isActive: Boolean) -> Unit
) {
    var editingMember by remember { mutableStateOf<MemberEntity?>(null) }
    var nameInput by remember { mutableStateOf("") }
    var selectedColor by remember { mutableStateOf(MemberColorPalette.first()) }

    val resetInputs = {
        editingMember = null
        nameInput = ""
        selectedColor = MemberColorPalette[(members.size) % MemberColorPalette.size]
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Participantes") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(members, key = { it.id }) { member ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColor(member.colorHex))
                                )
                                Column {
                                    Text(
                                        text = member.name,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    if (!member.isActive) {
                                        Text(
                                            text = "Inativo (apenas histórico)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.outline
                                        )
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        editingMember = member
                                        nameInput = member.name
                                        selectedColor = member.colorHex
                                    }
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Editar")
                                }
                                Switch(
                                    checked = member.isActive,
                                    onCheckedChange = { onToggleActive(member.id, it) }
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()

                Text(
                    text = if (editingMember != null) {
                        "Editando: ${editingMember!!.name}"
                    } else {
                        "Novo participante"
                    },
                    style = MaterialTheme.typography.titleSmall
                )

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Nome") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MemberColorPalette.forEach { hex ->
                        val isSelected = hex.equals(selectedColor, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(hex))
                                .border(
                                    width = if (isSelected) 2.5.dp else 0.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        Color.Transparent
                                    },
                                    shape = CircleShape
                                )
                                .clickable { selectedColor = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (editingMember != null) {
                        TextButton(onClick = resetInputs) {
                            Text("Cancelar")
                        }
                    }
                    Button(
                        onClick = {
                            val target = editingMember
                            if (target != null) {
                                onUpdateMember(target.id, nameInput, selectedColor)
                            } else {
                                onAddMember(nameInput, selectedColor)
                            }
                            resetInputs()
                        },
                        enabled = nameInput.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (editingMember != null) Icons.Default.Check else Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (editingMember != null) " Salvar alteração" else " Adicionar"
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Fechar")
            }
        }
    )
}