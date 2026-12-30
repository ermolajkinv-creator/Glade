# TerraCode

[Скачать для Android · Download APK](https://github.com/ermolajkinv-creator/Glade/releases/tag/terracode-v1.5.0) · [English](#english) · [GPL-3.0-only](LICENSE)

Личный помощник для Android 8+. Устанавливается рядом с TerraK и TerraOne, открывается своей иконкой и оставляет рабочий стол без изменений. Приложение хранит переписки, настройки и модель в собственном каталоге. Данные из лаунчера автоматически не переносятся.

## TerraCode 1.5.0

<img src="docs/fold.png" width="600" alt="Новый чат TerraCode на развёрнутом Fold">

На снимке показан пример с Qwen и тремя тестовыми диалогами. Модель скачивается отдельно.

На экране шириной от 640 dp список чатов и инструменты остаются слева. В узком окне нажми **☰** или проведи пальцем от левого края. Нажми заголовок диалога, чтобы выбрать модель. Цветовая схема следует за светлой и тёмной темой Android. При обновлении с выпусков 1.0.0 и 1.1.0 оставь прежнее приложение установленным.

- **Диалог**. Укажи тему, текст или ошибку в одном из четырёх пресетов. Кнопка **Вставить в чат** добавит задание к черновику для проверки перед отправкой. В разделе **Все пресеты** доступны 12 задач и свои стили. Набери `/` для подсказок.
- **Правила чата**. Нажми значок карандаша под сообщением. Выбери готовую инструкцию или задай свою. Правило привязано к этому диалогу, его можно сменить в любое время. Настройки применяются и к ответам персонажа в плавающем окне.
- **Автопоиск**. Нажми **Поиск → Включить автопоиск**. На вопросы о свежих данных TerraCode сразу ищет источники. Если в обычном ответе модель признаётся, что не знает факта, TerraCode ищет сведения и заново отвечает на исходный вопрос. Под ответом можно открыть до трёх ссылок. Проверяй важные факты по ним.
- **Каталог Gallery** загружает открытые модели LiteRT-LM с Hugging Face прямо в TerraCode. В списке есть [Gemma 4 E4B IT](https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm), [Gemma 4 E2B IT](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm), Qwen, Phi и другие модели. Открытый файл `.litertlm` можно добавить по ссылке. Для моделей с ограниченным доступом прими условия в браузере и импортируй файл. Раздел «Фото и звук» ведёт в отдельное приложение Google AI Edge Gallery.

<p>
<img src="docs/chat.png" width="30%" alt="Экран телефона">
<img src="docs/menu.png" width="30%" alt="Боковая панель">
<img src="docs/models.png" width="30%" alt="Выбор модели">
</p>

[Пример переписки](docs/conversation.png) · [Чат с персонажем](docs/littleterras.png)

## Поиск в интернете

Попробуй «Какая сейчас версия Android?» или «Поищи в интернете, кто такой Алан Тьюринг?». TerraCode использует Википедию и Mwmbl. Они получают текст текущего вопроса или ключевые слова из него. Ответ по найденным фрагментам составляет выбранная модель на устройстве. Если модель не справилась, приложение покажет доступные выдержки. В истории сохраняются ответ и ссылки. При отсутствии сети или результатов черновик остаётся в поле ввода.

- При первом подходящем вопросе в обычном диалоге TerraCode предлагает включить автопоиск. До подтверждения вопрос остаётся на устройстве. Можно выбрать поиск для одного сообщения. Нажми **Автопоиск → Отключить автопоиск**, чтобы отвечать локально.
- В разделе «Код» и у каждого LittleTerra включай поиск отдельно. У персонажа настройка распространяется и на его плавающее окно. Нажатие «Стоп» отменяет обработку. Уже отправленный поисковый запрос отозвать нельзя.
- Лимит запроса составляет 256 символов. Автопоиск пропускает многострочный текст, некоторые фрагменты кода и очевидные личные данные. Фильтр может ошибаться. Не включай автопоиск для конфиденциальных вопросов. Файлы из редактора, история чата, системные правила, профиль и память бота к поисковому запросу не добавляются.
- Автопоиск распознаёт типичные формулировки на русском и английском. Модель может уверенно ошибаться, а найденные сведения могут устареть. Для обязательной проверки выбери **Поиск → Включить на один вопрос**.

## Как запустить Gemma 4 на GPU

1. На Android с ARM64 или x86_64 нажми на название модели под заголовком чата. В разделе LiteRT по умолчанию включено **Ускорение на GPU · LiteRT**. Для GGUF есть отдельный переключатель.
2. Нажми **Скачать модели LiteRT → Для чата**. Для первого запуска выбери полную **Gemma 4 E2B IT** (2,48 ГБ) или **E4B IT** (3,49 ГБ). Полная версия позволяет попробовать оба режима. Варианты с пометкой **GPU** (2,39 и 3,36 ГБ) требуют совместимого устройства и могут не запуститься на CPU.
3. Проверь имя и размер, подтверди загрузку и оставь каталог открытым. Приложение сверяет размер и SHA-256, проверяет структуру файла и только затем заменяет прежнюю модель. До завершения нужны место под новый файл и запас для работы приложения. Загрузку можно отменить. Если ты вышел из каталога, после завершения выбери **Использовать LiteRT** в настройках модели.
4. Задай короткий вопрос. При первом запуске подготовка GPU может занять время. Метка в шапке показывает запуск, затем режим ответа. Если GPU не смог начать ответ, TerraCode один раз попробует CPU. После успешного перехода этот режим сохранится до перезапуска, смены файла или ручного повтора GPU. При отмене и после начала вывода приложение не повторяет вопрос.
5. Если модель не запускается, попробуй меньший файл или выключи ускорение для полной версии. Совместимость и скорость зависят от драйвера, формата весов и доступной оперативной памяти.

<p>
<img src="docs/gallery.png" width="30%" alt="Загрузка Gemma 4 и других моделей">
<img src="docs/gemma.png" width="30%" alt="Подтверждение загрузки и размер модели">
<img src="docs/portrait.png" width="30%" alt="Камера и галерея для персонажа">
</p>

## LittleTerras и редактор

<p>
<img src="docs/profile.png" width="31%" alt="Биография и характер Рокки">
<img src="docs/studio.png" width="31%" alt="Студия персонажа с настройками анимации">
<img src="docs/search.png" width="31%" alt="Поиск и замена в файле">
</p>

### Персонаж поверх других приложений

1. В **LittleTerras** создай бота или выбери готовый образ и сохрани его. Опиши характер, биографию и манеру речи. В **Память обо мне** можно записать факты о себе. Этот текст добавляется в каждый запрос только выбранного бота. При копировании бота поле очищается. Удали запись из поля, чтобы исключить её из новых инструкций. Ранее отправленные сообщения останутся в истории.
   - В редакторе нажми **Камера** или **Галерея**, затем сохрани персонажа. Портрет появится в списке и переписке, а при отсутствии анимации ещё и в плавающем окне. **Убрать фото** возвращает эмодзи. Фотографии хранятся локально и не добавляются в текст запроса.
2. Коснись **На экран → Камера** или **Добавить фото**. Выбери до шести изображений по 16 МБ каждое. Приложение хранит уменьшенные копии с длинной стороной до 384 пикселей. Первый кадр виден в покое. Добавь второй кадр с открытым ртом или другой позой и включи предпросмотр **Речь**. Во время ответа кадры повторяются по кругу. С одной фотографией изображение статично. Без фото останется аватар.
3. Для съёмки на зелёном фоне включи **Убрать зелёный фон** и подбери порог. Зелёная одежда тоже может стать прозрачной. Для прозрачных PNG фильтр можно оставить выключенным. Расставь кадры стрелками, задай размер и длительность кадра.
4. Включи озвучку и послушай приветствие. Высота и темп настраиваются отдельно для каждого персонажа. Для речи нужен офлайн-голос подходящего языка в настройках синтеза речи Android. Без него можно читать текст. Анимация передаёт факт речи без покадровой синхронизации с фонемами.
5. Нажми **Показать поверх приложений** и разреши Android показ поверх окон. На Android 13 и новее приложение также может запросить уведомления. Перетащи персонажа или нажми на него, чтобы открыть окно вопроса. Введи вопрос и нажми стрелку. Реплика сохраняется в текущем чате бота. В окне доступны повторная озвучка, остановка, сворачивание и закрытие. Убрать персонажа можно и через уведомление.

В каждый момент виден один персонаж. Он появляется только после запуска пользователем. Приложение не читает экран, не использует службу специальных возможностей и не слушает микрофон в фоне. Android и отдельные приложения могут скрывать сторонние окна. При удалении TerraCode из недавних приложений окно закрывается.

### Редактор и история

В меню **⋮** редактора открываются и сохраняются текстовые файлы UTF-8 через системный диалог. Лупа включает поиск точного текста, переходы по совпадениям и замену одного или всех совпадений. Большой файл можно разделить на фрагменты. Выдели код и нажми **Только выделение**. Для замены части кода по ответу модели нажми **Сравнить с кодом → Заменить выделение**, заново выдели диапазон в исходнике, сравни результат и подтверди. Это защищает новые правки от применения ответа к устаревшим позициям.

В истории можно найти слово в названии, вопросе, ответе или текущем коде. Меню **⋮** у диалога позволяет закрепить его, переименовать и сохранить в Markdown. Файл содержит сообщения и текущий текст редактора. Проверь содержимое перед отправкой другим людям.

[Настройки голоса и анимации](docs/voice.png) · [Поиск в редакторе](docs/search.png)

## Первый запуск

1. Установи APK и открой **TerraCode**. Регистрация и ключ API не нужны.
2. Если Gemini Nano уже готов в Android AICore, можно сразу писать. Для проверки нажми на название модели под заголовком чата. Там также можно запросить канал Preview, доступность которого определяет AICore. Доступность зависит от устройства и версии сервисов Google.
3. На устройствах ARM64 и x86_64 можно нажать **Скачать Qwen · 491 МБ**. Дождись завершения загрузки и проверки, затем нажми **К чату**. После установки Qwen отвечает без интернета. В меню моделей также можно импортировать один совместимый файл GGUF v2/v3 из доверенного источника.
4. Для GGUF на ARM64 доступен режим «Пробовать GPU первым» с переходом на CPU при недоступности Vulkan. Скорость и возможность загрузки зависят от оперативной памяти и драйвера.

5. Если у тебя уже есть файл, выбери **Импортировать .litertlm** и затем **Использовать LiteRT**. Для локальной копии требуется свободное место. На текст, историю и ответ вместе отводится до 4000 токенов. [Как скачать модель и настроить GPU](#как-запустить-gemma-4-на-gpu).
6. В разделе GGUF открой **Каталог Hugging Face**. Введи название публичной модели или ссылку на отдельный файл. Выбери вариант с подходящим размером и проверь замену. В сеть уходят поисковый запрос каталога и обращения за файлами. Диалоги остаются на устройстве.

Для загрузки [Qwen2.5 0.5B Instruct Q4_K_M](https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF) используется Hugging Face. Приложение сверяет размер и SHA-256. Хранятся отдельно одна модель GGUF и одна LiteRT. Замена действует только внутри выбранного формата. Маленькая модель может ошибаться в коде и путать факты о персонаже и собеседнике.

## Три режима

- **Диалог**. Спроси, как поставить мат одной ладьёй, или выбери стиль ответа. Команды отдельным сообщением `/study`, `/quiz` и `/plan` включают обучение, викторину и планирование. Для возврата к обычному диалогу отправь `/exit`.
- **Код**. Открой редактор, вставь фрагмент и выбери «Объяснить», «Найти ошибки», «Улучшить» или «Дописать». Если ответ содержит завершённый блок кода, нажми **Сравнить с кодом**. Проверь изменения перед заменой. Доступна отмена последней правки. Черновик ограничен 12 000 символами, один запрос вместе с кодом и инструкцией — 2 048. Редактор работает с одним фрагментом в каждом диалоге. Он не запускает код и не читает репозитории.
- **LittleTerras**. Попробуй Лиру, Рокки или Сову, либо создай персонажа со своим именем, аватаром, характером, манерой речи и приветствием. Для смены, редактирования и копирования открой **Мои боты**. Переименование сохраняет чаты. Удаление персонажа после подтверждения удаляет и его переписку.

История разделена по режимам и персонажам. Можно создать до 16 ботов, вести по 12 диалогов на режим или персонажа и хранить последние 12 пар сообщений каждого диалога. В запрос попадают до трёх последних пар в пределах доступного контекста. Удалить отдельный диалог можно из истории.

## Инструменты и данные

Пункт **Инструменты** открывает TerraCalculator, TerraNotes, команды телефона и привязки MacroDroid. Эти инструменты работают и без модели. Для макроса с идентификатором `night` в MacroDroid укажи триггер получения Intent с действием `dev.terra.code.MACRO.night`. Команды запускает пользователь через инструменты. Текст ответа сам действий не выполняет.

Генерация локальная. Приложение не передаёт переписки облачному чат-боту. Кнопка микрофона вызывает установленное в Android распознавание речи, которое может использовать сеть. Заметки, список приложений и макросы автоматически в запрос не попадают. Удаление приложения удаляет его локальные данные.

## English

TerraCode is a standalone Android 8+ app with its own icon and storage. It leaves the home screen unchanged. No launcher, account or API key is required. ChatGPT and Codex accounts are not connected.

### Version 1.5.0

The monochrome chat follows the Android theme. Windows at least 640 dp wide show persistent navigation and recent threads. On smaller screens use the menu button or swipe from the left. Choose a starter or browse all twelve prompt templates. Insert a task into the draft, use a slash command to switch modes or tap the pencil to set a rule for one thread.

Choose **Search → Enable auto search** to check recent facts immediately and retry when the model expresses uncertainty in English or Russian. Regular chat asks for permission on first use. Code and each LittleTerra have separate opt-ins. A character’s setting also applies in its floating window. Choose **Use once** to force a lookup or **Turn off auto search** to stay offline.

Wikipedia and Mwmbl receive the current question or search terms derived from it, up to 256 characters. Chat history, character memory, custom rules and editor files stay local. Keep private details out of search questions. The automatic filters can miss sensitive content. The local model reads search excerpts and the app links to up to three sources. If synthesis fails you can read the excerpts. A confident model can still be wrong and sources may be stale.

Searching for models also uses the network. In Gallery, select a public LiteRT-LM file or paste a Hugging Face file link. Confirm and keep Gallery open until verification completes. The app checks the size, SHA-256 and model structure before replacing the current LiteRT file. Cancel to keep the old model. For gated models, accept the license in a browser and import your download. Multimedia tasks require the separate Google AI Edge Gallery application.

Tap the conversation header to check Gemini Nano through AICore or try its optional Preview channel. Choose **Download LiteRT models** or import a compatible text model. The context budget is 4,000 tokens. GPU acceleration for LiteRT is enabled by default, including LittleTerras. Try the standard Gemma 4 E2B (2.48 GB) or E4B (3.49 GB) first. Watch the header when sending a prompt. If GPU startup fails before output, the app tries CPU once and remembers a successful fallback for that model until you retry GPU or restart. GPU-specific files may require a compatible driver. This file is separate from the GGUF slot. Model compatibility and RAM requirements vary by device. The Hugging Face catalog accepts a search term or a direct link to a public GGUF. On ARM64 or x86_64 you can also download the verified 491 MB Qwen model or import one compatible, trusted GGUF v2/v3 file. The APK does not contain model weights. Replies run locally. Device speech recognition may use the network.

- **Chat** includes multiple threads, custom instructions, editable questions and regeneration.
- **Code** stores a snippet per conversation. Ask for an explanation, fix, improvement or completion. Review a proposed fenced code block before applying it, or undo the last edit. The editor cannot execute code or access repositories. It stores 12,000 characters and accepts up to 2,048 characters per request including code.
- **LittleTerras** lets you create, duplicate and edit up to 16 characters. Each keeps separate conversations across renames. Deleting a character also deletes its chats.
- **Tools** includes a calculator, notes, phone actions and MacroDroid shortcuts. Model responses never trigger commands.

### Version 1.1.0

Use **Camera** or **Gallery** in the character editor, then save. The portrait appears in chats, the character list and the floating overlay when no animation is configured. Photos stay local and are excluded from model prompts. Open **LittleTerras → On screen**. Capture or import up to six frames, remove green if needed, then adjust the size, frame duration and offline voice. The first frame is the idle pose. Other frames loop with it while speaking. You can also use a transparent PNG or keep the avatar. Tap **Show over other apps** to request Android overlay access. Drag to move, tap to ask, and close from the panel or notification. One character can be visible at a time. No screen reading or background microphone is used. Offline speech depends on the system voices installed for your language.

Each character has a bio and editable facts about you. Chats support full-text search, pinning, renaming and Markdown export. The editor adds UTF-8 import/export, literal find and replace, sending a selection, and reviewing edits to a manually selected range.

## Build and attribution

Use JDK 25, Android SDK 35, Build Tools 36.0.0 and the supplied Gradle 9.4.1 wrapper. The JVM tests load the Java 25 classes from LiteRT-LM 0.21.0. Google Maven supplies the LiteRT CPU and GPU runtimes. This app bundles no model weights.

```sh
git clone --branch terracode --single-branch https://github.com/ermolajkinv-creator/Glade.git TerraCode
cd TerraCode
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
./gradlew -PuiTests :app:testDebugUnitTest
```

Debug builds install as `dev.terra.code.debug`. Release builds use `dev.terra.code`. Sign the unsigned release APK locally with your own Android signing key.

This standalone app adapts components from [TerraK / Glade](https://github.com/ermolajkinv-creator/Glade/tree/3cfe5431847fdbe8b7185ffbd972abc8f69e7a28) and [TerraOne](https://github.com/ermolajkinv-creator/Wintr-One-Clean/tree/ee6866d5328ee985cb264e224755b70aab03629a/app/src/main/java/com/localmind/chat). The two prebuilt liblocalmind_gguf libraries originate from that TerraOne revision under app/src/main/jniLibs. See the [llama.cpp license](app/src/main/assets/licenses/llama.cpp.txt). The app is distributed under [GPL-3.0-only](LICENSE), without warranty. Dependencies, the Gradle wrapper and separately downloaded models retain their respective licenses.
