import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.pricelens.ocr"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

dependencies {
    // Публичный API движков возвращает доменные модели, поэтому api, а не implementation.
    api(project(":domain"))

    // Оба AAR лежат в ocr/libs и подключаются через flatDir-репозиторий из settings.gradle.kts:
    // сборка воспроизводимая и не требует сети. Модели RapidOCR уже внутри его AAR,
    // rus.traineddata — в assets модуля.
    val rapidOcrVersion = libs.versions.rapidOcr.get()
    val tesseractVersion = libs.versions.tesseract4android.get()
    api(group = "com.pricelens.localaar", name = "OcrLibrary", version = "$rapidOcrVersion-release", ext = "aar")
    api(group = "com.pricelens.localaar", name = "tesseract4android", version = tesseractVersion, ext = "aar")

    // JUnit 5 для будущих JVM-тестов ocr/src/test — без этого они молча не запускаются.
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.truth)

    androidTestImplementation(project(":domain"))
    androidTestImplementation(project(":testing"))
    // Только для инструментальных тестов: сквозной сценарий проверяет OCR через
    // production-провайдер из :data. Production-код :ocr от :data не зависит.
    androidTestImplementation(project(":data"))
    androidTestImplementation(libs.kotlinx.coroutines.core)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
