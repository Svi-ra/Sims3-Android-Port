# Рабочие команды и ловушки

Команды для Git Bash из корня проекта. Пересоздание `work/`, сборка и язык сценариев описаны в [README](../README.md).

## Окружение

| Что | Где |
|---|---|
| JDK | `export JAVA_HOME="C:/Program Files/Eclipse Adoptium/jdk-25.0.4.101-hotspot"` |
| Android SDK | `D:\Android\Sdk`, эмулятор `sims3` в `D:\Android\avd` |
| scrcpy | установлен через winget (`Genymobile.scrcpy`) |

## PixelLab (MCP, пиксель-арт)

Сервер описан в `.mcp.json` в корне проекта. Токен в файле не хранится: он берётся из переменной окружения
`PIXELLAB_API_TOKEN`. После её установки приложение Claude нужно закрыть полностью (из трея) и открыть снова,
в новой сессии одобрить сервер `pixellab`. Документация: https://api.pixellab.ai/mcp/docs.

## Сверка ядра с оригиналом

```bash
bash tools/core-check.sh                      # всё: сборка эталона, запись, сравнение
CORE_ONLY=ui ./gradlew -q :importer:coreCheck  # одна часть (или несколько через запятую), эталон уже записан; результат ядра при ошибке в work/oracle/core/ui.core.txt
python -X utf8 tools/step_shots.py 28641 35015  # обе картинки шагов `play`, где сверка нашла разницу (номер шага она печатает), в work/shots.png
PLAY_ONLY=minigames ./gradlew -q :importer:play -Pseeds=1 -Psteps=1  # только мини-игры, 4 секунды; PLAY_TELL=1 рассказывает, что мешает начать
PLAY_ONLY=pages ./gradlew -q :importer:play -Pseeds=1 -Psteps=1  # только страницы об игроке, картинки, окна и ссылки по городу; картинки в work/preview
./gradlew -q :importer:play -Pseeds=18 -Psteps=60000  # вся игра на своём ядре без телефона, картинки в work/preview
./gradlew -q :importer:uiPreview              # образцы меню и форм в work/preview
SHOTS=601,973 CORE_ONLY=menu ./gradlew -q :importer:coreCheck  # картинки строк 601 и 973 сверки menu; с той же переменной их пишет и эталон
COPIES=4 python -X utf8 tools/core_breaks.py work/s4.py  # намеренные поломки ядра в копиях проекта (work/brkN); печатает только незамеченные
bash tools/check.sh                           # всё своё ядро разом: сверка с готовым эталоном, сценарии, 48 случайных жизней; около 8 минут на половине процессора (tools/half.sh), журналы в work/check. После правок в tools/oracle нужен core-check.sh
python -X utf8 tools/finish.py                # отделка дома из D:/SimsResearch в art/finish; нужна перед сборкой, см. BUILDING.md
python -X utf8 tools/sides.py                 # недостающие стороны мебели из art/_sides в art/finish (sides0..2.png, sides.tsv); что рисовал PixelLab, записано в tools/sides.tsv; все стороны рядом — work/preview/sides_new.png
PLAY_ONLY=sides ./gradlew -q :importer:play -Pseeds=1 -Psteps=1  # мебель с четырёх сторон: картинки, места подхода, стены сзади, люди в ней; 5 секунд
PLAY_ONLY=building ./gradlew -q :importer:play -Pseeds=1 -Psteps=1  # стройка, двери и окна: клавишами и 10 000 случайных работ, меньше минуты; картинки build_*, дома целиком (built_*) рисует :importer:scenePreview
PLAY_ONLY=views ./gradlew -q :importer:play -Pseeds=1 -Psteps=1  # режимы просмотра и отделка дома, 5 секунд; картинки view_* в work/preview, дома целиком (view0walls и т. д.) рисует :importer:scenePreview
PLAY_ONLY=addons ./gradlew -q :importer:play  # пробное дополнение, сохранения с ним и без него, ошибки в описаниях
ADDONS=1 ./gradlew -q :importer:play -Pseeds=48  # все сценарии и случайные жизни с дополнениями из папки addons
./gradlew -q :importer:tables                 # таблицы игры с номерами и названиями в work/tables.txt
python -X utf8 tools/mapping_check.py         # существуют ли члены из mapping.tsv
```

Пока идёт `core-check.sh`, ничего не собирать: сборка подменяет классы под ним, и он падает с `NoClassDefFoundError`.

Часть эталона отдельно: `CORE_PART=menu`, `minigames` (классы из `work/oracle/minigames-classes`; `SHOTS=<шаг,…>` сохраняет картинки шагов у эталона и у ядра), `people` (люди и мебель), `life` (правила жизни, нужны ещё классы из `work/oracle/life-classes`), `scenes` (места и предметы) `talks` (люди и разговоры, классы те же, что у `deeds`), `deeds` (действия, классы из `work/oracle/deeds-classes`), `screens` (экраны работы и торговли, классы из `work/oracle/screens-classes`) или `rest` (всё остальное); `core-check.sh` запускает
их все, кроме `scenes`, одновременно, каждую в своей папке.

`play` (игровой шаг целиком, классы из `work/oracle/play-classes`) пишут четыре процесса: `PLAY_FROM=0..3 PLAY_STEP=4`, у каждого своя папка, потом файлы складываются по порядку. Жизнь выбывает из сверки после первого отличия. `SHOTS=<шаг,…>` сохраняет картинки этих шагов у эталона и у ядра.

Файл поломок для `core_breaks.py` задаёт `P='screens'` (какие части сверять) и `R=[('Screens.kt', 'было', 'стало'), …]`; строка «было» должна встречаться в файле один раз.
Перед запуском эталон этих частей должен быть уже записан.

Эталон пишет `tools/oracle/src/oracle/*Dump.java` в `work/oracle/core`, сравнивает
`importer/src/test/kotlin/port/sims3/importer/CoreCheck.kt`. Члены оригинала ищутся по имени, типу и параметрам
через `sims3.GameState.field` и `method`: у обфусцированного кода одно имя на несколько полей.

## Эмулятор

```bash
ANDROID_HOME=D:/Android/Sdk ANDROID_AVD_HOME=D:/Android/avd D:/Android/Sdk/emulator/emulator.exe -avd sims3 \
  -no-window -no-snapshot -no-boot-anim -gpu swiftshader_indirect -cores 4 -port 5580
```

- Телефон пользователя может быть подключён одновременно: всегда указывать устройство (`adb -s`, `ADB_SERIAL`).
- Свет: `adb shell setprop log.tag.GameLight DEBUG` до запуска игры сверяет каждый кадр шейдера с ядром (`adb logcat -s GameLight`), `log.tag.GameNoGL DEBUG` включает вывод без OpenGL. Вернуть: `INFO`.
- Картинки мест по часам на ПК: класс `LightPreviewKt` (`work/oracle/res work/preview 12,19.5,23 macromap,walls0`), проверки света: `LightCheckKt work/oracle/res`. Все окна: `WindowsPreviewKt work/oracle/res work/preview`; все вещи с тенями до и после: `ShadowsPreviewKt work/oracle/res`. Запускать классами тестов `importer`, как в `tools/check.sh`.
- Если выключить эмулятор сразу после установки, установка может пропасть.
- Пути вида `/data/...` в Git Bash портятся: нужен `MSYS_NO_PATHCONV=1`.

## Телефон пользователя

Redmi Note 12 (23021RAA2Y), Android 15, 1080×2400. Экран разблокирует сам пользователь.

```bash
export PHONE=<серийный номер из adb devices>
# для сборки на своём ядре добавить APP=port.sims3.core
python tools/phone.py work/q.png kr w2000 s t104,166 w1000 s
python tools/phone.py work/q.png kmenu w700 D dПеренести w1500 D  # меню самого приложения: d нажимает строку с этим текстом, D снимает весь экран
```

Команды: `kИМЯ` нажать, `hИМЯ,МС` удержать, `tX,Y` коснуться экрана игры, `wМС` ждать, `s` снимок. Имена клавиш в начале файла.

- Игра записывает слот уже при создании персонажа: пробная игра остаётся в списке, даже если отказаться от сохранения.
- Перед пробной игрой посмотреть слоты и занять только пустой.
- Кабель иногда теряет связь на секунду, `scrcpy` при этом закрывается.

## Чтение декомпилированного кода

- `var_int_c` означает поле `c` типа int, `int_a(...)` означает метод `a`, возвращающий int.
- CFR ошибается в типах и путает переменные в длинных методах (`y.void_b`): при сомнении смотреть байткод в `work/javap`.
