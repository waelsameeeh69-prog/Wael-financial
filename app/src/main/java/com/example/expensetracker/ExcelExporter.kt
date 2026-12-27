package com.example.expensetracker

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

object ExcelExporter {

    fun exportAndShareCsv(context: Context, transactions: List<BankTransaction>) {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        val fileName = "MyExpenses_${SimpleDateFormat("yyyy_MM", Locale.getDefault()).format(Date())}.csv"
        val file = File(context.cacheDir, fileName)

        val sb = StringBuilder()
        sb.append("\uFEFF")
        sb.append("التاريخ,البنك,النوع,المكان / الجهة,المبلغ (EGP)\n")

        for (tx in transactions) {
            val typeAr = if (tx.type == TransactionType.EXPENSE) "مصروف" else "دخل / وارد"
            val dateStr = dateFormat.format(Date(tx.dateMillis))
            val cleanMerchant = tx.merchant.replace(",", " ")
            sb.append("$dateStr,${tx.bank},$typeAr,$cleanMerchant,${tx.amount}\n")
        }

        file.writeText(sb.toString(), Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "تصدير ملخص المصاريف (Excel / CSV)"))
    }
}
