package com.example.expensetracker

import android.Manifest
import android.app.DatePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

// Simple local storage for manual entries (Salary / Cash)
object ManualTransactionStore {
    private const val PREFS_NAME = "manual_tx_prefs"
    private const val KEY_LIST = "manual_tx_list"

    fun load(context: Context): List<BankTransaction> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_LIST, null) ?: return emptyList()
        val list = mutableListOf<BankTransaction>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    BankTransaction(
                        bank = obj.optString("bank", "Manual"),
                        merchant = obj.optString("merchant", "Manual Entry"),
                        amount = obj.optDouble("amount", 0.0),
                        dateMillis = obj.optLong("dateMillis", System.currentTimeMillis()),
                        type = if (obj.optString("type") == "INCOME") TransactionType.INCOME else TransactionType.EXPENSE,
                        rawMessage = obj.optString("rawMessage", "Manual entry")
                    )
                )
            }
        } catch (_: Exception) {}
        return list
    }

    fun add(context: Context, tx: BankTransaction) {
        val current = load(context).toMutableList()
        current.add(tx)
        val arr = JSONArray()
        current.forEach { item ->
            val obj = JSONObject().apply {
                put("bank", item.bank)
                put("merchant", item.merchant)
                put("amount", item.amount)
                put("dateMillis", item.dateMillis)
                put("type", if (item.type == TransactionType.INCOME) "INCOME" else "EXPENSE")
                put("rawMessage", item.rawMessage)
            }
            arr.put(obj)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LIST, arr.toString())
            .apply()
    }
}

data class ChatMessage(val text: String, val isUser: Boolean)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                ExpenseTrackerScreen()
            }
        }
    }
}

@Composable
fun ExpenseTrackerScreen() {
    val context = LocalContext.current
    var smsTransactions by remember { mutableStateOf<List<BankTransaction>>(emptyList()) }
    var manualTransactions by remember { mutableStateOf(ManualTransactionStore.load(context)) }
    var isEnglish by remember { mutableStateOf(true) }
    var showAllSpending by remember { mutableStateOf(false) }

    // Combine SMS + Manual transactions
    val allTransactions = remember(smsTransactions, manualTransactions) {
        (smsTransactions + manualTransactions).sortedByDescending { it.dateMillis }
    }

    // Drill-down dialog state
    var detailTitle by remember { mutableStateOf<String?>(null) }
    var detailList by remember { mutableStateOf<List<BankTransaction>>(emptyList()) }
    var detailAddType by remember { mutableStateOf<TransactionType?>(null) }

    // Add manual transaction dialog state
    var showAddDialogType by remember { mutableStateOf<TransactionType?>(null) }
    var manualAmountText by remember { mutableStateOf("") }
    var manualDescText by remember { mutableStateOf("") }
    var manualSourceText by remember { mutableStateOf("Cash") }

    // Mini AI Chat dialog state
    var showAiChat by remember { mutableStateOf(false) }
    var chatInput by remember { mutableStateOf("") }
    var chatMessages by remember {
        mutableStateOf(
            listOf(
                ChatMessage(
                    "Hi! Ask me anything about your expenses (e.g. 'QNB', 'AlexBank', 'top', 'summary', 'cash', or search any merchant name).",
                    false
                )
            )
        )
    }

    // Default date range: start of current month -> today
    var fromDateMillis by remember {
        val cal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        mutableStateOf<Long?>(cal.timeInMillis)
    }
    var toDateMillis by remember {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        mutableStateOf<Long?>(cal.timeInMillis)
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) {
            smsTransactions = BankSmsParser.loadTransactionsFromSms(context)
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            smsTransactions = BankSmsParser.loadTransactionsFromSms(context)
        } else {
            permissionLauncher.launch(Manifest.permission.READ_SMS)
        }
    }

    val filteredTransactions = remember(allTransactions, fromDateMillis, toDateMillis) {
        allTransactions.filter { tx ->
            val afterFrom = fromDateMillis == null || tx.dateMillis >= fromDateMillis!!
            val beforeTo = toDateMillis == null || tx.dateMillis <= toDateMillis!!
            afterFrom && beforeTo
        }
    }

    val expenses = filteredTransactions.filter { it.type == TransactionType.EXPENSE }
    val incomes = filteredTransactions.filter { it.type == TransactionType.INCOME }
    val totalExpense = expenses.sumOf { it.amount }
    val totalIncome = incomes.sumOf { it.amount }

    val qnbCount = filteredTransactions.count { it.bank.contains("QNB", ignoreCase = true) }
    val alexCount = filteredTransactions.count { it.bank.contains("Alex", ignoreCase = true) }
    val manualCount = filteredTransactions.count {
        it.bank.contains("Cash", ignoreCase = true) || it.bank.contains("Manual", ignoreCase = true)
    }

    val groupedMerchants = expenses
        .groupBy { it.merchant }
        .entries
        .sortedByDescending { entry -> entry.value.sumOf { it.amount } }

    val displayedMerchants = if (showAllSpending) groupedMerchants else groupedMerchants.take(5)

    val dateFormatter = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }

    fun showDatePicker(initialMillis: Long?, isEndOfDay: Boolean, onSelected: (Long) -> Unit) {
        val cal = Calendar.getInstance()
        if (initialMillis != null) cal.timeInMillis = initialMillis
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val picked = Calendar.getInstance().apply {
                    set(year, month, dayOfMonth)
                    if (isEndOfDay) {
                        set(Calendar.HOUR_OF_DAY, 23)
                        set(Calendar.MINUTE, 59)
                        set(Calendar.SECOND, 59)
                        set(Calendar.MILLISECOND, 999)
                    } else {
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                }
                onSelected(picked.timeInMillis)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    // Mini local AI query engine
    fun answerQuery(query: String): String {
        val q = query.trim().lowercase()
        val data = filteredTransactions
        return when {
            q.contains("qnb") -> {
                val list = data.filter { it.bank.contains("QNB", ignoreCase = true) }
                val exp = list.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
                val inc = list.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
                "QNB (${list.size} tx):\n• Expenses: %.2f EGP\n• Income: %.2f EGP".format(exp, inc)
            }
            q.contains("alex") || q.contains("اسكندرية") || q.contains("الإسكندرية") -> {
                val list = data.filter { it.bank.contains("Alex", ignoreCase = true) }
                val exp = list.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
                val inc = list.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
                "AlexBank (${list.size} tx):\n• Expenses: %.2f EGP\n• Income: %.2f EGP".format(exp, inc)
            }
            q.contains("cash") || q.contains("manual") || q.contains("كاش") || q.contains("يدوي") -> {
                val list = data.filter {
                    it.bank.contains("Cash", ignoreCase = true) || it.bank.contains("Manual", ignoreCase = true)
                }
                val exp = list.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
                val inc = list.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
                "Cash / Manual (${list.size} tx):\n• Expenses: %.2f EGP\n• Income: %.2f EGP".format(exp, inc)
            }
            q.contains("top") || q.contains("أكثر") || q.contains("اكتر") || q.contains("أعلى") -> {
                val top = groupedMerchants.take(5)
                if (top.isEmpty()) "No expenses found in this period."
                else "Top Spending:\n" + top.joinToString("\n") { (m, l) ->
                    "• $m: %.2f EGP (%d tx)".format(l.sumOf { it.amount }, l.size)
                }
            }
            q.contains("summary") || q.contains("total") || q.contains("ملخص") || q.contains("اجمالي") || q.contains("إجمالي") -> {
                "Period Summary (${data.size} tx):\n• Total Expenses: %.2f EGP\n• Total Income: %.2f EGP\n• Net: %.2f EGP\n• Sources: QNB($qnbCount), AlexBank($alexCount), Cash($manualCount)"
                    .format(totalExpense, totalIncome, totalIncome - totalExpense)
            }
            q.contains("income") || q.contains("salary") || q.contains("دخل") || q.contains("مرتب") || q.contains("وارد") -> {
                "Total Income: %.2f EGP (${incomes.size} transactions).".format(totalIncome)
            }
            else -> {
                val keyword = q.replace("دور على", "").replace("search", "").trim()
                val matches = data.filter {
                    it.merchant.contains(keyword, ignoreCase = true) ||
                        it.bank.contains(keyword, ignoreCase = true)
                }
                if (matches.isEmpty()) {
                    "No transactions matched \"$keyword\". Try 'QNB', 'AlexBank', 'top', 'summary', or a merchant name."
                } else {
                    val sum = matches.sumOf { it.amount }
                    "Found ${matches.size} tx for \"$keyword\" (Total: %.2f EGP):\n".format(sum) +
                        matches.take(6).joinToString("\n") {
                            "• ${it.merchant} (${it.bank}): %.2f EGP".format(it.amount)
                        }
                }
            }
        }
    }

    // Localized strings
    val titleText = if (isEnglish) "My Expenses" else "ملخص مصاريفي"
    val exportText = "Excel"
    val langBtnText = if (isEnglish) "عربي" else "EN"
    val fromLabel = if (isEnglish) "From" else "من"
    val toLabel = if (isEnglish) "To" else "إلى"
    val allText = if (isEnglish) "All" else "الكل"
    val expenseLabel = if (isEnglish) "Total Expenses" else "إجمالي المصاريف"
    val incomeLabel = if (isEnglish) "Total Income" else "إجمالي الوارد"
    val chartTitle = if (showAllSpending) {
        if (isEnglish) "All Spending (${groupedMerchants.size})" else "كل المصاريف (${groupedMerchants.size})"
    } else {
        if (isEnglish) "Top Spending" else "أكثر الأماكن صرفاً"
    }
    val topTabText = if (isEnglish) "Top 5" else "أعلى 5"
    val allTabText = if (isEnglish) "All" else "الكل"
    val recentLabel = if (isEnglish) "Transactions (${filteredTransactions.size})" else "أحدث العمليات (${filteredTransactions.size})"
    val closeText = if (isEnglish) "Close" else "إغلاق"

    val layoutDir = if (isEnglish) LayoutDirection.Ltr else LayoutDirection.Rtl

    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF5F6FA))
                .padding(16.dp)
        ) {
            // Header row: Title + AI + Language + Export
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(titleText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { showAiChat = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("AI", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { isEnglish = !isEnglish },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(langBtnText, fontSize = 12.sp)
                    }
                    Button(
                        onClick = { ExcelExporter.exportAndShareCsv(context, filteredTransactions) },
                        enabled = filteredTransactions.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(exportText, fontSize = 12.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Source indicator strip (QNB / AlexBank / Cash)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SourceChip("QNB: $qnbCount", Color(0xFF1565C0))
                SourceChip("AlexBank: $alexCount", Color(0xFF00897B))
                SourceChip("Cash: $manualCount", Color(0xFF6A1B9A))
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Date range filter
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { showDatePicker(fromDateMillis, false) { fromDateMillis = it } },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        val txt = fromDateMillis?.let { dateFormatter.format(Date(it)) } ?: "---"
                        Text("$fromLabel:$txt", fontSize = 11.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { showDatePicker(toDateMillis, true) { toDateMillis = it } },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        val txt = toDateMillis?.let { dateFormatter.format(Date(it)) } ?: "---"
                        Text("$toLabel:$txt", fontSize = 11.sp, maxLines = 1)
                    }
                    TextButton(
                        onClick = {
                            fromDateMillis = null
                            toDateMillis = null
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text(allText, fontSize = 12.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Clickable Summary Cards (with manual add inside details)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SummaryCard(
                    title = expenseLabel,
                    amount = totalExpense,
                    color = Color(0xFFD32F2F),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        detailTitle = "$expenseLabel (${expenses.size})"
                        detailList = expenses.sortedByDescending { it.dateMillis }
                        detailAddType = TransactionType.EXPENSE
                    }
                )
                SummaryCard(
                    title = incomeLabel,
                    amount = totalIncome,
                    color = Color(0xFF388E3C),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        detailTitle = "$incomeLabel (${incomes.size})"
                        detailList = incomes.sortedByDescending { it.dateMillis }
                        detailAddType = TransactionType.INCOME
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Scrollable Main Content (Chart + Recent Transactions)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (groupedMerchants.isNotEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(chartTitle, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(
                                            onClick = { showAllSpending = false },
                                            colors = ButtonDefaults.textButtonColors(
                                                contentColor = if (!showAllSpending) Color(0xFF1976D2) else Color.Gray
                                            ),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                topTabText,
                                                fontSize = 12.sp,
                                                fontWeight = if (!showAllSpending) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                        TextButton(
                                            onClick = { showAllSpending = true },
                                            colors = ButtonDefaults.textButtonColors(
                                                contentColor = if (showAllSpending) Color(0xFF1976D2) else Color.Gray
                                            ),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                allTabText,
                                                fontSize = 12.sp,
                                                fontWeight = if (showAllSpending) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                                val maxVal = groupedMerchants.first().value.sumOf { it.amount }

                                displayedMerchants.forEach { (merchant, txList) ->
                                    val sum = txList.sumOf { it.amount }
                                    val ratio = if (maxVal > 0)
