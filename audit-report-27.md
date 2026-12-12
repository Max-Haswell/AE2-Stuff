# Аудит 27 — NEI-оверлей энкодера: MsgSetRecipe3 без гарда размера пакета

## Найденное

**Дефект:** `EncoderOverlayHandler.overlayRecipe` (NEI-перенос рецепта в энкодер) строит
NBT с до 9×64 альтернативных предметов на слот (wildcard-ингредиенты расширяются через
`getSubItems`, кэп 64 на слот) и отправляет `MsgSetRecipe3` **без проверки размера**.

Ванильный 1.7.10 жёстко ограничивает custom payload **32767 байтами**
(`C17PacketCustomPayload` бросает `IllegalArgumentException("Payload may not be larger
than 32767 bytes")` при превышении). Проверено по исходникам: bdlib
(`SerializedMessageCodec` → `writeObject(NBTHelper.toBytes(tag))`) не разбивает и не
проверяет размер; FML 1.7.10 `FMLProxyPacket.toS3FPacket()` — прямой passthrough в
`S3FPacketCustomPayload` без chunking'а. Итог: переполнение роняет отправку пакета
(клик по NEI-оверлею).

Оценка размера: ItemStack NBT ≈ 15 байт базовых полей + NBT-компаунд предмета
(моддед-предметы — сотни байт). 9 слотов × 64 стека × 200-500 Б ≈ 115-290 КБ ≫ 32 КБ.
Реалистичный триггер: рецепт с ore-dict/dye-альтернативами или предметами с крупным NBT.

**Как бы решил (и сделано):** бюджет 30720 байт — тот же стандарт, что уже принят в
`items/visualiser/data.scala` (`MAX_PACKET_BYTES = 30720`, аудиты 20-21) для того же
лимита, оставляет ~2 КБ на сериализационный оверхед. Если `NBTHelper.toBytes(data)`
(то самое сжатое GZIP-представление, которое bdlib кладёт в payload) больше бюджета —
списки альтернатив урезаются вдвое за итерацию (`take(max(1, n/2))`), ≤7 итераций.
Деградация безопасна: серверный `TileEncoder.findMatchingRecipeStack` ищет по списку
**любую** подходящую альтернативу в AE-хранилище — урезанный список лишь сужает поиск.
Фолбэк: если даже по 1 предмету на слот не влезает (патологический NBT) — пакет не
отправляется (return) + debug-лог.

## Проверено и признано чистым (по референсам)

1. **Grower vs `TileCrystalGrowthChamber` (GTNH-форк, прямой аналог):** темп роста
   1+`speedCards` прогресса за цикл (у нас `0 to speedCards`, у эталона `1+cards` —
   эквивалентно), whole-stack конверсия семян (`maybeStack(size)`), потребление пластин
   fluix-крафта, null-гарды `triggerGrowth` (в rv3-fork возвращает null только при
   прогрессе ≥ FINAL_STAGE — для легитимных предметов недостижимо; наш цикл гардит null),
   `canFitFluix` консистентна с bdlib `addStackToSlots` (одинаковый maxPerSlot).
   Sleep/wake-семантика: `injectAEPower → wakeup()` + self-heal раз в 100 тиков —
   машина не залипает при нехватке энергии.
2. **Inscriber (семантика Press/Inscribe):** наши 4 слота, потребление среднего всегда +
   top/bottom только для `InscriberProcessType.Press` — **идентично всем четырём
   эталонам**: AE2 vanilla `TileInscriber` (Press → `setInventorySlotContents(0/1, null)`),
   GTNH `TileAdvancedInscriber.tryStartJob()`, bdew-апстрим, наша версия. В rv3-GTNH
   пресс-рецепты зарегистрированы как `Inscribe` (пластины остаются — сольют
   `ingotGold + LogicProcessorPress → LogicProcessorPrint`, файл circuits.recipe), тип
   `Press` потребляет пластины — наш мод ведёт себя как вся экосистема. Отклонения от
   bdew-апстрима — осознанные прошлые фиксы: `.copy()` для registry-стека, кламп
   прогресса, `math.min(maxStackSize, inventoryStackLimit)` при доставке, null-гарды,
   rename через NamePress (как в AE2 getTask, но по 1 предмету за цикл без потери стека).
3. **ItemWirelessKit / ItemLocationStore vs bdew-апстрим:** отклонения — прошлые фиксы
   (chunk-load перед проверкой, FailedConnection-catch, null-гарды, sneak-clear,
   security-чек через getNode != null).
4. **UpdateChecker / UpdateNotifyHandler (только в нашем форке):** HTTP в daemon-потоке
   с таймаутами 5с, `@volatile` флаги, notifier @SideOnly(CLIENT) на FML bus, lang-ключи
   `ae2stuff.update.*` 1:1 в en_US/ru_RU, секция `UpdateChecker.Enabled` в tuning.cfg,
   сравнение версий покомпонентное, фильтр тегов `^v\d+(\.\d+)*$`.
5. **Серверный обработчик MsgSetRecipe3 (MachineEncoder):** требует открытый
   ContainerEncoder + `canInteractWith`, `take(64)`, `loadItemStackFromNBT` c фильтрами
   null/`getItem != null`,/MainThreadQueue.enqueue — инъекция произвольных стаков
   возможна только в открытый энкодер (нормально для крафт-оверлея), allowlist bdlib
   десериализации не затрагивается.
6. Слоты контейнера Grower (SlotValidating, апгрейды x=187, toolbox x=186) — согласованы
   с геометрией GuiGrower (аудит-19).

## Статус

- Исправление: `nei/EncoderOverlayHandler.scala` (бюджет + recipeNbt/payloadBytes/halveLists).
- Отчёты 26 (examplemod — дефект апстрима AE2, правок не требует) и 27 включены в коммит.
