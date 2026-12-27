package com.example.expensetracker

import java.util.Calendar
import java.util.Locale

// Offline assistant: answers questions from the transactions on the phone. Nothing is sent anywhere.
object ExpenseAssistant {
    private val TODAY = listOf("today", "النهارده", "النهاردة", "اليوم")
    private val YESTERDAY = listOf("yesterday", "امبارح", "إمبارح", "أمس")
    private val LAST_MONTH = listOf("last month", "الشهر اللي فات", "الشهر الماضي")
    private val THIS_MONTH = listOf("this month", "الشهر ده", "الشهر دا", "هذا الشهر")
    private val TOP = listOf("top", "most", "biggest", "أكثر", "اكثر", "أكتر", "اكتر", "أعلى", "اعلى")
    private val INCOME = listOf("income", "salary", "received", "دخل", "الدخل", "دخلي", "مرتب", "المرتب", "وارد", "انكم", "الانكم", "جالي")
    private val EXPENSE = listOf("expense", "expenses", "spend", "spent", "spending", "صرفت", "مصاريف", "مصاريفي", "المصاريف", "مصروف")
    private val STOP = setOf("how", "much", "what", "did", "the", "from", "for", "month", "last", "this", "all", "total",
        "summary", "search", "show", "دور", "على", "في", "من", "كام", "ايه", "الشهر", "اللي", "فات", "ده", "ملخص", "اجمالي", "إجمالي")

    fun answer(query: String, visible: List<BankTransaction>, all: List<BankTransaction>, en: Boolean): String {
        val q = query.trim().lowercase()
        val words = q.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        fun says(keys: List<String>) = keys.any { if (it.contains(' ')) q.contains(it) else it in words }

        // A period named in the question wins over the dates chosen on screen
        val (data, period) = when {
            says(TODAY) -> between(all, day(0), day(1)) to (if (en) "Today" else "النهارده")
            says(YESTERDAY) -> between(all, day(-1), day(0)) to (if (en) "Yesterday" else "امبارح")
            says(LAST_MONTH) -> between(all, month(-1), month(0)) to (if (en) "Last month" else "الشهر اللي فات")
            says(THIS_MONTH) -> between(all, month(0), month(1)) to (if (en) "This month" else "الشهر ده")
            else -> visible to (if (en) "Selected dates" else "الفترة المختارة")
        }

        if (q.contains("qnb")) return totals("QNB - $period", data.filter { it.bank.contains("QNB", true) }, en)
        if (q.contains("alex") || q.contains("اسكندري") || q.contains("إسكندري"))
            return totals("AlexBank - $period", data.filter { it.bank.contains("Alex", true) }, en)
        if (q.contains("cash") || q.contains("كاش"))
            return totals((if (en) "Cash" else "كاش") + " - $period", data.filter { it.bank.contains("Cash", true) }, en)

        if (says(TOP)) {
            val top = data.filter { it.type == TransactionType.EXPENSE }.groupBy { it.merchant }
                .map { (name, list) -> name to list.sumOf { it.amount } }
                .sortedByDescending { it.second }.take(5)
            if (top.isEmpty()) return none(period, en)
            return (if (en) "Top spending - " else "أكتر مصاريف - ") + period + ":\n" +
                top.joinToString("\n") { "• ${it.first}: ${money(it.second, en)}" }
        }

        val control = TODAY + YESTERDAY + TOP + INCOME + EXPENSE
        val terms = words.filter { it.length >= 3 && it !in STOP && it !in control }
        val hits = data.filter { tx -> terms.any { tx.merchant.contains(it, true) } }
        if (hits.isNotEmpty()) {
            val head = totals(terms.joinToString(" ") + " - $period", hits, en)
            return head + "\n" + hits.take(6).joinToString("\n") { "• ${it.merchant}: ${money(it.amount, en)}" }
        }

        val wantsSummary = says(listOf("summary", "total", "ملخص", "اجمالي", "إجمالي"))
        val named = period != (if (en) "Selected dates" else "الفترة المختارة")
        return when {
            says(INCOME) -> totals(period, data.filter { it.type == TransactionType.INCOME }, en)
            says(EXPENSE) -> totals(period, data.filter { it.type == TransactionType.EXPENSE }, en)
            wantsSummary || named -> totals(period, data, en)
            en -> "Nothing matched \"$query\". Try: spent today, top, income last month, QNB, or a shop name."
            else -> "مفيش نتيجة لـ \"$query\". جرب: صرفت كام النهارده، أكتر مصاريف، دخل الشهر اللي فات، QNB، أو اسم محل."
        }
    }

    private fun totals(title: String, list: List<BankTransaction>, en: Boolean): String {
        if (list.isEmpty()) return none(title, en)
        val out = list.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        val inc = list.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        return if (en) "$title (${list.size} transactions):\n• Expenses: ${money(out, en)}\n• Income: ${money(inc, en)}"
        else "$title (${list.size} عملية):\n• مصاريف: ${money(out, en)}\n• دخل: ${money(inc, en)}"
    }

    private fun none(title: String, en: Boolean) =
        if (en) "$title: no transactions found." else "$title: مفيش عمليات."

    private fun money(v: Double, en: Boolean) = String.format(Locale.US, "%,.2f", v) + if (en) " EGP" else " جنيه"

    private fun between(list: List<BankTransaction>, from: Long, to: Long) = list.filter { it.dateMillis in from until to }

    private fun midnight() = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }

    private fun day(offset: Int) = midnight().apply { add(Calendar.DAY_OF_MONTH, offset) }.timeInMillis

    private fun month(offset: Int) = midnight().apply {
        set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, offset)
    }.timeInMillis
}
