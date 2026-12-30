#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
RUNTIME_DIR="$ROOT_DIR/libs/llama.kt"
RUNTIME_URL="https://github.com/tensai-app/llama.kt.git"
RUNTIME_COMMIT="4477b48f17f4d5e905f9dab6f9a20b6e5504d178"

command -v git >/dev/null 2>&1 || { echo "git is required"; exit 1; }
command -v python3 >/dev/null 2>&1 || { echo "python3 is required for the native runtime bootstrap"; exit 1; }
command -v cmake >/dev/null 2>&1 || { echo "cmake is required"; exit 1; }

mkdir -p "$ROOT_DIR/libs"
if [ ! -d "$RUNTIME_DIR/.git" ]; then
    if [ -e "$RUNTIME_DIR" ]; then
        echo "Refusing to overwrite existing non-Git directory: $RUNTIME_DIR"
        exit 1
    fi
    git clone --filter=blob:none "$RUNTIME_URL" "$RUNTIME_DIR"
fi

git -C "$RUNTIME_DIR" fetch --depth 1 origin "$RUNTIME_COMMIT"
git -C "$RUNTIME_DIR" checkout --detach "$RUNTIME_COMMIT"
git -C "$RUNTIME_DIR" submodule update --init --recursive

echo "Bootstrapping llama.kt native sources at $RUNTIME_COMMIT"
bash "$RUNTIME_DIR/scripts/bootstrap.sh"
echo "NovaGPT Android runtime bootstrap complete."
