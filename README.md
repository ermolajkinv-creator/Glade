# TerraK

[Скачать APK 2.3.2 · Download](https://github.com/ermolajkinv-creator/Glade/releases/tag/v2.3.2) · [English](#english) · [GPL-3.0](LICENSE)

Лаунчер для Android 8 и новее. TerraK продолжает Glade Home. Установи обновление поверх TerraK 2.0–2.3.1 или Glade Home 1.1–1.3, чтобы сохранить виджеты, папки, ярлыки и избранное. Тестовый Glade 1.0 использует другой пакет и остаётся отдельно.

**Попробовать** можно из списка приложений. Чтобы заменить основной рабочий стол, открой **шестерёнку → Стол → Выбрать основной лаунчер → TerraK**. Та же кнопка позволяет вернуться к прежнему лаунчеру.

<p>
  <img src="docs/phone.png" height="340" alt="Телефон" />
  <img src="docs/fold.png" height="340" alt="Вертикальный сгиб" />
  <img src="docs/studio.png" height="340" alt="Студия TerraK" />
</p>

*Снимки с тестовыми приложениями.* [Полностью раскрытый экран](docs/unfolded.png) · [Горизонтальный сгиб](docs/tabletop.png) · [Настройка значка](docs/icon.png)

## Меню для одной руки

<img src="docs/one-hand.png" height="420" alt="Нижнее меню с тестовыми приложениями и поиском" />

На высоком узком экране проведи вверх по рабочему столу. Меню откроется внизу. Над строкой поиска будут недавно открытые приложения. Кнопки переключения сетки и списка и закрытия меню находятся рядом с поиском. При вводе текста короткий список результатов располагается прямо над строкой.

Нажми на ручку меню или потяни её вверх, чтобы развернуть список. Повторное нажатие опускает меню. Если хочешь всегда открывать список на всю высоту, выключи **Студия TerraK → Сетка → Меню для одной руки** и нажми **Применить**. На широких и низких экранах меню занимает всю доступную высоту.

## Параллельные анимации

<p>
  <img src="docs/parallel.webp" height="384" alt="Переход из Музыки в Почту" />
  <img src="docs/gestures.png" height="384" alt="Жесты и предпросмотр эффекта в Студии" />
</p>

*Тест версии 2.3.1 показывает анимацию лаунчера с замедлением в четыре раза. «Музыка» сворачивается, затем тест нажимает «Почту». Окна Android в запись не входят.*

В версии 2.3.2 TerraK передаёт запуск в Android сразу при отпускании значка. Длительность анимации больше не влияет на момент передачи. Лаунчер запрашивает плавное появление окна за 90 мс. Прошивка и само приложение могут добавлять свои переходы.

Открой **Студия TerraK → Жесты → Анимации приложений**. Выбери «Из иконки», «Подъём» или «Проявление». Коснись миниатюры, чтобы повторить переход, затем нажми **Применить**. По умолчанию выбран первый эффект и длительность 220 мс. Ползунок меняет её от 140 до 320 мс. Режим «Быстро» делит время пополам.

При нажатии на значок приложения сетка и док отдаляются, обои приближаются, а значок раскрывается в цвете приложения. Вернувшись домой, можешь сразу открыть следующее приложение, пока предыдущее сворачивается. Выключатель «Анимация возврата» управляет этим эффектом отдельно.

На Fold переход остаётся в пределах выбранной панели. Android и оболочка телефона управляют окном самого приложения и могут изменить финальную часть перехода. Лаунчер использует значок приложения и не записывает содержимое чужих окон.

## TerraCode

Проведи **вправо по пустому месту рабочего стола**. На широком доке есть также кнопка со звездой. Напечатай вопрос в нижней строке или выбери **Чат**. TerraCode теперь встроен в TerraK. Устанавливать TerraOne и копировать текст в другое приложение не нужно.

<p>
  <img src="docs/assistant.png" height="340" alt="Быстрая панель TerraCode" />
  <img src="docs/commands.png" height="340" alt="Подтверждение таймера" />
  <img src="docs/macros.png" height="340" alt="Связь с MacroDroid" />
</p>

### Первый запуск чата

[Как выглядит выбор модели](docs/models.png)

1. Открой **Чат → Выбери модель**. Если доступен Gemini Nano, выбери AICore. На некоторых телефонах Android предложит загрузить модель.
2. Для локального GGUF на 64-битном ARM или x86 нажми **Скачать**. TerraK запросит подтверждение, загрузит [Qwen2.5 0.5B Instruct Q4_K_M](https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF) с Hugging Face и проверит SHA‑256. Это отдельная загрузка около 491 МБ. Для замены модели нужно место и под старый, и под новый файл.
3. Если уже есть совместимый файл, нажми **Импортировать GGUF** и выбери его через системный диалог. Поддерживаются одиночные файлы GGUF v2/v3 с шаблоном диалога (Instruct или Chat) и известными движку архитектурой и типами тензоров. Выбирай только проверенные файлы. Закрытое хранилище TerraOne не переносится автоматически.
4. Вернись к вопросу. Ответ генерируется на устройстве. На ARM64 можно включить попытку запуска на GPU через Vulkan. При ошибке инициализации движок пробует CPU. Доступность AICore, скорость и размер модели зависят от телефона.

Можно выбрать один из 12 режимов TerraCode или нажать **+** рядом с режимами и задать свои инструкции. Отправь отдельной строкой `/study`, `/plan`, `/code` или `/exit`, чтобы сменить режим или выйти из него. В памяти приложения остаются 12 последних пар сообщений. В новый запрос попадают до трёх последних пар с учётом длины. Корзина очищает историю после подтверждения.

### Команды без модели

| Что ввести в нижней строке | Что откроется |
| --- | --- |
| `Открой Telegram` | Список подходящих установленных приложений |
| `Таймер 5 минут`, `будильник 7:30`, `громкость 40%` | Подтверждение действия |
| `Открой Wi-Fi`, `открой Bluetooth` | Переход к системной панели после подтверждения |
| `(1350 + 450) / 3` | TerraCalculator с результатом |
| `Запиши купить молоко` | Редактор черновика TerraNotes |
| `Макрос Ночь` | Именованная привязка MacroDroid с подтверждением |

Кнопка микрофона использует системное распознавание речи. На поддерживаемых прошивках можно выбрать TerraCode в Android как цифрового помощника. Для команд используется заданный список действий. Ответ модели остаётся текстом и не выполняется как команда.

### MacroDroid

Открой **MacroDroid → Добавить макрос** в панели TerraCode, введи имя «Ночь» и идентификатор `night`. Скопируй полное действие `dev.glade.launcher.home.MACRO.night`. В самом MacroDroid создай триггер **Получен интент / Intent Received**, вставь строку в **Action**, добавь нужные действия и включи макрос. Вернись в TerraK и подтверди запуск. Проверить выполнение можно в журнале MacroDroid. Используй этот способ только для безопасных действий, поскольку другие приложения тоже могут отправить такой интент.

## Как настроить рабочий стол

Нажми шестерёнку, проведи вниз на свободном месте или удерживай его и выбери **Студия TerraK**. Выбери **Стол → Pixel → Применить** для нового оформления. После обновления сохраняются заданная форма иконок, цвет и обои. **Классика** возвращает коралловый фон и часы-цветок.

| Вкладка | Возможности |
| --- | --- |
| Стол | Шесть пресетов, фоны «Аврора» и «Туман», градиенты и системные обои. Сводка с датой, зарядом и ближайшим будильником, часы-цветок, цифровые часы или пустая верхняя часть. |
| Иконки | Стеклянный блик и пружинящая анимация при касании. Восемь масок, размеры от 40 до 92 dp, подписи от 10 до 16 sp. Системные цвета Android 12+, шесть акцентов или свой HEX. |
| Цвета | Светлая, тёмная и системная темы. Выбор цветов для дока, поиска, меню, папок, подписей, иконок и градиента. |
| Сетка | Плитки или список, отдельные подписи в меню, настройки сеток рабочего стола и папок. От трёх до шести мест в доке, поиск, прозрачность дока и недавние приложения. |
| Жесты | Двойное касание и свайп вниз на свободном месте открывают поиск или выбранное меню. Доступны обычные и быстрые переходы, а также отключение анимации лаунчера. |
| Fold | Размер значков и две сетки внутреннего экрана. Предпросмотр обеих раскладок. Режимы «Авто», «Одна панель», «Две панели» и смена сторон. |

Чтобы запомнить свой вариант оформления, нажми **Сохранить как «Стиль 1» → Применить**. Доступно три слота. Пресеты сохраняют твои жесты, выбор режима Fold, скорость анимаций и настройку истории.

Студия позволяет настроить упругость, глубину фона, переходы и стеклянное оформление папок и дока. Можно закрепить раскладку или отменить последнее перемещение через меню рабочего стола.

## Приложения и виджеты

- Проведи вверх или нажми сетку внизу, чтобы открыть все приложения. Касание строки поиска сразу открывает клавиатуру. Справа от поиска можно переключаться между сеткой и списком.
- Удерживай приложение на рабочем столе, в папке или в меню. Нажми **Настроить значок**, чтобы изменить имя, размер, форму и цвета рисунка и подложки. Поиск понимает оба названия. Чтобы вернуться к оформлению темы, нажми **Сбросить → Применить**.
- Нажми **+** в поиске либо перетащи значок из списка на рабочий стол. Перетаскивание одного ярлыка на другой создаёт папку. Нажми название открытой папки, чтобы переименовать её. Удерживай значок внутри, чтобы вынести его из папки. В сетке до 120 ячеек.
- Нажми пустое место в доке для выбора приложения. Удерживай избранное для замены или удаления из дока. При уменьшении числа мест скрытые значки сохраняются.
- Нажми **+** рядом с шестерёнкой или удерживай свободное место и выбери **Добавить виджет**. Android может запросить согласие, затем открыть настройки виджета. Меню **⋮** меняет высоту (96–400 dp), порядок и позволяет убрать виджет. Доступно до 12 виджетов.
- Отключение **Сетка → Недавние приложения** с последующим нажатием **Применить** очищает локальный список. В нём до шести приложений, открытых через TerraK.

## Складные экраны

В режиме **Авто** разверни телефон полностью, чтобы получить единый рабочий стол. Сдвинь ярлык на свободное место и сложи устройство. На внешнем экране он останется на старом месте. Добавление и удаление приложений на столе, содержимое папок и набор виджетов общие. TerraK сохраняет позиции ярлыков и размеры виджетов отдельно для каждого экрана.

На вкладке **Fold → Внутренний экран** укажи размер значков (40–92 dp) и число колонок на столе и в меню (авто или 4–10). При нехватке места лаунчер подгонит сетку под доступную ширину. На широком столе можно поставить два виджета в ряд. Нажми **⋮ → На всю ширину**, чтобы занять оба места.

При частичном сгибе сводка и виджеты переходят на одну панель, приложения и док на другую. Панели могут располагаться рядом или друг над другом. Их можно поменять местами. Расположение сгиба и состояние устройства сообщает Jetpack WindowManager. Если этих данных нет, TerraK включает внутреннюю раскладку для окон от 600 × 440 dp, включая планшеты. Вручную разделить рабочий стол можно от 480 dp в ширину. Если панель слишком узкая, TerraK оставит одно рабочее пространство.

## English

TerraK is the next version of Glade Home. Install the signed APK over TerraK 2.0–2.3.1 or Glade Home 1.1–1.3 for an in-place update. Your existing wallpaper, icon choices, shortcuts, folders, widgets and favorites carry over. The original debug app uses a separate package.

Open **TerraK Studio → Home → Pixel → Apply** to switch to the new design. The gear, a downward swipe, or a long press on empty space opens customization. To use TerraK as your default, select **Home → Choose default launcher**.

- Use the dock search field to type, or swipe up to browse. Drag an app onto the desktop or onto another shortcut to create a folder. Long press to manage a shortcut. Use the top **+** to add Android widgets.
- Choose your header, shape, size, colors, labels, grids and dock. Save a personal preset alongside Pixel and Classic. Bind swipe down and double tap, and choose a transition speed.
- Long press a shortcut on the desktop, inside a folder or in the drawer to customize its name, size and shape. Search matches the original name and the alias. Switch between grid and list using the button next to search. Glass highlights and spring feedback are optional.
- **Fold → Inner display** controls icon size and both grids. Each display remembers its shortcut positions and widget dimensions. The two displays share shortcuts, folder contents and widget IDs. On wide desktops widgets can share a row or span both columns.
- Auto uses one workspace when fully open. When a half-open posture or display gap is reported, widgets and apps move to separate panes around the hinge if there is enough space. Swap the panes for left-handed or tabletop use. Without hinge data, windows at least 600 × 440 dp use the inner layout. Dual panes can be selected manually at 480 dp wide.

### One-handed app drawer

[Preview on a narrow phone](docs/one-hand.png)

Swipe up on a tall, narrow screen to open the drawer within thumb reach. Search, layout and close controls sit at the bottom with recent apps above them. Short search results stay next to the input. Tap or drag the handle up to expand the drawer. Tap again to lower it. To always use full height, turn off **TerraK Studio → Layout → One-handed app drawer** and choose **Apply**. Short or wide panes already use the full height.

### Parallel app animations

[Watch the transition at quarter speed](docs/parallel.webp) · [Settings preview](docs/gestures.png)

The 2.3.1 demo shows the launcher layers. The test taps Mail while Music is returning to Home. Android app windows are outside the recording.

In 2.3.2 the tap handler asks Android to launch the app immediately on release. The animation duration no longer affects dispatch. TerraK requests a 90 ms window fade. The device or app may add its own transition.

Go to **TerraK Studio → Gestures → App animations**. Pick From icon, Lift or Dissolve, tap the preview to replay it, then choose **Apply**. The default is From icon at 220 ms. Set a duration between 140 and 320 ms, or halve it by choosing Fast. Return motion has its own switch.

TerraK moves the grid, dock, wallpaper and icon together. You can tap another icon before the previous one finishes returning to Home. On foldable screens the animation stays in the source pane. TerraK uses the launcher icon without capturing other apps. Android controls the final window transition.

### Built-in TerraCode

Swipe right on an empty part of the home screen and choose **Chat → Choose a model**. Select Gemini Nano through AICore on supported devices, download the optional 491 MB Qwen2.5 0.5B Instruct Q4_K_M model, or import a trusted single-file GGUF v2/v3 with an embedded chat template. Local GGUF requires 64-bit ARM or x86. ARM64 can try Vulkan before CPU. Model weights stay separate from the launcher APK. No TerraOne installation is required.

Choose from 12 TerraCode modes, type `/study`, `/code`, `/plan` or `/exit` on its own line, or create a custom instruction. The app stores the last 12 exchanges locally and sends up to three recent exchanges to the on-device model. Use the trash icon to clear them.

Try **timer 5 minutes**, **volume 40%**, **open Wi-Fi**, **note shopping list**, or **200 + 15%** from the command bar even without a model. The microphone uses the Android speech recognizer. The Android assistant role is optional where supported. Phone actions use an explicit command parser and a review screen. Model output is display-only.

To run your own MacroDroid macro, add a shortcut named Night with ID `night`. Copy `dev.glade.launcher.home.MACRO.night` into an **Intent Received** trigger in MacroDroid and enable the macro. Type **macro Night**, then confirm. Verify the result in MacroDroid. Use low-risk actions because another app could send the same broadcast.

## Build and privacy

Use JDK 17 or 21, Android SDK 35 and the included Gradle wrapper.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The unsigned release APK is in `app/build/outputs/apk/release/app-release-unsigned.apk`. Sign personal builds with your own key. The release package remains `dev.glade.launcher.home` for update compatibility. The debug package is `dev.glade.launcher`. No keys are included.

TerraK lists launchable activities for the current Android user. Work profiles and private spaces are outside its scope. Internet access supports the optional model download. Local GGUF generation does not send prompts to a server. Android speech recognition and AICore availability, model downloads and diagnostics depend on their providers. Media volume and clock actions use MODIFY_AUDIO_SETTINGS and SET_ALARM. Preferences, icon choices, component names, widget IDs and up to six recently launched entries stay on the device. Disabling recent apps clears those entries. Android handles removal and widget consent. Before Play distribution, review eligibility for QUERY_ALL_PACKAGES and REQUEST_DELETE_PACKAGES. This independent project uses Kotlin, Compose and Android APIs. It requires neither root nor any vendor customization service.

The launcher adapts [TerraOne](https://github.com/ermolajkinv-creator/Wintr-One-Clean/tree/ee6866d5328ee985cb264e224755b70aab03629a/app/src/main/java/com/localmind/chat) chat modes, prompt templates, AICore flow and local inference. Its two prebuilt liblocalmind_gguf libraries originate from that revision under `app/src/main/jniLibs`. The unexported inference service runs in its own process. See the included [llama.cpp license](app/src/main/assets/licenses/llama.cpp.txt). The separate model download follows the model publisher's terms.

## License

TerraK builds on Glade Home and remains free software under the [GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`). It comes without warranty. The Gradle wrapper and third-party dependencies retain their respective licenses.
