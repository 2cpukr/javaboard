#!/usr/bin/env bash
# Builds the post editor (Tiptap, MIT) from src/main/editor into src/main/resources/static/site-ui/editor.js, and the
# colors and copy button of a post's code (highlight.js, BSD-3-Clause) into code-view.js, and the
# admin screen's choice of a phone's tools into admin/editor-ui/phone-picker.js, with esbuild. Needs Node.js and npm; the packages are pinned in src/main/editor/package-lock.json (npm ci). Run it after
# changing src/main/editor or the pinned versions, and commit the result (the application only serves the built file).
set -euo pipefail
cd "$(dirname "$0")/../src/main/editor"
npm ci --no-fund --no-audit
npx esbuild editor.js --bundle --format=iife --minify --target=es2020 --legal-comments=eof \
    --banner:js='/*! javaboard post editor. Tiptap (c) 2025 Tiptap GmbH, MIT; ProseMirror (c) 2015-2017 Marijn Haverbeke and others, MIT; linkifyjs (c) 2024 Nick Frasser, MIT; Lucide (c) 2026 Lucide Icons and Contributors, ISC; Feather (c) 2013-present Cole Bemis, MIT. Full texts: META-INF/BUNDLED-NOTICES.txt in javaboard.jar (src/main/licenses/BUNDLED-NOTICES.txt) */' \
    --outfile=../resources/static/site-ui/editor.js
npx esbuild code-view.js --bundle --format=iife --minify --target=es2020 --legal-comments=eof \
    --banner:js='/*! javaboard code view. highlight.js (c) 2006 Ivan Sagalaev, BSD-3-Clause; Lucide (c) 2026 Lucide Icons and Contributors, ISC. Full texts: META-INF/BUNDLED-NOTICES.txt in javaboard.jar (src/main/licenses/BUNDLED-NOTICES.txt) */' \
    --outfile=../resources/static/site-ui/code-view.js
npx esbuild phone-picker.js --bundle --format=iife --minify --target=es2020 --legal-comments=eof \
    --banner:js='/*! javaboard phone tools (src/main/editor/phone-picker.js). Lucide (c) 2026 Lucide Icons and Contributors, ISC; Feather (c) 2013-present Cole Bemis, MIT. Full texts: META-INF/BUNDLED-NOTICES.txt in javaboard.jar (src/main/licenses/BUNDLED-NOTICES.txt) */' \
    --outfile=../resources/static/admin/editor-ui/phone-picker.js
