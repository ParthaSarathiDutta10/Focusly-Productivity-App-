package com.focusly.app.feature.finance

import com.focusly.app.core.database.FinanceTransactionEntity
import com.focusly.app.core.database.FinanceTransactionRecord
import com.focusly.app.core.export.CsvWriter
import org.junit.Assert.*
import org.junit.Test

class FinanceCsvTest {
  @Test fun exportedRowsKeepUnicodeEscapingAndExactPoisha() {
    val record = FinanceTransactionRecord(
      FinanceTransactionEntity(type = "EXPENSE", amountMinor = 12550, categoryId = 1, date = "2026-10-08", timeMinutes = 13 * 60 + 5,
        note = "চা, \"coffee\"\nSecond line", isRecurringGenerated = true), "Food", 0xFF17BD98, "restaurant")
    val row = FinanceCsv.row(record)
    assertEquals(FinanceCsv.headers.size, row.size)
    assertEquals("125.50", row[4])
    assertEquals("Yes", row[6])
    assertEquals("2026-10-08,13:05,EXPENSE,Food,125.50,\"চা, \"\"coffee\"\"\nSecond line\",Yes\r\n", CsvWriter.row(row))
  }

  @Test fun onePoishaAndMissingTimeRemainExact() {
    val row = FinanceCsv.row(FinanceTransactionRecord(FinanceTransactionEntity(type = "INCOME", amountMinor = 1, categoryId = 1, date = "2026-10-08"), "Gift", 0xFF17BD98, "card_giftcard"))
    assertNull(row[1])
    assertEquals("0.01", row[4])
    assertEquals("No", row[6])
  }
}
