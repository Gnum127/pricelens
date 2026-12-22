# Структура проекта — быстрый ориентир для агентов

Документ описывает **фактическое** состояние кода (после этапа 17 — мультимодульный каркас).
Добавил файл, папку или модуль — обнови его до ревью.
Правила работы — в `AGENTS.md`, решения и потоки — в `docs/architecture.md`.

## 30 секунд

- Пять Gradle-модулей: `:app`, `:data`, `:ocr`, `:domain`, `:testing`. Один экран (сравнение до 5 товаров).
- Слои разнесены по модулям: `:app (ui) → :domain ← :data/:ocr`. `:domain` — чистый Kotlin JVM
  (Android SDK в нём физически недоступен, направление зависимостей production-кода проверяет компилятор).
- Вход: `PriceLensApp` (`@HiltAndroidApp`) → `MainActivity` (`@AndroidEntryPoint`) → `CompareScreen` + `CompareViewModel`.
- Фото → `:ocr` (Tesseract + RapidOCR) → `:domain` `parser/` → `:domain` `pricing/` → `ProductItem` → Room в `:data`.
- Версии библиотек — только `gradle/libs.versions.toml`. Сети нет (`INTERNET` удаляется из манифеста).
- OCR-AAR лежат в `ocr/libs/` и подключаются через `flatDir`-репозиторий из `settings.gradle.kts`.
- Тесты: JUnit 5 + Truth в `<модуль>/src/test`; инструментальные (камера, БД, OCR на реальных JPEG,
  Compose) — в `<модуль>/src/androidTest`. Общие эталоны и фикстуры — модуль `:testing`.

## Модули

| Модуль | Тип | Namespace / пакет | Содержимое |
| --- | --- | --- | --- |
| `:app` | Android application | `com.pricelens` | Compose-экраны, ViewModel, `core/design`, `core/util`, Hilt-модули `di/`, ресурсы, манифест |
| `:data` | Android library | `com.pricelens.data` | CameraX-контроллер, Room, DataStore, реализация репозитория |
| `:ocr` | Android library | `com.pricelens.ocr` | Движки OCR, декодер изображения, bundled AAR и `tessdata` |
| `:domain` | Kotlin JVM | `com.pricelens.domain` | Модели, парсер, расчёт цены, use case-ы, интерфейсы репозиториев |
| `:testing` | Kotlin JVM | `com.pricelens.testing` | Эталоны реальных ценников и OCR-фикстуры для тестов всех модулей |

## Дерево

```
pricelens/
├── AGENTS.md                  # правила работы (читать первым)
├── README.md                  # статус, сборка, ручная проверка офлайна
├── settings.gradle.kts        # rootProject "PriceLens", include :app/:domain/:testing/:ocr/:data,
│                              # flatDir-репозиторий ocr/libs для локальных AAR
├── build.gradle.kts           # root: плагины (все с apply false)
├── gradle.properties
├── gradle/libs.versions.toml  # ВСЕ версии и алиасы зависимостей
├── domain/                    # Kotlin JVM, без Android
│   ├── build.gradle.kts
│   └── src/
│       ├── main/java/com/pricelens/domain/
│       │   ├── model/         # ProductItem, ParsedPriceTag, UnitPrice, UnitPriceSource, WeightUnit,
│       │   │                  # ManualEntryInput, ManualUnit, OcrFrame/OcrToken/OcrBox, OcrResult, RawTextResult
│       │   ├── parser/        # OcrTokenMerger, PriceTagParser
│       │   ├── pricing/       # UnitPriceCalculator, PriceSelection (effectivePrice, isCardPriceUsed)
│       │   ├── usecase/       # RecognizePriceTag, CreateManualItem, AddItem, RemoveItem, CompareItems
│       │   └── repository/    # PriceTagRepository, ImageTextProvider (интерфейсы)
│       └── test/java/com/pricelens/domain/   # JVM-тесты parser, pricing, usecase
├── testing/                   # Kotlin JVM, фикстуры для тестов
│   ├── build.gradle.kts
│   └── src/main/java/com/pricelens/testing/
│       ├── RealPriceTagCases.kt   # эталоны реальных ценников (общие для JVM- и device-тестов)
│       └── OcrFrameFixtures.kt    # синтетические OcrFrame для юнит-тестов
├── ocr/                       # Android library
│   ├── build.gradle.kts
│   ├── libs/                  # локальные AAR: OcrLibrary (RapidOCR) 1.3.0, tesseract4android 4.9.0
│   └── src/
│       ├── main/
│       │   ├── assets/tessdata/rus.traineddata
│       │   └── java/com/pricelens/ocr/   # TextRecognizer, TwoLayerTextRecognizer, TesseractOcr,
│       │                                 # RapidOcr, OcrImageDecoder, OcrEngineUnavailableException
│       └── androidTest/
│           ├── java/com/pricelens/ocr/   # OcrImageDecoderAndroidTest, PriceTagRecognitionAndroidTest
│           └── assets/price-tags/        # 20 JPEG: 1–15, 17–18, 15-{name,price,weight}-stained
│                                         # (16 обрезан); не попадают в APK приложения
├── data/                      # Android library
│   ├── build.gradle.kts
│   └── src/
│       ├── main/java/com/pricelens/data/
│       │   ├── camera/        # CameraController(+CameraXCameraController), CameraPermissionChecker
│       │   │                  # (+AndroidCameraPermissionChecker), CameraImageTextProvider, CaptureCompletion
│       │   ├── local/db/      # AppDatabase (v4), PriceTagDao, ProductItemEntity, ComparisonSessionEntity,
│       │   │                  # Converters, Migrations (1→2, 2→3, 3→4)
│       │   ├── local/datastore/  # SettingsDataStore
│       │   └── repository/    # PriceTagRepositoryImpl, PriceTagMappings (entity ↔ domain)
│       ├── test/java/com/pricelens/data/      # JVM-тесты camera-хелперов и репозитория
│       └── androidTest/java/com/pricelens/data/   # камера (конфиг, зум), PriceTagDaoAndroidTest
├── app/                       # Android application
│   ├── build.gradle.kts       # namespace/applicationId com.pricelens, minSdk 26, targetSdk 35, JUnit Platform
│   ├── lint.xml               # отключены GradleDependency, AndroidGradlePluginVersion
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml    # CAMERA; INTERNET/ACCESS_NETWORK_STATE удалены через tools:node="remove"
│       │   ├── res/                   # values/{strings,colors,themes}.xml, xml/{backup_rules,data_extraction_rules}.xml, drawable, mipmap
│       │   └── java/com/pricelens/
│       │       ├── PriceLensApp.kt, MainActivity.kt
│       │       ├── core/design/       # AppTheme, Color, Shape, Type, PriceCard, ComparisonSummary, EntryActions, UnitPriceBadge
│       │       ├── core/util/         # PriceFormat.kt (formatMoney, formatAmount)
│       │       ├── ui/compare/        # CompareScreen, CompareViewModel, CompareUiState (+UiAction/UiEvent/CompareMessage), ManualEntryDialog
│       │       ├── ui/capture/        # CapturePanel (превью камеры, рамка, кнопка съёмки)
│       │       └── di/                # CameraModule, DatabaseModule, OcrModule, RepositoryModule, UseCaseModule
│       ├── test/java/com/pricelens/   # ManifestNetworkPermissionTest, core/util, ui/compare (ViewModel)
│       └── androidTest/java/com/pricelens/ui/compare/   # CompareScreenTest (Compose)
└── docs/
    ├── plan.md                # этапы 0–16, регламент, решения пользователя
    ├── rebuild-plan.md        # активный план: этапы 17+ и подэтапы для сабагентов
    ├── architecture.md        # слои, модули, потоки данных, выбор стека, SHA-256 AAR
    ├── product.md             # идея, скоуп, не-цели
    ├── ocr-notes.md           # форматы ценников и правила парсинга (живая спецификация)
    ├── structure.md           # этот файл
    ├── handoff.md             # бриф для новой сессии
    ├── release.md             # отчёт о передаче prototype-v1
    ├── third-party-licenses.md, licenses/
    └── agents/{code-review,test-review,orchestration}.md   # инструкции сабагентам
```

Не читать и не коммитить: `build/`, `*/build/`, `.gradle/`, `.kotlin/`, `.idea/`, `local.properties`.

## Сквозной поток (добавление ценника)

| Шаг | Где |
| --- | --- |
| Кнопка → `UiAction.AddClicked` / `CaptureConfirmed` | `:app` `ui/compare/CompareScreen`, `ui/capture/CapturePanel` |
| Съёмка во временный JPEG в `cacheDir` | `:data` `camera/CameraXCameraController.captureToFile` |
| JPEG → `Bitmap` (учёт EXIF), удаление файла | `:ocr` `OcrImageDecoder`, `:data` `camera/CameraImageTextProvider` |
| Два движка → `OcrFrame` (токены с координатами) | `:ocr` `TwoLayerTextRecognizer` → `TesseractOcr` + `RapidOcr` |
| Сборка канонического текста по координатам | `:domain` `parser/OcrTokenMerger` |
| Текст → цена, количество, единица, название | `:domain` `parser/PriceTagParser` (`parse`, `parsePartial`) |
| Цена за кг/л | `:domain` `pricing/UnitPriceCalculator`, `PriceSelection` |
| Оркестрация, результат `OcrResult` | `:domain` `usecase/RecognizePriceTagUseCase` |
| Лимит 5, добавление в список | `:domain` `AddItemUseCase`, `:app` `CompareViewModel` |
| Сохранение текущей сессии | `:data` `PriceTagRepositoryImpl` → `PriceTagDao` (Room) |
| Состояние и рендер | `:app` `CompareViewModel.uiState` → `CompareScreen` |

Ручной ввод: `ManualEntryDialog` → `UiAction.ManualEntrySubmitted` → `CreateManualItemUseCase` (те же parser/calculator).
Неполное распознавание (`OcrResult.Partial`) открывает `ManualEntryDialog` с подставленными полями и сырым OCR-текстом.

## Куда класть новый код

| Задача | Куда |
| --- | --- |
| Новое правило распознавания ценника | `:domain` `parser/` + тест в `domain/src/test` + кейс в `:testing` `RealPriceTagCases.kt` + запись в `docs/ocr-notes.md` |
| Новая формула/округление | `:domain` `pricing/` + юнит-тест в `domain/src/test` |
| Новый use case | `:domain` `usecase/` + провайдер в `:app` `di/UseCaseModule.kt` + юнит-тест |
| Новая модель данных логики | `:domain` `model/` |
| Новый OCR-движок или препроцессинг | `:ocr` `src/main/java/com/pricelens/ocr/` + привязка в `:app` `di/OcrModule.kt` |
| Новый источник данных (БД, файлы, настройки) | `:data` `local/` или `repository/`, интерфейс — в `:domain` `repository/`, привязка — в `:app` `di/` |
| Новый экран/диалог | `:app` `ui/<feature>`; общие визуальные куски — `:app` `core/design` |
| Новое действие/состояние экрана | `:app` `ui/compare/CompareUiState.kt` (`UiAction`, `CompareUiState`) + обработка в `CompareViewModel.onAction` |
| Пользовательская строка | `app/src/main/res/values/strings.xml` (не хардкодить в Composable) |
| Изменение схемы БД | сущность в `:data` `local/db`, поднять `version` в `AppDatabase`, миграция в `Migrations.kt`, тест в `data/src/androidTest/.../PriceTagDaoAndroidTest` |
| Новая зависимость | `gradle/libs.versions.toml` → `build.gradle.kts` нужного модуля → обоснование в `docs/architecture.md` |
| Новый локальный AAR | файл в `ocr/libs/` + координаты `com.pricelens.localaar:<name>:<version>@aar` в `ocr/build.gradle.kts` + SHA-256 в `docs/architecture.md` |
| Новое разрешение | `app/src/main/AndroidManifest.xml` + обоснование в `docs/architecture.md` (помним про офлайн) |
| Новый реальный ценник | JPEG в `ocr/src/androidTest/assets/price-tags/` + `:testing` `RealPriceTagCases.kt` + `PriceTagRecognitionAndroidTest` |
| Общая тестовая фикстура для двух модулей | `:testing` `src/main/java/com/pricelens/testing/` |
| Compose UI-тест | `app/src/androidTest/java/com/pricelens/ui/...` |

## Правила зависимостей между модулями

```
:app ──▶ :data ──▶ :ocr ──▶ :domain
  │        └──────────────────▶
  └──────────────────────────▶
                     :testing ──▶ :domain   (только для тестовых конфигураций)
```

- `:domain` — Kotlin JVM-модуль: Android SDK, Compose, Room, Hilt и OCR-движков в нём нет
  физически, поэтому нарушение слоя не компилируется, а не ловится на ревью.
- `:ocr` зависит от `:domain` через `api` (публичный API движков возвращает доменные модели)
  и от двух локальных AAR. От `:data` и `:app` не зависит.
- `:data` зависит от `:domain` и `:ocr` через `api` (`CameraImageTextProvider` принимает
  `TextRecognizer`, `PreviewView` и `room-runtime` видны потребителю). От `:app` не зависит.
- `:app` зависит от `:domain`, `:ocr`, `:data` и держит весь UI и Hilt-граф. Hilt-модули живут
  только здесь: библиотечные модули не знают про DI-граф приложения.
- `:testing` зависит только от `:domain` и подключается исключительно как `testImplementation` /
  `androidTestImplementation`. В production-зависимости не попадает.
- Осознанное тестовое исключение, зафиксированное комментарием в `ocr/build.gradle.kts`:
  `androidTestImplementation(project(":data"))` — сквозной тест распознавания гоняет
  production-класс `CameraImageTextProvider` из `:data`. Production-код `:ocr` (`src/main`)
  от `:data` не зависит; правило «направление проверяет компилятор» действует для
  production-кода, конфигурации `androidTest` под него не подпадают.
- Внутри `:app`: `ui` знает `domain` и `core/design`, но не лезет в `:data` напрямую
  (кроме контрактов камеры, которые внедряются в `MainActivity` и передаются в `CompareScreen`).
  `core/design` не знает про use case-ы и БД.

## Команды

```powershell
.\gradlew.bat :app:assembleDebug                  # APK: app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat test                                # JVM-тесты всех модулей
.\gradlew.bat :domain:test                        # только чистая логика (быстро, без Android)
.\gradlew.bat :data:test                          # JVM-тесты data
.\gradlew.bat lint
.\gradlew.bat connectedDebugAndroidTest          # все модули сразу (регламентный прогон)
.\gradlew.bat :app:connectedDebugAndroidTest      # Compose-тесты; нужен эмулятор/устройство
.\gradlew.bat :ocr:connectedDebugAndroidTest      # OCR на реальных JPEG
.\gradlew.bat :data:connectedDebugAndroidTest     # камера и Room
.\gradlew.bat :ocr:compileDebugAndroidTestKotlin :data:compileDebugAndroidTestKotlin   # быстрая проверка компиляции device-тестов
```

После прогона инструментальных тестов эмулятор гасится: `adb emu kill`.

## Именование пакетов

Базовый пакет: `com.pricelens`; модули используют `com.pricelens.domain`, `com.pricelens.ocr`,
`com.pricelens.data`, `com.pricelens.testing`. При переименовании менять `namespace` всех модулей,
`applicationId`, все package-директивы, `AGENTS.md` и этот документ **одновременно** одним коммитом.
