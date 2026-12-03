package com.aihub.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

enum class AppScreen { CHAT, LIBRARY, TOOLS, SETTINGS }

@Composable
fun App(vm: HubVM) {
    var screen by remember { mutableStateOf(AppScreen.CHAT) }
    AppTheme(vm.gold) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Box(Modifier.fillMaxSize()) {
                    BackHandler(enabled = screen != AppScreen.CHAT) {
                        screen = AppScreen.CHAT
                    }
                    when (screen) {
                        AppScreen.CHAT -> ChatScreen(vm) { screen = it }
                        AppScreen.LIBRARY -> SubScreen("مكتبتي", { screen = AppScreen.CHAT }) {
                            LibraryScreen(vm)
                        }
                        AppScreen.TOOLS -> SubScreen("الأدوات", { screen = AppScreen.CHAT }) {
                            ToolsScreen(vm) { screen = AppScreen.CHAT }
                        }
                        AppScreen.SETTINGS -> SubScreen("الإعدادات", { screen = AppScreen.CHAT }) {
                            SettingsScreen(vm)
                        }
                    }
                    StatusBanner(vm, Modifier.align(Alignment.BottomCenter))
                    Dialogs(vm)
                }
            }
        }
    }
}
