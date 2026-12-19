#!/usr/bin/env bash
# Fetch the open-source glyph libraries into vendor/: Simple Icons (CC0) via npm, Arcticons (CC BY-SA 4.0)
# via a sparse git clone. Then run tools/make_bundle.py to pack them into the app's assets.
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p vendor && cd vendor

rm -rf simple-icons && mkdir simple-icons
tgz=$(npm pack simple-icons --silent | tail -1)
tar xzf "$tgz" -C simple-icons --strip-components=1 && rm "$tgz"

rm -rf arcticons
git clone -q --depth 1 --filter=blob:none --sparse https://github.com/Arcticons-Team/Arcticons.git arcticons
git -C arcticons sparse-checkout set --no-cone '/icons/white/*' '/app/src/main/res/xml/appfilter.xml'
echo "vendor/ ready; now run tools/make_bundle.py"

# Material Symbols, outlined, weight 300 (Apache 2.0): a few Settings icons are redrawn from these
rm -rf svg-300 && mkdir svg-300
tgz=$(npm pack @material-symbols/svg-300 --silent | tail -1)
tar xzf "$tgz" -C svg-300 --strip-components=1 && rm "$tgz"
