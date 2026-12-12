# Аудит 28 — wrench-путь, security, GridTile/TileWireless, waila, UI-хендлеры: 0 дефектов

## Область проверки

Полный проход по оставшимся неаудированными файлам: `misc/BlockWrenchable`,
`compat/{WrenchRegistry, AEWrenchHandler, BCWrenchHandler, EventHelperBridge}`,
`grid/{Security, GridTile, VariableIdlePower}`, `machines/wireless/TileWireless`
(полное ядро: doLink/doUnlink/setupConnection/breakConnection), waila-провайдеры,
`nei/InscriberGuiHandler`, `misc/{MouseEventHandler, OverlayRenderHandler,
ContainerUpgradeable, UpgradeableHelper, WidgetSlotLock}`, GUI/Container энкодера
(SlotFakeCrafting/SlotFakeEncodedPattern), корневые `AE2Stuff/CreativeTabs/Items/
Machines/AE2Textures`, визуализатор (`VisualiserOverlayRender`, `data.scala`,
`VisualiserPlayerTracker`, `ItemVisualiser`).

## Что проверено и почему чисто

1. **Wrench-путь — права проверяются на всех трёх путях демонтажа:**
   sneak+wrench (`onBlockActivated` → `canPlayerModifyBlock` + `EventHelperBridge.cantBreak`),
   CoFH `dismantleBlock` (те же чеки, у апстрима НЕ было вообще),
   `canDismantle`. WrenchRegistry/AE/BC-хендлеры идентичны апстриму
   (пустой `doWrench` у AE — как в апстриме). `securityBreak()` в GridTile
   корректно дропает машину с NBT при блокировке по security AE2.
2. **Подозрение на двойной `destroy()` в `TileWireless.breakConnection`** (общее
   соединение уничтожается напрямую и в цикле по партнёру) — проверено по коду
   rv3-GTNH: `GridConnection.destroy()` = repath + `GridNode.removeConnection`
   (`connections.remove(...)` — списочное удаление, no-op при отсутствии) +
   `validateGrid()` — **идемпотентно**, лишний repath/уведомление безвредны.
   А уничтожение *устаревшего* соединения партнёра — улучшение: апстрим просто
   обнулял поле (утечка «висящего» соединения при расхождении полей). Не дефект.
3. **GridTile:** снапшоты узла (persistSave/persistLoad/onChunkUnload preserve=true,
   invalidate preserve=false) согласованы; ensureInitialized — сервер-only с проверкой
   getNode != null; `getNode` лениво восстанавливает узел из снапшота.
4. **Waila:** BaseDataProvider — все колбэки в try/catch с одним красным логом;
   getBodyStrings гардят `hasKey`; NBT-провайдеры пишут только свои ключи.
5. **UI-хендлеры:** InscriberGuiHandler (клик по зоне рецептов с пустым курсором),
   MouseEventHandler (scroll только с визуализатором в руке + cancel),
   OverlayRenderHandler (pushAttrib/pushMatrix и popAttrib/popMatrix симметричны),
   EventHelperBridge (fail-closed, одноразовый лог ошибки).
6. **Слоты энкодера:** SlotFakeCrafting поддерживает number-key (mods 2), гардит
   границы 0..8; SlotFakeEncodedPattern — shift-выдача только в mainInventory
   (9..35, затем 0..8), canTakeStack=false, требует blank-паттерн в слоте.
   ContainerEncoder — security-закрытие в detectAndSendChanges, null-safe blank.
7. **Визуализатор:** data.scala — верхняя граница estimatedSize (аудит-21),
   readExternal со всеми гардами (аудит-20); writeExternal — nodeMap всегда полон
   (линки строятся от тех же нод); GL-баланс VisualiserOverlayRender и
   renderFloatingText подтверждён; @volatile для cross-thread данных.
8. **Жизненный цикл AE2Stuff:** initClient() вынесен в @SideOnly(CLIENT) —
   клиент-классы не грузятся на сервере; GUI-хендлер с CCE-гардами;
   MainThreadQueue/VisualiserPlayerTracker чистятся на старт/стоп сервера (аудит-24).

## Статус

- **Дефектов не найдено — релиз не выпускается** (правило «проход без дефектов →
  без релиза», прецедент аудита-19).
- Отчёт закоммичен вместе со следующим кодовым коммитом (docs-only пуш запрещён).
- Примечание: отчёт утерян при пересоздании песочницы и восстановлен дословно
  перед аудитом-30.
