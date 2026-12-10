# Аудит кода AE2 Stuff — 12-й проход (хвосты TE/рендера + CI-инструментарий)

**Дата:** 2026-12-10 · **База:** `0d07fb3` (= `v0.5.1.27`) · **Фокус:** TileWireless/GridTile/BlockWireless целиком, BlockWrenchable+CoFH+EventHelper, GL-математика визуализатора, CI-скрипты как код, build.gradle

## Находка (исправлена): mcmod.info — пустое описание и URL оригинального автора

**Суть:** в `resources/mcmod.info` поле `description` пустое (в списке модов игры — пустая строка), а `url` указывает на `bdew.net` (сайт оригинального автора, к проекту форка отношения не имеет). Игрок кликает по ссылке мода в списке и попадает не туда.

**Как решил:** описание заполнено сжатой английской формулировкой (состав мода + «actively maintained fork»); `url` → `https://github.com/Max-Haswell/AE2-Stuff`; в `authorList` добавлен `Max-Haswell` (bdew сохранён первым с credit «Original mod by bdew»). Токен `@AE2STUFF_VER@` сохранён — CI-проверка подстановки версии не задета.

## Прочее проверено в этом проходе — чисто

| Область | Результат |
|---|---|
| `TileWireless` (хвост: setupConnection/breakConnection/invalidate/onChunkUnload/shouldRefresh) | чист: симметричная установка idle-мощности (половина на каждый конец), destroy идемпотентен (проверено в 8-м), meta-синхронизация с world-guard'ами, повторная установка линка через serverTick |
| `GridTile` (целиком) | чист: cachedNodeTag-снапшоты (chunk-unload → writeToNBT ordering), серверная-only инициализация узла, securityBreak сохраняет данные TE |
| Дроп при разборе (3 пути) | чист: добыча (`getDrops` → `getSavedBlock`), CoFH dismantle (getSavedBlock явно), wrench (`destroyBlock` → bdlib `BlockKeepData.getDrops` → getSavedBlock) — данные TE сохраняются везде |
| `BlockWrenchable` | чист: security + EventHelper fail-closed в обоих путях (canDismantle и активация), client/server разделение, `func_147480_a` с дропом |
| `BlockWireless` | чист: breakBlock → doUnlink до разрушения TE, client-safe |
| GL-математика визуализатора (грани кубов, renderLinks) | чист: Int-арифметика цветов, P2P-фильтр COMPRESSED, пустой тесселятор безопасен, push/pop сбалансированы |
| `MouseEventHandler` (хвост) | чист: отмена события только при реальной смене режима |
| `generate-release-notes.sh` (полный разбор) | чист: set -euo pipefail, trap на mktemp, экранирование `|`, fallback-строка пустого диапазона, устойчивый к отсутствию prev_tag |
| `update-gtnh-deps.sh` (head) | чист: set -u, retry/timeouts, sort -V вместо ненадёжного `<latest>`, комментарии задокументированы |
| `build.gradle` (полный) | чист: processResources токены, PSD-исключения во всех jar, FMLAT-манифест в jar и dev-jar, artifacts/publishing консистентны |
| `release.yml` (проверка jar) | чист: проверка наличия всех 3 jar, классов, версии в mcmod.info, absence токена, UTF-8 ru_RU, major-версия байткода ≤ 52 |

## Релиз
Исправление mcmod.info + отчёты аудита выпускаются коммитом → CI собирает v0.5.1.28.
