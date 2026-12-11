# Аудит кода AE2 Stuff — 17-й проход (recipes.cfg ↔ API AE2 rv3 + хвосты парсера)

**Дата:** 2026-12-10 · **База:** `a2aca8e` (= `v0.5.1.32`) · **Режим:** находки → исправления → релиз

## Контекст: закрытие пробела проверки 7-го прохода

В 7-м проходе моя bash-проверка `files.lst` (через `while read`) пропустила последнюю строку без завершающего `\n` — в списке две записи: `tuning.cfg` **и** `recipes.cfg`. Сам bdlib (`Iterator.continually(readLine)`) читает корректно, файл `recipes.cfg` существует — краша нет, но до сих пор его содержимое не было сверено с API. В этом проходе сверено полностью.

## Проверено — всё чисто (полная перекрёстная сверка с исходниками AE2 rv3-1107)

| Ссылка в recipes.cfg / коде | API rv3 | Результат |
|---|---|---|
| `M:calcProcessor`, `M:engProcessor` | `IMaterials.calcProcessor()/engProcessor()` | есть |
| `M:wireless` | `IMaterials.wireless()` | есть |
| `M:purifiedFluixCrystal` | `IMaterials.purifiedFluixCrystal()` | есть |
| `C:cableGlass/Transparent` | `IParts.cableGlass()` → `AEColoredItemDefinition` + `AEColor.Transparent` | есть; **константа в enum rv3 смешанного регистра** (`Transparent`, стр. 144) — `valueOf("Transparent")` работает, гипотеза о краше снята |
| Tuning: `blankPattern`, `namePress`, `certusQuartzCrystalCharged`, `fluixCrystal` | `IMaterials.*` | все есть |
| Tuning/ContainerEncoder: `items.encodedPattern()` | `IItems.encodedPattern()` | есть |
| `if MachineEnabled {Grower,Encoder,Inscriber,Wireless}` | секции tuning.cfg | имена совпадают 1:1 |
| `B:`/`I:`/`OD:` ссылки (hopper, chest, crafting_table, tile.BlockQuartzGrowthAccelerator, tile.BlockInscriber, item.ToolNetworkTool, itemIlluminatedPanel, ingotIron) | bdlib `StackBlock/StackItem/StackOreDict` | резолвятся при postInit (`loadDelayed`); неверное имя = краш при загрузке — 13 рабочих релизов подтверждают корректность всех имён |
| Реестровые имена наших блоков `B:ae2stuff:{Grower,Encoder,Inscriber}` / `I:ae2stuff:WirelessKit` / `B:ae2stuff:Visualiser` | `MachineManager.registerBlock(name)` / `regItem` | совпадают с регистрируемыми именами |

## Находка (исправлена): мёртвые `val` в `TuningLoader.loader`

`val materials = AE2Defs.materials` и `val parts = AE2Defs.parts` определены в объекте loader, но ни разу не используются (loader резолвит через `AE2Defs.material(name)`/`AE2Defs.part(name)`, остальные модули берут `AE2Defs.materials` напрямую). Категория «мёртвый код» по precedent 16-го прохода.
→ Удалены.

## Прочее проверено в этом проходе — чисто

| Проверка | Результат |
|---|---|
| bdlib `getList` на отсутствующем ключе (hostile-клиент в `MsgSetRecipe3` без ключей "0".."8") | vanilla 1.7.10 `getTagList` возвращает пустой список — пустые слоты рецепта, без краша; MainThreadQueue дополнительно ловит Throwable |
| bdlib `spec` для `B:`/`I:` (`maybeModId ~ str ~ maybeMeta`) | формат recipes.cfg соответствует |
| Структура shaped/shapeless в recipes.cfg | синтаксис bdlib (`GHG/GTG => B:… /GCG`, `shapeless: CLP => …`) |
| Рецепт Visualiser без условия | намеренно: предмет регистрируется безусловно в `Items` |

## Статус
- Удаление мёртвых val + этот отчёт → CI собирает **v0.5.1.33**.
- Примечание: recipes.cfg теперь просканирован по каждой ссылке; «слепых» файлов в репозитории больше нет.
