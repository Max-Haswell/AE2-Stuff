# Аудит 29 — активы, локализация, конфиги: 0 дефектов

## Область проверки

Механические сквозные проверки, которые CI не выполняет: код↔lang-ключи,
плейсхолдеры en↔ru, иконки↔файлы текстур, размеры PNG vs UV-прямоугольники,
FMLAT-манифест, `M:`/`P:`/`C:`/`B:`/`I:` ссылки recipes.cfg против API и реестра
пина AE2 rv3-beta-1107-GTNH, условия `MachineEnabled` против tuning.cfg,
mcmeta-анимации, parity остальных 7 языков (info), файлы кастом-конфигов.

## Что проверено и почему чисто

1. **Lang-ключи (33 ссылки из строковых литералов кода + 5 динамических
   `ae2stuff.visualiser.mode.*`):** все существуют в en_US и ru_RU. Ложные
   срабатывания первого скрипта (имена пакетов из импортов, усечённый
   `ae2stuff.Inscriber.name` = реально `tile.ae2stuff.Inscriber.name`) исключены
   повторным разбором только строковых литералов. Обратный проход: непрямые ключи
   (`tile./item.ae2stuff.*.name`, `itemGroup.bdew.ae2stuff`) — стандартные
   unlocalized-имена MC, присутствуют.
2. **Плейсхолдеры `%s/%d` en↔ru:** 0 расхождений по всем 48 ключам (CI проверяет
   только парность ключей; различие числа плейсхолдеров роняло бы форматирование
   в рантайме — проверено вручную).
3. **Иконки:** все 14 блочных (`encoder/{side,top_on,top_off}`,
   `grower/main_{on,off}`, `inscriber/{side_on,side_off,top}`,
   `wireless/{side_on,side_off,top_on,top_off}`, `icons/lock/{on,off}`) и 2
   предметных (`items/visualiser`, `items/wirelesskit`) существуют; конвенция
   bdlib `Misc.iconName` (lowercase → `textures/blocks/<name>/<path>.png`)
   подтверждена по исходнику bdlib.
4. **Размеры текстур:** `gui/encoder.png` и `gui/grower.png` 256×256 — все
   прямоугольники отрисовки (макс. 176×166) помещаются; анимированные
   `grower/main_on` 32×160 (5 кадров) и `inscriber/side_on` 32×224 (7 кадров) —
   высота кратна ширине, mcmeta — валидный JSON, индексы кадров в диапазоне.
   Текстуры AE2 (`textures/guis/inscriber.png`, `mac.png`,
   `advanced_toolbox.png` — 256×256) покрывают UV-ы всех полос апгрейдов/тулбоксов.
5. **FMLAT:** `META-INF/ae2stuff_at.cfg` существует (4 public-поля GuiContainer
   через SRG-имена, заимствованы из NEI — используется bdlib BaseScreen).
6. **recipes.cfg против пина AE2:**
   - `M:calcProcessor/engProcessor/wireless/purifiedFluixCrystal` (+ из
     custom-configs `M:fluixDust/skyDust`) — все есть в `IMaterials` (получен
     список методов из исходника API);
   - `C:cableGlass/Transparent` — `IParts.cableGlass()` существует,
     `AEColor.Transparent` существует;
   - `B:appliedenergistics2:"tile.BlockQuartzGrowthAccelerator"`,
     `"tile.BlockInscriber"`, `I:"item.ToolNetworkTool"` — валидность
     доказана по цепочке регистрации AE2:
     `AETileBlockFeatureHandler.register()` → `registryName = "tile." + name`,
     где `FeatureNameExtractor.get()` = `Class.getSimpleName()` (без subName) —
     `tile.BlockQuartzGrowthAccelerator`, `tile.BlockInscriber`;
     предмет — аналогично `item.ToolNetworkTool` (ItemFeatureHandler);
   - `B:ae2stuff:{Grower,Encoder,Inscriber,Wireless}` — имена наших блоков.
7. **Условия `MachineEnabled{Encoder,Grower,Inscriber,Wireless}`** — все секции
   есть в tuning.cfg с `Enabled = Y`; все ключи, читаемые кодом
   (IdlePower/CycleTicks/CyclePower/PowerCapacity/PowerBase/
   PowerDistanceMultiplier), присутствуют; «мёртвых» ключей tuning нет
   (энкодер, например, использует только IdlePower — так и задумано).
8. **files.lst** = `tuning.cfg + recipes.cfg` — совпадает с файлами в каталоге;
   **custom-configs/no_meteorites_v1.0.cfg** — опциональный файл: все его
   `M:`/`B:`/`OD:`-ссылки валидны (sky stone = `tile.BlockSkyStone`, подтверждено
   AEJSONConfig того же пина).
9. **mcmod.info:** `logoFile` пуст (нет ссылки на отсутствующий логотип),
   зависимости required-after из аудита-18 на месте.
10. **Остальные языки (de/fr/hu/it/ko/pt/zh):** частичные переводы, 0 лишних
    (несуществующих в en_US) ключей — при отсутствии ключа FML штатно откатывается
    на en_US; стоящее правило 1:1 касается только ru_RU — оно выполняется (CI).
11. **Геометрия adv-toolbox сеток** (5×5) в GuiGrower/GuiInscriber/контейнерах:
    сетки слотов внутри нарисованных фонов, колонка апгрейдов не пересекается
    с сеткой.

## Статус

- **Дефектов не найдено — релиз не выпускается** (правило «проход без дефектов →
  без релиза», прецеденты аудитов 19 и 28).
- Отчёт закоммичен вместе со следующим кодовым коммитом (docs-only пуш запрещён).
- Примечание: отчёт утерян при пересоздании песочницы и восстановлен дословно
  перед аудитом-30.
