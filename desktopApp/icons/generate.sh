#!/usr/bin/env bash
# icon.svg로부터 icns/ico/png를 재생성한다. (macOS 전용: rsvg-convert, iconutil, python3 필요)
# 생성물은 저장소에 커밋한다(CI에는 rsvg-convert가 없음).
set -euo pipefail
cd "$(dirname "$0")"

work="$(mktemp -d)"
trap 'rm -rf "$work" icon.iconset' EXIT

render() { rsvg-convert -w "$1" -h "$1" icon.svg -o "$2"; }

# macOS iconset (@2x 규칙)
mkdir -p icon.iconset
for s in 16 32 128 256 512; do
  render "$s" "icon.iconset/icon_${s}x${s}.png"
  render "$((s * 2))" "icon.iconset/icon_${s}x${s}@2x.png"
done
iconutil -c icns icon.iconset -o icon.icns

# Windows ico: PNG 페이로드 엔트리
for s in 16 24 32 48 64 128 256; do render "$s" "$work/$s.png"; done
python3 - "$work" icon.ico <<'PY'
import struct, sys
d, out = sys.argv[1], sys.argv[2]
sizes = [16, 24, 32, 48, 64, 128, 256]
data = [open(f"{d}/{s}.png", "rb").read() for s in sizes]
head = struct.pack("<HHH", 0, 1, len(sizes))
offset = 6 + 16 * len(sizes)
entries = b""
for s, p in zip(sizes, data):
    b = 0 if s >= 256 else s  # 256은 0으로 표기
    entries += struct.pack("<BBBBHHII", b, b, 0, 0, 1, 32, len(p), offset)
    offset += len(p)
open(out, "wb").write(head + entries + b"".join(data))
PY

# Linux 및 설정 창 아이콘
render 512 icon.png
mkdir -p ../src/main/resources
cp icon.png ../src/main/resources/icon.png
echo "생성 완료: icon.icns icon.ico icon.png"
