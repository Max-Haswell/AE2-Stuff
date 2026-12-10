# Аудит кода AE2 Stuff — 11-й проход (сетевой кодек и зависимости)

**Дата:** 2026-12-10 · **База:** `6b1274a` (= `v0.5.1.26`) · **Фокус:** безопасность десериализации сетевого канала bdlib, плейсхолдеры локалей, unused-зависимости

## Находка 1 (исправлена): legacy-сообщения MsgSetRecipe/MsgSetRecipe2 — недостижимый код с лишней поверхностью десериализации

**Доказательства (по исходникам bdlib 1.12.0-GTNH — точной версии, под которую собирается мод):**
- bdlib 1.12.0-GTNH содержит `SerializedMessageCodec` с **allowlist-фильтром классов** при десериализации (`resolveClass`), и в комплектном конфиге `net-filter.cfg` стоит `enforce = yes` — фильтр принудителен по умолчанию.
- Наши классы сообщений перечислены в жёстком белом списке bdlib, **но** у `MsgSetRecipe`/`MsgSetRecipe2` полезная нагрузка — вложенные scala-коллекции (`scala.collection.immutable.Map$MapX`, `$colon$colon`, `Nil$`), которых в списке нет и которые никто не добавляет (`addValidClass` вызывается bdlib только для своих классов).
- Следствие: эти сообщения **физически не могут пройти декодирование** при текущем bdlib — хендлеры (в т.ч. ответ «client outdated») никогда не выполнялись. Проверено по всей цепочке: `decode → resolveClass → InvalidClassException → "Error decoding packet"`.
- Живые пути НЕ задеты: `MsgSetRecipe3` транспортирует NBT байтовым массивом (`NBTTagCompoundSerialize.writeObject` → `[B`, `[B` в списке), `MsgVisualisationData` — Externalizable с примитивами, `MsgSetLock` — String (мимо resolveClass) + примитив, `MsgVisualisationMode` — `Enumeration$Val` из списка. NEI-оверлей энкодера (единственный отправитель) с самого upstream-коммита d5081aa использует MsgSetRecipe3.

**Как решил:** удалил `MsgSetRecipe`/`MsgSetRecipe2` (классы + импорты + два хендлер-кейса в `MachineEncoder`, включая неиспользуемые после этого импорты ChatComponentText/ChatStyle/EnumChatFormatting). Побочный эффект — на старых bdlib **без** фильтра из нашего протокола исчезают gadget-привлекательные структуры Map/List. Единственные отправители этих сообщений — клиенты эпохи 0.4.x, которых в GTNH-окружении нет.

## Находка 2 (исправлена): неиспользуемые сборочные зависимости GTNHLib и Baubles-Expanded

**Доказательства:** grep по `src/` — ноль импортов `cofh`-нет (CoFH используется: `IDismantleable` в `BlockWrenchable`), но `gtnhlib`/`GTNHLib`/`baubles`/`Baubles` в исходниках не встречаются ни разу; записи в `build.gradle` (compile-deps) и `build.properties` были скопированы из шаблона.

**Как решил:** убраны из `build.gradle` (2 compile-записи), `build.properties` (2 ключа), а также из трекинг-списков автообновления — `.github/scripts/update-gtnh-deps.sh` (DEPS-массив) и `build.gradle` (gtnhArtifacts-карта). Оба списка итерируются с guard'ами, укорочение безопасно. CoFH/waila/buildcraft/NEI/CCC **не тронуты** — реально используются компилятором.

## Прочее проверено в этом проходе — чисто

| Проверка | Результат |
|---|---|
| Плейсхолдеры `%s/%d` в en_US vs ru_RU (программная сверка по каждому ключу) | расхождений нет |
| `ItemVisualiser.getMode/setMode` | null-safe, bounds 0..maxId, дефолт FULL |
| `findGridNode` (перебор сторон) | distinct + headOption — чисто |
| bdlib `NBTTagCompoundSerialize`/`ItemStackSerialize` | байтовый транспорт NBT — без вложенных классов |
| bdlib `NetworkSecurityLoader` | конфиг `config/bdlib/*.cfg` читается после preInit bdlib (required-after гарантирует порядок) |
| `update-gtnh-deps.sh` после правки | итерация по укороченному списку, guard'ы на месте |

## Релиз
Оба исправления + отчёты аудита 10 и 11 выпускаются одним коммитом → CI автоматически собирает v0.5.1.27.
