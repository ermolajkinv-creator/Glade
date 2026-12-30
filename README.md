# TerraCode

[Скачать для Android · Download APK](https://github.com/ermolajkinv-creator/Glade/releases/tag/terracode-v1.0.0) · [English](#english) · [GPL-3.0-only](LICENSE)

Личный помощник для Android 8+. Устанавливается рядом с TerraK и TerraOne, открывается своей иконкой и оставляет рабочий стол без изменений. Приложение хранит переписки, настройки и модель в собственном каталоге. Данные из лаунчера автоматически не переносятся.

<p>
<img src="docs/chat.png" width="30%" alt="Первый запуск чата">
<img src="docs/code.png" width="31%" alt="Редактор с примером Kotlin">
<img src="docs/littleterras.png" width="31%" alt="Выбор персонажа в тёмной теме">
</p>

## Первый запуск

1. Установи APK и открой **TerraCode**. Регистрация и ключ API не нужны.
2. Если Gemini Nano уже готов в Android AICore, можно сразу писать. Для проверки нажми на название приложения вверху. Доступность зависит от устройства и версии сервисов Google.
3. На устройствах ARM64 и x86_64 можно нажать **Скачать Qwen · 491 МБ**. Дождись завершения загрузки и проверки, затем нажми **К чату**. После установки Qwen отвечает без интернета. В меню моделей также можно импортировать один совместимый файл GGUF v2/v3 из доверенного источника.
4. На ARM64 доступен режим «Пробовать GPU первым» с переходом на CPU при недоступности Vulkan. Скорость и возможность загрузки зависят от оперативной памяти и драйвера.

Для загрузки [Qwen2.5 0.5B Instruct Q4_K_M](https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF) используется Hugging Face. Приложение сверяет размер и SHA-256. Установка новой модели заменяет прошлую копию в TerraCode. Маленькая модель может ошибаться в коде и путать слова.

## Три режима

- **Чат**. Спроси, как поставить мат одной ладьёй, или выбери стиль ответа. Команды отдельным сообщением `/study`, `/quiz` и `/plan` включают обучение, викторину и планирование. Для возврата к обычному диалогу отправь `/exit`.
- **TerraCode**. Открой редактор, вставь фрагмент и выбери «Объяснить», «Найти ошибки», «Улучшить» или «Дописать». Если ответ содержит завершённый блок кода, нажми **Сравнить с кодом**. Проверь изменения перед заменой. Доступна отмена последней правки. Черновик ограничен 12 000 символами, один запрос вместе с кодом и инструкцией — 2 048. Редактор работает с одним фрагментом в каждом диалоге. Он не запускает код и не читает репозитории.
- **LittleTerras**. Попробуй Лиру, Рокки или Сову, либо создай персонажа со своим именем, аватаром, характером, манерой речи и приветствием. Для смены, редактирования и копирования открой **Мои боты**. Переименование сохраняет чаты. Удаление персонажа после подтверждения удаляет и его переписку.

История разделена по режимам и персонажам. Можно создать до 16 ботов, вести по 12 диалогов на режим или персонажа и хранить последние 12 пар сообщений каждого диалога. В запрос попадают до трёх последних пар в пределах доступного контекста. Удалить отдельный диалог можно из истории.

## Инструменты и данные

Значок ключа открывает TerraCalculator, TerraNotes, команды телефона и привязки MacroDroid. Эти инструменты работают и без модели. Для макроса с идентификатором `night` в MacroDroid укажи триггер получения Intent с действием `dev.terra.code.MACRO.night`. Команды запускает пользователь через инструменты. Текст ответа сам действий не выполняет.

Генерация локальная. Приложение не передаёт переписки облачному чат-боту. Кнопка микрофона вызывает установленное в Android распознавание речи, которое может использовать сеть. Заметки, список приложений и макросы автоматически в запрос не попадают. Удаление приложения удаляет его локальные данные.

## English

TerraCode is a standalone Android 8+ app with its own icon and storage. It leaves the home screen unchanged. No launcher, account or API key is required. ChatGPT and Codex accounts are not connected.

Tap the title to check Gemini Nano through AICore. On ARM64 or x86_64 you can also download the verified 491 MB Qwen model or import one compatible, trusted GGUF v2/v3 file. The APK does not contain model weights. Replies run locally. Device speech recognition may use the network.

- **Chat** includes multiple threads, custom instructions, editable questions and regeneration.
- **TerraCode** stores a snippet per conversation. Ask for an explanation, fix, improvement or completion. Review a proposed fenced code block before applying it, or undo the last edit. The editor cannot execute code or access repositories. It stores 12,000 characters and accepts up to 2,048 characters per request including code.
- **LittleTerras** lets you create, duplicate and edit up to 16 characters. Each keeps separate conversations across renames. Deleting a character also deletes its chats.
- **Tools** includes a calculator, notes, phone actions and MacroDroid shortcuts. Model responses never trigger commands.

## Build and attribution

Use JDK 17, Android SDK 35 and the supplied Gradle wrapper.

```sh
git clone --branch terracode --single-branch https://github.com/ermolajkinv-creator/Glade.git TerraCode
cd TerraCode
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Debug builds install as `dev.terra.code.debug`. Release builds use `dev.terra.code`. Sign the unsigned release APK locally with your own Android signing key.

This standalone app adapts components from [TerraK / Glade](https://github.com/ermolajkinv-creator/Glade/tree/3cfe5431847fdbe8b7185ffbd972abc8f69e7a28) and [TerraOne](https://github.com/ermolajkinv-creator/Wintr-One-Clean/tree/ee6866d5328ee985cb264e224755b70aab03629a/app/src/main/java/com/localmind/chat). The two prebuilt liblocalmind_gguf libraries originate from that TerraOne revision under app/src/main/jniLibs. See the [llama.cpp license](app/src/main/assets/licenses/llama.cpp.txt). The app is distributed under [GPL-3.0-only](LICENSE), without warranty. Dependencies, the Gradle wrapper and separately downloaded models retain their respective licenses.
