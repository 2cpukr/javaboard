#!/usr/bin/env bash
# Builds the post editor (Tiptap, MIT) from src/main/editor into src/main/resources/static/site-ui/editor.js, and the
# colors and copy button of a post's code (highlight.js, BSD-3-Clause) into code-view.js, and the
# admin screen's choice of a phone's tools into admin/editor-ui/phone-picker.js, with esbuild. Needs Node.js and npm; the packages are pinned in src/main/editor/package-lock.json (npm ci). Run it after
# changing src/main/editor or the pinned versions, and commit the result (the application only serves the built file).
set -euo pipefail
cd "$(dirname "$0")/../src/main/editor"
npm ci --no-fund --no-audit
npx esbuild editor.js --bundle --format=iife --minify --target=es2020 --legal-comments=eof \
    --banner:js='/*! javaboard post editor: Tiptap and ProseMirror (MIT licensed), see src/main/editor/package.json */' \
    --outfile=../resources/static/site-ui/editor.js
npx esbuild code-view.js --bundle --format=iife --minify --target=es2020 --legal-comments=eof \
    --banner:js='/*! javaboard code view: highlight.js (BSD-3-Clause licensed), see src/main/editor/package.json */' \
    --outfile=../resources/static/site-ui/code-view.js
npx esbuild phone-picker.js --bundle --format=iife --minify --target=es2020 --legal-comments=eof \
    --banner:js='/*! javaboard phone tools: src/main/editor/phone-picker.js */' \
    --outfile=../resources/static/admin/editor-ui/phone-picker.js
