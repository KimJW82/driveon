"""Pretendard 서브셋: KS X 1001 한글 2,350자 + 소스에 쓰인 모든 글자 + 라틴·기호.
쓰는 법: py -3.12 subset_fonts.py <소스폴더> <출력폴더> <글꼴...>
없는 글자(사용자 입력의 희귀 음절 등)는 Android/Flutter가 시스템 글꼴로 자동 대체한다.
"""
import sys, pathlib, re
from fontTools import subset
from fontTools.ttLib import TTFont

srcs, outdir, fonts = [pathlib.Path(x) for x in sys.argv[1].split(";")], pathlib.Path(sys.argv[2]), sys.argv[3:]
outdir.mkdir(parents=True, exist_ok=True)

cps = set(range(0x20, 0x7F)) | set(range(0xA0, 0x100))          # ASCII, Latin-1
for rng in [(0x2000, 0x206F), (0x2100, 0x214F), (0x2190, 0x21FF), (0x2200, 0x22FF),
            (0x2460, 0x24FF), (0x2500, 0x25FF), (0x2600, 0x26FF), (0x2700, 0x27BF),
            (0x3000, 0x303F), (0x3131, 0x318E), (0x3200, 0x32FF), (0xFF01, 0xFF5E), (0x20A9, 0x20A9)]:
    cps |= set(range(rng[0], rng[1] + 1))
# KS X 1001 완성형 한글 2,350자
for hi in range(0xB0, 0xC9):
    for lo in range(0xA1, 0xFF):
        try: cps.add(ord(bytes([hi, lo]).decode("euc-kr")))
        except UnicodeDecodeError: pass
# 소스에 실제로 쓰인 글자 전부
used = set()
for p in (q for s_ in srcs for q in s_.rglob("*")):
    if p.suffix in (".kt", ".xml", ".dart", ".arb", ".json") and "build" not in p.parts:
        used |= {ord(ch) for ch in p.read_text(encoding="utf-8", errors="ignore") if ord(ch) >= 0x80}
cps |= used

for f in fonts:
    f = pathlib.Path(f)
    full = TTFont(f)
    have = set(full.getBestCmap())
    missing_in_font = sorted(c for c in used if c not in have and c > 0x2FF)
    opts = subset.Options()
    opts.layout_features = ["*"]
    opts.name_IDs = ["*"]; opts.name_languages = ["*"]
    opts.notdef_outline = True; opts.glyph_names = False
    opts.hinting = False
    s = subset.Subsetter(opts)
    s.populate(unicodes=sorted(cps & have))
    s.subset(full)
    out = outdir / f.name
    full.save(out)
    print(f"{f.name}: {f.stat().st_size/1e6:.2f}MB -> {out.stat().st_size/1e6:.2f}MB, "
          f"glyphs {len(TTFont(out).getBestCmap())}, src-chars {len(used)}, "
          f"src chars missing in original font: {''.join(map(chr, missing_in_font))!r}")
