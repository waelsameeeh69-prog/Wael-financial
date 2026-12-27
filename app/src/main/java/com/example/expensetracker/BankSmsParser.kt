package com.example.expensetracker

import android.content.Context
import android.net.Uri
import java.util.*

enum class TransactionType { EXPENSE, INCOME }

data class BankTransaction(
    val bank: String,
    val type: TransactionType,
    val amount: Double,
    val merchant: String,
    val dateMillis: Long,
    val rawMessage: String
)

object BankSmsParser {

    fun loadTransactionsFromSms(context: Context): List<BankTransaction> {
        val list = mutableListOf<BankTransaction>()
        val uri = Uri.parse("content://sms/inbox")
        val cursor = context.contentResolver.query(
            uri,
            arrayOf("address", "body", "date"),
            null,
            null,
            "date DESC"
        )

        cursor?.use {
            val addrIdx = it.getColumnIndex("address")
            val bodyIdx = it.getColumnIndex("body")
            val dateIdx = it.getColumnIndex("date")

            while (it.moveToNext()) {
                val sender = it.getString(addrIdx) ?: ""
                val body = it.getString(bodyIdx) ?: ""
                val date = it.getLong(dateIdx)

                val tx = parseSingleSms(sender, body, date)
                if (tx != null) list.add(tx)
            }
        }
        return list
    }

    fun parseSingleSms(sender: String, rawBody: String, dateMillis: Long): BankTransaction? {
        val body = rawBody.replace("\n", " ").replace(Regex("\\s+"), " ").trim()
        val upperSender = sender.uppercase(Locale.getDefault())

        // 1) ALEXBANK: خصم من البطاقة
        if (upperSender.contains("ALEXBANK") || body.contains("تم خصم")) {
            val cardDebitRegex = Regex(
                """تم خصم\s+(?:EGP\s*)?(\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?)\s*(?:EGP|ج\.م|جم)?.*?من البطاقة.*?من\s+(.+?)\s+في\s+""",
                RegexOption.IGNORE_CASE
            )
            cardDebitRegex.find(body)?.let { match ->
                val amount = match.groupValues[1].replace(",", "").toDoubleOrNull()
                val merchant = match.groupValues[2].trim()
                if (amount != null) {
                    return BankTransaction("ALEXBANK", TransactionType.EXPENSE, amount, merchant, dateMillis, rawBody)
                }
            }

            // 2) ALEXBANK: تحويل لحظي صادر
            val ipnOutRegex = Regex(
                """قمت بتحويل لحظي بمبلغ\s+(\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?)\s*(?:جم|ج\.م|EGP)""",
                RegexOption.IGNORE_CASE
            )
            ipnOutRegex.find(body)?.let { match ->
                val amount = match.groupValues[1].replace(",", "").toDoubleOrNull()
                if (amount != null) {
                    return BankTransaction("ALEXBANK", TransactionType.EXPENSE, amount, "تحويل لحظي (IPN)", dateMillis, rawBody)
                }
            }
        }

        // 3) QNB EGYPT: تحويل مستلم (Income)
        if (upperSender.contains("QNB") || body.contains("IPN transfer received", ignoreCase = true)) {
            val qnbInRegex = Regex(
                """IPN transfer received with amount of\s+(?:EGP\s*)?(\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?)""",
                RegexOption.IGNORE_CASE
            )
            qnbInRegex.find(body)?.let { match ->
                val amount = match.groupValues[1].replace(",", "").toDoubleOrNull()
                if (amount != null) {
                    return BankTransaction("QNB EGYPT", TransactionType.INCOME, amount, "تحويل لحظي مستلم", dateMillis, rawBody)
                }
            }
        }

        return null
    }
}
