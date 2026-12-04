package com.ridemitra.app.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.ridemitra.app.data.remote.NetworkModule
import com.ridemitra.app.ui.screens.admin.AdminMainScreen
import com.ridemitra.app.ui.screens.auth.AuthScreen
import com.ridemitra.app.ui.screens.auth.RoleSelectionScreen
import com.ridemitra.app.ui.screens.driver.DriverMainScreen
import com.ridemitra.app.ui.screens.onboarding.OnboardingScreen
import com.ridemitra.app.ui.screens.passenger.PassengerMainScreen
import com.ridemitra.app.ui.screens.splash.SplashScreen

@Composable
fun RideMitraNavGraph(
    navController: NavHostController,
    modifier: Modifier = Modifier
) {
    val session by NetworkModule.sessionManager.sessionFlow.collectAsState()

    LaunchedEffect(Unit) {
        NetworkModule.sessionManager.sessionExpiredEvents.collect {
            navController.navigate(Screen.RoleSelection.route) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = Screen.Splash.route,
        modifier = modifier,
        enterTransition = {
            fadeIn(animationSpec = tween(350)) + slideIntoContainer(
                AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(350)
            )
        },
        exitTransition = {
            fadeOut(animationSpec = tween(350)) + slideOutOfContainer(
                AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(350)
            )
        },
        popEnterTransition = {
            fadeIn(animationSpec = tween(350)) + slideIntoContainer(
                AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = tween(350)
            )
        },
        popExitTransition = {
            fadeOut(animationSpec = tween(350)) + slideOutOfContainer(
                AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = tween(350)
            )
        }
    ) {
        // 1. Splash Screen
        composable(Screen.Splash.route) {
            SplashScreen(
                onNavigateNext = {
                    val existing = NetworkModule.sessionManager.currentSession()
                    val destination = when {
                        existing?.isPassenger == true -> Screen.PassengerMain.route
                        existing?.isDriver == true -> Screen.DriverMain.route
                        existing?.isAdmin == true -> Screen.AdminMain.route
                        else -> Screen.Onboarding.route
                    }
                    navController.navigate(destination) {
                        popUpTo(Screen.Splash.route) { inclusive = true }
                    }
                }
            )
        }

        // 2. Onboarding Screen
        composable(Screen.Onboarding.route) {
            OnboardingScreen(
                onFinishOnboarding = {
                    navController.navigate(Screen.RoleSelection.route) {
                        popUpTo(Screen.Onboarding.route) { inclusive = true }
                    }
                }
            )
        }

        // 3. Role Selection Gateway
        composable(Screen.RoleSelection.route) {
            RoleSelectionScreen(
                onSelectPassenger = {
                    if (session?.isPassenger == true) {
                        navController.navigate(Screen.PassengerMain.route)
                    } else {
                        navController.navigate(Screen.Auth.createRoute("PASSENGER"))
                    }
                },
                onSelectDriver = {
                    if (session?.isDriver == true) {
                        navController.navigate(Screen.DriverMain.route)
                    } else {
                        navController.navigate(Screen.Auth.createRoute("DRIVER"))
                    }
                },
                onSelectAdmin = {
                    navController.navigate(Screen.AdminMain.route)
                }
            )
        }

        // 3b. Passenger & Driver Authentication
        composable(
            route = Screen.Auth.route,
            arguments = listOf(navArgument("role") { type = NavType.StringType })
        ) { backStackEntry ->
            val role = backStackEntry.arguments?.getString("role") ?: "PASSENGER"
            AuthScreen(
                targetRole = role,
                onAuthenticated = {
                    val dest = if (role.equals("DRIVER", ignoreCase = true)) {
                        Screen.DriverMain.route
                    } else {
                        Screen.PassengerMain.route
                    }
                    navController.navigate(dest) {
                        popUpTo(Screen.Auth.route) { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        // 4. Passenger Experience (Role-protected)
        composable(Screen.PassengerMain.route) {
            LaunchedEffect(session) {
                if (session?.isPassenger != true) {
                    navController.navigate(Screen.Auth.createRoute("PASSENGER")) {
                        popUpTo(Screen.PassengerMain.route) { inclusive = true }
                    }
                }
            }
            if (session?.isPassenger == true) {
                PassengerMainScreen(
                    onNavigateBackToRole = {
                        navController.navigate(Screen.RoleSelection.route) {
                            popUpTo(Screen.PassengerMain.route) { inclusive = true }
                        }
                    }
                )
            }
        }

        // 5. Driver Experience (Role-protected)
        composable(Screen.DriverMain.route) {
            LaunchedEffect(session) {
                if (session?.isDriver != true) {
                    navController.navigate(Screen.Auth.createRoute("DRIVER")) {
                        popUpTo(Screen.DriverMain.route) { inclusive = true }
                    }
                }
            }
            if (session?.isDriver == true) {
                DriverMainScreen(
                    onNavigateBackToRole = {
                        navController.navigate(Screen.RoleSelection.route) {
                            popUpTo(Screen.DriverMain.route) { inclusive = true }
                        }
                    }
                )
            }
        }

        // 6. Admin Portal - Phase 4 Complete Dashboard (AdminLoginScreen gates internally)
        composable(Screen.AdminMain.route) {
            AdminMainScreen(
                onNavigateBackToRole = {
                    navController.navigate(Screen.RoleSelection.route) {
                        popUpTo(Screen.AdminMain.route) { inclusive = true }
                    }
                }
            )
        }
    }
}
