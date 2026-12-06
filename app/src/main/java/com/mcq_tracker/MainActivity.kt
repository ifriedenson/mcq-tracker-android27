package com.mcq_tracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.mcq_tracker.data.AppContainer
import com.mcq_tracker.domain.SessionMode
import com.mcq_tracker.ui.SessionViewModel
import com.mcq_tracker.ui.TrackerViewModel
import com.mcq_tracker.ui.screens.DashboardScreen
import com.mcq_tracker.ui.screens.ImportScreen
import com.mcq_tracker.ui.screens.PracticeScreen
import com.mcq_tracker.ui.screens.TodayScreen
import com.mcq_tracker.ui.tokens.McqTrackerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = AppContainer.repository(applicationContext)
        setContent {
            McqTrackerTheme {
                val trackerFactory = viewModelFactory {
                    initializer { TrackerViewModel(applicationContext, repo) }
                }
                val sessionFactory = viewModelFactory {
                    initializer { SessionViewModel(repo) }
                }
                val tracker: TrackerViewModel = viewModel(factory = trackerFactory)
                val session: SessionViewModel = viewModel(factory = sessionFactory)
                val trackerState by tracker.state.collectAsState()
                val imports by tracker.imports.collectAsState()
                val sessionState by session.state.collectAsState()

                val nav = rememberNavController()
                val startSession: (SessionMode, Int, Int?, String?) -> Unit = { mode, limit, minutes, skill ->
                    session.start(mode, limit, minutes, skill)
                    nav.navigate("practice") { launchSingleTop = true }
                }

                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            val backstack by nav.currentBackStackEntryAsState()
                            val route = backstack?.destination?.route
                            val items = listOf(
                                Triple("today", "Today", Icons.Outlined.Today),
                                Triple("practice", "Practice", Icons.Outlined.School),
                                Triple("dashboard", "Stats", Icons.Outlined.BarChart)
                            )
                            items.forEach { (target, label, icon) ->
                                NavigationBarItem(
                                    selected = route == target,
                                    onClick = { nav.navigate(target) { launchSingleTop = true } },
                                    label = { Text(label) },
                                    icon = { Icon(icon, contentDescription = label) }
                                )
                            }
                        }
                    }
                ) { pad ->
                    NavHost(nav, startDestination = "today", modifier = Modifier.padding(pad)) {
                        composable("today") {
                            TodayScreen(
                                state = trackerState,
                                onStart = startSession,
                                onImport = { nav.navigate("import") { launchSingleTop = true } }
                            )
                        }
                        composable("practice") {
                            PracticeScreen(
                                state = sessionState,
                                onStart = startSession,
                                onSubmit = session::submit,
                                onSelfGrade = session::selfGrade,
                                onNext = session::next,
                                onFlag = session::toggleFlag,
                                onPause = session::togglePause,
                                onExit = session::exit,
                                onImport = { nav.navigate("import") { launchSingleTop = true } }
                            )
                        }
                        composable("dashboard") {
                            DashboardScreen(
                                state = trackerState,
                                onPracticeWeak = { skill ->
                                    startSession(SessionMode.WEAK, 10, null, skill)
                                }
                            )
                        }
                        composable("import") {
                            ImportScreen(
                                imports = imports,
                                questionCount = trackerState.overall.total,
                                onTree = tracker::importTree,
                                onDocuments = tracker::importDocuments,
                                onSamples = tracker::importSamples,
                                onText = tracker::importText
                            )
                        }
                    }
                }
            }
        }
    }
}
