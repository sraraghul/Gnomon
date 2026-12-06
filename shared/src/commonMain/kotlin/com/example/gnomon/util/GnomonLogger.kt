package com.example.gnomon.util

object GnomonLogger {
    var enabled: Boolean = true

    fun d(tag: String, message: String) {
        if (enabled) println("[GNOMON][$tag] $message")
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        if (enabled) {
            println("[GNOMON][ERROR][$tag] $message")
            throwable?.printStackTrace()
        }
    }
}