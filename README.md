# TerraK

[Скачать APK 2.1.0 · Download](https://github.com/ermolajkinv-creator/Glade/releases/tag/v2.1.0) · [English](#english) · [GPL-3.0](LICENSE)

Лаунчер для Android 8 и новее. TerraK продолжает Glade Home. Установи обновление поверх TerraK 2.0 или Glade Home 1.1–1.3, чтобы сохранить виджеты, папки, ярлыки и избранное. Тестовый Glade 1.0 использует другой пакет и остаётся отдельно.

**Попробовать** можно из списка приложений. Чтобы заменить основной рабочий стол, открой **шестерёнку → Стол → Выбрать основной лаунчер → TerraK**. Та же кнопка позволяет вернуться к прежнему лаунчеру.

<p>
  <img src="docs/phone.png" height="340" alt="Телефон" />
  <img src="docs/fold.png" height="340" alt="Вертикальный сгиб" />
  <img src="docs/studio.png" height="340" alt="Студия TerraK" />
</p>

*Снимки с тестовыми приложениями.* [Полностью раскрытый экран](docs/unfolded.png) · [Горизонтальный сгиб](docs/tabletop.png) · [Настройка значка](docs/icon.png)

## Как настроить рабочий стол

Нажми шестерёнку, проведи вниз на свободном месте или удерживай его и выбери **Студия TerraK**. Выбери **Стол → Pixel → Применить** для нового оформления. После обновления сохраняются заданная форма иконок, цвет и обои. **Классика** возвращает коралловый фон и часы-цветок.

| Вкладка | Возможности |
| --- | --- |
| Стол | Пресеты, фон «Туман», три градиента и системные обои. Сводка с датой, зарядом и ближайшим будильником, часы-цветок, цифровые часы или пустая верхняя часть. |
| Иконки | Стеклянный блик и пружинящая анимация при касании. Восемь масок, размеры от 40 до 92 dp, подписи от 10 до 16 sp. Системные цвета Android 12+, шесть акцентов или свой HEX. |
| Сетка | Плитки или список, отдельные подписи в меню, настройки сеток рабочего стола и папок. От трёх до шести мест в доке, поиск, прозрачность дока и недавние приложения. |
| Жесты | Двойное касание и свайп вниз на свободном месте открывают поиск или выбранное меню. Доступны обычные и быстрые переходы, а также отключение анимации лаунчера. |
| Fold | Размер значков и две сетки внутреннего экрана. Предпросмотр обеих раскладок. Режимы «Авто», «Одна панель», «Две панели» и смена сторон. |

Чтобы запомнить свой вариант оформления, нажми **Сохранить как «Мой стиль» → Применить**. Пресеты сохраняют твои жесты, выбор режима Fold, скорость анимаций и настройку истории.

## Приложения и виджеты

- Проведи вверх или нажми сетку внизу, чтобы открыть все приложения. Касание строки поиска сразу открывает клавиатуру. Справа от поиска можно переключаться между сеткой и списком.
- Удерживай приложение на рабочем столе, в папке или в меню. Нажми **Настроить значок**, чтобы изменить имя, размер и форму. Поиск понимает оба названия. Чтобы вернуться к оформлению темы, нажми **Сбросить → Применить**.
- Нажми **+** в поиске либо перетащи значок из списка на рабочий стол. Перетаскивание одного ярлыка на другой создаёт папку. Нажми название открытой папки, чтобы переименовать её. Удерживай значок внутри, чтобы вынести его из папки. В сетке до 120 ячеек.
- Нажми пустое место в доке для выбора приложения. Удерживай избранное для замены или удаления из дока. При уменьшении числа мест скрытые значки сохраняются.
- Нажми **+** рядом с шестерёнкой или удерживай свободное место и выбери **Добавить виджет**. Android может запросить согласие, затем открыть настройки виджета. Меню **⋮** меняет высоту (96–400 dp), порядок и позволяет убрать виджет. Доступно до 12 виджетов.
- Отключение **Сетка → Недавние приложения** с последующим нажатием **Применить** очищает локальный список. В нём до шести приложений, открытых через TerraK.

## Складные экраны

В режиме **Авто** разверни телефон полностью, чтобы получить единый рабочий стол. Сдвинь ярлык на свободное место и сложи устройство. На внешнем экране он останется на старом месте. Добавление и удаление приложений на столе, содержимое папок и набор виджетов общие. TerraK сохраняет позиции ярлыков и размеры виджетов отдельно для каждого экрана.

На вкладке **Fold → Внутренний экран** укажи размер значков (40–92 dp) и число колонок на столе и в меню (авто или 4–10). При нехватке места лаунчер подгонит сетку под доступную ширину. На широком столе можно поставить два виджета в ряд. Нажми **⋮ → На всю ширину**, чтобы занять оба места.

При частичном сгибе сводка и виджеты переходят на одну панель, приложения и док на другую. Панели могут располагаться рядом или друг над другом. Их можно поменять местами. Расположение сгиба и состояние устройства сообщает Jetpack WindowManager. Если этих данных нет, TerraK включает внутреннюю раскладку для окон от 600 × 440 dp, включая планшеты. Вручную разделить рабочий стол можно от 480 dp в ширину. Если панель слишком узкая, TerraK оставит одно рабочее пространство.

## English

TerraK is the next version of Glade Home. Install the signed APK over TerraK 2.0 or Glade Home 1.1–1.3 for an in-place update. Your existing wallpaper, icon choices, shortcuts, folders, widgets and favorites carry over. The original debug app uses a separate package.

Open **TerraK Studio → Home → Pixel → Apply** to switch to the new design. The gear, a downward swipe, or a long press on empty space opens customization. To use TerraK as your default, select **Home → Choose default launcher**.

- Use the dock search field to type, or swipe up to browse. Drag an app onto the desktop or onto another shortcut to create a folder. Long press to manage a shortcut. Use the top **+** to add Android widgets.
- Choose your header, shape, size, colors, labels, grids and dock. Save a personal preset alongside Pixel and Classic. Bind swipe down and double tap, and choose a transition speed.
- Long press a shortcut on the desktop, inside a folder or in the drawer to customize its name, size and shape. Search matches the original name and the alias. Switch between grid and list using the button next to search. Glass highlights and spring feedback are optional.
- **Fold → Inner display** controls icon size and both grids. Each display remembers its shortcut positions and widget dimensions. The two displays share shortcuts, folder contents and widget IDs. On wide desktops widgets can share a row or span both columns.
- Auto uses one workspace when fully open. When a half-open posture or display gap is reported, widgets and apps move to separate panes around the hinge if there is enough space. Swap the panes for left-handed or tabletop use. Without hinge data, windows at least 600 × 440 dp use the inner layout. Dual panes can be selected manually at 480 dp wide.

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
