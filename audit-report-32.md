# Аудит 32 — система сборки и контракты зависимостей: 1 дефект (исправлен)

## Область проверки

`build.gradle`/`build.properties` (custom-updater версий, подстановка токенов,
AT/psd/сourсeJar-упаковка, publishing), публикуемые границы зависимостей
`@Mod(dependencies = ...)` против фактически используемых API bdlib и AE2.

## Верификация контракта bdlib@[1.9.4.109,)

Проверено содержимое `SerializedMessageCodec.scala` и `KeepData.scala` на всех
публикуемых тегах bdlib (GitHub API):

| Тег | ae2stuff в allowlist | enforceFilter | Наши сообщения |
|---|---|---|---|
| 1.9.5, 1.9.6 | 0 | отсутствует (фильтра нет) | проходят без фильтра |
| 1.9.7-GTNH | 9 (в т.ч. MsgSetRecipe3, VisualisationData) | true (по умолчанию) | allowlisted |
| 1.9.8-GTNH, 1.10.0-GTNH, 1.11.0-GTNH, 1.12.0-GTNH | 9 | true | allowlisted |

- Security-коммит `d0f0e8225` («Add checks in deserialization code», 2022-03-27)
  = день релиза 1.9.7-GTNH; ae2stuff-записи добавлены тем же коммитом — до этого
  фильтра не было вообще, поэтому наша сеть работает на **всех** версиях линии.
- Хуки `beforeTileBreakLoad`/`afterTileBreakSave` (KeepData.scala) существуют с
  основания форка (1.9.5) — фикс ориентации энкодера (аудит-25) валиден для всех
  версий ≥ нижней границы.
- Расхождение документации: наш комментарий в packets.scala утверждает
  «1.9.4.109-GTNH — enforce=yes»; на GitHub main-линии enforce появился в
  1.9.7-GTNH, а тега/ветки 1.9.4.x нет (сборка существует только в GTNH Maven,
  недоступном из песочницы). По contemporaneous-исследованию аудита-10 это была
  backport-линия с фильтром. В любом случае граница корректна: обе ветки
  функционирования покрыты.
- Кандидат «java.lang.Boolean вне allowlist» (аудит-31) закрыт тем же
  доказательством: до 1.9.7 фильтра нет, с 1.9.7 примитивные поля не проходят
  resolveClass.

## Дефект: отсутствующая граница зависимости AE2

**Проблема:** `required-after:appliedenergistics2` (без версии) в @Mod и
mcmod.info пропускал rv2-сборки оригинального AE2. Наш код использует rv3-only
поверхность (Optional-аксессоры `IInscriberRecipe` в TileInscriber, definitions
API через рефлексию AE2Defs, `crystalSeed` и пр.) — с rv2 мод падал бы в
рантайме криптичным NoSuchMethod/NoSuchField вместо понятной ошибки FML.

**Как бы решил (и сделано):** жёсткая нижняя граница. Ключевой момент —
**наивная граница `[rv3,)` ошибочна**: Maven `ComparableVersion` считает
`beta` известным pre-release-квалификатором (order −4 < release), поэтому
`rv3-beta-1107-GTNH` < `rv3` и диапазон отвергал бы сами сборки rv3-GTNH.
Корректная граница — `[rv3-beta,)`:
- `rv3-beta-N-GTNH` ≥ `rv3-beta` (дополнительные токены N/GTNH больше null);
- будущий релиз `rv3` (final) и `rv3-rc-*` тоже проходят (release/rc > beta);
- rv2 (`rv2`, `rv2-stable-*`) — отвергаются;
- `rv4-*` (будущее) — проходит.

Исправлено в `AE2Stuff.scala` (@Mod) и зеркально в `mcmod.info`
(bdlib-граница выведена через `@BDLIB_VER@`-токен ReplaceTokens, чтобы
не дублировать константу из build.gradle).

## build.gradle — проверено и чисто

1. Custom-updater: таймауты, graceful-фолбэк на закреплённую версию,
   `Pattern.quote` для ключей, естественная сортировка версий с паддингом
   `%010d`, замена только при изменении; `$`-спецсимволы в версиях GTNH
   невозможны (replaceFirst безопасен).
2. Токены: классы — замена на уровне байткода ForgeGradle (`BDLIB_VER`,
   `AE2STUFF_VER` в @Mod), mcmod.info — ReplaceTokens с `@`-делимитерами
   (CI проверяет подстановку и отсутствие незамещённого токена).
3. Упаковка: FMLAT-манифест в main и dev jar; `**/*.psd` исключены везде;
   sourceJar собирается из sourceMainScala outputs; publishing публикует все 3 jar.
4. Scala 2.11.12 force (бинарно совместим с 2.11.1 Forge) + `-Xexperimental`
   для default-методов — согласовано с комментарием.
5. CI-пины (`update-gtnh-deps.sh` + build.gradle-updater) дублируют друг друга
   согласованно (одинаковый набор артефактов, одинаковое исключение
   -pre/-snapshot).

## Статус

- Исправление: `src/net/bdew/ae2stuff/AE2Stuff.scala`, `resources/mcmod.info`.
- Отчёты аудитов 28-31 (утерянные при пересозданиях песочницы и восстановленные
  дословно) и 32 включены в коммит.
- Релиз v0.5.1.42 выпускается автоматическим workflow.
