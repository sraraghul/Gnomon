package com.example.gnomon

import androidx.compose.ui.window.ComposeUIViewController
import com.example.gnomon.platform.PlatformActionBridge
import com.example.gnomon.ui.GnomonApp

fun MainViewController() = ComposeUIViewController {
    GnomonApp(PlatformActionBridge())
}