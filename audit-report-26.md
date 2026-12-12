# Аудит 26 — ошибки в логе AE2: `Could not find block in registry for (in)validSpawnBlockWhiteList`

```
[18:37:59] [ОШИБКА] AE2: Could not find block in registry for validSpawnBlockWhiteList: examplemod:example_block | Error: Block not found
[18:37:59] [ОШИБКА] AE2: Could not find block in registry for invalidSpawnBlockWhiteList: examplemod:example_block | Error: Block not found
```

## Вердикт

**Дефект НЕ в AE2-Stuff.** Источник — GTNH-форк Applied Energistics 2 (`GTNewHorizons/Applied-Energistics-2-Unofficial`).
В коде AE2-Stuff (`grep -i "examplemod|SpawnBlockWhiteList|spawnblock"` по всему репозиторию) связанных
строк нет — мод не пишет в чужие конфиги и не участвует в worldgen метеоритов.

## Разбор по пунктам

1. **Заглушка в дефолтах конфига AE2.**
   `appeng/core/AEConfig.java:128-129` (пин rv3-beta-1107-GTNH; то же в HEAD master и rv3-beta-1108-GTNH):
   ```java
   public String[] meteoriteValidBlocks = { "examplemod:example_block" };
   public String[] meteoriteInvalidBlocks = { "examplemod:example_block" };
   ```
   Это забытая заглушка разработчика: блока `examplemod:example_block` не существует ни в одной сборке.

2. **Как попадает в конфиг пользователя.**
   При первом запуске AEConfig сохраняет секцию `worldGen` в `config/AppliedEnergistics2.cfg`
   (AEConfig.java:219-221): ключи `meteoriteValidSpawnBlocks` / `meteoriteInvalidSpawnBlocks`
   со значением-заглушкой. Любая чистая установка получает эти строки.

3. **Кто пишет ошибку.**
   `appeng/worldgen/MeteoritePlacer.initializeSpawnLists()` (строки 96-112 и 133-149): при первой
   попытке разместить метеорит списки парсятся, `GameRegistry.findBlock("examplemod", "example_block")`
   возвращает null → `AELog.error("AE2: Could not find block in registry for ... | Error: Block not found")`.
   Гард `if (validSpawn.isEmpty())` на static-коллекции → инициализация **один раз за сессию JVM**,
   поэтому в логе ровно 2 строки (по одной на список), а не спам каждый тик. Это совпадает с логом
   пользователя (обе строки за одну секунду).

4. **Влияние на геймплей: нулевое.**
   Фиктивный блок просто пропускается (`if (blk != null)`). Базовые ванильные списки заполняются
   в любом случае: validSpawn = stone, cobblestone, grass, sand, dirt, gravel, netherrack,
   руды (железо/золото/алмаз/редстоун), hardened/stained clay, ice, snow;
   invalidSpawn = skystone, planks, двери, решётки, кирпич, clay, water, брёвна.
   Генерация метеоритов не изменяется. Это чистый шум в логе.

5. **Апстрим: фикс не вышел, issue не заведён.**
   Проверено API GitHub: master (строки 128-129 те же) и последний релиз rv3-beta-1108-GTNH содержат
   ту же заглушку; `gh search issues "example_block"` / `"meteoriteValid"` по репозиторию — 0 результатов.

## План «как бы решил»

1. **Апстрим-фикс (правильное место):** в AE2-Unofficial заменить дефолты на пустые списки —
   `public String[] meteoriteValidBlocks = {};` / `meteoriteInvalidBlocks = {};`
   (списки и так содержат полный ванильный набор, конфиг нужен только для ДОБАВЛЕНИЯ моддед-блоков).
   Релиз не вышел, issue не заведён — могу завести issue по просьбе.
2. **Мгновенный фикс на стороне пользователя (рекомендовано):** в `config/AppliedEnergistics2.cfg`,
   секция `worldGen`, удалить строку `examplemod:example_block` из обоих списков, оставив пустые
   `< >`. Ошибки исчезнут, поведение не изменится.
   Фолбэк, если пустой список при следующем сохранении снова заменится дефолтом: заменить заглушку
   на реально существующие блоки (например, `minecraft:stone` в valid и `minecraft:planks` в
   invalid) — они уже входят в захардкоженные наборы, т.е. поведение идентично, но парсер
   перестаёт ругаться.
3. **AE2-Stuff: ничего не правим.** Чужой конфиг из нашего мода не трогаем (инвазивно и сюрприз
   для пользователей); патчить чужой код мы не можем. По standing-правилу «проход без дефектов в
   нашем коде → релиз не запускать» релиз в этом проходе не выпускается.

## Статус

- Релиз **не** выпускается (0 дефектов в коде AE2-Stuff, как в аудите 19).
- Отчёт закоммичен вместе со следующим кодовым коммитом (docs-only пуш запрещён workflow релизов).
- Отчёт был утерян при пересоздании песочницы между ходами и восстановлен дословно из истории чата
  перед аудитом-27.
