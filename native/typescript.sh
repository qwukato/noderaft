#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-only
# Makes composeApp/src/plugins/typescript.js: Sucrase (MIT) and what typescript.js here asks of it, as one file.
set -e
here="$(cd "$(dirname "$0")" && pwd)"; t=$(mktemp -d); cp "$here/typescript.js" "$t/in.js"; cd "$t"
npm init -y > /dev/null; npm i --silent sucrase@3.35.1 esbuild
npx esbuild in.js --bundle --minify --format=iife --platform=neutral --main-fields=module,main --target=es2020 --charset=ascii --outfile=ts.js
{ echo "/* Sucrase 3.35.1, (c) 2012-2018 various contributors, MIT License: https://github.com/alangpierce/sucrase. Made by native/typescript.sh. */"; cat ts.js; } > "$here/../composeApp/src/plugins/typescript.js"
