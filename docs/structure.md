# Структура проекта — быстрый ориентир для агентов

Дерево ниже — целевое. Если папки ещё нет, создавай её по мере появления кода и обновляй этот файл.

```
pricelens/
├── AGENTS.md                      # правила работы (читать первым)
├── README.md                      # краткое описание и как запустить
├── settings.gradle.kts            # включение :app, репозитории
├── build.gradle.kts               # root: плагины, общие настройки
├── gradle.properties              # JVM args, AndroidX, compose flags
├── gradle/
│   └── libs.versions.toml         # ВСЕ версии и алиасы зависимостей
├── app/
│   ├── build.gradle.kts           # applicationId, namespace, dependencies
│   ├── lint.xml                   # подавление информационных предупреждений о версиях
│   ├── libs/                      # локальные AAR: RapidOCR 1.3.0, Tesseract4Android 4.9.0
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── assets/tessdata/            # rus.traineddata (включён в APK)
│       │   ├── java/com/pricelens/
│       │   │   ├── PriceLensApp.kt            # @HiltAndroidApp
│       │   │   ├── MainActivity.kt             # @AndroidEntryPoint, setContent
│       │   │   ├── core/
│       │   │   │   ├── design/                 # AppTheme, Color/Shape/Type, PriceCard, EntryActions, UnitPriceBadge
│       │   │   │   └── util/                   # Result-алиасы, decimal formatters, Dispatchers
│       │   │   ├── domain/
│       │   │   │   ├── model/                  # ProductItem, ParsedPriceTag, ManualEntryInput/ManualUnit, UnitPrice, UnitPriceSource, OcrFrame/OcrToken/OcrBox
│       │   │   │   ├── parser/                 # OcrTokenMerger + PriceTagParser (чистый Kotlin)
│       │   │   │   ├── pricing/                # UnitPriceCalculator, PriceSelection (меньшая из двух цен), сравнение
│       │   │   │   ├── usecase/                # Recognize/CreateManual/Add/Remove/Compare use cases
│       │   │   │   └── repository/             # интерфейс PriceTagRepository
│       │   │   ├── data/
│       │   │   │   ├── camera/                 # CameraController, CaptureCompletion, снимок в файл
│       │   │   │   ├── ocr/                    # TwoLayerTextRecognizer, TesseractOcr, RapidOcr, TextRecognizer, OcrImageDecoder
│       │   │   │   ├── local/
│       │   │   │   │   ├── db/                 # AppDatabase, DAO, Entity, Converters, Migrations
│       │   │   │   │   └── datastore/          # SettingsDataStore
│       │   │   │   └── repository/             # PriceTagRepositoryImpl
│       │   │   ├── ui/
│       │   │   │   ├── compare/                # CompareScreen, CompareViewModel, CompareUiState, ManualEntryDialog
│       │   │   │   └── capture/                # CameraScreen / CameraBottomSheet
│       │   │   └── di/                         # Hilt-модули
│       │   └── res/
│       │       ├── drawable/                   # ic_launcher_foreground.xml
│       │       ├── mipmap/                     # адаптивная иконка приложения (minSdk 26)
│       │       ├── values/                     # strings.xml, colors.xml, themes.xml
│       │       └── xml/                        # backup_rules.xml, data_extraction_rules.xml, file_paths.xml (при необходимости)
│       ├── test/                               # юнит-тесты: parser, calculator, usecases, проверка манифеста
│       ├── sharedTest/                         # общие эталоны реальных ценников для test и androidTest
│       │   └── java/com/pricelens/testing/     # RealPriceTagCases.kt
│       └── androidTest/                        # инструментальные тесты камеры/БД и Compose UI-тесты
│           ├── java/com/pricelens/data/ocr/    # PriceTagRecognitionAndroidTest (реальные JPEG)
│           └── assets/price-tags/              # JPEG 1–15, 17–18 и 15-*-stained.jpg только для теста (16 обрезан; не в APK)
├── docs/
│   ├── agents/
│   │   ├── code-review.md          # инструкция ревью кода сабагентом
│   │   └── test-review.md          # инструкция ревью тестов сабагентом
│   ├── plan.md                     # план этапов, регламент и зафиксированные решения
│   ├── release.md                  # отчёт о передаче прототипа prototype-v1
│   ├── handoff.md                  # краткий бриф для передачи в новую сессию
│   ├── product.md                  # идея, скоуп прототипа, не-цели
│   ├── architecture.md             # слои, потоки, решения
│   ├── structure.md                # этот файл
│   ├── ocr-notes.md                # форматы ценников и правила парсинга
│   ├── third-party-licenses.md     # лицензии и атрибуция bundled OCR-библиотек
│   └── licenses/                   # полные тексты лицензий (APACHE-2.0.txt)
```

## Куда класть новый код

| Задача | Куда |
| --- | --- |
| Новое правило распознавания ценника | `domain/parser` + тест в `src/test` + запись в `docs/ocr-notes.md` |
| Новая формула/округление | `domain/pricing` + юнит-тест |
| Новый экран/диалог | `ui/<feature>`; общие визуальные куски — `core/design` |
| Новый источник данных | `data/local` или `data/ocr`, интерфейс — в `domain/repository` |
| Новая зависимость | `gradle/libs.versions.toml`, затем `app/build.gradle.kts`, затем `docs/architecture.md` |
| Минимальный Compose UI-тест критического пути | `src/androidTest/java/com/pricelens/ui/...` |
| Сквозной OCR-тест на реальном JPEG | `src/androidTest/assets/price-tags/` + `src/androidTest/java/com/pricelens/data/ocr/PriceTagRecognitionAndroidTest.kt` |
| Общие эталоны 17 ценников | `src/sharedTest/java/com/pricelens/testing/RealPriceTagCases.kt` |
| Новое разрешение | `AndroidManifest.xml` + обоснование в `docs/architecture.md` (помним про офлайн) |

## Правила зависимостей между папками

- `domain` не импортирует `android.*`, `androidx.*`, `com.google.mlkit.*`.
- `data` может импортировать `domain`, но не `ui`.
- `ui` может импортировать `domain` и `core/design`, но не напрямую `data` (кроме контрактов камеры
  `data/camera`, которые внедряются через DI в `MainActivity` и передаются в экран).
- `core/design` не знает про use case-ы и БД.

## Именование пакетов

Базовый пакет: `com.pricelens`. Если продукт переименуется, менять `namespace` в `app/build.gradle.kts`,
`applicationId`, все package-директивы и этот документ **одновременно** одним коммитом.
