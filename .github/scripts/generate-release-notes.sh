#!/usr/bin/env bash
# Генерирует описание релиза на русском языке для GitHub Release.
# Использование: .github/scripts/generate-release-notes.sh <output.md> <version_str> [prev_tag]

set -euo pipefail

OUT="${1:?укажите путь к выходному файлу}"
VERSION_STR="${2:?укажите версию (например 0.5.1.10)}"
PREV_TAG="${3:-}"

REPO="${GITHUB_REPOSITORY:-Max-Haswell/AE2-Stuff}"
SERVER="${GITHUB_SERVER_URL:-https://github.com}"
REPO_URL="${SERVER}/${REPO}"

if [ -n "$PREV_TAG" ] && git rev-parse --verify --quiet "${PREV_TAG}^{commit}" >/dev/null; then
  RANGE="${PREV_TAG}..HEAD"
  FROM_TEXT="с предыдущего релиза (\`${PREV_TAG}\`)"
else
  # Первый релиз в ветке rv3 — берём базовый коммит ответвления rv3
  BASE="d5081aa9427c9934dcfbdfe68a1d21e2e6b7dd5e"
  if git rev-parse --verify --quiet "${BASE}^{commit}" >/dev/null && [ "$(git rev-parse HEAD)" != "$BASE" ]; then
    RANGE="${BASE}..HEAD"
    FROM_TEXT="от базовой ревизии \`d5081aa\`"
  else
    RANGE="HEAD~1..HEAD"
    FROM_TEXT="в этой сборке"
  fi
fi

ROWS="$(mktemp)"
trap 'rm -f "$ROWS"' EXIT

idx=0
while IFS=$'\x1f' read -r sha short subject; do
  [ -n "${sha:-}" ] || continue
  idx=$((idx + 1))
  subject="${subject//|/\\|}"
  printf '| %d | [`%s`](%s/commit/%s) | %s |\n' "$idx" "$short" "$REPO_URL" "$sha" "$subject" >> "$ROWS"
done < <(git log --reverse --no-merges --pretty=tformat:'%H%x1f%h%x1f%s' "$RANGE")

{
  echo "## Внесённые изменения"
  echo
  echo "Изменения ${FROM_TEXT}:"
  echo
  echo "| # | Коммит | Описание изменения |"
  echo "|---:|---|---|"
  if [ "$idx" -gt 0 ]; then
    cat "$ROWS"
  else
    SHA_HEAD="$(git rev-parse HEAD)"
    SHORT_HEAD="$(git rev-parse --short=7 HEAD)"
    echo "| 1 | [\`${SHORT_HEAD}\`](${REPO_URL}/commit/${SHA_HEAD}) | Релизная пересборка с актуальными зависимостями GTNH |"
  fi
  echo
  echo "## Файлы релиза"
  echo
  echo "| Файл | Назначение |"
  echo "|---|---|"
  echo "| \`AE2.Stuff.rv3-v${VERSION_STR}.jar\` | Основной релизный мод для Minecraft 1.7.10 (клиент и сервер) |"
  echo "| \`AE2.Stuff.rv3-v${VERSION_STR}-dev.jar\` | Деобфусцированная сборка для разработчиков |"
  echo "| \`AE2.Stuff.rv3-v${VERSION_STR}-sources.jar\` | Исходный код сборки |"
} > "$OUT"
