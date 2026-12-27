package com.example.expensetracker

import android.Manifest
import android.app.DatePickerDialog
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
import java.text.SimpleDateFormat
import java.util.*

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
    var allTransactions by remember { mutableStateOf<List<BankTransaction>>(emptyList()) }
    var isEnglish by remember { mutableStateOf(true) }
    var showAllSpending by remember { mutableStateOf(false) }

    // Drill-down dialog state
    var detailTitle by remember { mutableStateOf<String?>(null) }
    var detailList by remember { mutableStateOf<List<BankTransaction>>(emptyList()) }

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
            allTransactions = BankSmsParser.loadTransactionsFromSms(context)
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            allTransactions = BankSmsParser.loadTransactionsFromSms(context)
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

    // Localized strings
    val titleText = if (isEnglish) "My Expenses" else "ملخص مصاريفي"
    val exportText = if (isEnglish) "Export Excel" else "تصدير Excel"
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
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(titleText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { isEnglish = !isEnglish },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(langBtnText, fontSize = 13.sp)
                    }
                    Button(
                        onClick = { ExcelExporter.exportAndShareCsv(context, filteredTransactions) },
                        enabled = filteredTransactions.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(exportText, fontSize = 13.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Date range filter
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { showDatePicker(fromDateMillis, false) { fromDateMillis = it } },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        val txt = fromDateMillis?.let { dateFormatter.format(Date(it)) } ?: "---"
                        Text("$fromLabel: $txt", fontSize = 11.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { showDatePicker(toDateMillis, true) { toDateMillis = it } },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        val txt = toDateMillis?.let { dateFormatter.format(Date(it)) } ?: "---"
                        Text("$toLabel: $txt", fontSize = 11.sp, maxLines = 1)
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

            Spacer(modifier = Modifier.height(12.dp))

            // Clickable Summary Cards
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SummaryCard(
                    title = expenseLabel,
                    amount = totalExpense,
                    color = Color(0xFFD32F2F),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        detailTitle = "$expenseLabel (${expenses.size})"
                        detailList = expenses.sortedByDescending { it.dateMillis }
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
                    }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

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
                                            Text(topTabText, fontSize = 12.sp, fontWeight = if (!showAllSpending) FontWeight.Bold else FontWeight.Normal)
                                        }
                                        TextButton(
                                            onClick = { showAllSpending = true },
                                            colors = ButtonDefaults.textButtonColors(
                                                contentColor = if (showAllSpending) Color(0xFF1976D2) else Color.Gray
                                            ),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(allTabText, fontSize = 12.sp, fontWeight = if (showAllSpending) FontWeight.Bold else FontWeight.Normal)
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                                val maxVal = groupedMerchants.first().value.sumOf { it.amount }

                                displayedMerchants.forEach { (merchant, txList) ->
                                    val sum = txList.sumOf { it.amount }
                                    val ratio = if (maxVal > 0) (sum / maxVal).toFloat() else 0f
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                detailTitle = "$merchant (${txList.size})"
                                                detailList = txList.sortedByDescending { it.dateMillis }
                                            }
                                            .padding(vertical = 6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                "$merchant (${txList.size})",
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                String.format("%.2f EGP", sum),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Canvas(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(10.dp)
                                        ) {
                                            drawRoundRect(
                                                color = Color(0xFFE0E0E0),
                                                size = Size(size.width, size.height),
                                                cornerRadius = CornerRadius(8f, 8f)
                                            )
                                            drawRoundRect(
                                                color = Color(0xFF1976D2),
                                                size = Size(size.width * ratio, size.height),
                                                cornerRadius = CornerRadius(8f, 8f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(recentLabel, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }

                items(filteredTransactions.sortedByDescending { it.dateMillis }) { tx ->
                    TransactionRow(
                        tx = tx,
                        onClick = {
                            val sameMerchant = filteredTransactions
                                .filter { it.merchant == tx.merchant }
                                .sortedByDescending { it.dateMillis }
                            detailTitle = "${tx.merchant} (${sameMerchant.size})"
                            detailList = sameMerchant
                        }
                    )
                }
            }
        }

        // Details Dialog (when clicking any card, chart bar, or transaction row)
        if (detailTitle != null) {
            Dialog(onDismissRequest = { detailTitle = null }) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.75f),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF5F6FA))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        val totalSum = detailList.sumOf { it.amount }
                        Text(detailTitle ?: "", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(
                            String.format("Total: %.2f EGP", totalSum),
                            fontSize = 13.sp,
                            color = Color.Gray
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(detailList) { tx ->
                                TransactionRow(tx = tx, onClick = {})
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { detailTitle = null },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(closeText)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SummaryCard(
    title: String,
    amount: Double,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, fontSize = 12.sp, color = Color.Gray)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                String.format("%.2f EGP", amount),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}

@Composable
fun TransactionRow(tx: BankTransaction, onClick: () -> Unit) {
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.getDefault()) }
    val amountColor = if (tx.type == TransactionType.EXPENSE) Color(0xFFD32F2F) else Color(0xFF388E3C)
    val sign = if (tx.type == TransactionType.EXPENSE) "-" else "+"

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(tx.merchant, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("${tx.bank} • ${dateFormat.format(Date(tx.dateMillis))}", fontSize = 12.sp, color = Color.Gray)
            }
            Text(
                "$sign${String.format("%.2f", tx.amount)} EGP",
                fontWeight = FontWeight.Bold,
                color = amountColor,
                fontSize = 15.sp
            )
        }
    }
}
