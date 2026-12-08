#!/usr/bin/env bash
# 渲染 HTML 设计稿并推到电视盒子上全屏显示
# 用法: ./push.sh [design/proto_history.html]
# 电视地址: echo 192.168.1.50:5555 > .tv   或  export TV=192.168.1.50:5555
set -euo pipefail
cd "$(dirname "$0")"

FILE="${1:-design/proto_history.html}"
NAME="${FILE%.html}"
PNG="$NAME.png"

if [ -z "${TV:-}" ] && [ -f .tv ]; then
  TV="$(tr -d '[:space:]' < .tv)"
fi
: "${TV:?请先设置电视地址，例如： echo 192.168.1.50:5555 > .tv}"

chromium --headless=new --disable-gpu --hide-scrollbars \
  --force-device-scale-factor=1 --window-size=1920,1080 \
  --screenshot="$PNG" --virtual-time-budget=1500 \
  "file://$PWD/$FILE" 2>/dev/null

adb connect "$TV" >/dev/null 2>&1 || true
adb -s "$TV" shell am force-stop com.rockchips.mediacenter >/dev/null 2>&1 || true
adb -s "$TV" push "$PNG" "/sdcard/Download/$PNG" >/dev/null
adb -s "$TV" shell am start -n com.rockchips.mediacenter/.imageplayer.InternalImagePlayer \
  -a android.intent.action.VIEW -d "file:///sdcard/Download/$PNG" -t image/png >/dev/null

echo "已上屏: $PNG"
