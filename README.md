# The Sims 3 «Карьера»: порт с Java ME на Android

- [docs/STATUS.md](docs/STATUS.md) — где мы сейчас и что дальше
- [docs/DECISIONS.md](docs/DECISIONS.md) — принятые решения
- [docs/PLAN.md](docs/PLAN.md) — план реверса и порта
- [docs/WORKFLOW.md](docs/WORKFLOW.md) — рабочие команды и ловушки
- [CLAUDE.md](CLAUDE.md) — вход для новой рабочей сессии
- [docs/ARCHITECTURE-ORIGINAL.md](docs/ARCHITECTURE-ORIGINAL.md) — как устроена оригинальная игра
- [docs/FORMATS.md](docs/FORMATS.md) — форматы ресурсов
- [docs/ADDONS.md](docs/ADDONS.md) — как сделать дополнение
- [docs/BUILDING.md](docs/BUILDING.md) — стройка: комнаты, отделка, двери и окна, начальный дом, место для вещей хобби
- [docs/HALLOWEEN.md](docs/HALLOWEEN.md) — план хэллоуинского ивента

| Папка | Что внутри |
|---|---|
| `original/` | исходный jar, не изменять |
| `tools/` | скрипты разбора и эталонный запуск |
| `work/` | всё, что получено из jar, можно пересоздать |
| `art/` | отделка дома, её делает `tools/finish.py` из каталога The Sims |

`original/`, `work/` и `art/` содержат материалы EA и исключены из git. Без `art/` игра собирается и работает, но без выбора отделки, дверей и окон.

## Пересоздать `work/`

Нужны JDK, Python 3 с Pillow и Git Bash. Команды выполняются из корня проекта.

```bash
mkdir -p work/jar && unzip -qo original/game.jar -d work/jar
java -jar tools/cfr.jar original/game.jar --outputdir work/cfr --renamedupmembers true --silent true
python tools/bfc_extract.py work/jar work/res
python tools/bfc_names.py
python tools/text_extract.py
python tools/anim_render.py
```

Байткод: `javap -p -c -v` для каждого класса в `work/javap`.

## Собрать APK

Нужны JDK 24+ и Android SDK (platform 36, build-tools 36.1.0), путь к SDK — в `local.properties`. Оригинал должен лежать
в `original/game.jar`.

```bash
./gradlew :app:assembleRelease      # app/build/outputs/apk/{original,own}/release/app-{original,own}-release.apk
```

Для сборки `own` с отделкой сначала `python -X utf8 tools/finish.py` (нужен `D:/SimsResearch`).

APK содержит материалы EA и подписан отладочным ключом: он только для личного использования.

Проверка, что Android рисует то же, что ПК (нужен подключённый телефон или эмулятор и отладочная сборка):

```bash
./gradlew :app:installOriginalDebug
bash tools/oracle/run.sh town $(cat tools/oracle/scripts/new-game-to-town.txt)
bash tools/android-check.sh town new-game-to-town
```

| Папка | Содержимое |
|---|---|
| `app` | приложение: корпус, экран, звук, сохранения |
| `core` | своё ядро на Kotlin, без Android |
| `importer` | чтение ресурсов оригинала для ядра |
| `j2me` | прослойка Java ME на чистой Java, одна для ПК и Android |
| `tools/patcher` | подмена вызовов часов, ресурсов и gc в классах оригинала при сборке |
| `tools/oracle` | запуск оригинала на ПК |

Сравнить своё ядро с оригиналом по частям:

```bash
bash tools/core-check.sh   # вместе с новым эталоном
bash tools/check.sh        # с готовым эталоном, ещё сценарии и случайные жизни, около 4 минут
```

Как сделать свой корпус: [docs/SKINS.md](docs/SKINS.md).

## Запустить оригинал на ПК

```bash
bash tools/oracle/run.sh town $(cat tools/oracle/scripts/new-game-to-town.txt)
python tools/montage.py town
```

Снимки и общий лист `all.png` появятся в `work/oracle/town`. Время виртуальное: минуты игры проходят за секунды,
повторный запуск даёт те же кадры и тот же хэш. Команды сценария: `wN` — ждать N мс, `kN` — клавиша, `tX,Y` — касание,
`sИМЯ` — снимок.

Команды-ярлыки только для проверок: `oТ` — навести курсор на предмет типа Т, `e` — список предметов, `nN` — все потребности, `gN` — перейти в место, `mN` — начать мини-игру, `lS,L` — уровень навыка, `$N` — деньги,
`jC,L` — работа, `aK` и `aT` — сыграть мини-игру до конца кнопками или касанием. Номера — в
[docs/ARCHITECTURE-ORIGINAL.md](docs/ARCHITECTURE-ORIGINAL.md). Сценарий запускается по имени файла из `tools/oracle/scripts`.

В классах игры при загрузке подменяются только часы, `sleep` и чтение ресурсов. Звук не проигрывается, сеть отключена,
сохранения живут до конца запуска. Нужен JDK 24 или новее.
