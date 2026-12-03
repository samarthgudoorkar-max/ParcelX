#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BACKEND_DIR="$ROOT_DIR/backend"
LIB_DIR="$BACKEND_DIR/lib"

mkdir -p "$LIB_DIR"

ensure_jar() {
  local name="$1"
  local url="$2"
  if [[ ! -f "$LIB_DIR/$name" ]]; then
    echo "[ParcelX] Downloading dependency $name..."
    curl -sSL -o "$LIB_DIR/$name" "$url"
  fi
}

ensure_jar "sqlite-jdbc-3.47.2.0.jar" "https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/3.47.2.0/sqlite-jdbc-3.47.2.0.jar"
ensure_jar "slf4j-api-2.0.16.jar" "https://repo1.maven.org/maven2/org/slf4j/slf4j-api/2.0.16/slf4j-api-2.0.16.jar"
ensure_jar "slf4j-nop-2.0.16.jar" "https://repo1.maven.org/maven2/org/slf4j/slf4j-nop/2.0.16/slf4j-nop-2.0.16.jar"
ensure_jar "json-20240303.jar" "https://repo1.maven.org/maven2/org/json/json/20240303/json-20240303.jar"

cd "$BACKEND_DIR"
mkdir -p out

echo "[ParcelX] Compiling Java backend..."
find src/main/java -name "*.java" -print0 | xargs -0 javac -cp "lib/*" -d out

JAVA_MAJOR=$(java -version 2>&1 | awk -F '"' '/version/ {print $2}' | awk -F '.' '{print ($1 == "1" ? $2 : $1)}')
EXTRA_FLAGS=()
if [[ "${JAVA_MAJOR:-0}" -ge 24 ]]; then
  EXTRA_FLAGS+=(--enable-native-access=ALL-UNNAMED)
fi

echo "[ParcelX] Starting ParcelX..."
exec java "${EXTRA_FLAGS[@]}" -cp "out:lib/*" com.parcelx.Main "$@"
