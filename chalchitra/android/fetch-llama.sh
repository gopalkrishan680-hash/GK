#!/bin/sh
# Downloads the exact llama.cpp version the app is built with into android/llama.cpp
set -e
cd "$(dirname "$0")"
REV=a7309679fed956cbe27856a5e013835b8c658db5
[ "$(git -C llama.cpp rev-parse HEAD 2>/dev/null)" = "$REV" ] && exit 0
mkdir -p llama.cpp && cd llama.cpp
[ -d .git ] || git init -q
git fetch -q --depth 1 https://github.com/ggml-org/llama.cpp "$REV"
git checkout -q FETCH_HEAD
