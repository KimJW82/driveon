"""Android VectorDrawable XML -> SVG 조각(<g>) 변환. 필요한 만큼만 지원:
path(fill/stroke/alpha/gradient), group(translate/scale/pivot/rotation)."""
import re, xml.etree.ElementTree as ET

A = "{http://schemas.android.com/apk/res/android}"
_gid = [0]


def color(c, colors):
    if c is None:
        return None, 1.0
    c = c.strip()
    if c.startswith("@color/"):
        c = colors[c[7:]]
    c = c.lstrip("#")
    if len(c) == 3:
        c = "".join(ch * 2 for ch in c)
    if len(c) == 8:
        return "#" + c[2:], int(c[:2], 16) / 255
    return "#" + c, 1.0


def grad(el, colors, defs):
    g = el.find("gradient")
    _gid[0] += 1
    gid = f"g{_gid[0]}"
    stops = "".join(
        f'<stop offset="{it.get(A+"offset")}" stop-color="{color(it.get(A+"color"), colors)[0]}" '
        f'stop-opacity="{color(it.get(A+"color"), colors)[1]:.3f}"/>' for it in g.findall("item"))
    if g.get(A + "type") == "radial":
        defs.append(f'<radialGradient id="{gid}" gradientUnits="userSpaceOnUse" cx="{g.get(A+"centerX")}" '
                    f'cy="{g.get(A+"centerY")}" r="{g.get(A+"gradientRadius")}">{stops}</radialGradient>')
    else:
        defs.append(f'<linearGradient id="{gid}" gradientUnits="userSpaceOnUse" x1="{g.get(A+"startX")}" '
                    f'y1="{g.get(A+"startY")}" x2="{g.get(A+"endX")}" y2="{g.get(A+"endY")}">{stops}</linearGradient>')
    return f"url(#{gid})"


def node(el, colors, defs):
    tag = el.tag.split("}")[-1]
    if tag == "group":
        px, py = float(el.get(A + "pivotX", 0)), float(el.get(A + "pivotY", 0))
        sx, sy = float(el.get(A + "scaleX", 1)), float(el.get(A + "scaleY", 1))
        tx, ty = float(el.get(A + "translateX", 0)), float(el.get(A + "translateY", 0))
        rot = float(el.get(A + "rotation", 0))
        tf = f"translate({tx+px} {ty+py}) rotate({rot}) scale({sx} {sy}) translate({-px} {-py})"
        return f'<g transform="{tf}">' + "".join(node(c, colors, defs) for c in el if c.tag.split("}")[-1] in ("group", "path")) + "</g>"
    if tag != "path":
        return ""
    attrs = {"fill": "none"}
    for at in el.findall("{http://schemas.android.com/aapt}attr"):
        name = at.get("name").split(":")[-1]
        attrs[{"fillColor": "fill", "strokeColor": "stroke"}[name]] = grad(at, colors, defs)
    fc, fa = color(el.get(A + "fillColor"), colors)
    if fc:
        attrs["fill"] = fc
        if fa < 1: attrs["fill-opacity"] = f"{fa:.3f}"
    sc, sa = color(el.get(A + "strokeColor"), colors)
    if sc:
        attrs["stroke"] = sc
        if sa < 1: attrs["stroke-opacity"] = f"{sa:.3f}"
    if el.get(A + "fillAlpha"): attrs["fill-opacity"] = el.get(A + "fillAlpha")
    if el.get(A + "strokeWidth"): attrs["stroke-width"] = el.get(A + "strokeWidth")
    if el.get(A + "strokeLineCap"): attrs["stroke-linecap"] = el.get(A + "strokeLineCap")
    if el.get(A + "strokeLineJoin"): attrs["stroke-linejoin"] = el.get(A + "strokeLineJoin")
    if el.get(A + "fillType") == "evenOdd": attrs["fill-rule"] = "evenodd"
    a = " ".join(f'{k}="{v}"' for k, v in attrs.items())
    return f'<path d="{el.get(A+"pathData")}" {a}/>'


def convert(path, colors=None):
    """returns (inner svg markup, defs list, viewport w, h)"""
    root = ET.parse(path).getroot()
    defs = []
    body = "".join(node(c, colors or {}, defs) for c in root)
    return body, defs, float(root.get(A + "viewportWidth")), float(root.get(A + "viewportHeight"))


def load_colors(xml_path):
    return {c.get("name"): c.text.strip() for c in ET.parse(xml_path).getroot().findall("color")}
