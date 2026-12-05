# VoltGrid — нативный Android-монитор зарядки (BatteryManager + Виджет)

## Что внутри
- `BatteryTelemetry.kt` — прямое чтение аппаратных датчиков через `android.os.BatteryManager`:
  - `BATTERY_PROPERTY_CURRENT_NOW` (сила тока в А) и `EXTRA_VOLTAGE` (напряжение в В) → реальная мощность **W = V × A**
  - `computeChargeTimeRemaining()` (Android 9+) + расчёт остатка времени до **100%**
  - Отслеживание набранных процентов за текущую сессию (`+%`)
- `VoltGridWidgetProvider.kt` — системный виджет на рабочий стол Android на английском языке (`Charging Power`, `Time to 100%`, `Battery`, `Limit`).
- `BatteryMonitorService.kt` — фоновый сервис обновления виджета и звукового/push-оповещения при достижении лимита (50–100%).

## Как собрать APK

### Способ 1: Через Android Studio на ПК
1. Распакуйте папку `voltgrid-android`.
2. Откройте её в **Android Studio** (File → Open → выберите `voltgrid-android`).
3. Дождитесь синхронизации Gradle.
4. В верхнем меню нажмите **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
5. Скопируйте готовый `app/build/outputs/apk/debug/app-debug.apk` на телефон и установите.

### Способ 2: В облаке без Android Studio (через GitHub Actions)
1. Создайте новый репозиторий на GitHub и загрузите туда содержимое папки `voltgrid-android` (включая скрытую папку `.github/workflows/build-apk.yml`).
2. Откройте вкладку **Actions** на GitHub → запустите workflow **Build VoltGrid Android APK**.
3. Скачайте готовый `VoltGrid-debug-apk` прямо из раздела Artifacts на телефон.

## Как добавить английский виджет на рабочий стол Android
1. Установите APK и один раз откройте приложение **VoltGrid**.
2. На главном экране телефона зажмите пустое место → выберите **Виджеты** → найдите **VoltGrid Charging Widget**.
3. Перетащите виджет на рабочий стол (он показывает мощность в **W** и **Time to 100%** на английском).
