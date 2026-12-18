#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
FRONTEND_DIR="${ROOT_DIR}/frontend"
BACKEND_DIR="${ROOT_DIR}/backend"
STATIC_DIR="${BACKEND_DIR}/src/main/resources/static"

echo "=== [1/3] Building Web frontend ==="
cd "${FRONTEND_DIR}"
npm run build:web

echo "=== [2/3] Embedding static assets into backend ==="
rm -rf "${STATIC_DIR}"
mkdir -p "${STATIC_DIR}"
cp -r "${FRONTEND_DIR}/dist/"* "${STATIC_DIR}/"

echo "=== [3/3] Packaging all-in-one Web JAR ==="
cd "${BACKEND_DIR}"
mvn -B package -DskipTests

echo "=== Web JAR ready: ${BACKEND_DIR}/target/mq-desktop-backend-1.0.0.jar ==="
