package id.kasaku.app.ui.navigation

import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import id.kasaku.app.domain.ledger.DefaultLedgerCalculator
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.ui.components.MemphisFloatingNavBar
import id.kasaku.app.ui.components.kasakuNavTabs
import id.kasaku.app.ui.components.memphisFadeThroughEnter
import id.kasaku.app.ui.components.memphisFadeThroughExit
import id.kasaku.app.ui.components.memphisModalBackdropExit
import id.kasaku.app.ui.components.memphisModalBackdropPopEnter
import id.kasaku.app.ui.components.memphisModalSheetEnter
import id.kasaku.app.ui.components.memphisModalSheetExit
import id.kasaku.app.ui.components.memphisSharedAxisXEnter
import id.kasaku.app.ui.components.memphisSharedAxisXExit
import id.kasaku.app.ui.components.memphisSharedAxisYEnter
import id.kasaku.app.ui.components.memphisSharedAxisYExit
import id.kasaku.app.ui.components.rememberReducedMotion
import id.kasaku.app.ui.draft.DraftInboxScreen
import id.kasaku.app.ui.history.HistoryScreen
import id.kasaku.app.ui.history.MonthDetailScreen
import id.kasaku.app.ui.home.HomeScreen
import id.kasaku.app.ui.ingest.ReviewImportScreen
import id.kasaku.app.ui.onboarding.OnboardingScreen
import id.kasaku.app.ui.production.ProductionScreen
import id.kasaku.app.ui.sales.SalesScreen
import id.kasaku.app.ui.settings.SettingsScreen
import id.kasaku.app.ui.theme.MemphisTheme
import id.kasaku.app.ui.tx.TransactionFormScreen
import java.time.YearMonth

object KasakuRoutes {
    const val HOME = "home"
    const val HISTORY = "history"
    const val SALES = "sales"
    const val SETTINGS = "settings"
    const val DRAFTS = "drafts"
    const val REVIEW_IMPORT = "review_import"
    const val PRODUCTION = "production"
    const val ONBOARDING = "onboarding"
    const val TX_FORM = "tx_form?txId={txId}&bookKind={bookKind}&autoScan={autoScan}"
    const val MONTH_DETAIL = "month_detail/{bookId}/{yearMonth}"

    val TOP_LEVEL = setOf(HOME, HISTORY, SALES, SETTINGS)

    fun topLevelIndex(route: String?): Int? = when (route) {
        HOME -> 0
        HISTORY -> 1
        SALES -> 2
        SETTINGS -> 3
        else -> null
    }

    fun txForm(
        txId: String? = null,
        bookKind: BookKind = BookKind.PERSONAL,
        autoScan: Boolean = false,
    ): String {
        val encodedId = Uri.encode(txId.orEmpty())
        return "tx_form?txId=$encodedId&bookKind=${bookKind.name}&autoScan=$autoScan"
    }

    fun monthDetail(bookId: String, yearMonth: YearMonth): String {
        return "month_detail/${Uri.encode(bookId)}/$yearMonth"
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.topLevelEnter(
    reducedMotion: Boolean,
): EnterTransition {
    if (initialState.destination.route?.startsWith("tx_form") == true) {
        return memphisModalBackdropPopEnter(reducedMotion)
    }
    return memphisFadeThroughEnter(reducedMotion)
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.topLevelExit(
    reducedMotion: Boolean,
): ExitTransition {
    if (targetState.destination.route?.startsWith("tx_form") == true) {
        return memphisModalBackdropExit(reducedMotion)
    }
    return memphisFadeThroughExit(reducedMotion)
}

private fun pushForwardEnter(reducedMotion: Boolean): EnterTransition =
    memphisSharedAxisXEnter(forward = true, reducedMotion = reducedMotion)

private fun pushForwardPopExit(reducedMotion: Boolean): ExitTransition =
    memphisSharedAxisXExit(forward = false, reducedMotion = reducedMotion)

private fun modalRiseEnter(reducedMotion: Boolean): EnterTransition =
    memphisModalSheetEnter(reducedMotion)

private fun modalDropExit(reducedMotion: Boolean): ExitTransition =
    memphisModalSheetExit(reducedMotion)

@Composable
fun KasakuNavHost(
    modifier: Modifier = Modifier,
    startDestination: String = KasakuRoutes.HOME,
    openDraftsSignal: Int = 0,
    openAddTxSignal: Int = 0,
    openScanSignal: Int = 0,
    openSettingsSignal: Int = 0,
    availableUpdateVersion: String? = null,
    syncStatus: id.kasaku.app.sync.SheetsSyncStatus = id.kasaku.app.sync.SheetsSyncStatus.Idle(),
    onManualSync: () -> Unit = {},
) {
    val navController = rememberNavController()
    LaunchedEffect(openDraftsSignal) {
        if (openDraftsSignal > 0) {
            navController.navigate(KasakuRoutes.DRAFTS) {
                launchSingleTop = true
            }
        }
    }
    LaunchedEffect(openAddTxSignal) {
        if (openAddTxSignal > 0) {
            navController.navigate(KasakuRoutes.txForm(txId = null, bookKind = BookKind.PERSONAL)) {
                launchSingleTop = true
            }
        }
    }
    LaunchedEffect(openScanSignal) {
        if (openScanSignal > 0) {
            navController.navigate(KasakuRoutes.txForm(txId = null, bookKind = BookKind.PERSONAL, autoScan = true)) {
                launchSingleTop = true
            }
        }
    }
    LaunchedEffect(openSettingsSignal) {
        if (openSettingsSignal > 0) {
            navController.navigate(KasakuRoutes.SETTINGS) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in KasakuRoutes.TOP_LEVEL
    val reducedMotion = rememberReducedMotion()

    var activeBookKind by rememberSaveable { mutableStateOf(BookKind.PERSONAL) }
    var openAddSaleOrderSheet by rememberSaveable { mutableStateOf(false) }

    val colors = MemphisTheme.colors
    val effectiveAccentColor = if (activeBookKind == BookKind.BUSINESS || currentRoute == KasakuRoutes.SALES) {
        colors.teal
    } else {
        colors.yellow
    }

    fun navigateToTopTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.fillMaxSize(),
            enterTransition = { topLevelEnter(reducedMotion) },
            exitTransition = { topLevelExit(reducedMotion) },
            popEnterTransition = { topLevelEnter(reducedMotion) },
            popExitTransition = { topLevelExit(reducedMotion) },
        ) {
            composable(KasakuRoutes.HOME) {
                HomeScreen(
                    onOpenDrafts = { navController.navigate(KasakuRoutes.DRAFTS) },
                    onEditTx = { txId ->
                        navController.navigate(KasakuRoutes.txForm(txId = txId, bookKind = activeBookKind))
                    },
                    activeBookKind = activeBookKind,
                    onOpenSales = { navigateToTopTab(KasakuRoutes.SALES) },
                    onOpenSettings = { navigateToTopTab(KasakuRoutes.SETTINGS) },
                    onAddTransaction = { kind ->
                        activeBookKind = kind
                        navController.navigate(KasakuRoutes.txForm(txId = null, bookKind = kind))
                    },
                    onAddSaleOrder = {
                        openAddSaleOrderSheet = true
                        navigateToTopTab(KasakuRoutes.SALES)
                    },
                    onBookKindChanged = { kind -> activeBookKind = kind },
                    availableUpdateVersion = availableUpdateVersion,
                    syncStatus = syncStatus,
                    onManualSync = onManualSync,
                )
            }

            composable(KasakuRoutes.HISTORY) {
                HistoryScreen(
                    onOpenMonthDetail = { bookId, yearMonth ->
                        navController.navigate(KasakuRoutes.monthDetail(bookId, yearMonth))
                    },
                    onOpenSettings = { navigateToTopTab(KasakuRoutes.SETTINGS) },
                    activeBookKind = activeBookKind,
                    onBookKindChanged = { kind -> activeBookKind = kind },
                )
            }

            composable(KasakuRoutes.SALES) {
                SalesScreen(
                    onOpenSettings = { navigateToTopTab(KasakuRoutes.SETTINGS) },
                    onOpenProduction = { navController.navigate(KasakuRoutes.PRODUCTION) },
                    openAddSheetInitially = openAddSaleOrderSheet,
                    onConsumedInitialAdd = { openAddSaleOrderSheet = false },
                )
            }

            composable(KasakuRoutes.SETTINGS) {
                SettingsScreen(
                    onOpenOnboarding = { navController.navigate(KasakuRoutes.ONBOARDING) },
                )
            }

            composable(
                route = KasakuRoutes.PRODUCTION,
                enterTransition = { pushForwardEnter(reducedMotion) },
                exitTransition = { fadeOut(tween(160)) },
                popEnterTransition = { fadeIn(tween(180)) },
                popExitTransition = { pushForwardPopExit(reducedMotion) },
            ) {
                ProductionScreen(
                    onBack = { navController.popBackStack() },
                    onOpenSettings = { navigateToTopTab(KasakuRoutes.SETTINGS) },
                )
            }

            composable(
                route = KasakuRoutes.ONBOARDING,
                enterTransition = { modalRiseEnter(reducedMotion) },
                exitTransition = { fadeOut(tween(160)) },
                popEnterTransition = { fadeIn(tween(180)) },
                popExitTransition = { modalDropExit(reducedMotion) },
            ) {
                OnboardingScreen(
                    onFinished = {
                        navController.navigate(KasakuRoutes.HOME) {
                            popUpTo(KasakuRoutes.ONBOARDING) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(
                route = KasakuRoutes.DRAFTS,
                enterTransition = { pushForwardEnter(reducedMotion) },
                exitTransition = { fadeOut(tween(160)) },
                popEnterTransition = { fadeIn(tween(180)) },
                popExitTransition = { pushForwardPopExit(reducedMotion) },
            ) {
                DraftInboxScreen(
                    onBack = { navController.popBackStack() },
                    onEditTx = { txId ->
                        navController.navigate(KasakuRoutes.txForm(txId = txId, bookKind = activeBookKind))
                    },
                    onAddManual = {
                        navController.navigate(KasakuRoutes.txForm(txId = null, bookKind = activeBookKind))
                    },
                    onOpenReviewImport = {
                        navController.navigate(KasakuRoutes.REVIEW_IMPORT)
                    },
                )
            }

            composable(
                route = KasakuRoutes.REVIEW_IMPORT,
                enterTransition = { pushForwardEnter(reducedMotion) },
                exitTransition = { fadeOut(tween(160)) },
                popEnterTransition = { fadeIn(tween(180)) },
                popExitTransition = { pushForwardPopExit(reducedMotion) },
            ) {
                ReviewImportScreen(
                    onBack = { navController.popBackStack() },
                    onSaved = {
                        navController.popBackStack()
                    },
                )
            }

            composable(
                route = KasakuRoutes.TX_FORM,
                enterTransition = { modalRiseEnter(reducedMotion) },
                exitTransition = { fadeOut(tween(160)) },
                popEnterTransition = { fadeIn(tween(180)) },
                popExitTransition = { modalDropExit(reducedMotion) },
                arguments = listOf(
                    navArgument("txId") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument("bookKind") {
                        type = NavType.StringType
                        defaultValue = BookKind.PERSONAL.name
                    },
                    navArgument("autoScan") {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                ),
            ) { entry ->
                val rawTxId = entry.arguments?.getString("txId").orEmpty()
                val txId = rawTxId.takeIf { it.isNotBlank() }
                val rawBookKind = entry.arguments?.getString("bookKind").orEmpty()
                val bookKind = runCatching { BookKind.valueOf(rawBookKind) }
                    .getOrDefault(BookKind.PERSONAL)
                val autoScan = entry.arguments?.getBoolean("autoScan") ?: false

                TransactionFormScreen(
                    txId = txId,
                    initialBookKind = bookKind,
                    autoScan = autoScan,
                    onDone = { navController.popBackStack() },
                    onOpenReviewImport = {
                        navController.popBackStack()
                        navController.navigate(KasakuRoutes.REVIEW_IMPORT)
                    },
                )
            }

            composable(
                route = KasakuRoutes.MONTH_DETAIL,
                enterTransition = { pushForwardEnter(reducedMotion) },
                exitTransition = { fadeOut(tween(160)) },
                popEnterTransition = { fadeIn(tween(180)) },
                popExitTransition = { pushForwardPopExit(reducedMotion) },
                arguments = listOf(
                    navArgument("bookId") { type = NavType.StringType },
                    navArgument("yearMonth") { type = NavType.StringType },
                ),
            ) { entry ->
                val bookId = entry.arguments?.getString("bookId").orEmpty()
                val ymRaw = entry.arguments?.getString("yearMonth").orEmpty()
                val yearMonth = remember(ymRaw) {
                    runCatching { YearMonth.parse(ymRaw) }
                        .getOrDefault(YearMonth.now(DefaultLedgerCalculator.JAKARTA_ZONE))
                }

                MonthDetailScreen(
                    bookId = bookId,
                    yearMonth = yearMonth,
                    onBack = { navController.popBackStack() },
                    onEditTx = { txId ->
                        navController.navigate(KasakuRoutes.txForm(txId = txId, bookKind = activeBookKind))
                    },
                )
            }
        }

        AnimatedVisibility(
            visible = showBottomBar,
            enter = if (reducedMotion) {
                fadeIn(tween(90))
            } else {
                slideInVertically(
                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                    initialOffsetY = { it },
                ) + fadeIn(tween(200))
            },
            exit = if (reducedMotion) {
                fadeOut(tween(90))
            } else {
                slideOutVertically(
                    animationSpec = tween(160, easing = FastOutSlowInEasing),
                    targetOffsetY = { it },
                ) + fadeOut(tween(160))
            },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            val strings = MemphisTheme.strings
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.28f to colors.background.copy(alpha = 0.90f),
                            0.55f to colors.background,
                            1f to colors.background,
                        ),
                    )
                    .padding(top = 18.dp),
            ) {
                MemphisFloatingNavBar(
                    tabs = kasakuNavTabs(strings),
                    selectedRoute = currentRoute ?: KasakuRoutes.HOME,
                    accentColor = effectiveAccentColor,
                    onSelectTab = { route -> navigateToTopTab(route) },
                    onAddClick = {
                        val targetKind = if (currentRoute == KasakuRoutes.SALES) {
                            BookKind.BUSINESS
                        } else {
                            activeBookKind
                        }
                        navController.navigate(KasakuRoutes.txForm(txId = null, bookKind = targetKind))
                    },
                    addButtonContentDescription = strings.navAddTxContentDescription,
                )
            }
        }
    }
}
