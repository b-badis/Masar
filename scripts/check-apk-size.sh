#!/usr/bin/env bash
# Vérifie que l'APK release (arm64, la plupart des téléphones) reste sous la limite fixée dans docs/QUALITE.md.
set -euo pipefail

LIMIT_MB="${APK_SIZE_LIMIT_MB:-20}"
APK="$(find app/build/outputs/apk/release -name '*arm64-v8a*-release.apk' | head -n 1)"

if [[ -z "$APK" ]]; then
  echo "::error::APK release arm64 introuvable. Lancer d'abord ./gradlew assembleRelease."
  exit 1
fi

SIZE_BYTES=$(stat -c%s "$APK")
LIMIT_BYTES=$((LIMIT_MB * 1024 * 1024))
SIZE_MB=$(awk "BEGIN { printf \"%.2f\", $SIZE_BYTES / 1048576 }")

echo "Taille de $(basename "$APK") : ${SIZE_MB} Mo (limite : ${LIMIT_MB} Mo)"
if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
  echo "| APK | Taille | Limite |" >> "$GITHUB_STEP_SUMMARY"
  echo "|---|---|---|" >> "$GITHUB_STEP_SUMMARY"
  echo "| $(basename "$APK") | ${SIZE_MB} Mo | ${LIMIT_MB} Mo |" >> "$GITHUB_STEP_SUMMARY"
fi

if (( SIZE_BYTES > LIMIT_BYTES )); then
  echo "::error::L'APK dépasse la limite de ${LIMIT_MB} Mo."
  exit 1
fi
