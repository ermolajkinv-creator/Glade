# Glade Home

[Скачать APK 1.1.0 · Download for Android](https://github.com/ermolajkinv-creator/Glade/releases/tag/v1.1.0) · [Glade 1.0 debug](https://raw.githubusercontent.com/ermolajkinv-creator/Glade/eec6c6fe1b412a3edfd5b8fb4ae3249e61c2dcab/Glade-debug.apk)

Лаунчер для Android 8 и новее. Glade Home устанавливается рядом с тестовым Glade 1.0. У каждой версии своё избранное. Можно попробовать лаунчер, не меняя основной рабочий стол.

## Как настроить

1. Нажми шестерёнку или удерживай свободное место на рабочем столе. Включи **Перекрасить иконки**. Цвета системы зависят от палитры Android 12 и новее. На старых версиях по умолчанию используется зелёная палитра Glade.
2. Выбери готовый оттенок или нажми **Свой цвет** и введи код, например `#4267C5`. Glade подберёт контрастную пару оттенков. Выбери форму и размер значков. Предпросмотр показывает приложения с телефона.
3. Настрой подписи, сетку и фон дока. Нажми **Применить**. Кнопка **Сбросить** возвращает стандартные настройки в предпросмотре. Избранное сохранится.
4. Нажми плюс в доке, чтобы добавить приложение. Удерживай его для замены или удаления из дока. Смахни вверх для поиска по приложениям.
5. Чтобы сделать Glade основным, открой шестерёнку → **Выбрать основной лаунчер** → **Glade Home**. Здесь же можно вернуть прежний лаунчер.

Оформление действует только внутри Glade. На Android 13 и новее лаунчер использует одноцветный значок, если приложение его предоставляет. Для остальных значков Glade создаёт двухцветный вариант локально. Мелкие детали сложных логотипов могут отличаться от оригинала. Чтобы вернуть исходные иконки, выключи перекраску.

## English

Glade Home is a Kotlin and Jetpack Compose launcher for Android 8.0 and newer. It uses Material You dynamic colors on Android 12+ with a green fallback. Themed icons use monochrome artwork on Android 13+ where available and a local two-tone conversion otherwise. The launcher works offline.

## Build and install

Use JDK 17 or 21, Android SDK Platform 35, Build Tools 35.0.0 and Platform Tools. Open the project in Android Studio or set ANDROID_HOME and run the following from the project directory.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Open Glade from your existing launcher to try it. To make it your home screen, tap the gear and **Choose default launcher → Glade Home**. Choose your previous launcher in the same menu to switch back. Menu names vary by device.

## Controls

- Tap the gear or long-press an empty area. Switch on **Themed icons** for two-tone icons in both the dock and the app drawer. Choose system colors, one of six swatches or your own RGB hex value. The selected hue produces light and dark shades to keep icons legible.
- Pick a circle, rounded square or tile when themed icons are on. Original mode preserves app artwork. Set icon size (40–64 dp), app names, a dock background, and an adaptive grid or 3–6 columns. Glade reduces the count if needed to fit the icons.
- The preview uses your favorites and fills any gaps with other apps. **Apply** saves on this device. **Cancel** or Back discards the preview. **Reset** restores the default draft without clearing favorites.
- Swipe up or tap the arrow to see apps. Search by any part of the name.
- Tap an empty dock slot to fill it. Long-press a favorite to replace or remove it. Choosing an existing favorite moves it to the selected slot.
- Long-press a drawer app for App Info or Uninstall. Android handles confirmation and may prevent removal of protected apps.

## Scope and distribution

The app queries MAIN/LAUNCHER activities for the current Android user, excluding Glade itself. It preserves separate launchable activities within one package. Work profiles and private spaces are outside this implementation. Dock choices are local component identifiers. The app has no network permission. It requests QUERY_ALL_PACKAGES for broad visibility and REQUEST_DELETE_PACKAGES for system-mediated removal. The manifest scopes a lint exception for QueryAllPackagesPermission to that declaration. Before Play distribution, review restricted-permission eligibility and declaration requirements. Consider scoped package visibility if broad access is unnecessary.

Release uses `dev.glade.launcher.home`, separate from the original debug package `dev.glade.launcher`. The two apps have independent settings. The unsigned build is at `app/build/outputs/apk/release/app-release-unsigned.apk`. Sign it with your own key for a personal build. Updates require the same package and signing certificate. No private keys are distributed with this project.

## Device checks before release

1. On API 26–30 and 31+, check wallpaper visibility, day/night contrast, date rollover, battery updates, rotation, large fonts and system navigation insets.
2. Open the drawer from blank space and over the dock. Check scrolling, keyboard dismissal, Back and Home. Launch two activities from the same package.
3. Move and remove favorites, restart the process and confirm the saved order. Install, update and remove a test app while Glade is active. Verify cancellation of uninstall leaves the app available.
4. Profile drawer scrolling and app refresh on a low-memory device with a large app library.

## License

Glade is free software distributed under the [GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`). It comes without warranty. The Gradle wrapper and third-party dependencies retain their respective licenses.
