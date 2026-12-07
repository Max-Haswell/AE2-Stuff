#!/usr/bin/env bash
# Проверяет последние релизные версии зависимостей GTNH (без -pre / -snapshot)
# в Maven GTNH (nexus.gtnewhorizons.com/repository/public) и при наличии более
# свежих версий автоматически обновляет build.properties перед сборкой.
# Если сеть недоступна, сборка не падает — используются закреплённые версии.

set -u

PROP_FILE="${1:-build.properties}"
MAVEN="${GTNH_MAVEN:-https://nexus.gtnewhorizons.com/repository/public}"
GROUP="com/github/GTNewHorizons"
SUMMARY="${GITHUB_STEP_SUMMARY:-}"

if [ ! -f "$PROP_FILE" ]; then
  echo "::error::Файл $PROP_FILE не найден" >&2
  exit 1
fi

get_prop() {
  sed -n "s/^${1}=//p" "$PROP_FILE" | head -n 1 | tr -d '[:space:]'
}

set_prop() {
  local key="$1" val="$2"
  sed -i "s|^${key}=.*|${key}=${val}|" "$PROP_FILE"
}

fetch_latest_gtnh() {
  local artifact="$1"
  local xml ver
  xml="$(curl -fsSL --retry 2 --connect-timeout 15 -m 30 "$MAVEN/$GROUP/$artifact/maven-metadata.xml" 2>/dev/null || true)"
  if [ -z "$xml" ]; then
    return 1
  fi
  # Сначала проверяем <latest> / <release>, если они не являются -pre / -snapshot;
  # иначе сортируем все <version> натуральной сортировкой версий (sort -V), чтобы
  # 1107 шло после 999 (в XML Nexus версии могут идти лексикографически).
  ver="$(printf '%s\n' "$xml" | sed -n 's:.*<latest>\([^<]*\)</latest>.*:\1:p' | head -n 1)"
  if [ -z "$ver" ] || printf '%s' "$ver" | grep -qE '(-pre|-snapshot)$'; then
    ver="$(printf '%s\n' "$xml" | sed -n 's:.*<release>\([^<]*\)</release>.*:\1:p' | head -n 1)"
  fi
  if [ -z "$ver" ] || printf '%s' "$ver" | grep -qE '(-pre|-snapshot)$'; then
    ver="$(printf '%s\n' "$xml" \
      | sed -n 's:.*<version>\([^<]*\)</version>.*:\1:p' \
      | grep -v -E '(-pre|-snapshot)$' \
      | sort -V \
      | tail -n 1)"
  fi
  [ -n "$ver" ] && printf '%s' "$ver"
}

DEPS=(
  "bdlib.version:bdlib"
  "ae2.version:Applied-Energistics-2-Unofficial"
  "nei.version:NotEnoughItems"
  "ccc.version:CodeChickenCore"
  "waila.version:waila"
  "buildcraft.version:BuildCraft"
  "gtnhlib.version:GTNHLib"
  "baubles.version:Baubles-Expanded"
)

ROWS=""
UPDATED_COUNT=0

for entry in "${DEPS[@]}"; do
  key="${entry%%:*}"
  artifact="${entry#*:}"
  current="$(get_prop "$key")"
  latest="$(fetch_latest_gtnh "$artifact" || true)"

  if [ -z "$latest" ]; then
    echo "[$artifact] не удалось получить метаданные GTNH — остаётся $current"
    echo "::warning title=$artifact::Метаданные GTNH недоступны, используется закреплённая версия $current"
    ROWS="${ROWS}| \`$artifact\` | \`$current\` | \`$current\` | закреплена (сеть недоступна) |"$'\n'
  elif [ "$latest" != "$current" ]; then
    set_prop "$key" "$latest"
    echo "[$artifact] обновлено: $current -> $latest"
    echo "::notice title=$artifact::Обновлено $current -> $latest"
    ROWS="${ROWS}| \`$artifact\` | \`$current\` | \`$latest\` | обновлено (GTNH Maven) |"$'\n'
    UPDATED_COUNT=$((UPDATED_COUNT + 1))
  else
    echo "[$artifact] актуально: $current"
    ROWS="${ROWS}| \`$artifact\` | \`$current\` | \`$latest\` | актуально (GTNH Maven) |"$'\n'
  fi
done

if [ -n "$SUMMARY" ]; then
  {
    echo "### Проверка зависимостей GTNH перед сборкой"
    echo
    echo "| Артефакт | Было | Стало | Статус |"
    echo "|---|---|---|---|"
    printf '%s' "$ROWS"
    echo
    echo "Обновлено зависимостей: **$UPDATED_COUNT**."
  } >> "$SUMMARY"
fi

exit 0
