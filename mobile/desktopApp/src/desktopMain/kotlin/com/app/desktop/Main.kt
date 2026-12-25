package com.app.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.app.App
import com.app.di.initKoin

fun main() = application {
    initKoin()
    Window(onCloseRequest = ::exitApplication, title = "Interior AI") {
        App()
    }
}