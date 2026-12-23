#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-only
# Packs the app image made by `./gradlew :composeApp:createDistributable` as .deb, .rpm, .AppImage and .tar.gz.
# Usage: installer/linux/package.sh <version>       (from the project's root; results go to out/)
# Needs dpkg-deb and rpmbuild; appimagetool is taken from $APPIMAGETOOL.
set -euo pipefail
VER=${1:?version}
HERE=$(cd "$(dirname "$0")" && pwd)
ROOT=$(cd "$HERE/../.." && pwd)
APP="$ROOT/composeApp/build/compose/binaries/main/app/Noderaft"
OUT="$ROOT/out"
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
case "$(uname -m)" in
  x86_64) DEB=amd64; RPM=x86_64 ;;
  aarch64) DEB=arm64; RPM=aarch64 ;;
  *) echo "Unknown processor $(uname -m)"; exit 1 ;;
esac
[ -x "$APP/bin/Noderaft" ] || { echo "Build the app image first: ./gradlew :composeApp:createDistributable"; exit 1; }
mkdir -p "$OUT"
# The graphics card on Wayland's own windows (needs libwayland-dev and libegl-dev)
cc -shared -fPIC -O2 -fvisibility=hidden -Wall "$HERE/native/noderaft_wayland.c" -o "$APP/lib/app/libnoderaft_wayland.so" -lwayland-client -lwayland-egl -lEGL -ldl

# What is the same in every package: /opt/noderaft, a command, a menu entry, icons, the .noderaft file type
TREE="$WORK/tree"
mkdir -p "$TREE/opt" "$TREE/usr/bin" "$TREE/usr/share/applications" "$TREE/usr/share/mime/packages" "$TREE/usr/share/doc/noderaft"
cp -a "$APP" "$TREE/opt/noderaft"
ln -s /opt/noderaft/bin/Noderaft "$TREE/usr/bin/noderaft"
cp "$HERE/noderaft.desktop" "$TREE/usr/share/applications/"
cp "$HERE/noderaft.xml" "$TREE/usr/share/mime/packages/"
cp "$ROOT/LICENSE" "$ROOT/NOTICE.md" "$ROOT/THIRD_PARTY_NOTICES.md" "$TREE/usr/share/doc/noderaft/"
for s in 512 256 128 64 48; do
  d="$TREE/usr/share/icons/hicolor/${s}x${s}/apps"; mkdir -p "$d"
  if [ $s = 512 ]; then cp "$ROOT/composeApp/icons/noderaft.png" "$d/noderaft.png"; else convert "$ROOT/composeApp/icons/noderaft.png" -resize ${s}x${s} "$d/noderaft.png"; fi
done
mkdir -p "$TREE/usr/share/icons/hicolor/scalable/apps"; cp "$ROOT/docs/logo.svg" "$TREE/usr/share/icons/hicolor/scalable/apps/noderaft.svg"
chmod -R u+rwX,go+rX,go-w "$TREE"

AFTER='update-desktop-database -q /usr/share/applications 2>/dev/null || true
update-mime-database /usr/share/mime 2>/dev/null || true
gtk-update-icon-cache -q -t -f /usr/share/icons/hicolor 2>/dev/null || true'

# .deb: Debian, Ubuntu, Mint
D="$WORK/deb"; cp -a "$TREE" "$D"; mkdir -p "$D/DEBIAN"
cat > "$D/DEBIAN/control" <<EOF
Package: noderaft
Version: $VER
Architecture: $DEB
Maintainer: qwukato <noreply@github.com>
Installed-Size: $(du -sk "$TREE" | cut -f1)
Section: graphics
Priority: optional
Homepage: https://github.com/qwukato/noderaft
Depends: libc6, libx11-6, libxext6, libxi6, libxrender1, libxtst6, libfontconfig1, libgl1, zlib1g
Recommends: xdg-utils, libgtk-3-0 | libgtk-3-0t64, libglib2.0-bin
Description: Interface design editor in the spirit of Figma
 Draw interfaces with frames, auto layout, components and prototypes, and pass
 them between a phone and a computer over Wi-Fi. No account, works offline.
EOF
printf '#!/bin/sh\nset -e\n%s\n' "$AFTER" | tee "$D/DEBIAN/postinst" > "$D/DEBIAN/postrm"
chmod 755 "$D/DEBIAN/postinst" "$D/DEBIAN/postrm"
dpkg-deb --root-owner-group -Zxz --build "$D" "$OUT/noderaft-$DEB.deb"

# .rpm: Fedora, openSUSE. The bundled Java runtime isn't stripped and offers nothing to other packages
R="$WORK/rpm"; mkdir -p "$R"
cat > "$R/noderaft.spec" <<EOF
Name: noderaft
Version: ${VER//-/_}
Release: 1
Summary: Interface design editor in the spirit of Figma
License: GPL-3.0-only
URL: https://github.com/qwukato/noderaft
AutoReqProv: no
Requires: fontconfig
Recommends: xdg-utils
%define _build_id_links none
%define __strip /bin/true
%define __os_install_post %{nil}
%define debug_package %{nil}
%description
Draw interfaces with frames, auto layout, components and prototypes, and pass
them between a phone and a computer over Wi-Fi. No account, works offline.
%install
cp -a $TREE/. %{buildroot}/
%files
%defattr(-,root,root,-)
/opt/noderaft
/usr/bin/noderaft
/usr/share/applications/noderaft.desktop
/usr/share/mime/packages/noderaft.xml
/usr/share/icons/hicolor/*/apps/noderaft.*
/usr/share/doc/noderaft
%post
$AFTER
%postun
$AFTER
EOF
rpmbuild -bb --quiet --define "_topdir $R" --define "_rpmdir $R" --target "$RPM" "$R/noderaft.spec"
cp "$R/$RPM"/noderaft-*.rpm "$OUT/noderaft-$RPM.rpm"

# .AppImage: any distribution, nothing to install
if [ -n "${APPIMAGETOOL:-}" ]; then
  A="$WORK/Noderaft.AppDir"; mkdir -p "$A/opt" "$A/usr/share"
  cp -a "$TREE/opt/noderaft" "$A/opt/noderaft"; cp -a "$TREE/usr/share/." "$A/usr/share/"
  cp "$HERE/noderaft.desktop" "$A/"; cp "$ROOT/composeApp/icons/noderaft.png" "$A/noderaft.png"; ln -s noderaft.png "$A/.DirIcon"
  printf '#!/bin/sh\nexec "$(dirname "$(readlink -f "$0")")/opt/noderaft/bin/Noderaft" "$@"\n' > "$A/AppRun"; chmod 755 "$A/AppRun"
  ARCH=$(uname -m) VERSION=$VER "$APPIMAGETOOL" --no-appstream "$A" "$OUT/noderaft-$(uname -m).AppImage"
fi

# .tar.gz: unpack anywhere and run bin/Noderaft
mkdir -p "$WORK/tar"; cp -a "$APP" "$WORK/tar/noderaft"; cp "$ROOT/LICENSE" "$HERE/noderaft.desktop" "$ROOT/composeApp/icons/noderaft.png" "$WORK/tar/noderaft/"
tar -C "$WORK/tar" -czf "$OUT/noderaft-linux-$(uname -m).tar.gz" noderaft
ls -la "$OUT"
