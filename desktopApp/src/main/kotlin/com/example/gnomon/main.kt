package com.example.gnomon

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.example.gnomon.platform.PlatformActionBridge
import com.example.gnomon.ui.GnomonApp

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "Gnomon — Local KMP Agent") {
        GnomonApp(PlatformActionBridge())
    }
}