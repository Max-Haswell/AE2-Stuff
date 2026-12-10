# Аудит кода AE2 Stuff — 9-й проход

**Дата:** 2026-12-10 · **База:** `ba66497` (= `v0.5.1.25`) · **Фокус:** свежие файлы после threading-фикса, GUI-рендер, гровер, путь данных визуализатора

## Находка 1 (исправлена): поля VisualiserOverlayRender без @volatile — межпоточная видимость

**Суть:** поля `currentLinks`, `dense`, `normal`, `needListRefresh`, `lastBound` пишутся из Netty-потока (clientChain-хендлер `MsgVisualisationData`), а читаются render-тредом и `clearCache` на главном треде. Без `@volatile` JMM не гарантирует видимость записи — в худшем случае рендер продолжает рисовать старые данные и не перестраивает display list.

**Как решил:** `@volatile` на этих 5 полях + комментарии о потоках. `staticList`/`lastMode` оставлены обычными — они используются только render-тредом (потоково-замкнутые данные, помечены комментарием). Поведенчески ничего не меняется, стоимость нулевая.

## Прочее проверено в этом проходе — чисто

| Файл/область | Результат |
|---|---|
| `MainThreadQueue` (после прошлого фикса) | чист: ConcurrentLinkedQueue, дренаж на ServerTick END, try/catch на действие, регистрацию получает обе стороны; устаревшие действия после рестарта сервера безопасно отбрасываются проверками контейнера |
| `UpdateNotifyHandler` / `UpdateChecker` (после правок) | чист: @volatile-флаги, single-shot notify, фильтр формата тега |
| `TileGrower` (полное перечитывание) | чист: 3 позиции ингредиентов всегда различны (разные предметы), `canFitFluix` корректно считает освобождающиеся слоты (≤1), изъятие через `canExtractItem = !isItemValid` (входы нельзя вытащить трубами — намеренно), вывод fluix извлекаем |
| `MachineGrower` / `MachineInscriber` config | чист: `math.max(0, …)`/`math.max(1, …)` на всех tuning-значениях, registerItem в postInit |
| `GuiGrower` / `ContainerGrower` | чист: прямоугольник фона 176 при xSize>256 (UV не заворачивается), сетка tool-слотов не пересекается с апгрейдами (y-разнос), `canInteractWith` с security-проверкой |
| `GuiEncoder` | чист |
| `slots.scala` (перепроверка) | чист: number-key 0..8, cursor-swap семантика, вынос паттерна в основной инвентарь 9..35 + хотбар 0..8 |
| `TileEncoder.isItemValidForSlot` | чист: только бланк-паттерн в паттерн-слот, canExtract=false, доступ только patterns-слот |
| `ItemVisualiser` сборка данных (server→client) | чист: Set-dedup соединений, фильтр `isInWorld(world)`, кламп каналов 0..255 (клиент корректно `& 0xFF`), permission-проверка BUILD перед отправкой |
| `WirelessOverlayRender` | чист: GL push/pop сбалансированы, guard'ы на mop/tile/link |
| `OverlayRenderHandler.renderFloatingText` | чист: pushAttrib/popAttrib, матрицы сбалансированы, null-guard'ы |
| `ItemLocationStore` | чист: hasLocation-guard перед getLocation |
| `MachineManager.enabled` порядок инициализации | чист: Machines.load() до Items.load()/NEI-конфига; disabled-машины не регистрируют блок/GUI |
| Ограничение размера пакетов | чист: vanilla C17 limit 32767 байт ограничивает NBT MsgSetRecipe3 до декодирования |

## Итог
- Найдено и исправлено: 1 (JMM-видимость полей визуализатора).
- Файл отчёта включён в релизный коммит; релиз v0.5.1.26 собирается CI автоматически.
