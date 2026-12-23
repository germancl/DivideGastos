package com.german.dividegastos.data.backup

import com.german.dividegastos.data.local.entity.CycleEntity
import com.german.dividegastos.data.local.entity.ExpenseEntity
import com.german.dividegastos.data.local.entity.ExpenseSplitEntity
import com.german.dividegastos.data.local.entity.MemberEntity
import com.german.dividegastos.data.local.entity.SettlementEntity
import com.german.dividegastos.data.prefs.FinancePreferences
import com.german.dividegastos.domain.model.Currency
import com.german.dividegastos.domain.model.CycleStatus
import com.german.dividegastos.domain.model.SplitType
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.time.LocalDate

data class BackupPayload(
    val schemaVersion: Int = BackupSerializer.CURRENT_SCHEMA_VERSION,
    val exportedAtEpochMs: Long = System.currentTimeMillis(),
    val clpPerBrlRate: BigDecimal = FinancePreferences.DEFAULT_CLP_PER_BRL,
    val selectedCycleId: Long? = null,
    val members: List<MemberEntity>,
    val cycles: List<CycleEntity>,
    val expenses: List<ExpenseEntity>,
    val splits: List<ExpenseSplitEntity>,
    val settlements: List<SettlementEntity>
)

data class BackupImportSummary(
    val membersCount: Int,
    val cyclesCount: Int,
    val expensesCount: Int,
    val settlementsCount: Int
)

object BackupSerializer {

    const val CURRENT_SCHEMA_VERSION = 1

    fun toJson(payload: BackupPayload): String {
        val root = JSONObject().apply {
            put("app", "DivideGastos")
            put("schemaVersion", payload.schemaVersion)
            put("exportedAtEpochMs", payload.exportedAtEpochMs)
            put("clpPerBrlRate", payload.clpPerBrlRate.stripTrailingZeros().toPlainString())
            put("selectedCycleId", payload.selectedCycleId ?: JSONObject.NULL)

            put("members", JSONArray().apply {
                payload.members.forEach { m ->
                    put(JSONObject().apply {
                        put("id", m.id)
                        put("name", m.name)
                        put("colorHex", m.colorHex)
                        put("isActive", m.isActive)
                    })
                }
            })

            put("cycles", JSONArray().apply {
                payload.cycles.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("name", c.name)
                        put("status", c.status.name)
                        put("createdAtEpochMs", c.createdAtEpochMs)
                    })
                }
            })

            put("expenses", JSONArray().apply {
                payload.expenses.forEach { e ->
                    put(JSONObject().apply {
                        put("id", e.id)
                        put("cycleId", e.cycleId)
                        put("paidByMemberId", e.paidByMemberId)
                        put("description", e.description)
                        put("category", e.category)
                        put("expenseDate", e.expenseDate.toString())
                        put("currency", e.currency.name)
                        put("originalAmountUnits", e.originalAmountUnits)
                        put(
                            "exchangeRateClpPerBrl",
                            e.exchangeRateClpPerBrl?.stripTrailingZeros()?.toPlainString()
                                ?: JSONObject.NULL
                        )
                        put("amountBrlCents", e.amountBrlCents)
                        put("isAmountManuallyOverridden", e.isAmountManuallyOverridden)
                        put("splitType", e.splitType.name)
                        put("recurringTemplateId", e.recurringTemplateId ?: JSONObject.NULL)
                        put("notes", e.notes ?: JSONObject.NULL)
                        put("updatedAtEpochMs", e.updatedAtEpochMs)
                    })
                }
            })

            put("splits", JSONArray().apply {
                payload.splits.forEach { s ->
                    put(JSONObject().apply {
                        put("expenseId", s.expenseId)
                        put("memberId", s.memberId)
                        put("owedBrlCents", s.owedBrlCents)
                    })
                }
            })

            put("settlements", JSONArray().apply {
                payload.settlements.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id)
                        put("cycleId", s.cycleId)
                        put("fromMemberId", s.fromMemberId)
                        put("toMemberId", s.toMemberId)
                        put("amountBrlCents", s.amountBrlCents)
                        put("settlementDate", s.settlementDate.toString())
                        put("note", s.note ?: JSONObject.NULL)
                    })
                }
            })
        }
        return root.toString(2)
    }

    fun fromJson(rawJson: String): BackupPayload {
        val root = JSONObject(rawJson)
        val version = root.optInt("schemaVersion", -1)
        require(version == CURRENT_SCHEMA_VERSION) {
            "Versão de backup não suportada ou arquivo inválido (schemaVersion=$version)."
        }

        val rate = root.optNullableString("clpPerBrlRate")
            ?.toBigDecimalOrNull()
            ?.takeIf { it > BigDecimal.ZERO }
            ?: FinancePreferences.DEFAULT_CLP_PER_BRL

        val selectedCycleId = root.optNullableLong("selectedCycleId")

        val membersArray = root.getJSONArray("members")
        val members = List(membersArray.length()) { i ->
            val obj = membersArray.getJSONObject(i)
            MemberEntity(
                id = obj.getLong("id"),
                name = obj.getString("name"),
                colorHex = obj.optString("colorHex", "#1E6091"),
                isActive = obj.optBoolean("isActive", true)
            )
        }

        val cyclesArray = root.getJSONArray("cycles")
        val cycles = List(cyclesArray.length()) { i ->
            val obj = cyclesArray.getJSONObject(i)
            CycleEntity(
                id = obj.getLong("id"),
                name = obj.getString("name"),
                status = CycleStatus.valueOf(obj.getString("status")),
                createdAtEpochMs = obj.getLong("createdAtEpochMs")
            )
        }

        val expensesArray = root.getJSONArray("expenses")
        val expenses = List(expensesArray.length()) { i ->
            val obj = expensesArray.getJSONObject(i)
            ExpenseEntity(
                id = obj.getLong("id"),
                cycleId = obj.getLong("cycleId"),
                paidByMemberId = obj.getLong("paidByMemberId"),
                description = obj.getString("description"),
                category = obj.optString("category", "Geral"),
                expenseDate = LocalDate.parse(obj.getString("expenseDate")),
                currency = Currency.valueOf(obj.getString("currency")),
                originalAmountUnits = obj.getLong("originalAmountUnits"),
                exchangeRateClpPerBrl = obj.optNullableString("exchangeRateClpPerBrl")
                    ?.toBigDecimalOrNull(),
                amountBrlCents = obj.getLong("amountBrlCents"),
                isAmountManuallyOverridden = obj.optBoolean("isAmountManuallyOverridden", false),
                splitType = SplitType.valueOf(obj.getString("splitType")),
                recurringTemplateId = obj.optNullableLong("recurringTemplateId"),
                notes = obj.optNullableString("notes"),
                updatedAtEpochMs = obj.optLong("updatedAtEpochMs", System.currentTimeMillis())
            )
        }

        val splitsArray = root.getJSONArray("splits")
        val splits = List(splitsArray.length()) { i ->
            val obj = splitsArray.getJSONObject(i)
            ExpenseSplitEntity(
                expenseId = obj.getLong("expenseId"),
                memberId = obj.getLong("memberId"),
                owedBrlCents = obj.getLong("owedBrlCents")
            )
        }

        val settlementsArray = root.getJSONArray("settlements")
        val settlements = List(settlementsArray.length()) { i ->
            val obj = settlementsArray.getJSONObject(i)
            SettlementEntity(
                id = obj.getLong("id"),
                cycleId = obj.getLong("cycleId"),
                fromMemberId = obj.getLong("fromMemberId"),
                toMemberId = obj.getLong("toMemberId"),
                amountBrlCents = obj.getLong("amountBrlCents"),
                settlementDate = LocalDate.parse(obj.getString("settlementDate")),
                note = obj.optNullableString("note")
            )
        }

        return BackupPayload(
            schemaVersion = version,
            exportedAtEpochMs = root.optLong("exportedAtEpochMs", System.currentTimeMillis()),
            clpPerBrlRate = rate,
            selectedCycleId = selectedCycleId,
            members = members,
            cycles = cycles,
            expenses = expenses,
            splits = splits,
            settlements = settlements
        )
    }

    private fun JSONObject.optNullableString(key: String): String? {
        return if (!has(key) || isNull(key)) null else optString(key)
    }

    private fun JSONObject.optNullableLong(key: String): Long? {
        return if (!has(key) || isNull(key)) null else optLong(key)
    }
}