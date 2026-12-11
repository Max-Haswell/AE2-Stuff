# Аудит кода AE2 Stuff — 14-й проход (обратная сверка локализаций + контракты AE2 + GUI-виджеты)

**Дата:** 2026-12-10 · **База:** `e4d7037` (= `v0.5.1.29`) · **Режим:** находки → подтверждение → исправление → релиз

## Находка 1 (исправлена): прогресс инскрайбера может превысить 1.0 — переполнение UV прогресс-бара

**Механика дефекта:**
- `TileInscriber`: `progress += progressPerTick` без клампа; `progressPerTick = (1/cycleTicks) * (1 + speedCards)`.
- bdlib `WidgetFillDataSlot.draw` вычисляет `fill = value / maxVal` **без ограничения**, `drawTextureInterpolate` → `Texture.interpolate(t, 0, 1-fill, …)` — при `fill > 1` UV-координаты выходят за пределы текстуры в атласе → сэмплы из соседних текстур атласа (видимый мусор в полоске).
- Два сценария: (а) финальный тик с картами скорости — перескок с ~0.95 до ~1.0x на 1 тик (тултип показывает «103%»); (б) конфиг `CycleTicks = 1` + 5 карт скорости → `progressPerTick = 6.0` → явный артефакт, значение висит при заблокированном выходе.

**Как решил:** в `TileInscriber.serverTick` `progress := math.min(1F, progress.value + progressPerTick)`. Условие финиша `progress >= 1F` не меняется, расход энергии не меняется, визуально полоска и тултип ограничены 100%.

## Находка 2 (исправлена): NPE от сторонних реализаций IInscriberRecipe с нарушенным контрактом

**Механика:** встроенные рецепты AE2 несут `@Nonnull Optional` — безопасно. Но `InscriberRegistry.addRecipe` принимает **любую** реализацию `IInscriberRecipe` от третьих модов; `null` из `getTopOptional()/getBottomOptional()` или `getInputs()` у чужого аддона → NPE внутри `serverTick` → падение сервера.

**Как решил:** в `TileInscriber` добавлены нормализующие хелперы `safeOptional` (null → `Optional.absent()`) и `recipeInputs` (null → `Seq.empty`), применены во всех точках доступа (`isMatchingFullRecipe`, `isMatchingPartialRecipe` × 4 вызова). Содержимое null уже обрабатывается `isSameRecipeStack`.

## Проверено в этом проходе — чисто

| Проверка | Результат |
|---|---|
| **Обратная сверка локализаций**: все 31 статический ключ `ae2stuff.*` из кода + динамические суффиксы `visualiser.mode.*` (5 режимов) | присутствуют в en_US и ru_RU |
| `ItemWirelessKit`: исключение `FailedConnection` | перехвачено (сообщение + `tile.doUnlink()`), состояние линка вычищено; серверный тик ловит Throwable |
| AE2 `IGrowableCrystal.triggerGrowth` контракт | null-возврат обработан циклом гровера |
| bdlib `DataSlotNumeric` | `+=`/`:=`/`.value` публичны — кламп без изменения API |

## Статус
- **Исправления применены** (по подтверждению владельца): кламп прогресса + null-guard'ы контракта `IInscriberRecipe` — одним коммитом с этим отчётом → CI собрал **v0.5.1.30**.
