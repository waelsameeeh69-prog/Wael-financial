package com.example.expensetracker

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

object ExcelExporter {

    fun exportAndShare(context: Context, transactions: List<BankTransaction>, en: Boolean) {
        val file = File(context.cacheDir, "Wael_Expensive_${SimpleDateFormat("yyyy_MM_dd", Locale.US).format(Date())}.xlsx")
        file.outputStream().use { XlsxWriter.write(it, buildSheets(transactions, en), rtl = !en) }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, if (en) "Save or share Excel sheet" else "حفظ أو مشاركة شيت الإكسل"))
    }

    fun buildSheets(list: List<BankTransaction>, en: Boolean): List<XlsxWriter.Sheet> {
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        fun t(a: String, b: String) = if (en) a else b
        val out = list.filter { it.type == TransactionType.EXPENSE }
        val inc = list.filter { it.type == TransactionType.INCOME }

        val rows = listOf<List<Any>>(
            listOf(t("Date", "التاريخ"), t("Bank", "البنك"), t("Type", "النوع"), t("Place", "المكان / الجهة"), t("Amount (EGP)", "المبلغ (جنيه)"))
        ) + list.map {
            listOf<Any>(df.format(Date(it.dateMillis)), it.bank,
                if (it.type == TransactionType.EXPENSE) t("Expense", "مصروف") else t("Income", "دخل"), it.merchant, it.amount)
        }

        val totalOut = out.sumOf { it.amount }
        val totalIn = inc.sumOf { it.amount }
        val summary = listOf<List<Any>>(
            listOf(t("Summary", "الملخص"), t("Amount (EGP)", "المبلغ (جنيه)")),
            listOf(t("Total income", "إجمالي الدخل"), totalIn),
            listOf(t("Total expenses", "إجمالي المصاريف"), totalOut),
            listOf(t("Net", "الصافي"), totalIn - totalOut),
            listOf("", ""),
            listOf(t("Spending by place", "المصاريف حسب المكان"), "")
        ) + out.groupBy { it.merchant }.map { (name, l) -> name to l.sumOf { it.amount } }
            .sortedByDescending { it.second }.map { listOf<Any>(it.first, it.second) }

        return listOf(
            XlsxWriter.Sheet(t("Summary", "الملخص"), listOf(34, 18), summary),
            XlsxWriter.Sheet(t("Transactions", "العمليات"), listOf(18, 14, 12, 34, 16), rows)
        )
    }
}
