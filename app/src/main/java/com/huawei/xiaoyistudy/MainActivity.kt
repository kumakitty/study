package com.huawei.xiaoyistudy

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.huawei.xiaoyistudy.ui.navigation.Screen
import com.huawei.xiaoyistudy.ui.screens.*
import com.huawei.xiaoyistudy.ui.theme.XiaoyiStudyTheme
import com.huawei.xiaoyistudy.ui.viewmodel.HistoryViewModel
import com.huawei.xiaoyistudy.ui.viewmodel.UserViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            XiaoyiStudyTheme {
                MainScreen()
            }
        }
    }
}

@Composable
fun MainScreen() {
    val navController = rememberNavController()
    val items = Screen.items
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val userViewModel: UserViewModel = viewModel()
    val historyViewModel: HistoryViewModel = viewModel()

    // Hide tab bar while keyboard is visible to avoid stacked bottom insets.
    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val showBottomBar = items.any { it.route == currentDestination?.route } && !imeVisible

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    items.forEach { screen ->
                        val selected = currentDestination?.hierarchy?.any { it.route == screen.route } == true
                        NavigationBarItem(
                            icon = {
                                Icon(
                                    imageVector = if (selected) screen.selectedIcon else screen.unselectedIcon,
                                    contentDescription = screen.title
                                )
                            },
                            label = { Text(screen.title) },
                            selected = selected,
                            onClick = {
                                navController.navigate(screen.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        )
                    }
                }
            }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = Modifier.padding(if (showBottomBar) innerPadding else PaddingValues(0.dp))
        ) {
            composable(Screen.Home.route) {
                val selectedGrade by userViewModel.selectedGrade.collectAsState()
                HomeScreen(
                    selectedGrade = selectedGrade,
                    onNavigateToCamera = { mode ->
                        navController.navigate("camera/$mode")
                    },
                    onNavigateToMistakeBook = {
                        navController.navigate("mistake_book")
                    },
                    onNavigateToHistory = {
                        navController.navigate("history")
                    },
                    onNavigateToGradeSelection = {
                        navController.navigate("grade_selection")
                    }
                )
            }
            composable(Screen.AITeacher.route) { AITeacherScreen() }
            composable(Screen.QandA.route) { QandAScreen() }
            composable(Screen.Me.route) { 
                MeScreen(
                    userViewModel = userViewModel,
                    onNavigateToGradeSelection = { navController.navigate("grade_selection") }
                ) 
            }

            // Camera Screen
            composable(
                route = "camera/{mode}",
                arguments = listOf(navArgument("mode") { type = NavType.StringType })
            ) { backStackEntry ->
                val mode = backStackEntry.arguments?.getString("mode") ?: "Q&A"
                CameraScreen(
                    mode = mode,
                    onImageCaptured = { path ->
                        // Navigate to manual crop selection before OCR
                        val encodedImageUri = Uri.encode(path)
                        navController.navigate("crop_selection/$mode?imageUri=$encodedImageUri")
                    },
                    onClose = { navController.popBackStack() }
                )
            }

            // Crop Selection Screen (manual region selection)
            composable(
                route = "crop_selection/{mode}?imageUri={imageUri}",
                arguments = listOf(
                    navArgument("mode") { type = NavType.StringType },
                    navArgument("imageUri") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    }
                )
            ) { backStackEntry ->
                val mode = backStackEntry.arguments?.getString("mode") ?: "Q&A"
                val imageUri = backStackEntry.arguments?.getString("imageUri").orEmpty()
                CropSelectionScreen(
                    mode = mode,
                    imageUri = imageUri,
                    onCropConfirmed = { croppedUri ->
                        val encodedUri = Uri.encode(croppedUri)
                        navController.navigate("result/$mode?imageUri=$encodedUri") {
                            // Remove the crop_selection screen from the back-stack so
                            // Back from result goes straight to Home (not back to crop view)
                            popUpTo("crop_selection/$mode?imageUri=$imageUri") { inclusive = true }
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            // Result Screen
            composable(
                route = "result/{mode}?imageUri={imageUri}&historyTitle={historyTitle}&historyResult={historyResult}",
                arguments = listOf(
                    navArgument("mode") { type = NavType.StringType },
                    navArgument("imageUri") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                    navArgument("historyTitle") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    },
                    navArgument("historyResult") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = ""
                    }
                )
            ) { backStackEntry ->
                val mode = backStackEntry.arguments?.getString("mode") ?: "Q&A"
                val imageUri = backStackEntry.arguments?.getString("imageUri").orEmpty()
                val historyTitle = backStackEntry.arguments?.getString("historyTitle").orEmpty()
                val historyResult = backStackEntry.arguments?.getString("historyResult").orEmpty()
                ResultScreen(
                    mode = mode,
                    imageUri = imageUri,
                    historyTitle = historyTitle,
                    historyResult = historyResult,
                    onBack = {
                        navController.popBackStack(Screen.Home.route, false)
                    },
                    onResultAnalyzed = { title, result ->
                        historyViewModel.addHistory(mode, title, result)
                    }
                )
            }

            // Mistake Book Screen
            composable("mistake_book") {
                MistakeBookScreen(
                    onBack = { navController.popBackStack() }
                )
            }

            // History Screen
            composable("history") {
                HistoryScreen(
                    viewModel = historyViewModel,
                    onNavigateToResult = { mode, title, result ->
                        val encodedTitle = Uri.encode(title)
                        val encodedResult = Uri.encode(result)
                        navController.navigate(
                            "result/$mode?historyTitle=$encodedTitle&historyResult=$encodedResult"
                        )
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            // Grade Selection Screen
            composable("grade_selection") {
                GradeSelectionScreen(
                    userViewModel = userViewModel,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
