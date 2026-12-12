# Аудит 31 — сетевой слой (MainThreadQueue, bdlib NetChannel/SerializedMessageCodec) + кумулятивная регрессия: 0 дефектов

## Область проверки

1. `misc/MainThreadQueue.scala` (наш класс, полностью);
2. bdlib `network/NetChannel.scala` + `SerializedMessageCodec.scala` (allowlist,
   enforce-фильтр, пайплайн) + конфигурация `assets/bdlib/config/net-filter.cfg` +
   `NetworkSecurityConfig`;
3. Совместимость всех 4 наших сообщений с allowlist bdlib;
4. Кумулятивная регрессионная проверка правок аудитов 8–27 против HEAD.

## Что проверено и почему чисто

1. **MainThreadQueue:** `ConcurrentLinkedQueue` (потокобезопасно для Netty-потока →
   server thread); drain в `ServerTickEvent END` с try/catch на каждое действие
   (одна ошибка не роняет очередь); `clear()` на старт/стоп сервера (аудит-24);
   все три серверных обработчика (MsgSetRecipe3/MsgSetLock/MsgVisualisationMode)
   идут через `enqueue`; клиентский обработчик (MsgVisualisationData) мутирует
   только `@volatile`-поля и читает инвентарь без записи — очередь не нужна.
2. **NetChannel:** обработчики ставятся в пайплайн после кодека; `channelRead0`
   в try/catch — кидание в хендлере не убивает Netty-тред; `isDefinedAt`-гард с
   warn для неизвестных сообщений; инициализация каналов одноразовая (`sys.error`
   при повторе); send-методы используют правильные стороны (SERVER для отправки
   игрокам, CLIENT для toServer).
3. **SerializedMessageCodec:** allowlist через переопределение `resolveClass`,
   `enforceFilter = true` (поставляемый `net-filter.cfg` пуст, enforce=yes);
   `decode` в catch Throwable — битый пакет дропается, не роняя соединение.
4. **Исследование-кандидат (java.lang.Boolean):** в allowlist есть
   Float/Double/Integer/Number, но нет Boolean; у `MsgSetLock(slot, lock)` поле
   Boolean. Разбор: параметр `Boolean` в Scala case class компилируется в
   **примитивное** поле `Z` — Java-сериализация пишет примитивные поля сырыми
   байтами внутри дескриптора класса (resolveClass вызывается только для
   ordinary-object классов; String — через TC_STRING, примитивы — inline).
   Значит `resolveClass("java.lang.Boolean")` для MsgSetLock не вызывается.
   Float/Double/Integer в allowlist — для боксированных полей сообщений других
   модов bdew. Все поля наших сообщений: примитивы, String, NBTTagCompoundSerialize
   (пишет `[B` — allowlisted), VisualisationData (Externalizable, allowlisted,
   внутри примитивы), Enumeration$Val/Value/ValueSet + VisualisationModes$ +
   BaseMessage — всё allowlisted. **Дефекта нет** (кандидат снят с доказательством).
5. **Кумулятивная регрессия аудитов 8–27 (10 проверок, все зелёные):**
   `damageDropped(meta)=0` во всех 4 блоках; TileEncoder — afterTileBreakSave
   удаляет только `ae_node`, `beforeTileBreakLoad` подставляет UP; константы
   estimatedSize (13/10/2048) и MAX_PACKET_BYTES=30720; guard+oversizeWarned в
   ItemVisualiser; `MainThreadQueue.clear()` ×2 в AE2Stuff; heal-блок в
   TileWireless; бюджет 30720 + halveLists в EncoderOverlayHandler;
   required-after ×2 в mcmod.info; number-key гард в SlotFakeCrafting;
   `take(64)` ×2 (клиент и сервер).

## Статус

- **Дефектов не найдено — релиз не выпускается** (правило «проход без дефектов →
  без релиза», прецеденты аудитов 19/28/29/30).
- Отчёт закоммичен вместе со следующим кодовым коммитом (docs-only пуш запрещён).
