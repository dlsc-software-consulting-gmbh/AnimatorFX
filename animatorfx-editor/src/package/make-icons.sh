#!/bin/sh
# Regenerates the About-dialog icon from the repository root's icon.png (jDeploy's master):
#   ../main/resources/com/dlsc/animatorfx/editor/app-icon.png
#                           256 px copy shown in the About dialog (macOS only: sips)
# Usage: sh animatorfx-editor/src/package/make-icons.sh
set -e
cd "$(dirname "$0")"
MASTER=../../../icon.png

if command -v sips >/dev/null 2>&1; then
    sips -Z 256 "$MASTER" --out ../main/resources/com/dlsc/animatorfx/editor/app-icon.png >/dev/null
    echo "Wrote ../main/resources/com/dlsc/animatorfx/editor/app-icon.png"
else
    echo "sips not found: the About-dialog icon was not rebuilt"
fi
