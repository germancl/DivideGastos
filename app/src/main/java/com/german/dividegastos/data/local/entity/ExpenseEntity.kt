// ExpenseEntity.kt
package com.german.dividegastos.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.german.dividegastos.domain.model.Currency
import com.german.dividegastos.domain.model.SplitType
import java.math.BigDecimal
import java.time.LocalDate

@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(
            entity = CycleEntity::class,
            parentColumns = ["id"],
            childColumns = ["cycleId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = MemberEntity::class,
            parentColumns = ["id"],
            childColumns = ["paidByMemberId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index("cycleId"),
        Index("paidByMemberId"),
        Index("expenseDate")
    ]
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val cycleId: Long,
    val paidByMemberId: Long,
    val description: String,
    val category: String,
    val expenseDate: LocalDate,
    val currency: Currency,
    /** BRL em centavos; CLP em pesos inteiros. */
    val originalAmountUnits: Long,
    /** Snapshot da cotação (CLP por 1 BRL); null para despesas em BRL. */
    val exchangeRateClpPerBrl: BigDecimal? = null,
    /** Valor final em centavos de BRL (convertido ou ajustado manualmente). */
    val amountBrlCents: Long,
    val isAmountManuallyOverridden: Boolean = false,
    val splitType: SplitType,
    val recurringTemplateId: Long? = null,
    val notes: String? = null,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)