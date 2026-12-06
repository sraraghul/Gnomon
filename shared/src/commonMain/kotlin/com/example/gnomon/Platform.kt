package com.example.gnomon

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform