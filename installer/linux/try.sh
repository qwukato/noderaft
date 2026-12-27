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
stop() { pkill -x noderaft; pkill -x Noderaft; sleep 2; pkill -9 -x noderaft; pkill -9 -x Noderaft; true; }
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
kill $LAST; sleep 2; stop; sleep 1
# A plugin's window with its web page (the picture shows whether it is there)
export NODERAFT_START=editor,plugin; run plugin noderaft; grep -q "Web view:" "$OUT/plugin.log" && bad "no web view for plugins"; unset NODERAFT_START; stop; sleep 1
# An X11 screen that asks for 150 %
echo "Xft.dpi: 144" | xrdb -merge; run x11_150 noderaft; xrdb -remove; stop; sleep 1
# A Wayland desktop scaled to 150 %: the app's window must be Wayland's own (sharp); an X11 one there is stretched
export XDG_RUNTIME_DIR=$(mktemp -d); chmod 700 "$XDG_RUNTIME_DIR"
printf 'output HEADLESS-1 resolution 2160x1350 scale 1.5\nxwayland enable\ndefault_border none\n' > "$HOME/sway.conf"
( unset DISPLAY; WLR_BACKENDS=headless WLR_LIBINPUT_NO_DEVICES=1 WLR_RENDERER=pixman sway -c "$HOME/sway.conf" > "$OUT/sway.log" 2>&1 & )
sleep 4; export WAYLAND_DISPLAY=$(cd "$XDG_RUNTIME_DIR"; ls -d wayland-? | head -1)
XWAY=$(cd /tmp/.X11-unix; ls | grep -v X77 | tail -1 | tr X :); echo "sway: $WAYLAND_DISPLAY $XWAY"
way() { # name, value of NODERAFT_WINDOWS
  DISPLAY=$XWAY NODERAFT_WINDOWS=$2 noderaft > "$OUT/$1.log" 2>&1 & sleep 22
  grim "$OUT/$1.png" || bad "$1: no picture"
  swaymsg -s "$(ls "$XDG_RUNTIME_DIR"/sway-ipc.* | head -1)" -t get_tree | grep -E '"(shell|app_id|name)": "?(xwayland|xdg_shell|Noderaft|app)' | sort -u | tee "$OUT/$1.txt"
  cat "$OUT/$1.log"
}
way wayland ""
grep -q '"shell": "xdg_shell"' "$OUT/wayland.txt" || bad "no Wayland window on a scaled Wayland screen"
wtype -k F1 2>/dev/null; sleep 2; grim "$OUT/wayland_keys.png"
grep -q "Graphics: Wayland" "$OUT/wayland.log" || bad "the graphics card isn't used on Wayland"
stop; sleep 2
export NODERAFT_START=editor,plugin; way wayland_plugin ""; grep -qE "Plugin page:|fatal error" "$OUT/wayland_plugin.log" && bad "no plugin window on Wayland"; unset NODERAFT_START; stop; sleep 2
# How many pictures a second, drawing without a pause (no graphics card here: Mesa does it on the processor)
export NODERAFT_FPS=1; way wayland_fps ""; stop; sleep 1; way x11_fps x11; stop; unset NODERAFT_FPS; sleep 1
way wayland_as_x11 x11; stop; pkill sway; unset WAYLAND_DISPLAY; sleep 1
APPIMAGE_EXTRACT_AND_RUN=1 run appimage ./out/noderaft-*.AppImage
pkill -f Noderaft; sleep 1
rpm -qpl out/noderaft-*.rpm | grep -E "bin/noderaft|desktop|xml" || bad "rpm lacks files"
rpm -qp --requires --scripts out/noderaft-*.rpm | head -20
sudo apt-get remove -yq noderaft; [ ! -e /opt/noderaft ] || bad "removal leaves files"
exit $fail
