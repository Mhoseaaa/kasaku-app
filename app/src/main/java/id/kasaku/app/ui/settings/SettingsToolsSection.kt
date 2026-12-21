package id.kasaku.app.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.kasaku.app.BuildConfig
import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.data.preferences.AppLanguage
import id.kasaku.app.data.preferences.AppPreferenceStore
import id.kasaku.app.data.repository.KasakuRepository
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.Budget
import id.kasaku.app.domain.model.Category
import id.kasaku.app.domain.model.Order
import id.kasaku.app.domain.model.RecurringTransaction
import id.kasaku.app.domain.model.Transaction
import id.kasaku.app.domain.model.TxType
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.export.ReportExporter
import id.kasaku.app.security.AppLockManager
import id.kasaku.app.ui.components.MemphisButton
import id.kasaku.app.ui.components.MemphisCard
import id.kasaku.app.ui.components.MemphisChip
import id.kasaku.app.ui.components.RupiahThousandVisualTransformation
import id.kasaku.app.ui.components.memphisDestructiveInk
import id.kasaku.app.ui.components.memphisTextFieldColors
import id.kasaku.app.ui.theme.MemphisTheme
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.util.UUID
import javax.inject.Inject

data class ToolsPanelState(
    val books: List<Book> = emptyList(),
    val wallets: List<Wallet> = emptyList(),
    val categories: List<Category> = emptyList(),
    val budgets: List<Budget> = emptyList(),
    val recurring: List<RecurringTransaction> = emptyList(),
    val transactions: List<Transaction> = emptyList(),
    val orders: List<Order> = emptyList(),
    val githubToken: String = "",
)

@HiltViewModel
class SettingsToolsViewModel @Inject constructor(
    private val repository: KasakuRepository,
    private val appPreferenceStore: AppPreferenceStore,
    val appLockManager: AppLockManager,
) : ViewModel() {

    private val coreFlow = combine(
        repository.observeBooks(),
        repository.observeWallets(),
        repository.observeCategories(),
        repository.observeBudgets(),
        repository.observeRecurringTransactions(),
    ) { books, wallets, categories, budgets, recurring ->
        ToolsPanelState(
            books = books.filter { it.deletedAt == null },
            wallets = wallets.filter { it.deletedAt == null && !it.isArchived },
            categories = categories.filter { it.deletedAt == null },
            budgets = budgets.filter { it.deletedAt == null },
            recurring = recurring.filter { it.deletedAt == null },
        )
    }

    val state = combine(
        coreFlow,
        repository.observeTransactions(),
        repository.observeOrders(),
        appPreferenceStore.githubUpdateToken,
    ) { base, txs, orders, ghToken ->
        base.copy(transactions = txs, orders = orders, githubToken = ghToken)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ToolsPanelState())

    fun saveBudget(bookId: String, categoryId: String?, monthlyLimit: Long) {
        if (bookId.isBlank() || monthlyLimit <= 0L) return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            repository.upsertBudget(
                Budget(
                    id = UUID.randomUUID().toString(),
                    bookId = bookId,
                    categoryId = categoryId,
                    monthlyLimit = monthlyLimit,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        }
    }

    fun deleteBudget(id: String) {
        viewModelScope.launch { repository.softDeleteBudget(id) }
    }

    fun saveRecurring(
        bookId: String,
        walletId: String,
        categoryId: String?,
        type: TxType,
        amount: Long,
        merchant: String,
        note: String,
        dayOfMonth: Int,
    ) {
        if (bookId.isBlank() || walletId.isBlank() || amount <= 0L) return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            repository.upsertRecurringTransaction(
                RecurringTransaction(
                    id = UUID.randomUUID().toString(),
                    bookId = bookId,
                    walletId = walletId,
                    categoryId = categoryId,
                    type = type,
                    amount = amount,
                    merchant = merchant.trim(),
                    note = note.trim(),
                    dayOfMonth = dayOfMonth.coerceIn(1, 28),
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            repository.runDueRecurringTransactions()
        }
    }

    fun deleteRecurring(id: String) {
        viewModelScope.launch { repository.softDeleteRecurringTransaction(id) }
    }

    fun saveGithubToken(token: String) {
        viewModelScope.launch { appPreferenceStore.setGithubUpdateToken(token.trim()) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsToolsAndSecurityCard(
    viewModel: SettingsToolsViewModel = hiltViewModel(),
) {
    val colors = MemphisTheme.colors
    val isId = MemphisTheme.strings.language == AppLanguage.ID
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lockEnabled by viewModel.appLockManager.isEnabled.collectAsStateWithLifecycle()

    var showBudgetDialog by remember { mutableStateOf(false) }
    var showRecurringDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showTokenDialog by remember { mutableStateOf(false) }

    val currentMonth = remember { YearMonth.now(DefaultLedgerCalculator.JAKARTA_ZONE) }
    val primaryBook = state.books.firstOrNull { it.kind == id.kasaku.app.domain.model.BookKind.BUSINESS }
        ?: state.books.firstOrNull()

    MemphisCard(
        containerColor = colors.surface,
        contentColor = colors.ink,
        accentStripeColor = colors.periwinkle,
        cornerRadius = 18.dp,
        shadowOffset = 3.dp,
        contentPadding = PaddingValues(14.dp),
    ) {
        Text(
            text = if (isId) "Laporan, Budget & Keamanan" else "Reports, Budgets & Security",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = colors.ink,
        )
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MemphisButton(
                onClick = {
                    val book = primaryBook ?: return@MemphisButton
                    scope.launch {
                        runCatching {
                            ReportExporter.exportAndSharePdf(
                                context = context,
                                month = currentMonth,
                                bookName = book.name,
                                transactions = state.transactions.filter { it.bookId == book.id },
                                orders = state.orders.filter { it.bookId == book.id },
                                categories = state.categories,
                                wallets = state.wallets,
                            )
                        }.onFailure {
                            Toast.makeText(context, it.message ?: "Export PDF gagal", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                containerColor = colors.yellow,
                modifier = Modifier.weight(1f),
            ) {
                Text("EXPORT PDF", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold))
            }
            MemphisButton(
                onClick = {
                    val book = primaryBook ?: return@MemphisButton
                    scope.launch {
                        runCatching {
                            ReportExporter.exportAndShareCsv(
                                context = context,
                                month = currentMonth,
                                bookName = book.name,
                                transactions = state.transactions.filter { it.bookId == book.id },
                                orders = state.orders.filter { it.bookId == book.id },
                                categories = state.categories,
                                wallets = state.wallets,
                            )
                        }.onFailure {
                            Toast.makeText(context, it.message ?: "Export CSV gagal", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                containerColor = colors.teal,
                modifier = Modifier.weight(1f),
            ) {
                Text("EXPORT CSV", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold))
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MemphisChip(
                selected = state.budgets.isNotEmpty(),
                onClick = { showBudgetDialog = true },
                label = if (isId) "Budget (${state.budgets.size})" else "Budgets (${state.budgets.size})",
                selectedColor = colors.yellow,
                unselectedColor = colors.surfaceElevated,
            )
            MemphisChip(
                selected = state.recurring.isNotEmpty(),
                onClick = { showRecurringDialog = true },
                label = if (isId) "Berulang (${state.recurring.size})" else "Recurring (${state.recurring.size})",
                selectedColor = colors.periwinkle,
                unselectedColor = colors.surfaceElevated,
            )
            MemphisChip(
                selected = lockEnabled,
                onClick = { showPinDialog = true },
                label = if (lockEnabled) {
                    if (isId) "Kunci PIN: ON" else "App Lock: ON"
                } else {
                    if (isId) "Kunci PIN: OFF" else "App Lock: OFF"
                },
                selectedColor = colors.teal,
                unselectedColor = colors.surfaceElevated,
            )
            if (BuildConfig.ENABLE_SHEETS_SYNC) {
                MemphisChip(
                    selected = state.githubToken.isNotBlank(),
                    onClick = { showTokenDialog = true },
                    label = if (isId) "Token Update" else "Update Token",
                    selectedColor = colors.teal,
                    unselectedColor = colors.surfaceElevated,
                )
            }
        }
    }

    if (showBudgetDialog) {
        var selectedBookId by remember { mutableStateOf(state.books.firstOrNull()?.id.orEmpty()) }
        var selectedCatId by remember { mutableStateOf<String?>(null) }
        var limitInput by remember { mutableStateOf("") }
        val activeBook = state.books.firstOrNull { it.id == selectedBookId }
        val matchingCats = state.categories.filter { activeBook == null || it.bookKind == activeBook.kind }

        AlertDialog(
            onDismissRequest = { showBudgetDialog = false },
            containerColor = colors.surface,
            title = { Text(if (isId) "Budget Bulanan" else "Monthly Budgets", fontWeight = FontWeight.ExtraBold, color = colors.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.budgets.forEach { b ->
                        val catLabel = b.categoryId?.let { id -> state.categories.firstOrNull { it.id == id }?.name } ?: (if (isId) "Total" else "Total")
                        val bkLabel = state.books.firstOrNull { it.id == b.bookId }?.name.orEmpty()
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("$bkLabel · $catLabel: ${Rupiah.format(b.monthlyLimit)}", style = MaterialTheme.typography.bodySmall, color = colors.ink, modifier = Modifier.weight(1f))
                            TextButton(onClick = { viewModel.deleteBudget(b.id) }) {
                                Text(if (isId) "Hapus" else "Del", color = memphisDestructiveInk())
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.books.forEach { bk ->
                            MemphisChip(selected = selectedBookId == bk.id, onClick = { selectedBookId = bk.id; selectedCatId = null }, label = bk.name, selectedColor = colors.teal)
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MemphisChip(selected = selectedCatId == null, onClick = { selectedCatId = null }, label = if (isId) "Total Buku" else "Book Total", selectedColor = colors.yellow)
                        matchingCats.take(6).forEach { cat ->
                            MemphisChip(selected = selectedCatId == cat.id, onClick = { selectedCatId = cat.id }, label = cat.name, selectedColor = colors.periwinkle)
                        }
                    }
                    OutlinedTextField(
                        value = limitInput,
                        onValueChange = { limitInput = it.filter(Char::isDigit) },
                        label = { Text(if (isId) "Batas / bulan (Rp)" else "Monthly Limit (Rp)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        visualTransformation = RupiahThousandVisualTransformation(),
                        colors = memphisTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val lim = Rupiah.parse(limitInput) ?: 0L
                    if (selectedBookId.isNotBlank() && lim > 0L) {
                        viewModel.saveBudget(selectedBookId, selectedCatId, lim)
                        showBudgetDialog = false
                    }
                }) { Text(if (isId) "TAMBAH" else "ADD", fontWeight = FontWeight.ExtraBold, color = colors.ink) }
            },
            dismissButton = {
                TextButton(onClick = { showBudgetDialog = false }) { Text(if (isId) "TUTUP" else "CLOSE", color = colors.mutedInk) }
            },
        )
    }

    if (showRecurringDialog) {
        var selectedBookId by remember { mutableStateOf(state.books.firstOrNull()?.id.orEmpty()) }
        var merchant by remember { mutableStateOf("") }
        var amountInput by remember { mutableStateOf("") }
        var dayInput by remember { mutableStateOf("1") }
        val walletForBook = state.wallets.firstOrNull { it.bookId == selectedBookId } ?: state.wallets.firstOrNull()

        AlertDialog(
            onDismissRequest = { showRecurringDialog = false },
            containerColor = colors.surface,
            title = { Text(if (isId) "Transaksi Berulang" else "Recurring Transactions", fontWeight = FontWeight.ExtraBold, color = colors.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.recurring.forEach { r ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Tgl ${r.dayOfMonth} · ${r.merchant.ifBlank { r.note }} (${Rupiah.format(r.amount)})", style = MaterialTheme.typography.bodySmall, color = colors.ink, modifier = Modifier.weight(1f))
                            TextButton(onClick = { viewModel.deleteRecurring(r.id) }) {
                                Text(if (isId) "Hapus" else "Del", color = memphisDestructiveInk())
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.books.forEach { bk ->
                            MemphisChip(selected = selectedBookId == bk.id, onClick = { selectedBookId = bk.id }, label = bk.name, selectedColor = colors.teal)
                        }
                    }
                    OutlinedTextField(value = merchant, onValueChange = { merchant = it }, label = { Text(if (isId) "Nama tagihan (mis. Listrik)" else "Label (e.g. Electric)") }, singleLine = true, colors = memphisTextFieldColors(), modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = amountInput, onValueChange = { amountInput = it.filter(Char::isDigit) }, label = { Text("Rp") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), visualTransformation = RupiahThousandVisualTransformation(), colors = memphisTextFieldColors(), modifier = Modifier.weight(1f))
                        OutlinedTextField(value = dayInput, onValueChange = { dayInput = it.filter(Char::isDigit).take(2) }, label = { Text(if (isId) "Tgl" else "Day") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = memphisTextFieldColors(), modifier = Modifier.fillMaxWidth(0.32f))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val amt = Rupiah.parse(amountInput) ?: 0L
                    val day = dayInput.toIntOrNull()?.coerceIn(1, 28) ?: 1
                    val wId = walletForBook?.id.orEmpty()
                    if (selectedBookId.isNotBlank() && wId.isNotBlank() && amt > 0L) {
                        viewModel.saveRecurring(selectedBookId, wId, null, TxType.EXPENSE, amt, merchant, merchant, day)
                        showRecurringDialog = false
                    }
                }) { Text(if (isId) "TAMBAH" else "ADD", fontWeight = FontWeight.ExtraBold, color = colors.ink) }
            },
            dismissButton = {
                TextButton(onClick = { showRecurringDialog = false }) { Text(if (isId) "TUTUP" else "CLOSE", color = colors.mutedInk) }
            },
        )
    }

    if (showPinDialog) {
        var pinInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            containerColor = colors.surface,
            title = { Text(if (isId) "Kunci Aplikasi (PIN)" else "App Lock (PIN)", fontWeight = FontWeight.ExtraBold, color = colors.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isId) "Masukkan PIN 4-6 digit. Kunci layar / sidik jari HP juga bisa dipakai saat membuka." else "Enter a 4-6 digit PIN. Device biometrics also work on unlock.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedInk,
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it.filter(Char::isDigit).take(6) },
                        label = { Text("PIN (4-6 digit)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        colors = memphisTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (viewModel.appLockManager.setPin(pinInput)) {
                        showPinDialog = false
                    } else {
                        Toast.makeText(context, if (isId) "PIN harus 4-6 angka" else "PIN must be 4-6 digits", Toast.LENGTH_SHORT).show()
                    }
                }) { Text(if (isId) "SIMPAN PIN" else "SAVE PIN", fontWeight = FontWeight.ExtraBold, color = colors.ink) }
            },
            dismissButton = {
                Row {
                    if (lockEnabled) {
                        TextButton(onClick = {
                            viewModel.appLockManager.disableLock()
                            showPinDialog = false
                        }) { Text(if (isId) "MATIKAN" else "DISABLE", color = memphisDestructiveInk()) }
                    }
                    TextButton(onClick = { showPinDialog = false }) { Text(if (isId) "BATAL" else "CANCEL", color = colors.mutedInk) }
                }
            },
        )
    }

    if (showTokenDialog) {
        var tokenInput by remember { mutableStateOf(state.githubToken) }
        AlertDialog(
            onDismissRequest = { showTokenDialog = false },
            containerColor = colors.surface,
            title = { Text(if (isId) "GitHub Token Update Private" else "Private Update GitHub Token", fontWeight = FontWeight.ExtraBold, color = colors.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isId) "Fine-grained PAT dengan izin Contents: Read-only pada repo kasaku-releases agar Check Update tetap jalan walau private." else "Fine-grained PAT with Contents: Read-only access to kasaku-releases.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedInk,
                    )
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text("github_pat_...") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = memphisTextFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.saveGithubToken(tokenInput)
                    showTokenDialog = false
                }) { Text(if (isId) "SIMPAN" else "SAVE", fontWeight = FontWeight.ExtraBold, color = colors.ink) }
            },
            dismissButton = {
                TextButton(onClick = { showTokenDialog = false }) { Text(if (isId) "BATAL" else "CANCEL", color = colors.mutedInk) }
            },
        )
    }
}
