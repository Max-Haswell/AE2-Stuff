# Аудит кода AE2 Stuff — 23-й проход (damageDropped активных машин)

**Дата:** 2026-12-11 · **База:** `99ce059` (= `v0.5.1.37`) · **Режим:** находки → исправления → релиз

## Находка (исправлена): разбор активной машины даёт предмет с damage=1

**Механика (унаследовано от upstream, там не исправлено):**
- Все четыре машины хранят индикатор активности в блочном metadata (0/1): Encoder — `networkPowerStatusChange`, Grower/Inscriber — `syncActivityMeta`, Wireless — `setActiveMetadata` (upstream-механика для текстур «вкл/выкл»; поворот энкодера хранится в TE, поэтому meta свободна — подтверждено по bdlib `BaseRotatableBlock`: world-перегрузка `getIcon` передаёт `world.getBlockMetadata`).
- Vanilla `Block.damageDropped(meta)` по умолчанию возвращает meta; ни один из наших блоков (и upstream) его не переопределял.
- Цепочки дропа: bdlib `BlockKeepData.getDrops → getSavedBlock` явно вызывает `damageDropped(metadata)` (Encoder/Grower/Inscriber); Wireless без BlockKeepData идёт ванильным `dropBlockAsItem` → тот же `damageDropped`; wrench (`func_147480_a`) и CoFH dismantle — те же пути; creative pick (средняя кнопка) — тоже.

**Последствия до фикса:** разбор **активной** машины давал предмет с damage=1:
1. такой предмет не стакается с предметами от неактивных машин;
2. размещение ставило блок с meta=1 (ItemBlock берёт damage как metadata) — текстура «вкл» до первого события сети/тика.

**Как решил:** `override def damageDropped(meta: Int) = 0` во всех четырёх блоках с комментарием. Дроп всегда damage=0 → полная стакабельность, размещение с meta=0 (корректный «выключенный» старт, состояние самол correctness синхронизируется событием сети/тиком в первый тик).

## Регрессия — чисто
- Единственный читатель метаданных энкодера — `TileEncoder.networkPowerStatusChange` (проверка «изменилась ли» перед записью) — от damageDropped не зависит.
- Творческая вкладка (`getItemFromBlock`) и вся остальная логика meta не используют.
- Фикс zombie-link (22-й проход) перечитан: `link := None` без `breakConnection` — корректно.

## Статус
- Исправление + этот отчёт → CI собирает **v0.5.1.38**.
