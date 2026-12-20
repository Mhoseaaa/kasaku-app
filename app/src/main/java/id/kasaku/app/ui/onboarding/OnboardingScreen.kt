package id.kasaku.app.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.kasaku.app.data.preferences.AppLanguage
import id.kasaku.app.data.preferences.AppPreferenceStore
import id.kasaku.app.data.preferences.ThemeMode
import id.kasaku.app.data.repository.KasakuRepository
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.Book
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.HppPricePolicy
import id.kasaku.app.domain.model.Partner
import id.kasaku.app.domain.model.Wallet
import id.kasaku.app.ui.components.MemphisButton
import id.kasaku.app.ui.components.MemphisCard
import id.kasaku.app.ui.components.MemphisChip
import id.kasaku.app.ui.components.MemphisIcon
import id.kasaku.app.ui.components.MemphisProgressBar
import id.kasaku.app.ui.components.MemphisSquiggle
import id.kasaku.app.ui.components.MemphisVectorIcon
import id.kasaku.app.ui.components.memphisTextFieldColors
import id.kasaku.app.ui.theme.MemphisTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val appPreferenceStore: AppPreferenceStore,
    private val repository: KasakuRepository,
) : ViewModel() {
    val themeMode = appPreferenceStore.themeMode
    val language = appPreferenceStore.language

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { appPreferenceStore.setThemeMode(mode) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { appPreferenceStore.setLanguage(language) }
    }

    suspend fun completeOnboarding(
        includeBusiness: Boolean,
        personalWalletName: String,
        businessBookName: String,
        businessWalletName: String,
    ) {
        val now = System.currentTimeMillis()
        val today = LocalDate.now(DefaultLedgerCalculator.JAKARTA_ZONE)

        val books = repository.observeBooks().first()
        val wallets = repository.observeWallets().first()

        val personalBook = books.firstOrNull { it.kind == BookKind.PERSONAL }
        if (personalBook != null && personalWalletName.isNotBlank()) {
            val firstPersonalWallet = wallets.firstOrNull { it.bookId == personalBook.id }
            if (firstPersonalWallet != null) {
                repository.upsertWallet(
                    firstPersonalWallet.copy(name = personalWalletName.trim(), updatedAt = now),
                )
            }
        }

        if (includeBusiness && books.none { it.kind == BookKind.BUSINESS }) {
            val bizBookId = UUID.randomUUID().toString()
            repository.upsertBook(
                Book(
                    id = bizBookId,
                    name = businessBookName.trim().ifEmpty { "Usaha" },
                    kind = BookKind.BUSINESS,
                    hppPricePolicy = HppPricePolicy.HIGHEST,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            repository.upsertWallet(
                Wallet(
                    id = UUID.randomUUID().toString(),
                    bookId = bizBookId,
                    name = businessWalletName.trim().ifEmpty { "Kas Usaha" },
                    openingBalance = 0L,
                    openingDate = today,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            repository.upsertPartner(
                Partner(
                    id = UUID.randomUUID().toString(),
                    bookId = bizBookId,
                    name = "Owner",
                    shareBps = 10_000,
                    isSelf = true,
                    openingCapital = 0L,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        }

        appPreferenceStore.setHasCompletedOnboarding(true)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val scope = rememberCoroutineScope()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
    val language by viewModel.language.collectAsStateWithLifecycle(initialValue = AppLanguage.ID)

    var step by remember { mutableIntStateOf(0) }
    var includeBusiness by remember { mutableStateOf(false) }
    var personalWalletName by remember { mutableStateOf(strings.walletDefaultName) }
    var businessBookName by remember { mutableStateOf(strings.bookBusiness) }
    var businessWalletName by remember { mutableStateOf("Kas Usaha") }
    var isSaving by remember { mutableStateOf(false) }

    val textFieldColors = memphisTextFieldColors()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = strings.onboarding.welcomeTitle,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.ink,
            )
            MemphisSquiggle(color = colors.yellow, amplitude = 3.dp, wavelength = 18.dp)
            Text(
                text = strings.onboarding.welcomeSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mutedInk,
            )
        }

        MemphisProgressBar(
            progress = (step + 1) / 3f,
            fillColor = if (includeBusiness) colors.teal else colors.yellow,
            modifier = Modifier.fillMaxWidth(),
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (step) {
                0 -> {
                    MemphisCard(
                        containerColor = colors.surface,
                        contentPadding = PaddingValues(16.dp),
                    ) {
                        Text(
                            text = strings.onboarding.stepLanguageTheme,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.ink,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = strings.settings.languageTitle,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = colors.ink,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MemphisChip(
                                selected = language == AppLanguage.ID,
                                onClick = { viewModel.setLanguage(AppLanguage.ID) },
                                label = "Indonesia",
                                selectedColor = colors.yellow,
                            )
                            MemphisChip(
                                selected = language == AppLanguage.EN,
                                onClick = { viewModel.setLanguage(AppLanguage.EN) },
                                label = "English",
                                selectedColor = colors.yellow,
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = strings.settings.themeTitle,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = colors.ink,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                ThemeMode.SYSTEM to strings.settings.themeSystem,
                                ThemeMode.LIGHT to strings.settings.themeLight,
                                ThemeMode.DARK to strings.settings.themeDark,
                            ).forEach { (mode, label) ->
                                MemphisChip(
                                    selected = themeMode == mode,
                                    onClick = { viewModel.setThemeMode(mode) },
                                    label = label,
                                    selectedColor = colors.teal,
                                )
                            }
                        }
                    }
                }

                1 -> {
                    Text(
                        text = strings.onboarding.stepSetupMode,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = colors.ink,
                    )
                    MemphisCard(
                        containerColor = if (!includeBusiness) colors.yellow else colors.surface,
                        contentColor = if (!includeBusiness) colors.onMemphisAccent else colors.ink,
                        contentPadding = PaddingValues(16.dp),
                        onClick = { includeBusiness = false },
                    ) {
                        Text(
                            text = strings.onboarding.modePersonalOnlyTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = if (!includeBusiness) colors.onMemphisAccent else colors.ink,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = strings.onboarding.modePersonalOnlyDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (!includeBusiness) colors.onMemphisAccent else colors.mutedInk,
                        )
                    }
                    MemphisCard(
                        containerColor = if (includeBusiness) colors.teal else colors.surface,
                        contentColor = if (includeBusiness) colors.onMemphisAccent else colors.ink,
                        contentPadding = PaddingValues(16.dp),
                        onClick = { includeBusiness = true },
                    ) {
                        Text(
                            text = strings.onboarding.modePersonalAndBizTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = if (includeBusiness) colors.onMemphisAccent else colors.ink,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = strings.onboarding.modePersonalAndBizDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (includeBusiness) colors.onMemphisAccent else colors.mutedInk,
                        )
                    }
                    OutlinedTextField(
                        value = personalWalletName,
                        onValueChange = { personalWalletName = it },
                        label = { Text(strings.onboarding.personalWalletNameLabel) },
                        singleLine = true,
                        colors = textFieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (includeBusiness) {
                        OutlinedTextField(
                            value = businessBookName,
                            onValueChange = { businessBookName = it },
                            label = { Text(strings.onboarding.businessBookNameLabel) },
                            singleLine = true,
                            colors = textFieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = businessWalletName,
                            onValueChange = { businessWalletName = it },
                            label = { Text(strings.onboarding.businessWalletNameLabel) },
                            singleLine = true,
                            colors = textFieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                else -> {
                    MemphisCard(
                        containerColor = colors.periwinkle,
                        contentColor = colors.onMemphisAccent,
                        contentPadding = PaddingValues(18.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MemphisVectorIcon(
                                icon = MemphisIcon.Check,
                                tint = colors.onMemphisAccent,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = strings.onboarding.stepReady,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = colors.onMemphisAccent,
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (includeBusiness) strings.onboarding.readySummaryBoth else strings.onboarding.readySummaryPersonal,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.onMemphisAccent,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (step > 0) {
                MemphisButton(
                    onClick = { step -= 1 },
                    enabled = !isSaving,
                    containerColor = colors.surface,
                    contentColor = colors.ink,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(strings.onboarding.btnBack)
                }
            }
            MemphisButton(
                onClick = {
                    if (step < 2) {
                        step += 1
                    } else {
                        isSaving = true
                        scope.launch {
                            viewModel.completeOnboarding(
                                includeBusiness = includeBusiness,
                                personalWalletName = personalWalletName,
                                businessBookName = businessBookName,
                                businessWalletName = businessWalletName,
                            )
                            isSaving = false
                            onFinished()
                        }
                    }
                },
                enabled = !isSaving,
                containerColor = if (step == 2) colors.teal else colors.yellow,
                modifier = Modifier.weight(1f),
            ) {
                Text(if (step < 2) strings.onboarding.btnNext else strings.onboarding.btnFinish)
            }
        }
    }
}
