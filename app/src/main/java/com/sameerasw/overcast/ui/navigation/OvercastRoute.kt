package com.sameerasw.overcast.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

sealed interface OvercastRoute {
    data object Onboarding : OvercastRoute
    data object Weather : OvercastRoute
    data object Settings : OvercastRoute
}

class OvercastNavigationViewModel : ViewModel() {
    val backStack = mutableStateListOf<OvercastRoute>()
    var lastNavWasPop by mutableStateOf(false)
    var isTwoPane = false

    fun ensureInitialized(onboarding: Boolean) {
        if (backStack.isEmpty()) {
            backStack.add(if (onboarding) OvercastRoute.Onboarding else OvercastRoute.Weather)
        }
    }

    fun finishOnboarding() {
        lastNavWasPop = false
        backStack.clear()
        backStack.add(OvercastRoute.Weather)
    }

    fun navigate(route: OvercastRoute) {
        if (route is OvercastRoute.Weather) {
            if (backStack.size > 1) lastNavWasPop = true
            while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
            if (backStack.isEmpty() || backStack.first() !is OvercastRoute.Weather) {
                backStack.clear()
                backStack.add(OvercastRoute.Weather)
            }
            return
        }
        if (isTwoPane) {
            while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
        }
        if (backStack.lastOrNull() != route) {
            lastNavWasPop = false
            backStack.add(route)
        }
    }

    fun pop() {
        if (backStack.size > 1) {
            lastNavWasPop = true
            backStack.removeAt(backStack.lastIndex)
        }
    }
}
