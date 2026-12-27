# Kuzmetr

Шумомер для Android. Показывает уровень шума в реальном времени и предупреждает голосом или баннером, когда становится слишком громко.

**[Предложить идею](https://github.com/noisoba/Kuzmeter/issues/new?template=01-idea.yml)** · **[Сообщить об ошибке](https://github.com/noisoba/Kuzmeter/issues/new?template=02-bug.yml)** · [Все обращения](https://github.com/noisoba/Kuzmeter/issues)

Если похожая идея уже есть, поставьте 👍 или напишите в комментариях, как вы будете пользоваться этой функцией. Все обращения публичны. Не прикладывайте записи разговоров и скриншоты с личными данными.

**English** · Kuzmetr is a sound level meter for Android with voice and on-screen alerts. [Suggest a feature](https://github.com/noisoba/Kuzmeter/issues/new?template=01-idea.yml) or [report a bug](https://github.com/noisoba/Kuzmeter/issues/new?template=02-bug.yml). All posts are public. Please leave out personal details and audio recordings.

## Как работают предупреждения

- **Простой dB** срабатывает, когда уровень шума превышает заданный порог.
- **Умный голос** учитывает фоновый шум и реагирует на продолжительную громкую речь.

В настройках можно выбрать порог, голос и громкость предупреждений. На главном экране видны текущий уровень шума, спектр и статистика за сеанс.

Показания ориентировочные. Чувствительность микрофона зависит от устройства.

## Сборка и запуск

1. Откройте проект в Android Studio и дождитесь синхронизации Gradle.
2. Запустите сборку `debug` на устройстве с Android 12 (API 31) или новее.
3. Разрешите доступ к микрофону. Для проверки измерений лучше использовать реальный телефон.

Для сборки из корня проекта используйте `./gradlew assembleDebug`, для запуска модульных тестов — `./gradlew testDebugUnitTest`.

## Исходный код

Приложение написано на Kotlin с Jetpack Compose и Material 3. Настройки хранятся в DataStore.

- [NoiseMeter.kt](app/src/main/java/com/kuzma/metr/audio/NoiseMeter.kt) — получение звука через AudioRecord, расчёт уровня и сглаживание показаний.
- [NoiseAnalyzer.kt](app/src/main/java/com/kuzma/metr/domain/NoiseAnalyzer.kt) — анализ голоса на фоне окружающего шума.
- [MainScreen.kt](app/src/main/java/com/kuzma/metr/ui/main/MainScreen.kt) — индикатор, спектр и статистика.
- [SettingsScreen.kt](app/src/main/java/com/kuzma/metr/ui/settings/SettingsScreen.kt) — управление предупреждениями и языком приложения.

Первоначальные требования описаны в [ТЗ](TZ.md) и [ТЗ для версии 1.1](TZ-v1.1.md).

## Обработка звука

Шумомер обрабатывает звук на устройстве в реальном времени и не сохраняет аудиозаписи. В проект подключены Firebase Analytics, Crashlytics и Remote Config.
