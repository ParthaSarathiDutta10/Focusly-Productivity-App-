package com.focusly.app.core.backup

import com.focusly.app.core.export.CsvWriter
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

internal data class BackupDocument(val manifest: JSONObject, val data: JSONObject)

/** One UTF-8 CSV row per database record or preference, with a manifest as the last row. */
internal object CsvBackup {
  private val header = listOf("section", "name", "record")
  private const val MAX_FILE_BYTES = 128 * 1024 * 1024
  private const val MAX_RECORD_BYTES = 16 * 1024 * 1024

  fun write(output: OutputStream, data: JSONObject, manifest: JSONObject) {
    val stream = output.buffered()
    val checksum = MessageDigest.getInstance("SHA-256")
    var written = 0
    fun writeLine(fields: List<String>, includeInChecksum: Boolean = false) {
      val bytes = CsvWriter.row(fields).toByteArray(Charsets.UTF_8)
      written += bytes.size
      require(bytes.size <= MAX_RECORD_BYTES && written <= MAX_FILE_BYTES) { "CSV backup exceeds safe size limits." }
      if (includeInChecksum) checksum.update(bytes)
      stream.write(bytes)
    }

    writeLine(header)
    val tables = data.getJSONObject("tables")
    for (name in tables.keys()) {
      val rows = tables.getJSONArray(name)
      for (index in 0 until rows.length()) {
        writeLine(listOf("row", name, rows.getJSONObject(index).toString()), includeInChecksum = true)
      }
    }
    val settings = data.getJSONObject("settings")
    for (name in settings.keys()) {
      writeLine(listOf("setting", name, settings.getJSONObject(name).toString()), includeInChecksum = true)
    }
    manifest.put("dataSha256", checksum.digest().toHex())
    writeLine(listOf("manifest", "focusly", manifest.toString()))
    stream.flush()
  }

  fun read(input: BufferedInputStream, tableNames: List<String>, settingNames: Set<String>): BackupDocument {
    val decoder = Charsets.UTF_8.newDecoder()
    var bytesRead = 0
    fun readLine(): String? {
      val bytes = ByteArrayOutputStream()
      while (true) {
        val byte = input.read()
        if (byte == -1) {
          if (bytes.size() == 0) return null
          break
        }
        bytesRead++
        require(bytesRead <= MAX_FILE_BYTES && bytes.size() < MAX_RECORD_BYTES) { "CSV backup exceeds safe size limits." }
        if (byte == '\n'.code) break
        bytes.write(byte)
      }
      return decoder.decode(ByteBuffer.wrap(bytes.toByteArray())).toString().removeSuffix("\r")
    }

    require(readLine()?.removePrefix("\uFEFF") == header.joinToString(",")) {
      "Choose a complete Focusly CSV backup from Backup & Restore."
    }
    val checksum = MessageDigest.getInstance("SHA-256")
    val tables = JSONObject()
    tableNames.forEach { tables.put(it, JSONArray()) }
    val settings = JSONObject()
    var totalRows = 0
    while (true) {
      val line = readLine() ?: error("CSV backup is incomplete.")
      val fields = line.split(',', limit = 3)
      require(fields.size == 3) { "Invalid CSV backup row." }
      val (section, name, cell) = fields
      // JSON keeps typed values and escapes line breaks inside the CSV field.
      require(cell.length >= 2 && cell.first() == '"' && cell.last() == '"') { "Invalid CSV backup field." }
      val record = cell.substring(1, cell.lastIndex).replace("\"\"", "\"")
      require(CsvWriter.escaped(record) == cell) { "Invalid CSV backup field." }
      val payload = JSONObject(record)
      when (section) {
        "row" -> {
          require(tables.has(name)) { "Unknown table in CSV backup." }
          val rows = tables.getJSONArray(name)
          require(rows.length() < FullBackup.MAX_ROWS && totalRows < FullBackup.MAX_TOTAL_ROWS) { "Too many records in backup." }
          rows.put(payload)
          totalRows++
        }
        "setting" -> {
          require(name in settingNames && !settings.has(name)) { "Unknown or duplicate backup setting." }
          settings.put(name, payload)
        }
        "manifest" -> {
          require(name == "focusly" && readLine() == null) { "Invalid CSV backup manifest." }
          require(payload.getString("dataSha256") == checksum.digest().toHex()) { "Backup checksum does not match." }
          return BackupDocument(payload, JSONObject().put("tables", tables).put("settings", settings))
        }
        else -> error("Invalid CSV backup section.")
      }
      checksum.update((line + "\r\n").toByteArray(Charsets.UTF_8))
    }
  }
}

internal fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
