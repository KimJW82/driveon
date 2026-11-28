#!/usr/bin/env bash
# 사용법: source ui.sh ; tapt "텍스트" ; shot 이름
A="/c/Android/Sdk/platform-tools/adb.exe -s 192.168.0.155:5555"
D="C:/Hermes/빌드테스트/drive-on/design"
dump() { $A shell rm -f /sdcard/u.xml; $A shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; $A shell cat /sdcard/u.xml 2>/dev/null; }
# 텍스트(정확히 일치) 노드의 가운데를 누름
tapt() {
  local b; b=$(dump | grep -oE "text=\"$1\"[^>]*bounds=\"\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]\"" | head -1 | grep -oE '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]')
  if [ -z "$b" ]; then echo "못 찾음: $1"; return 1; fi
  local xy; xy=$(echo "$b" | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\1 \2 \3 \4/' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}')
  $A shell input tap $xy; echo "누름: $1 ($xy)"
}
texts() { dump | grep -oE 'text="[^"]+"' | sed 's/text=//' | tr '\n' ' '; echo; }
shot() { $A exec-out screencap -p > "$D/$1.png"; echo "$D/$1.png"; }
