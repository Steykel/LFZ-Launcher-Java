#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
APP_ROOT="$(cd -- "${SCRIPT_DIR}/.." && pwd)"

if [[ -n "${APP_JAVA:-}" && -x "${APP_JAVA}" ]]; then
  JAVA_BIN="${APP_JAVA}"
elif [[ -x "/app/jre/bin/java" ]]; then
  JAVA_BIN="/app/jre/bin/java"
elif [[ -x "${APP_ROOT}/jre/bin/java" ]]; then
  JAVA_BIN="${APP_ROOT}/jre/bin/java"
elif [[ -x "/usr/lib/sdk/openjdk21/jvm/openjdk-21/bin/java" ]]; then
  JAVA_BIN="/usr/lib/sdk/openjdk21/jvm/openjdk-21/bin/java"
else
  JAVA_BIN="$(command -v java || true)"
fi

if [[ -z "${JAVA_BIN}" ]]; then
  echo "LFZ Launcher: Java 21 runtime not found." >&2
  exit 1
fi

LIB_DIR=""
for candidate in \
  "${APP_ROOT}/lib" \
  "/app/lib" \
  "${SCRIPT_DIR}/lib"
do
  if [[ -d "${candidate}" ]]; then
    LIB_DIR="${candidate}"
    break
  fi
done

if [[ -z "${LIB_DIR}" ]]; then
  echo "LFZ Launcher: application lib directory not found." >&2
  exit 1
fi

export GDK_BACKEND="${GDK_BACKEND:-x11,wayland}"
if [[ -f "/.flatpak-info" ]]; then
  export GTK_USE_PORTAL="${GTK_USE_PORTAL:-1}"
fi

exec "${JAVA_BIN}" \
  --module-path "${LIB_DIR}" \
  --add-modules javafx.controls,javafx.fxml,javafx.swing \
  -cp "${LIB_DIR}/*" \
  com.lfz.Launcher "$@"
