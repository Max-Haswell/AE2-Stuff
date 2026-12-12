# Аудит 30 — CI-workflow релизов, bdlib Machine-база, серверные обработчики сообщений: 0 дефектов

## Область проверки

Последние не покрытые области: `.github/workflows/release.yml` +
`.github/scripts/{generate-release-notes.sh, update-gtnh-deps.sh}` (сам генератор
релизов), базовые классы bdlib (`machine/Machine`, `machine/PoweredMachine`,
`config/MachineManager`), наш `Machines.scala`/`Items.scala` (гейтинг `enabled`),
серверные обработчики `MsgSetLock`/`MsgVisualisationMode` (валидация контейнера,
прав и аргументов).

## Что проверено и почему чисто

1. **release.yml:** checkout с полной историей/тегами; последовательный concurrency
   (не отменяет идущие релизы); строгая построчная проверка ru_RU vs en_US (ключи +
   плейсхолдеры); вычисление версии = max(теги, опубликованные релизы) + 1, с
   переиспользованием тега HEAD при ручном перезапуске; проверка артефактов
   (3 jar не пустые, классы мода, подстановка версии в mcmod.info, отсутствие
   незамещённого токена, валидный UTF-8 ru_RU, bytecode major ≤ 52 = Java 8);
   публикация с явной проверкой `draft=false`/`prerelease=false` через API.
2. **generate-release-notes.sh:** соответствует standing-формату (таблица
   `| # | Описание изменения | Коммит |`, экранирование `|`, ссылка
   `[short7](repo/commit/sha)`, единственный `---`, установка в 4 шага с Forge из
   build.properties, обязательные ссылки AE2 rv3 + BdLib); диапазон
   prev_tag..HEAD (все коммиты пуша, в хронологическом порядке); фолбэки
   (первый релиз — от базового коммита rv3; пустой диапазон — строка о пересборке).
3. **update-gtnh-deps.sh:** сортировка версий `sort -V` вместо лексикографического
   `<latest>` Nexus (комментарий обоснован), исключение `-pre/-snapshot`,
   graceful-деградация при недоступной сети (закреплённые версии), sed-замена
   безопасна (версии не содержат `|`/`&`). Авто-обновление пинов GTNH при push —
   осознанный дизайн workflow (opt-out только для ручного запуска).
4. **bdlib Machine/MachineManager:** `registerMachine` гейтит по `getBoolean
   ("Enabled")` → блок/TE/GUI регистрируются только включённым машинам; TE —
   под именем `modid.name`; наш `Machines.scala` регистрирует все 4 машины,
   `Items.scala` — WirelessKit только при `MachineWireless.enabled` (рецепт кита
   в recipes.cfg тоже под `if MachineEnabled Wireless` — согласовано).
   `MachineWireless` без GuiProvider → не попадает в GuiHandler (guiId-unique
   инвариант аудита-13 не нарушается).
5. **PoweredMachine lazy-ключи** (`MaxReceivedEnergy`/`ActivationEnergy`/
   `MaxStoredEnergy`) в нашем tuning.cfg отсутствуют, но нигде не читаются
   (lazy — не вычисляются; grep 0 использований; tuning.cfg апстрима идентичен
   нашему без секции UpdateChecker) — dormant, не дефект.
6. **MsgSetLock (MachineInscriber):** обработчик требует открытый
   `ContainerInscriber` + `canInteractWith` (= isUseableByPlayer +
   canPlayerModifyBlock — security BUILD), выполняется в MainThreadQueue (server
   thread), имя слота валидировано («top»/«bottom», иначе warn) — произвольная
   запись в чужие TE невозможна.
7. **MsgVisualisationMode (ItemVisualiser):** валидация `mode != null &&
   modes.contains(mode)` (белый список 5 режимов) + игрок должен ДЕРЖАТЬ
   визуализатор в текущем слоте — модифицируется только свой предмет; в
   MainThreadQueue. `getMode` при чтении из NBT гардирует диапазон id
   (`0 <= id < maxId`, иначе FULL) — битый байт не уронит клиент.
8. **Upgrades.SPEED.registerItem(machine, max)**: max (3 у Grower, 5 у Inscriber)
   совпадает с размером UpgradeInventory (3/5 слотов, stackLimit=1) — переполнение
   карт по построению невозможно; `cards(SPEED)` согласован с обеими
   тиковыми логиками.

## Статус

- **Дефектов не найдено — релиз не выпускается** (правило «проход без дефектов →
  без релиза», прецеденты аудитов 19/28/29).
- Отчёты 28 и 29 (утерянные при пересоздании песочницы) восстановлены дословно;
  все три отчёта закоммичены со следующим кодовым коммитом.
