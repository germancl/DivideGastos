package com.german.dividegastos.data.local

import androidx.room.TypeConverter
import com.german.dividegastos.domain.model.Currency
import com.german.dividegastos.domain.model.CycleStatus
import com.german.dividegastos.domain.model.SplitType
import java.math.BigDecimal
import java.time.LocalDate

class Converters {
    @TypeConverter fun fromLocalDate(value: LocalDate?): String? = value?.toString()
    @TypeConverter fun toLocalDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

    @TypeConverter fun fromBigDecimal(value: BigDecimal?): String? = value?.toPlainString()
    @TypeConverter fun toBigDecimal(value: String?): BigDecimal? = value?.let(::BigDecimal)

    @TypeConverter fun fromCurrency(value: Currency): String = value.name
    @TypeConverter fun toCurrency(value: String): Currency = Currency.valueOf(value)

    @TypeConverter fun fromCycleStatus(value: CycleStatus): String = value.name
    @TypeConverter fun toCycleStatus(value: String): CycleStatus = CycleStatus.valueOf(value)

    @TypeConverter fun fromSplitType(value: SplitType): String = value.name
    @TypeConverter fun toSplitType(value: String): SplitType = SplitType.valueOf(value)
}