#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-only
# Builds out/noderaft.ipa for iPhone and iPad, without a signature: the program that installs it (AltStore, SideStore,
# Sideloadly…) signs it with the user's own Apple ID. Usage, on a Mac with Xcode 16 or newer: iosApp/package.sh <version>
set -euo pipefail
VER=${1:?version}
cd "$(dirname "$0")/.."
IFS=. read -r A B C <<< "${VER%%-*}"
CODE=$(( ${A:-0} * 10000 + ${B:-0} * 100 + ${C:-0} ))
export ORG_GRADLE_PROJECT_appVersion="$VER"
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Release -sdk iphoneos -destination 'generic/platform=iOS' \
  -derivedDataPath build/ios CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO CODE_SIGN_IDENTITY="" MARKETING_VERSION="$VER" CURRENT_PROJECT_VERSION="$CODE" -quiet build
APP=build/ios/Build/Products/Release-iphoneos/Noderaft.app
[ -d "$APP" ]
rm -rf build/ipa; mkdir -p build/ipa/Payload out
cp -R "$APP" build/ipa/Payload/
rm -f out/noderaft.ipa
(cd build/ipa && zip -qry ../../out/noderaft.ipa Payload)
ls -la "$APP" out
