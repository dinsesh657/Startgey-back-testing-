package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ai.configureAppCheck
import com.example.engine.strategy.StrategyRegistry
import com.example.ui.screens.AiStrategyAnalystScreen
import com.example.ui.screens.AssetComparisonScreen
import com.example.ui.screens.BacktestReportsScreen
import com.example.ui.screens.BatchBacktestingScreen
import com.example.ui.screens.HistoricalDataManagerScreen
import com.example.ui.screens.MainDashboardScreen
import com.example.ui.screens.MarketConditionAnalyzerScreen
import com.example.ui.screens.OptimizationLabScreen
import com.example.ui.screens.SessionAnalysisScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StrategyDetailsScreen
import com.example.ui.screens.StrategyLibraryScreen
import com.example.ui.screens.StrategyRankingsScreen
import com.example.ui.screens.StrategyRulesEditorScreen
import com.example.ui.screens.TimeframeAnalyzerScreen
import com.example.ui.theme.DqrTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.QuantCyan
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.viewmodel.DqrViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            DqrTheme {
                DqrAppShell()
            }
        }
    }
}

private object DqrRoutes {
    const val DASHBOARD = "dashboard"
    const val LIBRARY = "library"
    const val STRATEGY_DETAILS = "strategy/{strategyId}"
    const val RULES_EDITOR = "rules/{strategyId}"
    const val DATA_MANAGER = "data"
    const val BATCH_BACKTEST = "batch"
    const val MARKET_CONDITIONS = "conditions"
    const val TIMEFRAMES = "timeframes"
    const val ASSETS = "assets"
    const val SESSIONS = "sessions"
    const val RANKINGS = "rankings"
    const val OPTIMIZATION = "optimization"
    const val AI_ANALYST = "analyst"
    const val REPORTS = "reports"
    const val SETTINGS = "settings"

    fun strategyDetails(id: String) = "strategy/$id"
    fun rulesEditor(id: String) = "rules/$id"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DqrAppShell(viewModel: DqrViewModel = viewModel()) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: DqrRoutes.DASHBOARD

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val datasets by viewModel.datasets.collectAsStateWithLifecycle()
    val selectedDatasetId by viewModel.selectedDatasetId.collectAsStateWithLifecycle()
    val selectedStrategyId by viewModel.selectedStrategyId.collectAsStateWithLifecycle()
    val previewCandles by viewModel.previewCandles.collectAsStateWithLifecycle()
    val editedRules by viewModel.editedRules.collectAsStateWithLifecycle()
    val runs by viewModel.backtestRuns.collectAsStateWithLifecycle()
    val activeJob by viewModel.activeJob.collectAsStateWithLifecycle()
    val batchSelectedIds by viewModel.batchSelectedStrategyIds.collectAsStateWithLifecycle()
    val batchMode by viewModel.batchMode.collectAsStateWithLifecycle()
    val selectedRankingCategory by viewModel.selectedRankingCategory.collectAsStateWithLifecycle()
    val rankedEntries by viewModel.rankedStrategies.collectAsStateWithLifecycle()
    val optimizationReport by viewModel.optimizationReport.collectAsStateWithLifecycle()
    val isOptimizing by viewModel.isOptimizing.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val savedAiReports by viewModel.savedAiReports.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    val topDestinations = listOf(
        Triple(DqrRoutes.DASHBOARD, "Dashboard", Icons.Default.Dashboard),
        Triple(DqrRoutes.LIBRARY, "Strategies", Icons.Default.GridView),
        Triple(DqrRoutes.BATCH_BACKTEST, "Batch Lab", Icons.Default.CompareArrows),
        Triple(DqrRoutes.MARKET_CONDITIONS, "Regimes", Icons.Default.Analytics),
        Triple(DqrRoutes.AI_ANALYST, "AI Analyst", Icons.Default.AutoAwesome)
    )
    val isTopLevel = topDestinations.any { it.first == currentRoute }

    val screenTitle = when {
        currentRoute == DqrRoutes.DASHBOARD -> "DQR Strategy Intelligence"
        currentRoute == DqrRoutes.LIBRARY -> "Strategy Library"
        currentRoute.startsWith("strategy/") -> "Strategy Details"
        currentRoute.startsWith("rules/") -> "Strategy Rules Editor"
        currentRoute == DqrRoutes.DATA_MANAGER -> "Historical Data Manager"
        currentRoute == DqrRoutes.BATCH_BACKTEST -> "Batch & Comparison"
        currentRoute == DqrRoutes.MARKET_CONDITIONS -> "Market Condition Analyzer"
        currentRoute == DqrRoutes.TIMEFRAMES -> "Timeframe Analyzer"
        currentRoute == DqrRoutes.ASSETS -> "Asset Comparison"
        currentRoute == DqrRoutes.SESSIONS -> "Session Analysis"
        currentRoute == DqrRoutes.RANKINGS -> "Strategy Rankings"
        currentRoute == DqrRoutes.OPTIMIZATION -> "Optimization Lab"
        currentRoute == DqrRoutes.AI_ANALYST -> "AI Strategy Analyst"
        currentRoute == DqrRoutes.REPORTS -> "Backtest Reports"
        currentRoute == DqrRoutes.SETTINGS -> "Settings"
        else -> "DQR Strategy"
    }

    fun navigateTop(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = { Text(screenTitle, style = MaterialTheme.typography.titleMedium, color = TextPrimary) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceDark),
                    navigationIcon = {
                        if (!isTopLevel) {
                            IconButton(
                                onClick = { navController.popBackStack() },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("nav_back_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { navController.navigate(DqrRoutes.SETTINGS) },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("top_settings_button")
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings", tint = QuantCyan)
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = SurfaceDark) {
                        topDestinations.forEach { (route, label, icon) ->
                            NavigationBarItem(
                                selected = currentRoute == route,
                                onClick = { navigateTop(route) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = QuantCyan,
                                    selectedTextColor = QuantCyan,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = SurfaceDark) {
                        topDestinations.forEach { (route, label, icon) ->
                            NavigationRailItem(
                                selected = currentRoute == route,
                                onClick = { navigateTop(route) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = DqrRoutes.DASHBOARD,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(DqrRoutes.DASHBOARD) {
                        MainDashboardScreen(
                            strategiesCount = viewModel.allStrategies.size,
                            datasets = datasets,
                            selectedDatasetId = selectedDatasetId,
                            runs = runs,
                            activeJob = activeJob,
                            onSelectDataset = viewModel::selectDataset,
                            onRunAllStrategies = viewModel::runAllStrategies,
                            onPauseJob = viewModel::pauseActiveJob,
                            onResumeJob = viewModel::resumeSavedJob,
                            onCancelJob = viewModel::cancelActiveJob,
                            onNavigateRoute = { route -> navController.navigate(route) },
                            onOpenStrategyDetail = { sid ->
                                viewModel.selectStrategy(sid)
                                navController.navigate(DqrRoutes.strategyDetails(sid))
                            }
                        )
                    }
                    composable(DqrRoutes.LIBRARY) {
                        StrategyLibraryScreen(
                            strategies = viewModel.allStrategies,
                            activeDataset = datasets.firstOrNull { it.id == selectedDatasetId },
                            runs = runs,
                            onOpenStrategy = { sid ->
                                viewModel.selectStrategy(sid)
                                navController.navigate(DqrRoutes.strategyDetails(sid))
                            },
                            onEditRule = { sid ->
                                viewModel.selectStrategy(sid)
                                navController.navigate(DqrRoutes.rulesEditor(sid))
                            },
                            onQuickRun = { sid -> viewModel.runSingleBacktest(sid) }
                        )
                    }
                    composable(
                        route = DqrRoutes.STRATEGY_DETAILS,
                        arguments = listOf(navArgument("strategyId") { type = NavType.StringType })
                    ) { entry ->
                        val sid = entry.arguments?.getString("strategyId") ?: selectedStrategyId
                        val strat = StrategyRegistry.getById(sid) ?: viewModel.allStrategies.first()
                        val rule = editedRules[strat.id] ?: strat.toDefaultEditableRule()
                        val latestRun = runs.firstOrNull { it.strategyId == strat.id }
                        StrategyDetailsScreen(
                            strategy = strat,
                            rule = rule,
                            latestRun = latestRun,
                            onRunBacktest = { viewModel.runSingleBacktest(strat.id) },
                            onRunMultiTimeframe = { viewModel.runMultiTimeframeDiscovery(strat.id) },
                            onEditRules = { navController.navigate(DqrRoutes.rulesEditor(strat.id)) },
                            onOptimize = {
                                viewModel.selectStrategy(strat.id)
                                navController.navigate(DqrRoutes.OPTIMIZATION)
                            },
                            onAnalyzeWithAi = {
                                navController.navigate(DqrRoutes.AI_ANALYST)
                            }
                        )
                    }
                    composable(
                        route = DqrRoutes.RULES_EDITOR,
                        arguments = listOf(navArgument("strategyId") { type = NavType.StringType })
                    ) { entry ->
                        val sid = entry.arguments?.getString("strategyId") ?: selectedStrategyId
                        val strat = StrategyRegistry.getById(sid) ?: viewModel.allStrategies.first()
                        val rule = editedRules[strat.id] ?: strat.toDefaultEditableRule()
                        StrategyRulesEditorScreen(
                            strategy = strat,
                            initialRule = rule,
                            onSave = { updated ->
                                viewModel.saveStrategyRule(updated)
                                navController.popBackStack()
                            },
                            onReset = {
                                viewModel.resetStrategyRule(strat.id)
                            }
                        )
                    }
                    composable(DqrRoutes.DATA_MANAGER) {
                        HistoricalDataManagerScreen(
                            datasets = datasets,
                            selectedDatasetId = selectedDatasetId,
                            previewCandles = previewCandles,
                            onSelectDataset = viewModel::selectDataset,
                            onImportCsv = viewModel::importCsv,
                            onDeleteDataset = viewModel::deleteDataset
                        )
                    }
                    composable(DqrRoutes.BATCH_BACKTEST) {
                        BatchBacktestingScreen(
                            strategies = viewModel.allStrategies,
                            selectedStrategyIds = batchSelectedIds,
                            datasets = datasets,
                            selectedDatasetId = selectedDatasetId,
                            mode = batchMode,
                            activeJob = activeJob,
                            runs = runs,
                            onSetMode = viewModel::setBatchMode,
                            onSelectDataset = viewModel::selectDataset,
                            onToggleStrategy = viewModel::toggleBatchStrategy,
                            onSelectPreset = viewModel::selectBatchPreset,
                            onRunBatch = { viewModel.runBatchBacktest() },
                            onPauseJob = viewModel::pauseActiveJob,
                            onResumeJob = viewModel::resumeSavedJob,
                            onCancelJob = viewModel::cancelActiveJob,
                            onExportCsv = { list ->
                                val csv = viewModel.exportResultsCsv(list)
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/csv"
                                    putExtra(Intent.EXTRA_SUBJECT, "DQR Batch Comparison CSV")
                                    putExtra(Intent.EXTRA_TEXT, csv)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Export Comparison CSV"))
                            }
                        )
                    }
                    composable(DqrRoutes.MARKET_CONDITIONS) {
                        MarketConditionAnalyzerScreen(
                            runs = runs,
                            settings = settings,
                            onRunBatchOnCurrent = { viewModel.runBatchBacktest() }
                        )
                    }
                    composable(DqrRoutes.TIMEFRAMES) {
                        TimeframeAnalyzerScreen(
                            strategies = viewModel.allStrategies,
                            selectedStrategyId = selectedStrategyId,
                            runs = runs,
                            onSelectStrategy = viewModel::selectStrategy,
                            onScanAllTimeframesAndAssets = viewModel::runMultiTimeframeDiscovery
                        )
                    }
                    composable(DqrRoutes.ASSETS) {
                        AssetComparisonScreen(
                            strategies = viewModel.allStrategies,
                            selectedStrategyId = selectedStrategyId,
                            runs = runs,
                            onSelectStrategy = viewModel::selectStrategy,
                            onScanAllAssets = viewModel::runMultiTimeframeDiscovery
                        )
                    }
                    composable(DqrRoutes.SESSIONS) {
                        SessionAnalysisScreen(runs = runs)
                    }
                    composable(DqrRoutes.RANKINGS) {
                        StrategyRankingsScreen(
                            selectedCategory = selectedRankingCategory,
                            rankedEntries = rankedEntries,
                            onSelectCategory = viewModel::setRankingCategory,
                            onOpenStrategy = { sid ->
                                viewModel.selectStrategy(sid)
                                navController.navigate(DqrRoutes.strategyDetails(sid))
                            }
                        )
                    }
                    composable(DqrRoutes.OPTIMIZATION) {
                        OptimizationLabScreen(
                            strategies = viewModel.allStrategies,
                            selectedStrategyId = selectedStrategyId,
                            isOptimizing = isOptimizing,
                            report = optimizationReport,
                            onSelectStrategy = viewModel::selectStrategy,
                            onRunOptimization = { sid -> viewModel.runOptimization(sid) }
                        )
                    }
                    composable(DqrRoutes.AI_ANALYST) {
                        AiStrategyAnalystScreen(
                            runs = runs,
                            aiState = aiState,
                            savedReports = savedAiReports,
                            defaultHindi = settings.defaultHindiReport,
                            onGenerateReport = viewModel::generateAiReport
                        )
                    }
                    composable(DqrRoutes.REPORTS) {
                        BacktestReportsScreen(
                            runs = runs,
                            onExportCsvText = viewModel::exportResultsCsv,
                            onDeleteRun = viewModel::deleteBacktestRun,
                            onClearAll = viewModel::clearAllBacktestRuns,
                            onOpenStrategy = { sid ->
                                viewModel.selectStrategy(sid)
                                navController.navigate(DqrRoutes.strategyDetails(sid))
                            }
                        )
                    }
                    composable(DqrRoutes.SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            onSaveSettings = viewModel::updateSettings
                        )
                    }
                }
            }
        }
    }
}
