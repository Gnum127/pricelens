pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Оба OCR-AAR лежат в репозитории (ocr/libs): сборка воспроизводима и не требует сети.
        // Через flatDir, а не files(): прямые local .aar запрещены в Android-библиотеке.
        flatDir { dirs("$rootDir/ocr/libs") }
    }
}

rootProject.name = "PriceLens"
include(":app")
include(":domain")
include(":testing")
include(":ocr")
include(":data")
