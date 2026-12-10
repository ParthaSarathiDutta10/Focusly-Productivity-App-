package com.focusly.app.core.export

import java.io.OutputStream
import java.io.OutputStreamWriter
import java.io.Writer
import java.math.BigDecimal

/** RFC 4180 records, UTF-8 when writing a stream, and deterministic currency precision. */
object CsvWriter {
  fun escaped(value: Any?): String {
    val text = value?.toString() ?: ""
    return if (text.any { it == ',' || it == '"' || it == '\r' || it == '\n' })
      "\"${text.replace("\"", "\"\"")}\"" else text
  }

  fun row(values: Iterable<Any?>): String = values.joinToString(",") { escaped(it) } + "\r\n"

  fun write(writer: Writer, headers: List<String>, records: Sequence<List<Any?>>) {
    writer.write(row(headers))
    records.forEach { record ->
      require(record.size == headers.size) { "CSV record does not match its header." }
      writer.write(row(record))
    }
    writer.flush()
  }

  fun write(output: OutputStream, headers: List<String>, records: Sequence<List<Any?>>) =
    write(OutputStreamWriter(output, Charsets.UTF_8), headers, records)

  fun money(minorUnits: Long): String = BigDecimal.valueOf(minorUnits, 2).toPlainString()
}
