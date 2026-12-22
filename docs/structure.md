# Структура проекта — быстрый ориентир для агентов

Документ описывает **фактическое** состояние кода (после этапа 16). Добавил файл или папку — обнови его до ревью.
Правила работы — в `AGENTS.md`, решения и потоки — в `docs/architecture.md`.

## 30 секунд

- Один Gradle-модуль `:app`, один пакет `com.pricelens`, один экран (сравнение до 5 товаров).
- Слои: `ui → domain ← data`. `domain` — чистый Kotlin (без `android.*`).
- Вход: `PriceLensApp` (`@HiltAndroidApp`) → `MainActivity` (`@AndroidEntryPoint`) → `CompareScreen` + `CompareViewModel`.
- Фото → `data/ocr` (Tesseract + RapidOCR) → `domain/parser` → `domain/pricing` → `ProductItem` → Room.
- Версии библиотек — только `gradle/libs.versions.toml`. Сети нет (`INTERNET` удаляется из манифеста).
- Тесты: JUnit 5 + Truth в `src/test`; инструментальные (камера, БД, OCR на реальных JPEG, Compose) — `src/androidTest`.

## Дерево

```
pricelens/
├── AGENTS.md                  # правила работы (читать первым)
├── README.md                  # статус, сборка, ручная проверка офлайна
├── settings.gradle.kts        # rootProject "PriceLens", include(":app")
├── build.gradle.kts           # root: плагины
├── gradle.properties
├── gradle/libs.versions.toml  # ВСЕ версии и алиасы зависимостей
├── app/
│   ├── build.gradle.kts       # namespace/applicationId com.pricelens, minSdk 26, targetSdk 35, JUnit Platform
│   ├── lint.xml               # отключены GradleDependency, AndroidGradlePluginVersion
│   ├── proguard-rules.pro
│   ├── libs/                  # локальные AAR: OcrLibrary (RapidOCR) 1.3.0, tesseract4android 4.9.0
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml    # CAMERA; INTERNET/ACCESS_NETWORK_STATE удалены через tools:node="remove"
│       │   ├── assets/tessdata/rus.traineddata
│       │   ├── res/                   # values/{strings,colors,themes}.xml, xml/{backup_rules,data_extraction_rules}.xml, drawable, mipmap
│       │   └── java/com/pricelens/
│       │       ├── PriceLensApp.kt, MainActivity.kt
│       │       ├── core/design/       # AppTheme, Color, Shape, Type, PriceCard, ComparisonSummary, EntryActions, UnitPriceBadge
│       │       ├── core/util/         # PriceFormat.kt (formatMoney, formatAmount)
│       │       ├── domain/
│       │       │   ├── model/         # ProductItem, ParsedPriceTag, UnitPrice, UnitPriceSource, WeightUnit,
│       │       │   │                  # ManualEntryInput, ManualUnit, OcrFrame/OcrToken/OcrBox, OcrResult, RawTextResult
│       │       │   ├── parser/        # OcrTokenMerger, PriceTagParser
│       │       │   ├── pricing/       # UnitPriceCalculator, PriceSelection (effectivePrice, isCardPriceUsed)
│       │       │   ├── usecase/       # RecognizePriceTag, CreateManualItem, AddItem, RemoveItem, CompareItems
│       │       │   └── repository/    # PriceTagRepository, ImageTextProvider (интерфейсы)
│       │       ├── data/
│       │       │   ├── camera/        # CameraController(+CameraXCameraController), CameraPermissionChecker(+Android…),
│       │       │   │                  # CameraImageTextProvider, CaptureCompletion
│       │       │   ├── ocr/           # TextRecognizer, TwoLayerTextRecognizer, TesseractOcr, RapidOcr,
│       │       │   │                  # OcrImageDecoder, OcrEngineUnavailableException
│       │       │   ├── local/db/      # AppDatabase (v4), PriceTagDao, ProductItemEntity, ComparisonSessionEntity,
│       │       │   │                  # Converters, Migrations (1→2, 2→3, 3→4)
│       │       │   ├── local/datastore/  # SettingsDataStore
│       │       │   └── repository/    # PriceTagRepositoryImpl, PriceTagMappings (entity ↔ domain)
│       │       ├── ui/
│       │       │   ├── compare/       # CompareScreen, CompareViewModel, CompareUiState (+UiAction/UiEvent/CompareMessage), ManualEntryDialog
│       │       │   └── capture/       # CapturePanel (превью камеры, рамка, кнопка съёмки)
│       │       └── di/                # CameraModule, DatabaseModule, OcrModule, RepositoryModule, UseCaseModule
│       ├── test/java/com/pricelens/   # JVM-тесты (зеркалят структуру main) + testing/OcrFrameFixtures.kt
│       ├── sharedTest/java/com/pricelens/testing/RealPriceTagCases.kt   # эталоны реальных ценников для test и androidTest
│       └── androidTest/
│           ├── java/com/pricelens/    # data/camera, data/local/db, data/ocr (PriceTagRecognitionAndroidTest), ui/compare
│           └── assets/price-tags/     # 20 JPEG: 1–15, 17–18, 15-{name,price,weight}-stained (16 обрезан); не в APK
└── docs/
    ├── plan.md                # этапы 0–16, регламент, решения пользователя
    ├── architecture.md        # слои, потоки данных, выбор стека, SHA-256 AAR
    ├── product.md             # идея, скоуп, не-цели
    ├── ocr-notes.md           # форматы ценников и правила парсинга (живая спецификация)
    ├── structure.md           # этот файл
    ├── handoff.md             # бриф для новой сессии
    ├── release.md             # отчёт о передаче prototype-v1
    ├── third-party-licenses.md, licenses/
    └── agents/{code-review,test-review}.md   # инструкции сабагентам-ревьюерам
```

Не читать и не коммитить: `build/`, `app/build/`, `.gradle/`, `.kotlin/`, `.idea/`, `local.properties`.

## Сквозной поток (добавление ценника)

| Шаг | Где |
| --- | --- |
| Кнопка → `UiAction.AddClicked` / `CaptureConfirmed` | `ui/compare/CompareScreen`, `ui/capture/CapturePanel` |
| Съёмка во временный JPEG в `cacheDir` | `data/camera/CameraXCameraController.captureToFile` |
| JPEG → `Bitmap` (учёт EXIF), удаление файла | `data/ocr/OcrImageDecoder`, `data/camera/CameraImageTextProvider` |
| Два движка → `OcrFrame` (токены с координатами) | `data/ocr/TwoLayerTextRecognizer` → `TesseractOcr` + `RapidOcr` |
| Сборка канонического текста по координатам | `domain/parser/OcrTokenMerger` |
| Текст → цена, количество, единица, название | `domain/parser/PriceTagParser` (`parse`, `parsePartial`) |
| Цена за кг/л | `domain/pricing/UnitPriceCalculator`, `PriceSelection` |
| Оркестрация, результат `OcrResult` | `domain/usecase/RecognizePriceTagUseCase` |
| Лимит 5, добавление в список | `AddItemUseCase`, `CompareViewModel` |
| Сохранение текущей сессии | `PriceTagRepositoryImpl` → `PriceTagDao` (Room) |
| Состояние и рендер | `CompareViewModel.uiState` → `CompareScreen` |

Ручной ввод: `ManualEntryDialog` → `UiAction.ManualEntrySubmitted` → `CreateManualItemUseCase` (те же parser/calculator).
Неполное распознавание (`OcrResult.Partial`) открывает `ManualEntryDialog` с подставленными полями и сырым OCR-текстом.

## Куда класть новый код

| Задача | Куда |
| --- | --- |
| Новое правило распознавания ценника | `domain/parser` + тест в `src/test` + кейс в `sharedTest/RealPriceTagCases.kt` + запись в `docs/ocr-notes.md` |
| Новая формула/округление | `domain/pricing` + юнит-тест |
| Новый use case | `domain/usecase` + провайдер в `di/UseCaseModule.kt` + юнит-тест |
| Новый экран/диалог | `ui/<feature>`; общие визуальные куски — `core/design` |
| Новое действие/состояние экрана | `ui/compare/CompareUiState.kt` (`UiAction`, `CompareUiState`) + обработка в `CompareViewModel.onAction` |
| Пользовательская строка | `res/values/strings.xml` (не хардкодить в Composable) |
| Новый источник данных | `data/local` или `data/ocr`, интерфейс — в `domain/repository`, привязка — в `di/` |
| Изменение схемы БД | сущность в `data/local/db`, поднять `version` в `AppDatabase`, добавить миграцию в `Migrations.kt`, тест в `androidTest/.../PriceTagDaoAndroidTest` |
| Новая зависимость | `gradle/libs.versions.toml` → `app/build.gradle.kts` → обоснование в `docs/architecture.md` |
| Новое разрешение | `AndroidManifest.xml` + обоснование в `docs/architecture.md` (помним про офлайн) |
| Новый реальный ценник | JPEG в `src/androidTest/assets/price-tags/` + `RealPriceTagCases.kt` + `PriceTagRecognitionAndroidTest` |
| Compose UI-тест | `src/androidTest/java/com/pricelens/ui/...` |

## Правила зависимостей между папками

- `domain` не импортирует `android.*`, `androidx.*`, `com.google.mlkit.*`, Room, Hilt.
- `data` может импортировать `domain`, но не `ui`.
- `ui` может импортировать `domain` и `core/design`, но не `data` (кроме контрактов камеры
  `data/camera`, которые внедряются в `MainActivity` и передаются в `CompareScreen`).
- `core/design` не знает про use case-ы и БД.

## Команды

```powershell
.\gradlew.bat :app:assembleDebug                  # APK: app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat test                                # JVM-тесты
.\gradlew.bat lint
.\gradlew.bat :app:connectedDebugAndroidTest      # нужен эмулятор/устройство; после прогона — adb emu kill
```

## Именование пакетов

Базовый пакет: `com.pricelens`. При переименовании менять `namespace`, `applicationId`, все package-директивы,
`AGENTS.md` и этот документ **одновременно** одним коммитом.
