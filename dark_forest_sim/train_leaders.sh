#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TARGET="$SCRIPT_DIR/train_leaders.py"
if [ ! -f "$TARGET" ]; then
  echo "[ERROR] Missing train_leaders.py in $SCRIPT_DIR" >&2
  exit 1
fi

PY_BIN="${PYTHON_BIN:-python3}"
if ! command -v "$PY_BIN" >/dev/null 2>&1; then
  PY_BIN="python"
fi

exec "$PY_BIN" "$TARGET" "$@"
