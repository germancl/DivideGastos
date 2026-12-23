package com.german.dividegastos.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.german.dividegastos.domain.calculator.MoneyConverter
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

/**
 * Aceita "180,8" ou "180.8" e retorna null se for inválido ou <= 0.
 */
fun parseExchangeRate(input: String): BigDecimal? {
    val normalized = input.trim().replace(',', '.')
    return normalized.toBigDecimalOrNull()?.takeIf { it > BigDecimal.ZERO }
}

private fun formatRatePtBr(rate: BigDecimal): String {
    return rate.stripTrailingZeros().toPlainString().replace('.', ',')
}

private fun formatBrlFromCents(cents: Long): String {
    val nf = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR"))
    return nf.format(cents / 100.0)
}

/**
 * Chip compacto para a barra superior do tablet: mostra a taxa atual e abre a edição em 1 toque.
 */
@Composable
fun ExchangeRateChip(
    currentRate: BigDecimal,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AssistChip(
        onClick = onClick,
        modifier = modifier,
        label = { Text("1 R$ = ${formatRatePtBr(currentRate)} CLP") },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.CurrencyExchange,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
        },
        trailingIcon = {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "Editar cotação",
                modifier = Modifier.size(16.dp)
            )
        }
    )
}

/**
 * Diálogo rápido para atualizar a cotação padrão CLP -> BRL no DataStore.
 */
@Composable
fun EditExchangeRateDialog(
    currentRate: BigDecimal,
    onDismiss: () -> Unit,
    onSave: (BigDecimal) -> Unit
) {
    var text by remember(currentRate) { mutableStateOf(formatRatePtBr(currentRate)) }
    val parsedRate = remember(text) { parseExchangeRate(text) }

    val saveIfValid = {
        parsedRate?.let {
            onSave(it)
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cotação padrão (CLP / BRL)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Define quantos pesos chilenos equivalem a R$ 1,00 nos novos lançamentos. Gastos já salvos não são alterados.",
                    style = MaterialTheme.typography.bodySmall
                )

                OutlinedTextField(
                    value = text,
                    onValueChange = { raw ->
                        // Permite apenas dígitos, uma vírgula ou um ponto
                        val filtered = raw.filter { it.isDigit() || it == ',' || it == '.' }
                        if (filtered.count { it == ',' || it == '.' } <= 1) {
                            text = filtered
                        }
                    },
                    label = { Text("Pesos por 1 Real") },
                    prefix = { Text("1 R$ = ") },
                    suffix = { Text(" CLP") },
                    singleLine = true,
                    isError = text.isNotBlank() && parsedRate == null,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { saveIfValid() }),
                    modifier = Modifier.fillMaxWidth()
                )

                if (parsedRate != null) {
                    val sampleCents = MoneyConverter.clpToBrlCents(10_000L, parsedRate)
                    Text(
                        text = "Prévia: $10.000 CLP ≈ ${formatBrlFromCents(sampleCents)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(
                        text = "Informe um valor maior que zero (ex.: 180,8).",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { saveIfValid() },
                enabled = parsedRate != null
            ) {
                Text("Salvar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Spacer(Modifier.width(4.dp))
                Text("Cancelar")
            }
        }
    )
}