package com.focusly.app.feature.finance

import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.focusly.app.core.database.*
import com.focusly.app.core.export.CsvWriter
import com.focusly.app.core.export.DocumentFiles
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.OutputStream
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class FinanceFilter(
  val start: LocalDate = YearMonth.now().atDay(1),
  val end: LocalDate = YearMonth.now().atEndOfMonth(),
  val type: String? = null,
  val categoryId: Long? = null,
  val query: String = "",
  val minAmount: Long? = null,
  val maxAmount: Long? = null,
)

object FinanceCsv {
  val headers = listOf("Date", "Time", "Type", "Category", "Amount (BDT)", "Note", "Recurring")
  fun row(record: FinanceTransactionRecord): List<Any?> = with(record) {
    listOf(transaction.date, transaction.timeMinutes?.let { LocalTime.of(it / 60, it % 60).toString() },
      transaction.type, categoryName, CsvWriter.money(transaction.amountMinor), transaction.note,
      if (transaction.isRecurringGenerated) "Yes" else "No")
  }
}

/** Paginated UTF-8 output and local PDF generation run outside the UI thread. */
@Singleton
class FinanceExportService @Inject constructor(
  @ApplicationContext private val context: Context,
  private val db: FocuslyDatabase,
) {
  suspend fun csv(uri: Uri, filter: FinanceFilter) = withContext(Dispatchers.IO) {
    require(uri.scheme == "content") { "Choose an export destination" }
    context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
      writer.write(CsvWriter.row(FinanceCsv.headers))
      var offset = 0
      do {
        val rows = page(filter, offset)
        rows.forEach { writer.write(CsvWriter.row(FinanceCsv.row(it))) }
        offset += rows.size
      } while (rows.size == 1000)
    } ?: error("Cannot write to the selected destination")
  }

  suspend fun pdf(uri: Uri, filter: FinanceFilter) = withContext(Dispatchers.IO) {
    LocalPdfReport("Focusly Finance", "${filter.start} to ${filter.end}").use { report ->
      val totals = db.financeDao().getTotals(filter.start.toString(), filter.end.toString())
      report.heading("Period overview")
      report.line("Income: ${FinanceMath.formatMoney(totals.incomeMinor)}")
      report.line("Expenses: ${FinanceMath.formatMoney(totals.expenseMinor)}")
      report.line("Period balance: ${FinanceMath.formatMoney(totals.balanceMinor)}")
      report.line("Transactions: ${totals.transactionCount}")
      report.line("Overview includes all records in the period. The transaction list applies your active filters.")
      report.heading("Expense categories")
      val categories = db.financeDao().getCategoryTotals(filter.start.toString(), filter.end.toString())
      if (categories.isEmpty()) report.line("No expenses in this period.")
      categories.forEach { report.line("${it.name}: ${FinanceMath.formatMoney(it.totalMinor)} (${it.transactionCount} records)") }
      report.heading("Monthly budgets")
      val names = db.financeDao().getCategories().associate { it.id to it.name }
      var month = YearMonth.from(filter.start)
      while (month <= YearMonth.from(filter.end)) {
        val budgets = db.financeDao().getBudgets(month.toString())
        val monthTotals = db.financeDao().getTotals(month.atDay(1).toString(), month.atEndOfMonth().toString())
        val monthCategories = db.financeDao().getCategoryTotals(month.atDay(1).toString(), month.atEndOfMonth().toString()).associate { it.categoryId to it.totalMinor }
        budgets.forEach { budget ->
          val spent = if (budget.categoryKey == 0L) monthTotals.expenseMinor else monthCategories[budget.categoryKey] ?: 0L
          report.line("$month · ${if (budget.categoryKey == 0L) "Overall" else names[budget.categoryKey] ?: "Category"}: ${FinanceMath.formatMoney(spent)} / ${FinanceMath.formatMoney(budget.limitMinor)}; remaining ${FinanceMath.formatMoney(budget.limitMinor - spent)}")
        }
        if (budgets.isEmpty()) report.line("$month: no budget set.")
        month = month.plusMonths(1)
      }
      report.heading("Selected transactions")
      var offset = 0
      do {
        val rows = page(filter, offset)
        if (offset == 0 && rows.isEmpty()) report.line("No transactions match these filters.")
        rows.forEach { record ->
          val tx = record.transaction
          report.line("${tx.date} · ${record.categoryName} · ${tx.type} · ${FinanceMath.formatMoney(tx.amountMinor)}${if (tx.isRecurringGenerated) " · Scheduled record" else ""}")
          if (tx.note.isNotBlank()) report.line(tx.note, muted = true)
        }
        offset += rows.size
      } while (rows.size == 1000)
      report.line("Offline bookkeeping report. Entries are user records and do not verify bank payments.", muted = true)
      DocumentFiles.write(context, uri) { report.writeTo(it) }
    }
  }

  private suspend fun page(filter: FinanceFilter, offset: Int) = db.financeDao().getTransactions(
    filter.start.toString(), filter.end.toString(), filter.type, filter.categoryId, filter.query,
    filter.minAmount, filter.maxAmount, 1000, offset,
  )
}

/** Small paginated Canvas report shared only by the two local report modules. */
class LocalPdfReport(private val title: String, private val subtitle: String) : AutoCloseable {
  private val document = PdfDocument()
  private var page: PdfDocument.Page? = null
  private var pageNumber = 0
  private var y = 0f
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; typeface = Typeface.create("sans-serif", Typeface.NORMAL) }

  private fun startPage() {
    page?.let(document::finishPage)
    pageNumber++
    page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
    paint.color = AndroidColor.rgb(29, 30, 39)
    paint.textSize = 19f
    paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
    page!!.canvas.drawText(title, 42f, 48f, paint)
    paint.textSize = 10f
    paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    page!!.canvas.drawText(subtitle, 42f, 68f, paint)
    page!!.canvas.drawText("Page $pageNumber", 490f, 814f, paint)
    y = 98f
  }

  fun heading(text: String) {
    if (page == null || y > 760f) startPage()
    y += 10f
    paint.textSize = 13f
    paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
    paint.color = AndroidColor.rgb(56, 45, 91)
    drawWrapped(text)
    paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    paint.textSize = 11f
    y += 5f
  }

  fun line(text: String, muted: Boolean = false) {
    if (page == null) startPage()
    paint.textSize = 11f
    paint.color = if (muted) AndroidColor.DKGRAY else AndroidColor.rgb(29, 30, 39)
    drawWrapped(text)
    y += 5f
  }

  private fun drawWrapped(text: String) {
    for (paragraph in text.split('\n')) {
      var remaining = paragraph
      if (remaining.isEmpty()) y += 16f
      while (remaining.isNotEmpty()) {
        if (y > 775f) startPage()
        var length = paint.breakText(remaining, true, 511f, null).coerceAtLeast(1)
        if (length < remaining.length) remaining.substring(0, length).lastIndexOf(' ').takeIf { it > 0 }?.let { length = it }
        page!!.canvas.drawText(remaining.substring(0, length), 42f, y, paint)
        remaining = remaining.substring(length).trimStart()
        y += 16f
      }
    }
  }

  fun writeTo(output: OutputStream) {
    if (page == null) startPage()
    page?.let(document::finishPage)
    page = null
    document.writeTo(output)
  }

  override fun close() {
    page?.let(document::finishPage)
    page = null
    document.close()
  }
}
