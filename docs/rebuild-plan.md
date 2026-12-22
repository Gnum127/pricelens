# План перестройки PriceLens (этапы 17+)

Черновик на утверждение. Этапы 0–16 закрыты и описаны в [`plan.md`](plan.md).
Протокол работы через сабагентов — в [`agents/orchestration.md`](agents/orchestration.md).

## Зачем перестраиваем

По анализу кода и реальных жалоб (не находится вес, плохо читается название):

- Вес ищется внутри одного токена (`OcrTokenMerger`): Tesseract отдаёт «350» и «г» раздельно,
  и вес теряется. Нет варианта «гр», не маскируется «цена за 100 г», полосы вокруг цены узкие.
- Название берётся целиком из одного движка, таблица транслитерации RapidOCR подогнана под 17 фото,
  чёрный список содержит продуктовые слова («филе», «шпроты»), полоса названия ограничена 180 px.
- Парсер получает плоский текст: геометрия токенов теряется, и «вес» не отличить от «цена за 100 г».
- Нет обратной связи: фото и токены удаляются, реальный провал в магазине не посмотреть;
  бенчмарка нет, эталоны совпадают с обучающей выборкой.
- Всё в одном модуле и одной сессии — контекст переполняется.

Цели перестройки:

1. Структурный OCR-пайплайн: `OcrPage` (строки, слова, координаты, confidence, движок) →
   извлечение полей по геометрии.
2. Измеримость: бенчмарк на корпусе (старые 17 фото + новые реальные), отладочный дамп провалов.
3. Выбор движков по замерам: Tesseract (PSM), RapidOCR с кириллической моделью,
   ML Kit Cyrillic bundled — эксперимент с решающим гейтом.
4. Модульная структура: `:domain`, `:ocr`, `:data`, `:app`, `:testing` — границы слоёв проверяются
   компилятором, у сабагентов узкий фронт работ.
5. Процесс: оркестратор в основной сессии + сабагент на каждый подэтап.

Не входит: переделка экрана сравнения (кроме кнопки отладки в диалоге ручного ввода),
история сравнений, сеть.

## Целевая архитектура

```
:app      (Android app)  Compose UI, ViewModels, Hilt-модули, core/design, ресурсы
:data     (Android lib)  камера, Room, DataStore, репозиторий
:ocr      (Android lib)  декодер/препроцессинг, движки OCR, пайплайн, отладочный дамп
:domain   (Kotlin JVM)   модели, OcrPage, слияние, извлечение полей, расчёт, use cases, интерфейсы
:testing  (Kotlin JVM)   общие эталоны и фикстуры для тестов
```

Зависимости: `:app → :data, :ocr, :domain`; `:data → :domain`; `:ocr → :domain`;
`:domain` — чистый Kotlin без Android. Пакеты: `com.pricelens.domain.*`, `com.pricelens.ocr.*`,
`com.pricelens.data.*`, `com.pricelens.testing.*`; `:app` остаётся `com.pricelens`.

Поток:

```
JPEG → OcrImageDecoder (EXIF, downscale)
     → ImagePreprocessor (серый/контраст, кроп по рамке)
     → движки (Tesseract / RapidOCR / [ML Kit]) → OcrPage (строки, слова, боксы, confidence)
     → OcrPageMerger (склейка строк, дедупликация, выбор по confidence) → OcrPage
     → PriceTagFieldExtractor: цена, цена по карте, вес/объём, название, цена за 1 кг/л
     → UnitPriceCalculator → OcrResult (Success / Partial / ...)
```

При `Partial`/`Unparseable`: `DebugCaptureStore` сохраняет JPEG + JSON с токенами движков
(кольцевой буфер, только на устройстве).

## Решающие гейты

- **Гейт 1 (этап 19)** — выбор OCR-движков по бенчмарку на корпусе. Кандидаты: Tesseract tuned,
  RapidOCR + кириллическая rec-модель (если AAR позволяет), ML Kit Cyrillic bundled. Решение
  фиксируется в `docs/architecture.md` и утверждается пользователем. Если выбран ML Kit —
  обновить `AGENTS.md`, `docs/third-party-licenses.md`, проверить офлайн и размер APK.
- **Гейт 2 (этап 21)** — приёмка извлечения полей на корпусе v2 (старые 17 + новые фото).
  Критерии: цена — 100% на размеченных, вес — 100%, название — не хуже эталона по метрике
  бенчмарка, на новых фото нет регресса относительно baseline.

## Этапы и подэтапы

Формат подэтапа: **Сабагент** — кто выполняет; **Прочитать** — что дать в бриф;
**Сделать** — результат; **Готово** — проверки. Сабагент-исполнитель — `general-purpose`,
ревьюеры — по `docs/agents/*.md`.

---

### Этап 17. Мультимодульный каркас — ✅ выполнен

**Ветка:** `stage/17-multimodule-skeleton` от `main`.

Итог: код разложен по `:app`, `:data`, `:ocr`, `:domain`, `:testing`; актуальная карта —
`docs/structure.md`. Пути вида `app/src/...` и `app/libs/` в брифах 17.2–17.3 ниже описывают
**исходную** одномодульную раскладку (откуда переносили) и оставлены как история.

#### 17.1. Скелет модулей — ✅ выполнен
- **Сабагент:** исполнитель.
- **Прочитать:** `AGENTS.md`, `docs/architecture.md`, `settings.gradle.kts`, `build.gradle.kts`,
  `app/build.gradle.kts`, `gradle/libs.versions.toml`, `gradle.properties`.
- **Сделать:** модули `:domain` (kotlin JVM), `:ocr`, `:data` (android-library), `:testing` (kotlin JVM),
  `:app` остаётся; namespace модулей `com.pricelens.domain`, `com.pricelens.ocr`, `com.pricelens.data`;
  зависимости — через version catalog; `:app` зависит от новых модулей; заглушки классов.
- **Готово:** `./gradlew :app:assembleDebug`, `./gradlew test`.

#### 17.2. Перенос `:domain` и `:testing` — ✅ выполнен
- **Сабагент:** исполнитель.
- **Прочитать:** `docs/structure.md`, `app/src/main/java/com/pricelens/domain/**`,
  `app/src/test/java/com/pricelens/domain/**`, `app/src/sharedTest/**`,
  `app/src/test/java/com/pricelens/testing/OcrFrameFixtures.kt`.
- **Сделать:** перенести `domain/*` и его тесты в `:domain`; `RealPriceTagCases` и `OcrFrameFixtures` —
  в `:testing`; `:domain` и `:ocr` тесты подключают `testImplementation(project(":testing"))`;
  старые каталоги удалить.
- **Готово:** `./gradlew :domain:test`, `./gradlew :app:assembleDebug`.

#### 17.3. Перенос `:ocr` и `:data` — ✅ выполнен
- **Сабагент:** исполнитель.
- **Прочитать:** `docs/structure.md`, `app/build.gradle.kts`, `app/src/main/java/com/pricelens/data/**`,
  `app/src/androidTest/**`, `app/libs/**`.
- **Сделать:** `data/ocr` (пакеты → `com.pricelens.ocr.*`), `app/libs/*.aar`, `assets/tessdata`,
  OCR-androidTest — в `:ocr`; `data/camera`, `data/local`, `data/repository` и их тесты — в `:data`;
  Hilt-модули остаются в `:app/di`; тесты `:ocr` и `:data` компилируются.
- **Готово:** `./gradlew test`, `./gradlew :app:assembleDebug`,
  `./gradlew :ocr:compileDebugAndroidTestKotlin :data:compileDebugAndroidTestKotlin`.

#### 17.4. Уборка, документация, ревью — ✅ выполнен
- **Сабагент:** исполнитель, затем ревьюеры.
- **Сделать:** в `:app` остаются только `ui`, `core`, `di`, `MainActivity`, `PriceLensApp`, ресурсы;
  обновить `docs/structure.md`, `docs/architecture.md`, `docs/handoff.md`.
- **Готово:** `./gradlew test lint :app:assembleDebug`; code-review этапа — `APPROVE`.

---

### Этап 18. Дамп провалов и корпус v2

**Ветка:** `stage/18-debug-capture` от `main` (после merge 17).

#### 18.1. `DebugCaptureStore`
- **Сабагент:** исполнитель.
- **Прочитать:** `docs/architecture.md`, `ocr/.../CameraImageTextProvider.kt`, `ocr/.../TwoLayerTextRecognizer.kt`,
  `domain/usecase/RecognizePriceTagUseCase.kt`, `domain/model/OcrResult.kt`.
- **Сделать:** кольцевой буфер (max 20) в `filesDir/debug-captures/<id>/`: `photo.jpg` + `dump.json`
  (слова движков: текст, бокс, confidence, источник; сводка; результат извлечения; время).
  Перестроить провайдер/use case так, чтобы фото жило до выяснения результата: `Partial`/`Unparseable` —
  сохранить, `Success` — удалить. Юнит-тесты ротации и JSON.
- **Готово:** `./gradlew test`, `./gradlew :app:assembleDebug`.

#### 18.2. Кнопка «Поделиться отладкой»
- **Сабагент:** исполнитель.
- **Прочитать:** `ui/compare/ManualEntryDialog.kt`, `CompareUiState.kt`, `CompareViewModel.kt`,
  `MainActivity.kt`, `res/values/strings.xml`.
- **Сделать:** при ручном вводе после `Partial`/`Unparseable` показывать кнопку, которая отдаёт
  `dump.json` + путь к фото через `Intent.ACTION_SEND` (системный chooser) или копирует в буфер;
  строки — в `strings.xml`.
- **Готово:** `./gradlew :app:assembleDebug`; Compose-тест на видимость кнопки.

#### 18.3. Корпус v2 (ждёт фото от пользователя)
- **Вход:** пользователь кладёт 15–30 новых реальных фото (особенно провалы по весу и названию)
  в `incoming-price-tags/` (каталог в `.gitignore`).
- **Сабагент:** исполнитель.
- **Сделать:** перенести JPEG в `ocr/src/androidTest/assets/price-tags-v2/`; разметить каждое фото
  (название, вес/объём, цена, цена по карте) в `RealPriceTagCasesV2` в `:testing`; SHA-256 в
  `docs/ocr-notes.md`; таблицу разметки показать пользователю на подтверждение.
- **Готово:** тест контрольных сумм; `./gradlew test`.

---

### Этап 19. Бенчмарк и эксперименты с движками

**Ветка:** `stage/19-ocr-benchmark` от `main`.

#### 19.1. Harness бенчмарка
- **Сабагент:** исполнитель.
- **Прочитать:** `ocr/src/androidTest/**`, `ocr/.../TesseractOcr.kt`, `RapidOcr.kt`, `OcrImageDecoder.kt`,
  `domain/parser/OcrTokenMerger.kt`, `PriceTagParser.kt`, `testing/RealPriceTagCases*.kt`.
- **Сделать:** `OcrBenchmarkTest` (androidTest в `:ocr`): варианты пайплайна × фото → метрики
  (цена, вес, цена за единицу — точно; название — token F1 / сходство; задержка); `report.json`
  в external files dir + компактная таблица в logcat; скрипт `tools/benchmark.ps1` для запуска
  и `adb pull`. Baseline — текущий пайплайн на 17 фото, сводка в `docs/benchmarks/`.
- **Готово:** прогон на эмуляторе, отчёт сохранён; эмулятор погашен.

#### 19.2. Tesseract: настройки
- **Сабагент:** исполнитель.
- **Сделать:** прогнать варианты PSM (`AUTO`, `SPARSE_TEXT`, `SINGLE_BLOCK` и др.),
  `preserve_interword_spaces`, масштаб/серый; сравнить с baseline; оставить лучший вариант.
- **Готово:** таблица в `docs/benchmarks/`, `./gradlew test`.

#### 19.3. RapidOCR: кириллическая модель
- **Сабагент:** исполнитель.
- **Прочитать:** `docs/architecture.md` (раздел OCR), `ocr/libs/OcrLibrary-1.3.0-release.aar` (API/ассеты).
- **Сделать:** проверить, можно ли подменить rec-модель/словарь на кириллические; если да — bundled
  в `:ocr/src/main/assets`, прогон бенчмарка; если нет — зафиксировать ограничение и результат как есть.
- **Готово:** вывод и таблица в `docs/benchmarks/`.

#### 19.4. ML Kit Cyrillic bundled
- **Сабагент:** исполнитель.
- **Сделать:** добавить зависимость `text-recognition-cyrillic` (bundled, on-device), адаптер
  в `:ocr`, прогон бенчмарка; замерить дельту размера APK и проверить отсутствие сетевых разрешений
  и работу офлайн.
- **Готово:** таблица в `docs/benchmarks/`, дельта APK, проверка манифеста.

#### 19.5. Гейт 1: решение по движкам
- **Кто:** оркестратор + пользователь.
- **Сделать:** сравнить метрики, выбрать набор движков, записать ADR в `docs/architecture.md`;
  убрать проигравшие зависимости и код; при смене стека обновить `AGENTS.md` и лицензии.
- **Готово:** `./gradlew test lint :app:assembleDebug`; решение зафиксировано.

---

### Этап 20. Структурный OCR-слой

**Ветка:** `stage/20-ocr-pipeline` от `main`.

#### 20.1. Модель `OcrPage` в `:domain`
- **Сабагент:** исполнитель.
- **Сделать:** `OcrWord(text, box, confidence, engine)`, `OcrLine`, `OcrPage(width, height, lines)`,
  интерфейс `OcrEngine`; тесты на инварианты (границы, порядок).
- **Готово:** `./gradlew :domain:test`.

#### 20.2. Адаптеры движков
- **Сабагент:** исполнитель.
- **Прочитать:** `ocr/.../TesseractOcr.kt`, `RapidOcr.kt` (и адаптер ML Kit, если выбран).
- **Сделать:** движки возвращают `OcrPage` (строки/слова/боксы/confidence); `TextRecognizer`
  перестроить под `OcrPage`; androidTest на реальном JPEG.
- **Готово:** `./gradlew :ocr:compileDebugAndroidTestKotlin`, прогон на эмуляторе.

#### 20.3. Препроцессинг изображения
- **Сабагент:** исполнитель.
- **Прочитать:** `ocr/.../OcrImageDecoder.kt`, `ui/capture/CapturePanel.kt`.
- **Сделать:** `ImagePreprocessor`: EXIF, downscale до max side ~2048, серый/контраст, опциональный
  кроп по рамке наведения (нормализованный `Rect` из UI); тесты на синтетических Bitmap; A/B в бенчмарке.
- **Готово:** `./gradlew test`, прогон бенчмарка.

#### 20.4. Слияние `OcrPageMerger`
- **Сабагент:** исполнитель.
- **Сделать:** чистый Kotlin в `:domain`: группировка слов в строки (по вертикальному центру),
  дедупликация перекрывающихся слов (IoU), выбор по confidence и валидности кириллицы, сохранение
  источника; юнит-тесты на фикстурах.
- **Готово:** `./gradlew :domain:test`.

---

### Этап 21. Извлечение полей v2

**Ветка:** `stage/21-field-extraction` от `main`.

#### 21.1. Цена и цена по карте
- **Сабагент:** исполнитель.
- **Сделать:** поиск якорей-рублей (крупные числа ближе к центру), кластер цен одного ценника,
  копейки, привязка подписи «по карте»; юнит-тесты.
- **Готово:** `./gradlew :domain:test`.

#### 21.2. Вес и объём
- **Сабагент:** исполнитель.
- **Сделать:** склейка слов строки перед поиском (`350` + `г` → `350 г`); варианты `г`, `гр`, `гр.`,
  `кг`, `мл`, `л`; диапазоны; исправление OCR-цифр (`З`→`3` в числах); исключение «цена за 100 г»,
  «цена за 1 кг»; выбор по геометрии; тесты на все варианты.
- **Готово:** `./gradlew :domain:test`.

#### 21.3. Название
- **Сабагент:** исполнитель.
- **Сделать:** строки над ценой в адаптивной полосе по ширине ценника; чтение по строкам
  (кластеризация по вертикальному центру); объединение слов Tesseract и RapidOCR по перекрытию
  и confidence; фильтр только служебных слов (цена, вес, акция, штрихкод, дата, «по карте»);
  продуктовые слова не выбрасывать; убрать одиночные единицы измерения.
- **Готово:** `./gradlew :domain:test`, кейсы 17 + v2.

#### 21.4. Сборка и use case
- **Сабагент:** исполнитель.
- **Сделать:** `PriceTagFieldExtractor` объединяет 21.1–21.3; `RecognizePriceTagUseCase` v2 на
  `OcrPage`; сохранить `Partial`-семантику; подключить дамп при провале; прогон бенчмарка v2.
- **Готово:** `./gradlew test`; **гейт 2** — сравнение с baseline на корпусе v2.

#### 21.5. Документация правил
- **Сабагент:** исполнитель.
- **Сделать:** обновить `docs/ocr-notes.md` (новые форматы и правила), `docs/architecture.md` (поток).
- **Готово:** `docs/ocr-notes.md` соответствует тестам.

---

### Этап 22. Интеграция, регресс, релиз

**Ветка:** `stage/22-integration` от `main`.

#### 22.1. Замена пайплайна в приложении
- **Сабагент:** исполнитель.
- **Сделать:** подключить новый `:ocr`-пайплайн и `:domain`-экстрактор в `:app/di`; удалить старые
  `OcrTokenMerger`, `PriceTagParser`, `OcrFrame/OcrToken`, старые тесты; `UnitPriceCalculator` и UI
  сохранить; диалог ручного ввода работает.
- **Готово:** `./gradlew test :app:assembleDebug`.

#### 22.2. Полный регресс
- **Сабагент:** исполнитель.
- **Сделать:** `./gradlew test lint :app:assembleDebug`; на эмуляторе — `:ocr`, `:data`, `:app`
  `connectedDebugAndroidTest`; после прогона `adb emu kill`; ручная проверка офлайна в авиарежиме.
- **Готово:** все проверки зелёные, отчёт о прогоне.

#### 22.3. Документация и релиз
- **Кто:** оркестратор.
- **Сделать:** обновить `docs/structure.md`, `docs/architecture.md`, `docs/ocr-notes.md`, `README.md`,
  `docs/handoff.md`; ревью этапа; merge в `main`; `git push origin main`; собрать APK из `main`;
  GitHub Release `stage-22-structured-ocr` с SHA-256 и описанием.
- **Готово:** релиз опубликован, ссылка и хеш — в отчёте пользователю.
