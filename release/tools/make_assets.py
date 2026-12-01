"""두 앱의 Play 그래픽 SVG 생성: 아이콘 512×512, 그래픽 이미지 1024×500.
아이콘은 앱의 적응형 아이콘(VectorDrawable) 원본에서 그대로 변환한다(새로 그리지 않음)."""
import pathlib, sys
from vd2svg import convert, load_colors

OUT = pathlib.Path(sys.argv[1]); OUT.mkdir(parents=True, exist_ok=True)
DS = pathlib.Path("C:/Hermes/빌드테스트/drive-on/app/src/main/res")
JN = pathlib.Path("C:/Hermes/jwstudio-apps/apps/chagok/android/app/src/main/res")
FONT = "Pretendard"


def layer(path, colors=None):
    body, defs, w, h = convert(path, colors)
    return body, defs


def svg(w, h, defs, body):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}">'
            f'<defs>{"".join(defs)}</defs>{body}</svg>')


# ---------- DriveSwitch ----------
ds_colors = load_colors(DS / "values/colors.xml")
ds_bg = ds_colors["icon_bg"]
ds_fg, ds_defs = layer(DS / "drawable/ic_launcher_foreground.xml", ds_colors)
icon = svg(512, 512, ds_defs, f'<rect width="512" height="512" fill="{ds_bg}"/>'
           f'<g transform="scale({512/108})">{ds_fg}</g>')
(OUT / "driveswitch-icon-512.svg").write_text(icon, encoding="utf-8")

feat = svg(1024, 500, ds_defs,
    f'<rect width="1024" height="500" fill="{ds_bg}"/>'
    # 아이콘 마크: 108 뷰포트 중 마크가 있는 가운데 부분이 왼쪽에 크게
    f'<g transform="translate(20 -10) scale(4.9)">{ds_fg}</g>'
    f'<text x="520" y="228" font-family="{FONT}" font-weight="800" font-size="78" letter-spacing="-1.5">'
    f'<tspan fill="#1F2428">Drive</tspan><tspan fill="#0B8F5F">Switch</tspan></text>'
    f'<text x="524" y="300" font-family="{FONT}" font-weight="700" font-size="34" fill="#1F2428">차에 타면 네비가 켜지고,</text>'
    f'<text x="524" y="348" font-family="{FONT}" font-weight="700" font-size="34" fill="#1F2428">내리면 켰던 앱만 꺼져요</text>'
    f'<text x="524" y="402" font-family="{FONT}" font-weight="600" font-size="24" fill="#4E5A54">충전기 · 차 블루투스로 자동</text>')
(OUT / "driveswitch-feature-1024x500.svg").write_text(feat, encoding="utf-8")

# ---------- 주행노트 ----------
jn_bg, jn_bgdefs = layer(JN / "drawable/ic_launcher_background.xml")
jn_fg, jn_fgdefs = layer(JN / "drawable/ic_launcher_foreground.xml")
defs = jn_bgdefs + jn_fgdefs
icon = svg(512, 512, defs, f'<g transform="scale({512/108})">{jn_bg}{jn_fg}</g>')
(OUT / "juhaengnote-icon-512.svg").write_text(icon, encoding="utf-8")

feat = svg(1024, 500, defs,
    # 바탕: 아이콘 바탕 그라디언트를 가로로 늘려 씀
    f'<g transform="scale({1024/108} {500/108})">{jn_bg}</g>'
    f'<g transform="translate(20 -20) scale(5.0)">{jn_fg}</g>'
    f'<text x="540" y="225" font-family="{FONT}" font-weight="800" font-size="92" letter-spacing="-2" fill="#F7F6F2">주행노트</text>'
    f'<text x="544" y="298" font-family="{FONT}" font-weight="700" font-size="34" fill="#F7F6F2">업무용 차량 운행일지,</text>'
    f'<text x="544" y="346" font-family="{FONT}" font-weight="700" font-size="34" fill="#FF7A3D">타면 알아서 기록돼요</text>'
    f'<text x="544" y="400" font-family="{FONT}" font-weight="600" font-size="24" fill="#A8A39A">운행기록부 양식으로 바로 내보내기</text>')
(OUT / "juhaengnote-feature-1024x500.svg").write_text(feat, encoding="utf-8")
print("ok", sorted(p.name for p in OUT.glob("*.svg")))
