# Техническое задание v1.1

## Kuzzzmometer — итерация после MVP

**Версия документа:** 1.1
**Дата:** 26 апреля 2026
**База:** уже реализованный MVP (см. [`TZ.md`](./TZ.md), [`README.md`](./README.md))

Этот документ описывает следующий набор задач. Его можно использовать как промт для исполнителя (программиста или AI-агента в Android Studio), который будет дорабатывать существующий проект.

---

## Контекст для исполнителя

Стек проекта:
- Kotlin 2.2 + Jetpack Compose, Compose BOM 2026.02.01
- Material 3 + `material3-window-size-class`
- ViewModel + StateFlow, корутины
- Min SDK 26, Target/Compile SDK 36

Существующая архитектура:
- `audio/NoiseMeter.kt` — захват микрофона, RMS → dB, экспоненциальное сглаживание, статистика. Сейчас умеет UNPROCESSED-источник (Android 7+) и MIC fallback. Дефолтный калибровочный сдвиг `DEFAULT_CALIBRATION_DB = 18f`.
- `domain/NoiseZone.kt` — пороги зон и константа `WARNING_THRESHOLD_DB = 80f`.
- `ui/main/MainViewModel.kt` — состояние UI, троттлинг предупреждений (8 c).
- `ui/main/MainScreen.kt` — раскладка для портрета/ландшафта.
- `ui/components/NoiseGauge.kt` — круговой gauge с blur-glow и пульсацией.

Дальше — задачи. Каждая описана как «проблема → ожидаемое поведение → как делать».

---

## Задача 1. Glow обрезается по бокам, увеличить gauge

### Проблема

Glow-эффект (blur 36 dp на копии активной дуги) сейчас рисуется внутри того же Canvas, что и сам gauge. Поскольку Canvas ограничен размерами `aspectRatio(1f).padding(24.dp)`, размытие отрезается границами и видны жёсткие края по бокам.

### Ожидаемое поведение

- Окно (контейнер) с gauge занимает **всю ширину экрана** (с учётом системных insets).
- Gauge увеличен по высоте — он должен доминировать на главном экране.
- Glow по периметру не обрезается, выглядит как мягкое сияние, выходящее за пределы дуги.

### Как делать

В файле `app/src/main/java/com/kuzam/kuzzzmometer/ui/components/NoiseGauge.kt`:

1. **Убрать внутренний `padding(24.dp)`** в корневом `Box` (или сделать его существенно меньше — 4–8 dp).
2. **Расширить glow-Canvas** относительно основного:
   - Один из подходов: обернуть основной Canvas в `Box`, а glow Canvas сделать через `Modifier.matchParentSize().padding(-24.dp)` (отрицательный padding не поддерживается напрямую — используйте `.layout` modifier с увеличенным constraint).
   - Альтернативно: использовать `Modifier.graphicsLayer { renderEffect = BlurEffect(36f, 36f) }` поверх Canvas — он работает на уровне композиции и не клипит.
   - Или: уменьшить `blur` с 36 dp до 16–20 dp и добавить запас в `aspectRatio` (например, считать gauge как 1.15 от ширины).
3. **Убрать `aspectRatio(1f)`** из NoiseGauge или вынести его в callsite. В вызывающем коде (`MainScreen.PortraitContent`) gauge должен иметь:
   - `Modifier.fillMaxWidth().heightIn(min = 360.dp)` — по высоте больше квадрата.
   - В ландшафте — `fillMaxHeight()`.
4. В `MainScreen.PortraitContent`:
   - Убрать `widthIn(max = 480.dp)` для gauge — пусть растёт до краёв (для планшетов, возможно, поднять до 720 dp).
   - Уменьшить горизонтальные padding с 20 dp до 8–12 dp, чтобы оставить больше места.
   - Перенести `AppHeader` ближе к статус-бару, gauge — выше центра.

### Критерий приёмки

При запуске на телефоне портрет: gauge на ширину экрана, glow видно полностью без обрезки, неоновое свечение мягко уходит в фон со всех сторон.

---

## Задача 2. Калибровка dB — показания не соответствуют реальности

### Проблема

Текущая формула: `dB = 20 * log10(rms) + calibrationOffsetDb`, где `rms` — RMS значений PCM 16-bit (диапазон −32768..32767), `calibrationOffsetDb = 18`. Это даёт «псевдо-dB» без привязки к реальному SPL: число показывает «громче-тише», но числовое значение не соответствует профессиональному шумомеру.

### Ожидаемое поведение

Показания совпадают (с погрешностью ±3–5 dB) с эталонным шумомером в типовых сценариях:

| Сценарий | Эталон, dB |
|---|---|
| Глубокая тишина (анэхо-камера) | 0–20 |
| Тихая комната ночью | 25–35 |
| Тихий офис, шёпот в 1 м | 30–40 |
| Обычная речь в 1 м | 55–65 |
| Громкая речь, оживлённый бар | 70–80 |
| Метро, дорожный шум близко | 80–90 |
| Концерт, отбойный молоток | 95–110 |

### Как делать

В `app/src/main/java/com/kuzam/kuzzzmometer/audio/NoiseMeter.kt`:

1. **Перевести расчёт через dBFS → dBSPL:**
   ```kotlin
   private fun rmsToDb(rms: Double): Float {
       if (rms < 1.0) return MIN_DB
       val dbFs = 20.0 * log10(rms / 32768.0)   // -∞ .. 0
       val dbSpl = dbFs + REFERENCE_DBSPL_FOR_FULL_SCALE
       return dbSpl.toFloat()
   }
   ```
   `REFERENCE_DBSPL_FOR_FULL_SCALE` — константа калибровки. По индустриальному стандарту цифрового аудио 0 dBFS на микрофоне ≈ 94 dB SPL. Это даёт реалистичные показания «из коробки».
2. **Удалить старый `DEFAULT_CALIBRATION_DB = 18f` или установить его в 0** — теперь сдвиг не нужен (он встроен в `REFERENCE_DBSPL_FOR_FULL_SCALE`). Поле `calibrationOffsetDb` оставить — оно нужно для пользовательской калибровки в настройках.
3. **Эмпирическая подгонка:** на физическом устройстве (не эмулятор) проверить:
   - Выключенный микрофон в тихой комнате должен давать 25–35 dB.
   - Обычная речь у микрофона на расстоянии 30 см — 60–70 dB.
   - Если значения занижены/завышены — подобрать `REFERENCE_DBSPL_FOR_FULL_SCALE` (типичные значения для смартфонов: 90–100).
4. **Per-device калибровка** (опционально, для версии 1.2): отдельный экран «Калибровка», где пользователь подносит телефон к эталонному источнику (или приложению-генератору) и подтверждает истинный уровень.

### Критерий приёмки

В тихой комнате показания держатся в 25–40 dB. Громкая речь у микрофона — 65–80 dB. Резкие пики (хлопок) — кратковременно 90+. Эти границы совпадают с показаниями любого бесплатного шумомера-приложения для верификации.

---

## Задача 3. Экран настроек

### Что нужно настраивать

1. **Порог срабатывания предупреждения** — выбор из значений: 80, 85, 90, 95, 100, 105, 110 dB.
2. **Громкость голосовых предупреждений** — отдельная от системной, с возможностью выкрутить **громче** системного максимума (через программный gain).
3. **Список фраз** для голосовых предупреждений (см. задачу 4) с возможностью включать/выключать стандартные и добавлять свои.

### Навигация и расположение

- На главном экране сверху-справа добавить иконку шестерёнки (нарисовать в `Glyphs.kt` через Canvas, как уже сделано для Mic/Warning).
- По нажатию — открывать экран `SettingsScreen` через `androidx.navigation:navigation-compose` (добавить зависимость) **или** как `ModalBottomSheet` (Material 3) — выбрать на свой вкус, второй вариант проще.
- Стилистика — та же тёмная неоновая, что и на главном экране.

### Хранилище настроек

`androidx.datastore:datastore-preferences` (новая зависимость в `libs.versions.toml`).

Структура:
```kotlin
data class SettingsState(
    val thresholdDb: Int = 80,
    val voiceVolume: Float = 1.0f,         // 0.0..2.0, где 1.0 = system max
    val voiceEnabled: Boolean = true,
    val phrases: List<String> = DefaultPhrases,
)
```

Класс `SettingsRepository` оборачивает DataStore, отдаёт `Flow<SettingsState>` и принимает `suspend update*`.

### Реализация UI селектора порога

Лучший выбор для «свайп слева-направо» из 7 значений — **горизонтальная карусель** на основе `androidx.compose.foundation.pager.HorizontalPager` с `snapPosition = SnapPosition.Center`. Каждый «слайд» — крупное число dB, активное по центру, соседние — приглушённые.

Альтернативы (упомянуть в коде, выбрать одно):
- `SegmentedButtonRow` (Material 3) — компактнее, но не «крутится».
- Кастомный `WheelPicker` — красивее, но дольше делать.

Псевдокод HorizontalPager:
```kotlin
val pagerState = rememberPagerState(
    initialPage = thresholds.indexOf(currentThreshold),
    pageCount = { thresholds.size }
)
HorizontalPager(
    state = pagerState,
    pageSpacing = 0.dp,
    contentPadding = PaddingValues(horizontal = (LocalConfiguration.current.screenWidthDp.dp - 96.dp) / 2),
) { page ->
    val isCurrent = pagerState.currentPage == page
    Text(
        text = "${thresholds[page]}",
        fontSize = if (isCurrent) 64.sp else 36.sp,
        color = if (isCurrent) NeonCyan else TextDim,
    )
}
LaunchedEffect(pagerState.currentPage) {
    repo.setThresholdDb(thresholds[pagerState.currentPage])
}
```

### Реализация селектора громкости

`androidx.compose.material3.Slider` с диапазоном `0f..2f`, делениями на 0.25f. На шкале отметка «system max» в положении 1.0 — визуально подсветить.

Для воспроизведения **громче** системного максимума:
1. Базовая громкость через `STREAM_ALARM` или `STREAM_MUSIC` (для алармов система меньше «душит»).
2. Программный gain через `AudioTrack` с настраиваемым `setVolume(0f..1f)` для значений 0..1, и через **повторное микширование сигнала** с amplification > 1 для значений 1..2.
3. Альтернатива: использовать `LoudnessEnhancer` (`android.media.audiofx.LoudnessEnhancer`), который применяет постоянный gain в миллибелах. `enhancer.setTargetGain((extraGain * 1000).toInt())` — даёт +N dB к выходному сигналу.

> Важно: предупредить пользователя в подсказке, что громкость выше 100% может искажать звук и быть болезненной в наушниках.

### Список фраз

UI: `LazyColumn` с фразами, у каждой — `Switch` (включена/выключена) и иконка-крестик (удалить, только для пользовательских). Внизу — поле ввода и кнопка «Добавить».

Хранение: `Set<String>` (включённые фразы) и `List<String>` (все фразы) в DataStore.

### Критерий приёмки

- Открывается экран настроек, изменения сохраняются между запусками.
- Свайп по карусели меняет порог с тактильным кликом (`HapticFeedback.LongPress`).
- Слайдер громкости меняет громкость TTS в реальном времени (можно тут же нажать «Тест» — воспроизвести произвольную фразу).
- Можно добавлять и удалять кастомные фразы.

---

## Задача 4. Голосовые предупреждения через TTS

### Что нужно

При срабатывании предупреждения (см. задачу 5) приложение **озвучивает голосом** одну из фраз — случайно выбранную из активного списка.

Стандартный список фраз (русский):
- «ТИШЕ!»
- «ТИШЕ, БЛЯ!»
- «ТИШЕ! Шелест шин проезжающих машин!»
- «ЗАЕБАЛ ОРАТЬ, КОЖАНЫЙ МЕШОК!»

> Контент содержит обсценную лексику. Это осознанное решение продукта. В настройках добавить переключатель «Цензурный режим» (если включён — использовать только мягкие фразы), по умолчанию — выключен.

### Реализация

1. Класс `VoiceWarningPlayer` (новый файл `audio/VoiceWarningPlayer.kt`):
   ```kotlin
   class VoiceWarningPlayer(context: Context) {
       private val tts = TextToSpeech(context, ::onInit)
       private var ready = false
       private var loudnessEnhancer: LoudnessEnhancer? = null

       private fun onInit(status: Int) {
           if (status == TextToSpeech.SUCCESS) {
               tts.language = Locale("ru", "RU")
               // Настроить аудио-стрим
               tts.setAudioAttributes(
                   AudioAttributes.Builder()
                       .setUsage(AudioAttributes.USAGE_ALARM)
                       .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                       .build()
               )
               ready = true
           }
       }

       fun setVolume(volume: Float) { /* 0..2, через LoudnessEnhancer */ }

       fun speak(phrase: String) {
           if (!ready) return
           val params = Bundle().apply {
               putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0f, 1f))
           }
           tts.speak(phrase, TextToSpeech.QUEUE_FLUSH, params, "warn-${System.currentTimeMillis()}")
       }

       fun shutdown() { tts.shutdown() }
   }
   ```
2. В `MainViewModel`:
   - Инжектировать `VoiceWarningPlayer` (через AndroidViewModel + applicationContext, либо через простой DI).
   - При триггере предупреждения: `voicePlayer.speak(phrases.random())`.
   - Проверять флаг `voiceEnabled` из настроек.
3. Громче системного максимума — через `LoudnessEnhancer`, прикреплённый к audio session, который TTS выдаёт. TTS отдаёт `audioSessionId` через callback `UtteranceProgressListener.onAudioAvailable` — здесь сложно. Проще:
   - Перенаправить TTS в файл (`tts.synthesizeToFile`) → проиграть через `MediaPlayer`/`ExoPlayer` с прикреплённым `LoudnessEnhancer`. Этот вариант надёжнее работает на всех устройствах.

### Локализация

Если язык системы не русский — фразы озвучиваются на доступном языке. Для английского предложить дефолтные фразы (например: «QUIET!», «KEEP IT DOWN!», «PIPE DOWN, MEATBAG!», «SHUSH!»). Логика выбора: если `Locale.getDefault().language == "ru"` → русский набор, иначе → английский.

### Критерий приёмки

При срабатывании предупреждения телефон громко (даже на минимальной системной громкости, если выкручена громкость в приложении) произносит случайную фразу. В настройках можно отключить голос совсем, оставив только баннер и пульсацию.

---

## Задача 5. Умное определение «громкого голоса» (а не пика и не громкого фона)

### Проблема

Сейчас триггер: `db >= WARNING_THRESHOLD_DB` + троттлинг 8 секунд. Это даёт ложные срабатывания на:
- Кратковременные пики (хлопок дверью, проехавшая машина, кашель).
- Ровный громкий фон (бар, вокзал) — приложение постоянно орёт, хотя «всё нормально».

Цель: предупреждать **только когда конкретный человек говорит громче, чем общий фон**.

### Концепция

В реальном времени поддерживать две оценки уровня:
- **Baseline** (фон) — медленно адаптируется, отражает «обычную» громкость окружения за последние 30 секунд.
- **Foreground** (текущий уровень) — быстро адаптируется, показывает, что происходит прямо сейчас.

**Триггер:** Foreground превышает Baseline на ≥ Δ дБ И превышает абсолютный пользовательский порог И длится ≥ T секунд.

### Алгоритм (псевдокод)

```kotlin
class NoiseAnalyzer(
    private val absoluteThresholdDb: Float,  // из настроек
    private val deltaOverBaselineDb: Float = 8f,
    private val sustainSeconds: Float = 1.2f,
) {
    private val baselineWindowSec = 30f
    private val foregroundWindowSec = 0.5f

    private var baselineDb: Float = 40f
    private var foregroundDb: Float = 40f
    private var elevatedSinceMs: Long = 0L

    fun update(instantDb: Float, deltaTimeMs: Long): TriggerResult {
        // Скользящие средние
        val baseAlpha = deltaTimeMs / 1000f / baselineWindowSec
        val fgAlpha = deltaTimeMs / 1000f / foregroundWindowSec

        // Baseline обновляется только когда foreground НЕ повышен (чтобы не подтянуть baseline вверх)
        if (foregroundDb < baselineDb + deltaOverBaselineDb) {
            baselineDb = baselineDb + baseAlpha * (instantDb - baselineDb)
        }
        foregroundDb = foregroundDb + fgAlpha * (instantDb - foregroundDb)

        val isElevated =
            foregroundDb >= absoluteThresholdDb &&
            foregroundDb >= baselineDb + deltaOverBaselineDb

        val now = System.currentTimeMillis()
        return if (isElevated) {
            if (elevatedSinceMs == 0L) elevatedSinceMs = now
            val sustained = (now - elevatedSinceMs) >= (sustainSeconds * 1000).toLong()
            if (sustained) TriggerResult.Trigger else TriggerResult.Watching
        } else {
            elevatedSinceMs = 0L
            TriggerResult.Idle
        }
    }
}
```

### Дополнительно (по желанию, плюс к надёжности)

1. **Voice Activity Detection (VAD).** Простая эвристика: голос имеет много энергии в полосе 300–3400 Hz. Применить полосовой фильтр к PCM (Goertzel или БПФ через `kotlin-numerics`/`numpy-style` библиотеку), и срабатывать только если энергия в речевой полосе тоже выросла относительно baseline. Это отсечёт музыку с басом.
2. **Минимальная длительность baseline.** Если приложение запущено меньше 10 секунд, baseline ещё не «прогрелся» — не срабатывать вообще. Иначе первая громкая фраза после старта всегда будет ложной.
3. **Cooldown:** после срабатывания не реагировать ещё ≥ 6 секунд (чтобы голосовое предупреждение не накладывалось на следующее).

### Где править

1. Новый файл `domain/NoiseAnalyzer.kt` (или `audio/NoiseAnalyzer.kt`) с описанной логикой.
2. В `MainViewModel`:
   - Удалить простой троттлинг с `WARNING_THRESHOLD_DB`.
   - Создать `NoiseAnalyzer`, передавать ему каждый `NoiseSample.db`.
   - На `TriggerResult.Trigger` — поднимать `_showWarning`, вызывать `voicePlayer.speak(...)`.
3. Constants `deltaOverBaselineDb`, `sustainSeconds` — вынести в настройки (продвинутые) или оставить хардкодом для MVP+.

### Критерий приёмки

- Сидя в тишине, рядом проезжает мотоцикл (резкий пик 1–2 с) — приложение не орёт.
- В баре с громким фоном (стабильно 75–80 dB), пока никто не говорит выше фона — тихо.
- В баре кто-то рядом начинает громко (85+ dB) говорить дольше ~1.5 с — приложение срабатывает.
- После срабатывания и возврата фона к норме счётчик сбрасывается.

---

## Зависимости, которые нужно добавить

В `gradle/libs.versions.toml`:

```toml
[versions]
datastore = "1.1.1"
navigationCompose = "2.8.4"   # если выберете Navigation Compose

[libraries]
androidx-datastore-preferences = { group = "androidx.datastore", name = "datastore-preferences", version.ref = "datastore" }
androidx-navigation-compose = { group = "androidx.navigation", name = "navigation-compose", version.ref = "navigationCompose" }
```

В `app/build.gradle.kts`:

```kotlin
implementation(libs.androidx.datastore.preferences)
implementation(libs.androidx.navigation.compose) // если решите использовать
```

---

## Порядок реализации (рекомендуемый)

1. **Калибровка dB** (задача 2) — без правильных чисел всё остальное бессмысленно.
2. **Glow и размер gauge** (задача 1) — UX-блокер, делает приложение нормальным на вид.
3. **Умный триггер** (задача 5) — переписать MainViewModel-триггер на NoiseAnalyzer.
4. **Экран настроек** (задача 3) — каркас + хранилище DataStore.
5. **Голосовые предупреждения** (задача 4) — TTS-плеер, интеграция с триггером и настройками.

---

## Что вне рамок этой итерации

- App Widget на рабочий стол (отложено).
- Экспорт/запись лога сессий (отложено).
- График истории за сессию (можно добавить позже).
- A-взвешивание (dBA) — отдельная задача после стабилизации SPL-калибровки.

---

## Open questions

1. Цензурный режим включён или выключен по умолчанию?
2. Голосовые фразы для английской локали — генерировать аналоги «жёсткого» тона или ограничиться нейтральными «QUIET!»?
3. Делать `LoudnessEnhancer` (требует Android 4.1+ — у нас уже OK) или ограничиться громкостью 0..1 без overshoot?
