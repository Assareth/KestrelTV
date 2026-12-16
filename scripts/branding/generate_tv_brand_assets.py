#!/usr/bin/env python3
"""Generate KestrelTV brand assets adapted for Android TV.

Run from the repository root:  python scripts/branding/generate_tv_brand_assets.py
Requires Pillow. Uses the repo-bundled Inter variable font (SIL OFL 1.1) and never
falls back to system fonts; see scripts/branding/FONT_LICENSE.md.
"""
from __future__ import annotations

import math
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parents[2]
FONT_PATH = ROOT / "app/src/main/res/font/inter_variable.ttf"

BG = (11, 12, 14)            # #0B0C0E charcoal
BG_ELEVATED = (20, 19, 23)   # subtle banner gradient end
TEXT = (244, 244, 245)       # #F4F4F5
MAIN = ("FF5A5F", "FFB4B8")  # coral -> light coral

COLORS = {
    "": MAIN,
    "arctic_blue": ("38BDF8", "A5D8FF"),
    "emerald": ("34D399", "A7F3D0"),
    "rose_gold": ("F4A6A3", "FFD6C9"),
    "copper": ("D98B5F", "FFD0A8"),
    "graphite": ("A3AAB5", "E5E7EB"),
    "gold": ("F5C451", "FFE7A3"),
    "jade": ("22D37C", "7BF08D"),
}
LAUNCHER_VARIANTS = ("", "arctic_blue", "emerald", "rose_gold", "copper", "graphite")
WORDMARK_VARIANTS = ("", "arctic_blue", "gold", "graphite", "jade", "rose_gold")
DENSITIES = {"mdpi": 1.0, "hdpi": 1.5, "xhdpi": 2.0, "xxhdpi": 3.0, "xxxhdpi": 4.0}
RASTER_ICON_SIZE = 192

_MASK_CACHE: dict[tuple[int, bool], Image.Image] = {}
_GRADIENT_CACHE: dict[tuple[int, tuple[int, int, int], tuple[int, int, int], float], Image.Image] = {}


def hexc(h: str) -> tuple[int, int, int]:
    h = h.lstrip("#")
    red, green, blue = (int(h[i:i + 2], 16) for i in (0, 2, 4))
    return red, green, blue


def bezier(p0, p1, p2, p3, n=48):
    out = []
    for i in range(n + 1):
        t = i / n
        mt = 1 - t
        out.append((
            mt ** 3 * p0[0] + 3 * mt * mt * t * p1[0] + 3 * mt * t * t * p2[0] + t ** 3 * p3[0],
            mt ** 3 * p0[1] + 3 * mt * mt * t * p1[1] + 3 * mt * t * t * p2[1] + t ** 3 * p3[1],
        ))
    return out


def rounded_polygon(points, radius, n=12):
    out = []
    m = len(points)
    for i in range(m):
        p_prev, p, p_next = points[(i - 1) % m], points[i], points[(i + 1) % m]
        v1 = (p_prev[0] - p[0], p_prev[1] - p[1])
        v2 = (p_next[0] - p[0], p_next[1] - p[1])
        l1, l2 = math.hypot(*v1), math.hypot(*v2)
        r = min(radius, l1 / 2, l2 / 2)
        a = (p[0] + v1[0] / l1 * r, p[1] + v1[1] / l1 * r)
        b = (p[0] + v2[0] / l2 * r, p[1] + v2[1] / l2 * r)
        for k in range(n + 1):
            t = k / n
            mt = 1 - t
            out.append((
                mt * mt * a[0] + 2 * mt * t * p[0] + t * t * b[0],
                mt * mt * a[1] + 2 * mt * t * p[1] + t * t * b[1],
            ))
    return out


def glyph_mask(size: int, cut: bool = True) -> Image.Image:
    key = (size, cut)
    if key in _MASK_CACHE:
        return _MASK_CACHE[key]
    s = size * 4
    m = Image.new("L", (s, s), 0)
    d = ImageDraw.Draw(m)
    # Official Kestrel glyph: play/wing triangle with a swooping feather slash.
    pts = [(0.285 * s, 0.235 * s), (0.285 * s, 0.775 * s), (0.775 * s, 0.505 * s)]
    d.polygon(rounded_polygon(pts, 0.055 * s), fill=255)
    if cut:
        top = bezier((0.20 * s, 0.63 * s), (0.42 * s, 0.61 * s), (0.66 * s, 0.47 * s), (0.875 * s, 0.23 * s), 64)
        bot = bezier((0.875 * s, 0.31 * s), (0.64 * s, 0.55 * s), (0.42 * s, 0.685 * s), (0.20 * s, 0.715 * s), 64)
        d.polygon(top + list(reversed(bot)), fill=0)
        f_top = bezier((0.30 * s, 0.80 * s), (0.46 * s, 0.775 * s), (0.60 * s, 0.735 * s), (0.72 * s, 0.675 * s), 40)
        f_bot = bezier((0.72 * s, 0.72 * s), (0.60 * s, 0.79 * s), (0.46 * s, 0.825 * s), (0.30 * s, 0.845 * s), 40)
        d.polygon(f_top + list(reversed(f_bot)), fill=255)
    mask = m.resize((size, size), Image.Resampling.LANCZOS)
    _MASK_CACHE[key] = mask
    return mask


def gradient(size: int, c1, c2, angle: float = 35) -> Image.Image:
    key = (size, c1, c2, angle)
    if key in _GRADIENT_CACHE:
        return _GRADIENT_CACHE[key]
    base = 96
    g = Image.new("RGB", (base, base))
    px = g.load()
    assert px is not None
    a = math.radians(angle)
    dx, dy = math.cos(a), math.sin(a)
    vals = [(x / base) * dx + (y / base) * dy for y in range(base) for x in range(base)]
    mn, mx = min(vals), max(vals)
    denom = mx - mn or 1.0
    i = 0
    for y in range(base):
        for x in range(base):
            t = (vals[i] - mn) / denom
            i += 1
            px[x, y] = (
                int(c1[0] + (c2[0] - c1[0]) * t),
                int(c1[1] + (c2[1] - c1[1]) * t),
                int(c1[2] + (c2[2] - c1[2]) * t),
            )
    out = g.resize((size, size), Image.Resampling.BICUBIC)
    _GRADIENT_CACHE[key] = out
    return out


def make_glyph(size: int, c1, c2, cut: bool = True):
    mask = glyph_mask(size, cut=cut)
    grad = gradient(size, c1, c2)
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    out.paste(grad, (0, 0), mask)
    return out, mask


def icon(size: int, c1, c2, glyph_frac: float = 0.70) -> Image.Image:
    s = size * 4
    im = Image.new("RGBA", (s, s), BG + (255,))
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse((-s * 0.2, -s * 0.3, s * 0.8, s * 0.7), fill=c1 + (55,))
    gd.ellipse((s * 0.35, s * 0.45, s * 1.2, s * 1.25), fill=c1 + (32,))
    glow = glow.filter(ImageFilter.GaussianBlur(s * 0.12))
    im.alpha_composite(glow)
    mask = Image.new("L", (s, s), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, s, s), radius=int(s * 0.225), fill=255)
    out = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    out.paste(im, (0, 0), mask)
    im = out
    gw = int(s * glyph_frac)
    glyph, _ = make_glyph(gw, c1, c2)
    im.alpha_composite(glyph, ((s - gw) // 2, (s - gw) // 2))
    return im.resize((size, size), Image.Resampling.LANCZOS)


def glyph_only(size: int, c1, c2, frac: float = 0.58, white: bool = False) -> Image.Image:
    s = size * 4
    gw = int(s * frac)
    im = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    mask = glyph_mask(gw, cut=True)
    if white:
        fill = Image.new("RGBA", (gw, gw), (255, 255, 255, 255))
    else:
        fill = gradient(gw, c1, c2).convert("RGBA")
    im.paste(fill, ((s - gw) // 2, (s - gw) // 2), mask)
    return im.resize((size, size), Image.Resampling.LANCZOS)


def load_bold_font(size: int) -> ImageFont.FreeTypeFont:
    if not FONT_PATH.exists():
        raise SystemExit(f"Missing bundled font for the wordmark: {FONT_PATH}")
    font = ImageFont.truetype(str(FONT_PATH), size)
    font.set_variation_by_name("Bold")
    return font


def wordmark(width: int, height: int, c1, c2) -> Image.Image:
    scale = 4
    w, h = width * scale, height * scale
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    gw = int(h * 0.82)
    glyph, _ = make_glyph(gw, c1, c2)
    gx = int(h * 0.04)
    im.alpha_composite(glyph, (gx, (h - gw) // 2))
    text = "KestrelTV"
    fs = int(h * 0.62)
    avail = w - (gx + gw) - int(w * 0.035)
    while fs > 10:
        font = load_bold_font(fs)
        if font.getlength(text) <= avail:
            break
        fs -= 2
    font = load_bold_font(fs)
    text_width = font.getlength(text)
    x = gx + gw + int(h * 0.10)
    max_x = w - int(w * 0.035)
    if x + text_width > max_x:
        x = max(gx + gw + int(h * 0.06), max_x - text_width)
    tb = font.getbbox(text)
    y = (h - (tb[3] - tb[1])) // 2 - tb[1]
    ImageDraw.Draw(im).text((x, y), text, font=font, fill=TEXT + (255,))
    bbox = im.getbbox()
    if bbox is None:
        raise SystemExit("Empty wordmark image")
    cropped = im.crop(bbox)
    centered = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    centered.alpha_composite(cropped, ((w - cropped.width) // 2, (h - cropped.height) // 2))
    return centered.resize((width, height), Image.Resampling.LANCZOS)


def banner(width: int, height: int, c1, c2) -> Image.Image:
    im = Image.new("RGBA", (width, height), BG + (255,))
    shade = Image.linear_gradient("L").resize((width, height))
    im.paste(
        Image.new("RGBA", (width, height), BG_ELEVATED + (255,)),
        (0, 0),
        shade.point(lambda value: int(value * 0.55)),
    )
    glow = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse(
        (-width * 0.12, height * 0.20, width * 0.48, height * 1.05),
        fill=c1 + (38,),
    )
    gd.ellipse(
        (width * 0.55, -height * 0.25, width * 1.15, height * 0.55),
        fill=c1 + (20,),
    )
    glow = glow.filter(ImageFilter.GaussianBlur(max(2, width * 0.09)))
    im.alpha_composite(glow)
    wm_w = int(width * 0.88)
    wm_h = int(round(wm_w * 344 / 1085))
    wm = wordmark(wm_w, wm_h, c1, c2)
    im.alpha_composite(wm, ((width - wm_w) // 2, (height - wm_h) // 2))
    return im.convert("RGB")


def save(img: Image.Image, path: Path):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path, format="PNG")


def adaptive_icon_xml(foreground_name: str) -> str:
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <background android:drawable="@color/ic_launcher_background" />\n'
        f'    <foreground android:drawable="@mipmap/{foreground_name}" />\n'
        '    <monochrome android:drawable="@mipmap/ic_launcher_monochrome" />\n'
        '</adaptive-icon>\n'
    )


def main():
    res = ROOT / "app/src/main/res"
    assets_brand = ROOT / "assets/brand"

    c1, c2 = hexc(MAIN[0]), hexc(MAIN[1])

    # Brand mark (transparent, safe for API 31+ splash) and default wordmark.
    save(glyph_only(1080, c1, c2, frac=0.72), res / "drawable-nodpi/app_logo_mark.png")
    save(glyph_only(1080, c1, c2, frac=0.72), assets_brand / "app_logo_mark.png")

    default_mark = wordmark(1085, 344, c1, c2)
    save(default_mark, res / "drawable-nodpi/app_logo_wordmark.png")
    save(default_mark, assets_brand / "app_logo_wordmark.png")
    save(default_mark, ROOT / "assets/nuviotv.png")

    for variant in WORDMARK_VARIANTS[1:]:
        vc1, vc2 = hexc(COLORS[variant][0]), hexc(COLORS[variant][1])
        save(wordmark(1085, 344, vc1, vc2), res / f"drawable-nodpi/app_logo_wordmark_{variant}.png")

    # Launcher icons and banners for the default theme and every launcher variant.
    for variant in LAUNCHER_VARIANTS:
        vc1, vc2 = hexc(COLORS[variant][0]), hexc(COLORS[variant][1])
        suffix = f"_{variant}" if variant else ""
        if not variant:
            save(icon(1080, vc1, vc2), res / "drawable/ic_launcher.png")
            save(banner(1280, 720, vc1, vc2), res / "drawable/tv_banner.png")
            save(banner(1920, 1080, vc1, vc2), res / "drawable-nodpi/tv_banner.png")
        save(banner(320, 180, vc1, vc2), res / f"mipmap-xhdpi/banner{suffix}.png")
        save(
            icon(RASTER_ICON_SIZE, vc1, vc2),
            res / f"drawable-nodpi/ic_launcher_raster{suffix}.png",
        )
        for density, factor in DENSITIES.items():
            legacy = int(48 * factor)
            foreground = int(108 * factor)
            d = res / f"mipmap-{density}"
            save(icon(legacy, vc1, vc2), d / f"ic_launcher{suffix}.png")
            save(glyph_only(foreground, vc1, vc2, frac=0.58), d / f"ic_launcher{suffix}_foreground.png")
            if not variant:
                save(glyph_only(foreground, vc1, vc2, frac=0.58, white=True), d / "ic_launcher_monochrome.png")
        adaptive = res / "mipmap-anydpi-v26" / f"ic_launcher{suffix}.xml"
        adaptive.parent.mkdir(parents=True, exist_ok=True)
        adaptive.write_text(adaptive_icon_xml(f"ic_launcher{suffix}_foreground"), encoding="utf-8")

    print("KestrelTV brand assets generated.")


if __name__ == "__main__":
    main()
