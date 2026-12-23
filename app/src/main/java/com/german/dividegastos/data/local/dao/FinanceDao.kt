package com.german.dividegastos.data.local.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import com.german.dividegastos.domain.model.CycleStatus
import com.german.dividegastos.data.local.entity.CycleEntity
import com.german.dividegastos.data.local.entity.ExpenseEntity
import com.german.dividegastos.data.local.entity.ExpenseSplitEntity
import com.german.dividegastos.data.local.entity.MemberEntity
import com.german.dividegastos.data.local.entity.SettlementEntity
import kotlinx.coroutines.flow.Flow

data class ExpenseWithSplits(
    @Embedded val expense: ExpenseEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "expenseId"
    )
    val splits: List<ExpenseSplitEntity>
)

@Dao
interface FinanceDao {

    @Query("SELECT * FROM members ORDER BY id ASC")
    fun observeAllMembers(): Flow<List<MemberEntity>>

    @Query("UPDATE members SET name = :name, colorHex = :colorHex WHERE id = :memberId")
    suspend fun updateMemberDetails(memberId: Long, name: String, colorHex: String)

    @Query("UPDATE members SET isActive = :isActive WHERE id = :memberId")
    suspend fun updateMemberActive(memberId: Long, isActive: Boolean)

    @Query("SELECT COUNT(*) FROM members")
    suspend fun countMembers(): Int

    @Query("SELECT COUNT(*) FROM cycles")
    suspend fun countCycles(): Int

    @Query("SELECT id FROM cycles ORDER BY createdAtEpochMs DESC LIMIT 1")
    suspend fun getLatestCycleId(): Long?

    @Query("UPDATE cycles SET status = :status WHERE id = :cycleId")
    suspend fun updateCycleStatus(cycleId: Long, status: CycleStatus)

    @Query("SELECT * FROM cycles ORDER BY createdAtEpochMs DESC")
    fun observeCycles(): Flow<List<CycleEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCycle(cycle: CycleEntity): Long

    @Query("SELECT * FROM members WHERE isActive = 1 ORDER BY id ASC")
    fun observeActiveMembers(): Flow<List<MemberEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMember(member: MemberEntity): Long

    @Transaction
    @Query(
        """
        SELECT * FROM expenses
        WHERE cycleId = :cycleId
        ORDER BY expenseDate DESC, id DESC
        """
    )
    fun observeExpensesWithSplits(cycleId: Long): Flow<List<ExpenseWithSplits>>

    @Query(
        """
        SELECT * FROM settlements
        WHERE cycleId = :cycleId
        ORDER BY settlementDate DESC, id DESC
        """
    )
    fun observeSettlements(cycleId: Long): Flow<List<SettlementEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExpense(expense: ExpenseEntity): Long

    @Update
    suspend fun updateExpense(expense: ExpenseEntity)

    @Query("DELETE FROM expenses WHERE id = :expenseId")
    suspend fun deleteExpenseById(expenseId: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSplits(splits: List<ExpenseSplitEntity>)

    @Query("DELETE FROM expense_splits WHERE expenseId = :expenseId")
    suspend fun deleteSplitsByExpense(expenseId: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSettlement(settlement: SettlementEntity): Long

    @Query("DELETE FROM settlements WHERE id = :settlementId")
    suspend fun deleteSettlementById(settlementId: Long)

    @Transaction
    suspend fun insertExpenseWithSplits(
        expense: ExpenseEntity,
        splits: List<ExpenseSplitEntity>
    ): Long {
        require(splits.sumOf { it.owedBrlCents } == expense.amountBrlCents) {
            "A soma das divisões deve igualar amountBrlCents."
        }
        val expenseId = insertExpense(expense)
        insertSplits(splits.map { it.copy(expenseId = expenseId) })
        return expenseId
    }

    @Transaction
    suspend fun replaceExpenseWithSplits(
        expense: ExpenseEntity,
        splits: List<ExpenseSplitEntity>
    ) {
        require(splits.sumOf { it.owedBrlCents } == expense.amountBrlCents) {
            "A soma das divisões deve igualar amountBrlCents."
        }
        updateExpense(expense)
        deleteSplitsByExpense(expense.id)
        insertSplits(splits.map { it.copy(expenseId = expense.id) })
    }

    // --- Backup e Restauração ---

    @Query("SELECT * FROM members ORDER BY id ASC")
    suspend fun getAllMembersOnce(): List<MemberEntity>

    @Query("SELECT * FROM cycles ORDER BY id ASC")
    suspend fun getAllCyclesOnce(): List<CycleEntity>

    @Query("SELECT * FROM expenses ORDER BY id ASC")
    suspend fun getAllExpensesOnce(): List<ExpenseEntity>

    @Query("SELECT * FROM expense_splits ORDER BY expenseId ASC, memberId ASC")
    suspend fun getAllSplitsOnce(): List<ExpenseSplitEntity>

    @Query("SELECT * FROM settlements ORDER BY id ASC")
    suspend fun getAllSettlementsOnce(): List<SettlementEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMembers(members: List<MemberEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCycles(cycles: List<CycleEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExpenses(expenses: List<ExpenseEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSettlements(settlements: List<SettlementEntity>)

    @Query("DELETE FROM expense_splits")
    suspend fun deleteAllSplits()

    @Query("DELETE FROM settlements")
    suspend fun deleteAllSettlements()

    @Query("DELETE FROM expenses")
    suspend fun deleteAllExpenses()

    @Query("DELETE FROM cycles")
    suspend fun deleteAllCycles()

    @Query("DELETE FROM members")
    suspend fun deleteAllMembers()

    @Transaction
    suspend fun replaceAllData(
        members: List<MemberEntity>,
        cycles: List<CycleEntity>,
        expenses: List<ExpenseEntity>,
        splits: List<ExpenseSplitEntity>,
        settlements: List<SettlementEntity>
    ) {
        deleteAllSplits()
        deleteAllSettlements()
        deleteAllExpenses()
        deleteAllCycles()
        deleteAllMembers()

        if (members.isNotEmpty()) insertMembers(members)
        if (cycles.isNotEmpty()) insertCycles(cycles)
        if (expenses.isNotEmpty()) insertExpenses(expenses)
        if (splits.isNotEmpty()) insertSplits(splits)
        if (settlements.isNotEmpty()) insertSettlements(settlements)
    }
}