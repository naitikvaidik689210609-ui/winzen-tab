#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mvn -B clean package
JAR="target/WinZenTab-1.0.0.jar"
for entry in META-INF/MANIFEST.MF plugin.yml config.yml messages.yml com/winzen/winzentab/WinZenTabPlugin.class; do
  unzip -Z1 "$JAR" | grep -x "$entry" >/dev/null || { echo "Missing $entry in $JAR" >&2; exit 1; }
done
echo "OK: $JAR"
