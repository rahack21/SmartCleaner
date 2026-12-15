package com.smartcleaner.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.smartcleaner.app.ui.screens.BoostScreen
import com.smartcleaner.app.ui.screens.DuplicatesScreen
import com.smartcleaner.app.ui.screens.HomeScreen
import com.smartcleaner.app.ui.screens.JunkScreen
import com.smartcleaner.app.ui.screens.LargeFilesScreen
import com.smartcleaner.app.ui.screens.PermissionScreen
import com.smartcleaner.app.ui.screens.SettingsScreen
import com.smartcleaner.app.ui.theme.SmartCleanerTheme

object Routes {
    const val HOME = "home"
    const val JUNK = "junk"
    const val DUPLICATES = "duplicates"
    const val LARGE = "large"
    const val BOOST = "boost"
    const val SETTINGS = "settings"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SmartCleanerTheme {
                val vm: CleanerViewModel = viewModel()
                val state by vm.state.collectAsStateWithLifecycle()
                val context = LocalContext.current

                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }

                LaunchedEffect(state.message) {
                    state.message?.let {
                        Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
                        vm.consumeMessage()
                    }
                }

                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (!state.hasPermission) {
                        PermissionScreen(onResult = vm::refresh)
                    } else {
                        AppNavHost(vm, state)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppNavHost(vm: CleanerViewModel, state: UiState) {
    val nav = rememberNavController()
    val back: () -> Unit = { nav.popBackStack() }
    NavHost(
        navController = nav,
        startDestination = Routes.HOME,
        enterTransition = { slideInHorizontally { it / 5 } + fadeIn() },
        exitTransition = { fadeOut() },
        popEnterTransition = { fadeIn() },
        popExitTransition = { slideOutHorizontally { it / 5 } + fadeOut() },
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                state = state,
                onScan = vm::startScan,
                onCancel = vm::cancelScan,
                onNavigate = { nav.navigate(it) },
            )
        }
        composable(Routes.JUNK) { JunkScreen(state, vm, back) }
        composable(Routes.DUPLICATES) { DuplicatesScreen(state, vm, back) }
        composable(Routes.LARGE) { LargeFilesScreen(state, vm, back) }
        composable(Routes.BOOST) { BoostScreen(state, vm, back) }
        composable(Routes.SETTINGS) { SettingsScreen(state, vm, back) }
    }
}
