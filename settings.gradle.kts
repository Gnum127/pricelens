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
        // Фильтр по группе: flatDir не участвует в резолве остальных зависимостей
        // (иначе Gradle просматривал бы его для каждого модуля и выдавал предупреждения).
        flatDir {
            dirs("$rootDir/ocr/libs")
            content { includeGroup("com.pricelens.localaar") }
        }
    }
}

rootProject.name = "PriceLens"
include(":app")
include(":domain")
include(":testing")
include(":ocr")
include(":data")
