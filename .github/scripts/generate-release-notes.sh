#!/usr/bin/env bash
# Генерирует описание релиза на русском языке для GitHub Release в едином стиле:
# таблица «Внесённые изменения» (# / Тип / Описание изменения / Коммит) + раздел «Установка».
# Использование: generate-release-notes.sh <output.md> <version_str> [prev_tag] [end_ref]

set -euo pipefail

# Локаль с UTF-8 нужна для корректного сравнения регистра кириллицы в classify
# (GNU tr байтовый и кириллицу не понижает - используем ${s,,} + C.UTF-8).
export LC_ALL="${LC_ALL:-C.UTF-8}"

OUT="${1:?укажите путь к выходному файлу}"
VERSION_STR="${2:?укажите версию (например 0.5.1.10)}"
PREV_TAG="${3:-}"
END_REF="${4:-HEAD}"

REPO="${GITHUB_REPOSITORY:-Max-Haswell/AE2-Stuff}"
SERVER="${GITHUB_SERVER_URL:-https://github.com}"
REPO_URL="${SERVER}/${REPO}"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/../.." && pwd)"

# Версии для раздела «Установка» берём из конфигурации сборки
FORGE="$(sed -n 's/^forge\.version=//p' "${ROOT_DIR}/build.properties" | head -n 1)"
FORGE="${FORGE%%-*}"
FORGE="${FORGE:-10.13.4.1614}"
BDLIB_MIN="$(sed -n 's/.*ext\.minBdlibVersion = "\([^"]*\)".*/\1/p' "${ROOT_DIR}/build.gradle" | head -n 1)"
BDLIB_MIN="${BDLIB_MIN:-1.9.4.109}"

END_SHA="$(git rev-parse --verify "${END_REF}^{commit}" 2>/dev/null || git rev-parse HEAD)"

if [ -n "$PREV_TAG" ] && git rev-parse --verify --quiet "${PREV_TAG}^{commit}" >/dev/null; then
  RANGE="${PREV_TAG}..${END_SHA}"
else
  # Первый релиз в ветке rv3 — берём базовый коммит ответвления rv3
  BASE="d5081aa9427c9934dcfbdfe68a1d21e2e6b7dd5e"
  if git rev-parse --verify --quiet "${BASE}^{commit}" >/dev/null && [ "${END_SHA}" != "$BASE" ]; then
    RANGE="${BASE}..${END_SHA}"
  else
    RANGE="${END_SHA}~1..${END_SHA}"
  fi
fi

# Категория изменения по ключевым словам темы коммита (порядок проверок важен)
classify() {
  local s="$1" l
  l="${s,,}"
  case "$l" in
    # Оформление, документация, проверочные пересборки — механика игры не менялась
    *оформл*|*заметк*|*readme*|*wiki*|*документ*|*релизн*|*пересборк*)
      echo "Проверено" ;;
    # Новая функциональность (признаки сильнее, чем слово «защита» в описании)
    *добав*|*поддержк*|*интеграц*|*совместим*|*реализ*|*новый*|*новая*|*новое*)
      echo "Добавлено" ;;
    # Ошибки, краши, дюпы, потери, защита
    *исправ*|*фикс*|*fix*|*дюп*|*краш*|*ошибк*|*утеч*|*потер*|*рассинхрон*|*десинхрон*|*защит*)
      echo "Исправлено" ;;
    # Всё остальное — изменения поведения и сборки
    *)
      echo "Изменено" ;;
  esac
}

ROWS="$(mktemp)"
trap 'rm -f "$ROWS"' EXIT

idx=0
while IFS=$'\x1f' read -r sha short subject; do
  [ -n "${sha:-}" ] || continue
  idx=$((idx + 1))
  subject="${subject//|/\\|}"
  # Оформление как в образце: предложение с точкой в конце
  [[ "$subject" =~ [.!?]$ ]] || subject="${subject}."
  printf '| %d | %s | %s | [%s](%s/commit/%s) |\n' \
    "$idx" "$(classify "$subject")" "$subject" "$short" "$REPO_URL" "$sha" >> "$ROWS"
done < <(git log --reverse --no-merges --pretty=tformat:'%H%x1f%h%x1f%s' "$RANGE")

{
  # Заголовки - h3: GitHub даёт автоматическую линию снизу только h1/h2,
  # единственная линия между секциями - явный разделитель "---" перед установкой.
  echo "### Внесённые изменения"
  echo
  echo "| # | Тип | Описание изменения | Коммит |"
  echo "|---|---|---|---|"
  if [ "$idx" -gt 0 ]; then
    cat "$ROWS"
  else
    SHORT_HEAD="$(git rev-parse --short=7 "${END_SHA}")"
    echo "| 1 | Проверено | Релизная пересборка с актуальными зависимостями GTNH. Игровая механика не менялась. | [${SHORT_HEAD}](${REPO_URL}/commit/${END_SHA}) |"
  fi
  echo
  echo "---"
  echo
  echo "### Установка"
  echo
  echo "1. Установите Minecraft 1.7.10 и совместимый Forge (сборка использует Forge ${FORGE})."
  echo "2. Поместите \`AE2.Stuff.rv3-v${VERSION_STR}.jar\` в папку \`mods\` — один и тот же JAR для клиента и сервера."
  echo "3. Убедитесь, что установлены Applied Energistics 2 (rv3) и BD lib (\`${BDLIB_MIN}\` или новее): в сборке GTNH они уже присутствуют."
  echo "4. Установите на сервер [EventHelper](https://github.com/Max-Haswell/EventHelper/releases). Клиентская сборка не требует EventHelper."
  echo "5. Удалите предыдущие версии AE2 Stuff из соответствующих папок \`mods\` и перезапустите клиент и сервер."
} > "$OUT"
