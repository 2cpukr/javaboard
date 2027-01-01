#!/usr/bin/env bash
# Builds the admin stylesheet, the public/member page stylesheet and the site themes' with the Tailwind CSS standalone CLI (no Node.js needed).
# Run it after adding or changing Tailwind classes in templates or admin scripts, and commit the result.
#
# The CLI is not committed. Download it once into .tools/ (git-ignored) and check it against the official checksum:
#   mkdir -p .tools/tailwind-3.4.19
#   curl -sSfL -o .tools/tailwind-3.4.19/tailwindcss \
#     https://github.com/tailwindlabs/tailwindcss/releases/download/v3.4.19/tailwindcss-linux-x64
#   sha256sum .tools/tailwind-3.4.19/tailwindcss
#   # expected: 4af3198c015616ea7d6617974ec3d70d987ecc00c1ca8463b0a30fd65cc7c06e (linux-x64)
#   chmod +x .tools/tailwind-3.4.19/tailwindcss
set -euo pipefail
cd "$(dirname "$0")/.."
CLI=".tools/tailwind-3.4.19/tailwindcss"
if [[ ! -x "$CLI" ]]; then
    echo "Tailwind CLI not found at $CLI; see the download steps at the top of this script." >&2
    exit 1
fi
"$CLI" --config tailwind.config.js --input src/main/tailwind/admin.css \
    --output src/main/resources/static/admin/common-ui/admin.css --minify
"$CLI" --config tailwind.site.config.js --input src/main/tailwind/site.css \
    --output src/main/resources/static/site-ui/site.css --minify
"$CLI" --config tailwind.site.config.js --input src/main/tailwind/site-themes.css \
    --output src/main/resources/static/site-ui/themes.css --minify
