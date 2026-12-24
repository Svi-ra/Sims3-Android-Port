# Картинки пробного дополнения

Сделаны в PixelLab 24.12.2026 инструментом `create_image_pro_from_style`: стиль задан картинками игры из `work/style/`
(их выгружает `./gradlew -q :importer:tables`). Листы `lamp.png` и `icons.png` собирает `python -X utf8 tools/trial_addon.py`:
он добавляет пятнышки на шляпку и делает два кадра горящей лампы, осветляя цвета, как у ламп игры.

| Файл | Образцы стиля | Номер задания | Вариант | Номер ассета |
|---|---|---|---|---|
| `lamp.png` | `type59_0`, `type59_1` (лампа игры) | `7d7ed334-dbb1-4e2b-a42a-47d54eaae0f7` | 4-й из 16 | `b9c56d57-553b-5805-86ca-9bd71e0afe9a` |
| `mushroom.png` | `item40`, `item37` | `78d9aa93-f549-4051-8834-c54c998431ab` | 1-й из 64 | `ad44b235-1161-5fac-993f-b478ce3169d9` |
| `soup.png` | `item40`, `item37` | `8dd19100-b946-4d4d-af5a-7304977982bf` | 3-й из 64 | `83f19732-630c-573c-9eca-7a9302d1fd8e` |

Запросы:

- лампа: `thin tall floor lamp, the lampshade is shaped like a mushroom cap in muted dusty terracotta red with a few small cream spots, one very thin grey metal pole, small flat round grey base, switched off`, стиль: `small isometric furniture sprite of a 2009 mobile game, soft muted pastel colours, thin dark coloured outline, narrow and tall`
- гриб: `one forest mushroom with a brown cap and pale stem, food inventory icon`
- суп: `a bowl of creamy mushroom soup, food inventory icon`
