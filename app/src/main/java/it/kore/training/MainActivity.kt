package it.kore.training

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import it.kore.training.ui.K
import it.kore.training.ui.KoreTheme
import it.kore.training.ui.SplashOverlay
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import it.kore.training.ui.screens.BodyWeightScreen
import it.kore.training.ui.screens.DayEditScreen
import it.kore.training.ui.screens.DayScreen
import it.kore.training.ui.screens.ExerciseDetailScreen
import it.kore.training.ui.screens.MachineScanScreen
import it.kore.training.ui.screens.GuideScreen
import it.kore.training.ui.screens.HomeScreen
import it.kore.training.ui.screens.LibraryScreen
import it.kore.training.ui.screens.MembershipScreen
import it.kore.training.ui.screens.NutritionScreen
import it.kore.training.ui.screens.OneRmScreen
import it.kore.training.ui.screens.OnboardingScreen
import it.kore.training.ui.screens.PlatesScreen
import it.kore.training.ui.screens.ProfileScreen
import it.kore.training.ui.screens.ProgramScreen
import it.kore.training.ui.screens.ProgressScreen
import it.kore.training.ui.screens.RirScreen
import it.kore.training.ui.screens.SessionDetailScreen
import it.kore.training.ui.screens.ToolsScreen
import it.kore.training.ui.screens.WorkoutScreen
import it.kore.training.ui.screens.ActivityRecordScreen
import it.kore.training.ui.screens.MeasuresScreen
import it.kore.training.ui.screens.MeasureEntryScreen
import it.kore.training.ui.screens.SkinfoldScreen
import it.kore.training.ui.screens.BodyEvalScreen
import it.kore.training.ui.screens.ActivitySummaryScreen
import it.kore.training.ui.screens.HealthDashboardScreen
import it.kore.training.ui.screens.HealthDevicesScreen
import it.kore.training.ui.screens.HealthSettingsScreen
import it.kore.training.health.HealthHub
import it.kore.training.ui.screens.CoachScreen
import it.kore.training.ui.screens.CompareScreen
import it.kore.training.ui.screens.DiaryScreen
import it.kore.training.ui.screens.ImportHistoryScreen
import it.kore.training.ui.screens.SuggestionScreen
import it.kore.training.ui.screens.WeeksScreen
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { KoreTheme { KoreApp() } }
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Oggi", Icons.Filled.Home),
    Tab("program", "Programma", Icons.Filled.CalendarMonth),
    Tab("progress", "Progressi", Icons.AutoMirrored.Filled.ShowChart),
    Tab("tools", "Strumenti", Icons.Filled.Handyman),
    Tab("profile", "Profilo", Icons.Filled.Person)
)

@Composable
fun KoreApp(vm: AppViewModel = viewModel()) {
    val data by vm.data.collectAsState()
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val start = remember { if (data.profile.onboarded) "home" else "onboarding" }

    // Salute e attività: i sensori Bluetooth restano collegati solo con KORE visibile (o un allenamento in corso)
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val hub = HealthHub.get(ctx)
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> hub.onForeground()
                Lifecycle.Event.ON_STOP -> hub.onBackground(workoutInProgress = vm.data.value.active != null)
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    var showSplash by rememberSaveable { mutableStateOf(true) }
    Box(Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = K.Bg,
        bottomBar = {
            if (tabs.any { it.route == route }) {
                NavigationBar(containerColor = Color(0xFF150F18), tonalElevation = 0.dp) {
                    tabs.forEach { t ->
                        NavigationBarItem(
                            selected = route == t.route,
                            onClick = { nav.goTab(t.route) },
                            icon = { Icon(t.icon, t.label) },
                            label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.Black,
                                indicatorColor = K.Accent,
                                selectedTextColor = K.Accent,
                                unselectedIconColor = K.Muted,
                                unselectedTextColor = K.Muted
                            )
                        )
                    }
                }
            }
        }
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            NavHost(nav, startDestination = start) {
                composable("onboarding") {
                    OnboardingScreen(vm) {
                        nav.navigate("home") { popUpTo("onboarding") { inclusive = true } }
                    }
                }
                composable("home") { HomeScreen(vm, nav) }
                composable("program") { ProgramScreen(vm, nav) }
                composable("progress") { ProgressScreen(vm, nav) }
                composable("tools") { ToolsScreen(nav) }
                composable("profile") { ProfileScreen(vm, nav) }
                composable("workout") { WorkoutScreen(vm, nav) }
                composable("guide") { GuideScreen(nav) }
                composable("library") { LibraryScreen(nav) }
                composable("scan") { MachineScanScreen(vm, nav) }
                composable("day/{di}") { b -> DayScreen(vm, nav, b.arguments?.getString("di")?.toIntOrNull() ?: 0) }
                composable("dayEdit/{di}") { b -> DayEditScreen(vm, nav, b.arguments?.getString("di")?.toIntOrNull() ?: 0) }
                composable("exercise/{id}") { b -> ExerciseDetailScreen(vm, nav, b.arguments?.getString("id") ?: "") }
                composable("session/{id}") { b -> SessionDetailScreen(vm, nav, b.arguments?.getString("id")?.toLongOrNull() ?: 0L) }
                composable("bodyweight") { BodyWeightScreen(vm, nav) }
                composable("nutrition") { NutritionScreen(vm, nav) }
                composable("onerm") { OneRmScreen(vm, nav) }
                composable("plates") { PlatesScreen(vm, nav) }
                composable("rir") { RirScreen(nav) }
                composable("membership") { MembershipScreen(nav) }
                composable("measures") { MeasuresScreen(vm, nav) }
                composable("measures/new") { MeasureEntryScreen(vm, nav, skinOnly = false) }
                composable("measures/skin") { MeasureEntryScreen(vm, nav, skinOnly = true) }
                composable("skinfolds") { SkinfoldScreen(vm, nav) }
                composable("bodyeval") { BodyEvalScreen(vm, nav) }
                composable("health") { HealthDashboardScreen(nav) }
                composable("health/settings") { HealthSettingsScreen(nav) }
                composable("health/devices") { HealthDevicesScreen(nav) }
                composable("health/activity") { ActivityRecordScreen(nav) }
                composable("coach") { CoachScreen(vm, nav) }
                composable("coach/diary/{day}") { b -> DiaryScreen(vm, nav, b.arguments?.getString("day")?.toLongOrNull()) }
                composable("coach/today") { SuggestionScreen(vm, nav) }
                composable("coach/compare/{id}") { b -> CompareScreen(vm, nav, b.arguments?.getString("id")?.toLongOrNull() ?: 0L) }
                composable("coach/weeks") { WeeksScreen(vm, nav) }
                composable("coach/import") { ImportHistoryScreen(vm, onBack = { nav.popBackStack() }, onImported = {}) }
                composable("health/activity/{id}") { b -> ActivitySummaryScreen(nav, b.arguments?.getString("id")?.toLongOrNull() ?: 0L) }
            }
        }
    }
    if (showSplash) SplashOverlay { showSplash = false }
    }
}


fun NavHostController.goTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
