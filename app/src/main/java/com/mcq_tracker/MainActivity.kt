package com.mcq_tracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.navigation.compose.*
import com.mcq_tracker.ui.screens.*
import com.mcq_tracker.ui.tokens.McqTrackerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            McqTrackerTheme {
                val nav = rememberNavController()
                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            val backstack by nav.currentBackStackEntryAsState()
                            val route = backstack?.destination?.route
                            listOf("today" to "Today", "practice" to "Practice", "dashboard" to "Dashboard").forEach { (r, label) ->
                                NavigationBarItem(
                                    selected = route == r,
                                    onClick = { nav.navigate(r) { launchSingleTop = true } },
                                    label = { Text(label) },
                                    icon = {}
                                )
                            }
                        }
                    }
                ) { pad ->
                    NavHost(nav, startDestination = "today", Modifier.padding(pad)) {
                        composable("today") { TodayScreen(onStart = { nav.navigate("practice") }) }
                        composable("practice") { PracticeScreen(onDone = { nav.navigate("dashboard") }) }
                        composable("dashboard") { DashboardScreen() }
                    }
                }
            }
        }
    }
}
