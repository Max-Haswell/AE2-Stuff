# Аудит кода AE2 Stuff — 8-й проход (после v0.5.1.24)

**Дата:** 2026-12-09 · **Ревизия:** `60eab38` (= тег `v0.5.1.24`) · **Фокус:** потоки выполнения пакетов + повторная проверка grid/TE + новый код UpdateChecker

## Находка 1 (единственная содержательная): пакетные хендлеры выполняются в Netty-потоке, а не в главном треде игры

### Доказательная база
- bdlib `NetChannel` (наша база): `ServerHandler`/`ClientHandler` вызывают `serverChain`/`clientChain` прямо из `channelRead0` — это Netty IO-поток.
- FML 1.7.10: `SimpleChannelHandlerWrapper.channelRead0` (официальный `SimpleNetworkWrapper`) вызывает `onMessage` **без планирования**; собственный runtime-канал FML (`EntitySpawnHandler`) мутирует `WorldClient` прямо из `channelRead0`.
- AE2 rv3 (жёсткая зависимость): `pack.serverPacketData(...)` вызывается напрямую из хендлера — та же схема.
- В FML 1.7.10 **не существует API планирования вообще**: `IThreadListener`/`addScheduledTask` в исходниках ветки 1.7.10 отсутствуют (появились в 1.8).

### Что именно мутируется из Netty-потока у нас (каталог по хендлерам)
| Хендлер | Мутации | Тяжесть |
|---|---|---|
| `MsgSetRecipe2/3` (энкодер) | 9 последовательных записей слотов инвентаря TE + `updateRecipe()` (запись результата) | **Единственное окно с реальным последствием**: главный тред может тикать TE между записями — транзиентно несогласованный рецепт; в микросекундном окне можно закодировать неверный шаблон |
| `MsgSetLock` (инскрайбер) | `topLocked/bottomLocked :=` (boolean + `lastChange`), UpdateKind SAVE+GUI → только chunk-modified флаг | доброкачественно |
| `MsgVisualisationMode` (визуализатор) | запись в NBT held-стека (HashMap) с главного треда читается onUpdate | на Java 8 HashMap — максимум транзиентное неверное значение; доброкачественно |
| `MsgVisualisationData` (клиент) | замена ссылок на новые immutable Seq (`currentLinks`/`dense`/`normal`) | уже crash-безопасно по построению (swap-based); максимум 1 кадр смешения старых/новых данных |

### Как бы я это исправил (пошагово)
1. Новый `misc/MainThreadQueue`: `ConcurrentLinkedQueue[() => Unit]` + `@SubscribeEvent onServerTick(ev: TickEvent.ServerTickEvent)` (фаза END) — полный дренаж очереди на главном треде сервера каждый тик. Регистрация на FML bus рядом с `VisualiserPlayerTracker`.
2. `MachineEncoder`: тела `MsgSetRecipe2/3` оборачиваются в `MainThreadQueue.enqueue { () => <текущее тело> }`. Все проверки (`instanceof ContainerEncoder`, `canInteractWith`) выполняются в момент дренажа — семантика та же, даже свежее.
3. `MachineInscriber`: то же для `MsgSetLock` (унификация, почти бесплатно).
4. `ItemVisualiser`: то же для `MsgVisualisationMode` (убирает доступ к NBT HashMap с чужого потока).
5. Клиентский `MsgVisualisationData` **не трогаем** — уже безопасен (swap immutable-ссылок).
6. Стоимость: ≤1 тик (50 мс) задержки на эти GUI-действия — незаметно. Риск самого исправления: игрок может выйти из игры между постановкой в очередь и дренажом — дренаж это переживёт (проверки `canInteractWith` вернут false, сообщение просто отбрасывается).
7. Оценка severity ДО исправления: низкая (эпохальная норма экосистемы 1.7.10, 10+ лет работы этих модов). НО исправление дешёвое, локальное и строго безопасное — рекомендую выполнить.

## Находка 2 (мелочь): `UpdateChecker.checkAsync(side)` — параметр `side` не используется
Мёртвый параметр API. Как бы исправил: удалить параметр, вызов `UpdateChecker.checkAsync()` в `AE2Stuff.postInit`. Чистота кода, не дефект.

## Находка 3 (мелочь, харденинг): `isNewer` принимает любые строки с цифрами
Гипотетический тег не в формате `v0.5.1.N` (например, `v1.0-beta` или legacy `AE2.Stuff.rv3-v…` вернись вfuture) мог бы дать ложное срабатывание (`nums("v1.0-beta")=[1,0]` → «новее»). Сейчас все релизы `v0.5.1.N` — дефекта нет. Как бы исправил: в `fetchLatestReleaseTag` фильтр тега по шаблону релизов `"^v\\d+(\\.\\d+)*$".r.matches(tag)` — не подходящий тег просто игнорируется, «обновлений нет».

## Прочее, проверено в этом проходе — чисто
- `TileWireless`: все мутации `link` (WORLD-слот!) идут только из item-use путей (главный тред) — из хендлеров пакетов не мутируется; auto-reconnect в serverTick корректен.
- `Security`, `VariableIdlePower`, `SleepableTile`, `GridTile` (persist/invalidate/chunk-unload) — повторно чисты.
- `ContainerUpgradeable` (блокировка Network Tool слота, transferStackInSlot), `UpgradeableHelper`, `AE2Textures` — чисты.
- `WidgetSlotLock`, `ItemWirelessKit` (security-проверки обоих концов линка, loadChunk перед доступом) — чисты.
- `GUIs` в `AE2Stuff` — унаследованный member `GuiHandler`; наш override безопаснее базового bdlib (null вместо исключения на неизвестный ID).

## Итог
- **Исправления применены релизом v0.5.1.25** (коммит `ba66497`, CI зелёный): MainThreadQueue + перенос трёх серверных хендлеров на главный тред + чистки UpdateChecker. Клиентский `MsgVisualisationData` не тронут (уже безопасен).
- Поиск на этом проходе завершён; следующий аудит должен начаться с чистой проверки новых файлов (MainThreadQueue/UpdateNotifyHandler после правок) и менее изученных путей (bdlib multiblock, GUI-рендер).
