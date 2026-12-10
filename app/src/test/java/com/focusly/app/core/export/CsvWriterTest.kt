package com.focusly.app.core.export

import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test

class CsvWriterTest {
  @Test fun unicodeQuotesCommasAndLineBreaksRoundTripAsUtf8() {
    val output = ByteArrayOutputStream()
    CsvWriter.write(output, listOf("Name", "Note"), sequenceOf(listOf("অভ্যাস", "one, \"two\"\nthree")))
    assertEquals("Name,Note\r\nঅভ্যাস,\"one, \"\"two\"\"\nthree\"\r\n", output.toString("UTF-8"))
  }

  @Test fun minorCurrencyKeepsExactPrecision() {
    assertEquals("1.01", CsvWriter.money(101))
    assertEquals("-0.01", CsvWriter.money(-1))
    assertEquals("92233720368547758.07", CsvWriter.money(Long.MAX_VALUE))
  }

  @Test(expected = IllegalArgumentException::class) fun rejectsInconsistentColumns() {
    CsvWriter.write(ByteArrayOutputStream(), listOf("A", "B"), sequenceOf(listOf("A")))
  }
}
