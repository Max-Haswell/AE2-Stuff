# Аудит кода AE2 Stuff — 10-й проход (полное покрытие достигнуто)

**Дата:** 2026-12-10 · **База:** `6b1274a` (= `v0.5.1.26`) · **Фокус:** bdlib-интеракции не проверявшиеся напрямую + TileInscriber/TileEncoder перечитывание + раскладка всех GUI

## Вердикт: ошибок не найдено (0 дефектов). Релиз не требуется.

## Что проверено в этом проходе

### bdlib-интеракции (впервые напрямую по исходникам bdlib)
| Интеракция | Результат |
|---|---|
| `PersistentInventoryTile` persistLoad/persistSave | чист: bounds-check слота при загрузке (0..size), список Items с Slot-тегом |
| `SidedInventory.canInsertItem`/`canExtractItem` | чист: база `allowSided && isItemValidForSlot`; наши переопределения консистентны (allowSided=true у обоих TE) |
| `DataSlotPos` (TileWireless.link) | чист: симметричный save/load, отсутствие ключа → None (старые сейвы безопасны) |
| `Machine.tuning` порядок инициализации | чист: registerMachine присваивает секцию до использования lazy-значений |
| `PoweredMachine` (ключи MaxReceivedEnergy/…) | чист: lazy vals никогда не вычисляются (мы используем свои ключи) — конфиг не требуется |
| `BaseContainer.transferStackInSlot` + `addStackToSlots(null, …)` | чист: null-safe (`if (stack == null) return null`) — shift-click по пустому слоту не падает |
| `NoInvContainer.slotClick` SlotClickable-dispatch | чист: диапазон проверен `isDefinedAt`, наш ContainerEncoder переопределяет с доп. логикой |
| `InventoryCrafting` в `updateRecipe` | чист: onCraftMatrixChanged у Container — no-op по умолчанию, результат ставится явно |

### Перечитанные файлы (полностью)
- **`TileInscriber`** — старт/финиш рецепта, переименование именными прессами (incl. очистка имени + пустой NBT-тег), частичная валидация хопперами, ориентация пластин (обе стороны), приоритет rename → recipe, sleep/resume при занятом выходе. **Чист.**
- **`TileEncoder`** — encodePattern (null-guards, wildcard → NBT-плейсхолдеры совместимы с парсером MsgSetRecipe3), findMatchingRecipeStack (fuzzy/storage/craftable-fallback), markDirty без рекурсии. **Чист.**
- **`ContainerEncoder`** — slotClick (blank-pattern swap + detectAndSendChanges hack), transferStackInSlot (bounds + canTakeStack + TE-слоты только через patternSlot), detectAndSendChanges closeScreen security re-check. **Чист.**
- **`ContainerInscriber`/`GuiInscriber` раскладка** — ширины 211/246/317, апгрейды x=187 (y 8..96), tool-сетка 3×3 (186,113 → ≤238,165), 5×5 (221,72 → ≤309,160), инвентарь игрока (8,94/152 → ≤168,168) — пересечений нет, текстуры покрывают слоты, UV фона 176 без заворота. **Чист.**
- **`data.scala` (VisualisationData)** — version-check, bounds 65536, flag-маски, link-index bounds; на несовпадении версии остаётся пустой набор (не краш). **Чист.**
- **`VisualiserPlayerTracker`** — null-guards, UUID-карта (мутация только на главном треде), reset на logout/dim/respawn. **Чист.**
- **`CreativeTabs.findTabIcon`** — порядок инициализации объектов: на момент создания таба блоки ещё не зарегистрированы, но fallback (ItemVisualiser-объект / quartz) не-null → `.get` не падает. **Чист.**

### Полное покрытие кодовой базы
После 10 проходов прочитаны **все 63 Scala-файла** (60 исходных + MainThreadQueue, UpdateChecker, UpdateNotifyHandler), все ресурсы, конфиги, workflow и release-скрипт. Существенно перечитанные файлы проверялись по 2–3 раза в разных контекстах.

## Почему не запускается релизная сборка
По установленному правилу релиз выпускается **только при реальных исправлениях**: в этом проходе дефектов нет, изменений кода нет. Пуш docs-only коммита (отчёт) вызвал бы пустой релиз — как в случае с отчётом аудита 8, который я отменял. Отчёт остаётся в рабочем каталоге (`audit-report-10.md`) и будет включён в следующий коммит с реальными изменениями кода.

## Рекомендация на будущее
Кодовая база стабилизирована: 10 аудитов, последние 3 прохода дали только hardening (threading, JMM-видимость). Следующие возможные направления работы (по желанию):
- очистка неиспользуемых build-зависимостей (GTNHLib, Baubles-Expanded) — предложено ранее;
- тестовый релиз для проверки уведомления об обновлении у игроков на ≤ v0.5.1.26 (пустой коммит по запросу).
