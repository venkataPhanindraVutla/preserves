package app.jar

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
