# TerraK

[Скачать APK 2.0.0 · Download](https://github.com/ermolajkinv-creator/Glade/releases/tag/v2.0.0) · [English](#english) · [GPL-3.0](LICENSE)

Лаунчер для Android 8 и новее. TerraK продолжает Glade Home. Установи обновление поверх Glade Home 1.1–1.3, чтобы сохранить виджеты, папки, ярлыки и избранное. Тестовый Glade 1.0 использует другой пакет и остаётся отдельно.

**Попробовать** можно из списка приложений. Чтобы заменить основной рабочий стол, открой **шестерёнку → Стол → Выбрать основной лаунчер → TerraK**. Та же кнопка позволяет вернуться к прежнему лаунчеру.

<p>
  <img src="docs/phone.png" height="340" alt="Телефон" />
  <img src="docs/fold.png" height="340" alt="Раскрытый складной экран" />
  <img src="docs/studio.png" height="340" alt="Студия TerraK" />
</p>

*Снимки интерфейса с тестовыми приложениями. На твоём рабочем столе будут свои ярлыки.*

## Как настроить рабочий стол

Нажми шестерёнку, проведи вниз на свободном месте или удерживай его и выбери **Студия TerraK**. Выбери **Стол → Pixel → Применить** для нового оформления. После обновления сохраняются заданная форма иконок, цвет и обои. **Классика** возвращает коралловый фон и часы-цветок.

| Вкладка | Возможности |
| --- | --- |
| Стол | Пресеты, фон «Туман», три градиента и системные обои. Сводка с датой, зарядом и ближайшим будильником, часы-цветок, цифровые часы или пустая верхняя часть. |
| Иконки | Восемь масок, размеры от 40 до 92 dp, подписи от 10 до 16 sp. Системные цвета Android 12+, шесть акцентов или свой HEX. |
| Сетка | Раздельные настройки рабочего стола, списка и папок. От трёх до шести мест в доке, поиск, прозрачность дока и недавние приложения. |
| Жесты | Двойное касание и свайп вниз на свободном месте открывают выбранное меню. Доступны обычные и быстрые переходы, а также отключение анимации лаунчера. |
| Fold | Авто, одна или две панели, смена сторон и предпросмотр. |

Чтобы запомнить свой вариант оформления, нажми **Сохранить как «Мой стиль» → Применить**. Пресеты сохраняют твои жесты, выбор режима Fold, скорость анимаций и настройку истории.

## Приложения и виджеты

- Проведи вверх или нажми сетку внизу, чтобы открыть все приложения. Касание строки поиска сразу открывает клавиатуру. Удерживай приложение для добавления, просмотра сведений или системного удаления.
- Нажми **+** в поиске либо перетащи значок из списка на рабочий стол. Перетаскивание одного ярлыка на другой создаёт папку. Нажми название открытой папки, чтобы переименовать её. Удерживай значок внутри, чтобы вынести его из папки. В сетке до 120 ячеек.
- Нажми пустое место в доке для выбора приложения. Удерживай избранное для замены или удаления из дока. При уменьшении числа мест скрытые значки сохраняются.
- Нажми **+** рядом с шестерёнкой или удерживай свободное место и выбери **Добавить виджет**. Android может запросить согласие, затем открыть настройки виджета. Меню **⋮** меняет высоту (96–400 dp), порядок и позволяет убрать виджет. Доступно до 12 виджетов.
- Отключение **Сетка → Недавние приложения** с последующим нажатием **Применить** очищает локальный список. В нём до шести приложений, открытых через TerraK.

## Складные экраны

На внешнем экране рабочий стол занимает одну панель. При раскрытии устройства сводка и виджеты могут перейти на одну сторону, значки, поиск и док на другую. Перестановка панелей сохраняется. Раскладка общая, переносить ярлыки заново не нужно.

TerraK получает положение сгиба через Jetpack WindowManager. Для горизонтального сгиба доступны верхняя и нижняя панели. При отсутствии данных о сгибе режим «Авто» разделяет окно от 600 × 440 dp, а режим «Две панели» работает от 480 dp в ширину. Если места мало, лаунчер оставляет одну панель. Положение сгиба зависит от поддержки устройства.

## English

TerraK is the next version of Glade Home. Install the signed APK over Glade Home 1.1–1.3 for an in-place update. Your existing wallpaper, icon choices, shortcuts, folders, widgets and favorites carry over. The original debug app uses a separate package.

Open **TerraK Studio → Home → Pixel → Apply** to switch to the new design. The gear, a downward swipe, or a long press on empty space opens customization. To use TerraK as your default, select **Home → Choose default launcher**.

- Use the dock search field to type, or swipe up to browse. Drag an app onto the desktop or onto another shortcut to create a folder. Long press to manage a shortcut. Use the top **+** to add Android widgets.
- Choose your header, shape, size, colors, labels, grids and dock. Save a personal preset alongside Pixel and Classic. Bind swipe down and double tap, and choose a transition speed.
- Fold mode places widgets and apps on separate, swappable panes of a shared workspace. WindowManager reports vertical and horizontal fold features on supported devices. Without fold data, Auto uses two panes at 600 × 440 dp or larger. Two panes can be requested at 480 dp wide. Small cover screens use one pane.

## Build and privacy

Use JDK 17 or 21, Android SDK 35 and the included Gradle wrapper.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The unsigned release APK is in `app/build/outputs/apk/release/app-release-unsigned.apk`. Sign personal builds with your own key. The release package remains `dev.glade.launcher.home` for update compatibility. The debug package is `dev.glade.launcher`. No keys are included.

TerraK lists launchable activities for the current Android user. Work profiles and private spaces are outside its scope. The launcher has no Internet permission. Preferences, icon choices, component names, widget IDs and up to six recently launched entries stay on the device. Disabling recent apps clears those entries. Android handles removal and widget consent. Before Play distribution, review eligibility for QUERY_ALL_PACKAGES and REQUEST_DELETE_PACKAGES. This independent project uses Kotlin, Compose and Android APIs. It requires neither root nor any vendor customization service.

## License

TerraK builds on Glade Home and remains free software under the [GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`). It comes without warranty. The Gradle wrapper and third-party dependencies retain their respective licenses.
