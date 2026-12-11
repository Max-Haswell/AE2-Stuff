# Аудит кода AE2 Stuff — 18-й проход (шины событий FML/Forge + wrapper + mcmod.info)

**Дата:** 2026-12-11 · **База:** `b8b046c` (= `v0.5.1.33`) · **Режим:** находки → исправления → релиз

## Находка (исправлена): пустой `dependencies` в mcmod.info

**Суть:** массив зависимостей в `mcmod.info` пуст — в списке модов Forge (кнопка «Mods») AE2 Stuff показывался без информации о требуемых модах, хотя оба описаны в `@Mod.dependencies` аннотации (`required-after:appliedenergistics2;required-after:bdlib@[1.9.4.109,)`). Forge 1.7.10 использует mcmod.info только для отображения (принуждение делает аннотация), так что дефект — косметический, но реальный для пользователя.

**Как решил:** добавлены `"required-after:appliedenergistics2"` и `"required-after:bdlib"` — точно соответствуют аннотации (диапазон версий в mcmod.info не показывается, поэтому без `[...]`). Замена токенов `@AE2STUFF_VER@` в processResources не затронута (новые строки без токенов).

## Проверено в этом проходе — чисто (закрыта категория «шины событий»)

| Регистрация | Шина | События | Результат |
|---|---|---|---|
| `VisualiserOverlayRender` | FML bus | `ClientConnectedToServer`/`ClientDisconnection` + ClientTick | **подтверждено по исходникам FML 1.7.10** (`NetworkDispatcher` постит оба события на `FMLCommonHandler…bus()`, строки 181/390/405) — подписка корректна, `clearCache` срабатывает |
| `VisualiserPlayerTracker` | FML bus | PlayerLoggedOut/ChangedDimension/Respawn | FML bus — корректно |
| `MainThreadQueue` | FML bus | ServerTickEvent | корректно (дренаж на главном треде) |
| `UpdateNotifyHandler` | FML bus | ClientTickEvent | корректно |
| `MouseEventHandler` | Forge bus | MouseEvent | MouseEvent — Forge bus — корректно |
| `OverlayRenderHandler` | Forge bus | RenderWorldLast | корректно |
| bdlib `IconPreloader` (наш Icons) | Forge bus | TextureStitchEvent | корректно |

ШиныFML/Forge — историческая ловушка 1.7.10; теперь все 6 регистраций доказанно на правильных шинах.

| Прочее | Результат |
|---|---|
| `gradle-wrapper.properties` | Gradle 5.6.4-bin — согласован с ForgeGradle 1.2 и памятью CI; jar-wrapper в репозитории |
| `GuiGrower` tool-сетка 5×5 (advBaseY=77) | экранная геометрия: y ≤ 165 ≤ 166, x ≤ 274 ≤ 290 — сходится |
| `ContainerGrower` upgrade-слоты (187, 8+i*18) vs upgradesBackground3 (179,0,32,68) | слоты внутри текстурной области |
| `ContainerInscriber` upgrade-слоты vs upgradesBackground5 (179,0,32,104) | 5 слотов y 8..96 ≤ 104 — сходится |
| Само-регрессия правок 11–17 проходов | неиспользуемых импортов не осталось (packets.scala, MachineEncoder) |
| `UpdateNotifyHandler` single-shot | `notified` взводится независимо от результата — корректно (без повторных сообщений) |

## Статус
- mcmod.info dependencies + этот отчёт → CI собирает **v0.5.1.34**.
