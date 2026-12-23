// CycleEntity.kt
package com.german.dividegastos.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.german.dividegastos.domain.model.CycleStatus

@Entity(tableName = "cycles")
data class CycleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val status: CycleStatus = CycleStatus.OPEN,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)