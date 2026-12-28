#!/usr/bin/env bash
# Builds jaspr/ for hosting, local/, which opens from disk, and checks/ for the
# browser checks, in build/ or in the folder that BUILD_DIR names. Arguments go
# to the compiler of the page, for example -DREACTOR_LANGUAGE=de_DE.
set -euo pipefail
cd "$(dirname "$0")/.."
export BUILD_DIR="${BUILD_DIR:-$PWD/build}"
rm -rf "$BUILD_DIR/work"
mkdir -p "$BUILD_DIR/work"
(cd web && dart compile js -O2 --no-source-maps web/main.client.dart -o "$BUILD_DIR/work/main.client.dart.js" "$@")
(cd web && dart compile js --no-source-maps tool/sample_api.dart -o "$BUILD_DIR/work/sample_api.js")
(cd app && dart run tool/sample_data.dart "$BUILD_DIR/work/sample")
(cd app && dart run tool/mcp_file.dart "$BUILD_DIR/work/react-mcp.mjs")
python3 -B tool/site.py
rm -r "$BUILD_DIR/work"
