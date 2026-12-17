#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TARGET_JRE="${ROOT_DIR}/frontend/runtime/jre"
MODULES="java.base,java.compiler,java.desktop,java.instrument,java.logging,java.management,java.naming,java.net.http,java.rmi,java.scripting,java.security.jgss,java.security.sasl,java.sql,java.xml,jdk.crypto.ec,jdk.management,jdk.unsupported"

if [[ -n "${JAVA_HOME:-}" && -x "${JAVA_HOME}/bin/jlink" ]]; then
  JLINK_BIN="${JAVA_HOME}/bin/jlink"
else
  JLINK_BIN="$(command -v jlink)"
fi

echo "[build-jre] Using jlink: ${JLINK_BIN}"
rm -rf "${TARGET_JRE}"
mkdir -p "$(dirname "${TARGET_JRE}")"

"${JLINK_BIN}" \
  --add-modules "${MODULES}" \
  --strip-debug \
  --no-man-pages \
  --no-header-files \
  --compress=2 \
  --output "${TARGET_JRE}"

echo "[build-jre] Done: ${TARGET_JRE}"
du -sh "${TARGET_JRE}"
