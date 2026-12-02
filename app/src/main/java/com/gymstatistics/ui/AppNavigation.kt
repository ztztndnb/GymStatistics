package com.gymstatistics.ui

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver

internal enum class Screen { MAIN, PLAN, STATS, HISTORY, SETTINGS, SYNC, FOOD, NUTRITION, BODY, BODY_EDITOR }

internal enum class MainTab(val label: String, val screen: Screen) {
    HOME("首页", Screen.MAIN),
    PLAN("计划", Screen.PLAN),
    STATS("统计", Screen.STATS),
    LIBRARY("动作库", Screen.HISTORY),
}

/** Navigation owns no workout data or selected date. */
internal data class AppNavigationState(
    val screen: Screen = Screen.MAIN,
    val historyAction: String? = null,
) {
    val selectedTab: MainTab
        get() = if (screen == Screen.BODY || screen == Screen.BODY_EDITOR) MainTab.STATS
        else MainTab.entries.firstOrNull { it.screen == screen } ?: MainTab.HOME

    val showBottomNavigation: Boolean
        get() = (screen == Screen.BODY || MainTab.entries.any { it.screen == screen }) &&
            (screen != Screen.HISTORY || historyAction == null)

    fun selectTab(tab: MainTab): AppNavigationState =
        copy(screen = tab.screen, historyAction = null)

    fun open(screen: Screen): AppNavigationState = copy(screen = screen)

    fun selectHistoryAction(name: String?): AppNavigationState =
        copy(screen = Screen.HISTORY, historyAction = name)

    fun back(): AppNavigationState = when {
        screen == Screen.STATS && historyAction != null -> copy(screen = Screen.HISTORY)
        screen == Screen.HISTORY && historyAction != null -> copy(historyAction = null)
        screen == Screen.SYNC -> copy(screen = Screen.SETTINGS)
        screen == Screen.BODY_EDITOR -> copy(screen = Screen.BODY)
        screen == Screen.BODY -> copy(screen = Screen.STATS)
        else -> AppNavigationState()
    }
}

internal fun encodeNavigationState(state: AppNavigationState): List<String?> =
    listOf(state.screen.name, state.historyAction)

internal fun decodeNavigationState(saved: List<Any?>): AppNavigationState {
    val screenName = saved.getOrNull(0) as? String
    val screen = Screen.entries.firstOrNull { it.name == screenName } ?: Screen.MAIN
    val action = saved.getOrNull(1) as? String
    return AppNavigationState(screen = screen, historyAction = action)
}

internal val AppNavigationStateSaver: Saver<AppNavigationState, Any> = listSaver(
    save = { encodeNavigationState(it) },
    restore = { decodeNavigationState(it) },
)
