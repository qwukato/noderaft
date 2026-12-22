#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-only
# Installs the .deb, runs it and the AppImage on a virtual screen, checks the window, the file type and a file opened by
# a double click, and takes pictures (out/shots).
set -uo pipefail
cd "$(dirname "$0")/../.."
OUT=$PWD/out/shots; mkdir -p "$OUT"; fail=0
say() { echo "== $*"; }; bad() { echo "!! $*"; fail=1; }
sudo apt-get install -yq ./out/noderaft-*.deb || bad "the .deb doesn't install"
command -v noderaft || bad "no command"
export HOME_WAS=$HOME; export HOME=$(mktemp -d); export XDG_DATA_HOME="$HOME/.local/share"
printf '{"nodes"' > "$HOME/a.noderaft"
KIND=$(gio info -a standard::content-type "$HOME/a.noderaft" | grep -o "application/x-noderaft")
[ "$KIND" = application/x-noderaft ] && say "file type known" || bad "file type unknown: $(gio info -a standard::content-type "$HOME/a.noderaft")"
xdg-mime query default application/x-noderaft
Xvfb :77 -screen 0 1600x1000x24 >/dev/null 2>&1 &
export DISPLAY=:77; sleep 2; openbox >/dev/null 2>&1 & sleep 1
run() { # name, command…
  local name=$1; shift
  "$@" > "$OUT/$name.log" 2>&1 &
  local pid=$!; sleep 16
  import -window root "$OUT/$name.png"
  local win; win=$(xdotool search --name "^Noderaft$" | tail -1)
  [ -n "$win" ] && xprop -id "$win" WM_CLASS || bad "$name: no window"
  xprop -id "$win" WM_CLASS | grep -q app-maket-MainKt || bad "$name: window class isn't the menu entry's"
  LAST=$pid
}
run deb noderaft
# A second launch with a file goes to the window that is open
cp "$(find "$XDG_DATA_HOME" -path '*/docs/*.json' -size +4k | head -1)" "$HOME/design.noderaft" && { noderaft "$HOME/design.noderaft"; sleep 8; import -window root "$OUT/opened_file.png"; }
cmp -s "$OUT/deb.png" "$OUT/opened_file.png" && bad "a file given to a running app does not open"
find "$XDG_DATA_HOME" | head -20
kill $LAST; sleep 2; pkill -f /opt/noderaft; sleep 1
APPIMAGE_EXTRACT_AND_RUN=1 run appimage ./out/noderaft-*.AppImage
pkill -f Noderaft; sleep 1
rpm -qpl out/noderaft-*.rpm | grep -E "bin/noderaft|desktop|xml" || bad "rpm lacks files"
rpm -qp --requires --scripts out/noderaft-*.rpm | head -20
sudo apt-get remove -yq noderaft; [ ! -e /opt/noderaft ] || bad "removal leaves files"
exit $fail
