import re
import struct
import unittest
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

LAUNCHER_VARIANTS = ("", "arctic_blue", "emerald", "rose_gold", "copper", "graphite")
WORDMARK_VARIANTS = ("", "arctic_blue", "gold", "graphite", "jade", "rose_gold")
DENSITIES = {
    "mdpi": 1.0,
    "hdpi": 1.5,
    "xhdpi": 2.0,
    "xxhdpi": 3.0,
    "xxxhdpi": 4.0,
}


def png_info(path: Path) -> tuple[int, int, int, int, int]:
    data = path.read_bytes()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise AssertionError(f"not PNG: {path}")
    width, height, bit_depth, color_type, _comp, _filter, interlace = struct.unpack(
        ">IIBBBBB", data[16:29]
    )
    return width, height, bit_depth, color_type, interlace


def png_size(path: Path) -> tuple[int, int]:
    width, height, *_ = png_info(path)
    return width, height


def decode_png_rgba(path: Path) -> tuple[int, int, list[tuple[int, int, int, int]]]:
    data = path.read_bytes()
    width, height, bit_depth, color_type, interlace = png_info(path)
    if bit_depth != 8 or interlace != 0 or color_type not in (2, 6):
        raise AssertionError(f"unsupported PNG layout: {path}")
    bpp = 4 if color_type == 6 else 3
    pos = 8
    idat = bytearray()
    while pos < len(data):
        length = struct.unpack(">I", data[pos:pos + 4])[0]
        chunk_type = data[pos + 4:pos + 8]
        chunk = data[pos + 8:pos + 8 + length]
        if chunk_type == b"IDAT":
            idat.extend(chunk)
        elif chunk_type == b"IEND":
            break
        pos += 12 + length
    raw = zlib.decompress(bytes(idat))
    stride = width * bpp
    rows = []
    previous = bytearray(stride)
    offset = 0
    for _ in range(height):
        filter_type = raw[offset]
        offset += 1
        line = bytearray(raw[offset:offset + stride])
        offset += stride
        if filter_type == 1:
            for x in range(bpp, stride):
                line[x] = (line[x] + line[x - bpp]) & 255
        elif filter_type == 2:
            for x in range(stride):
                line[x] = (line[x] + previous[x]) & 255
        elif filter_type == 3:
            for x in range(stride):
                left = line[x - bpp] if x >= bpp else 0
                line[x] = (line[x] + ((left + previous[x]) >> 1)) & 255
        elif filter_type == 4:
            for x in range(stride):
                left = line[x - bpp] if x >= bpp else 0
                up = previous[x]
                up_left = previous[x - bpp] if x >= bpp else 0
                p = left + up - up_left
                pa, pb, pc = abs(p - left), abs(p - up), abs(p - up_left)
                predictor = left if (pa <= pb and pa <= pc) else (up if pb <= pc else up_left)
                line[x] = (line[x] + predictor) & 255
        elif filter_type != 0:
            raise AssertionError(f"unsupported PNG filter {filter_type}: {path}")
        rows.append(bytes(line))
        previous = line
    pixels = []
    for row in rows:
        if bpp == 4:
            pixels.extend((row[i], row[i + 1], row[i + 2], row[i + 3]) for i in range(0, stride, 4))
        else:
            pixels.extend((row[i], row[i + 1], row[i + 2], 255) for i in range(0, stride, 3))
    return width, height, pixels


def alpha_bbox(path: Path, threshold: int = 0) -> tuple[float, float, float, float]:
    width, height, pixels = decode_png_rgba(path)
    xs = []
    ys = []
    for index, (_r, _g, _b, alpha) in enumerate(pixels):
        if alpha > threshold:
            xs.append(index % width)
            ys.append(index // width)
    if not xs:
        raise AssertionError(f"empty alpha channel: {path}")
    return min(xs) / width, min(ys) / height, max(xs) / width, max(ys) / height


def color_bbox(path: Path, predicate) -> tuple[float, float, float, float]:
    width, height, pixels = decode_png_rgba(path)
    xs = []
    ys = []
    for index, (red, green, blue, alpha) in enumerate(pixels):
        if alpha > 128 and predicate(red, green, blue):
            xs.append(index % width)
            ys.append(index // width)
    if not xs:
        raise AssertionError(f"no matching pixels: {path}")
    return min(xs) / width, min(ys) / height, max(xs) / width, max(ys) / height


class BrandingAssetsTest(unittest.TestCase):
    def test_default_and_localized_app_names_use_kestreltv(self):
        strings_dir = ROOT / "app/src/main/res"
        default = (strings_dir / "values/strings.xml").read_text(encoding="utf-8")
        self.assertIn('<string name="app_name">KestrelTV</string>', default)
        for path in sorted(strings_dir.glob("values*/strings.xml")):
            text = path.read_text(encoding="utf-8")
            app_name = re.search(r'<string name="app_name">([^<]*)</string>', text)
            if app_name is None:
                self.fail(f"missing app_name in {path}")
            self.assertEqual("KestrelTV", app_name.group(1), path)
            logo_description = re.search(r'<string name="cd_nuvio_logo">([^<]*)</string>', text)
            if logo_description is not None:
                self.assertEqual("KestrelTV", logo_description.group(1), path)
            subtitle = re.search(
                r'<string name="licenses_attributions_subtitle">([^<]*)</string>', text
            )
            if subtitle is not None:
                self.assertNotIn("Nuvio", subtitle.group(1), path)
                self.assertNotIn("நுவியோ", subtitle.group(1), path)

    def test_onboarding_visible_strings_use_kestreltv(self):
        expected_defaults = {
            "experience_mode_choose_title": "Choose your KestrelTV experience",
            "layout_selection_welcome": "Welcome to KestrelTV",
            "appearance_launcher_artwork_subtitle": (
                "Choose how KestrelTV appears on your TV home screen"
            ),
        }
        strings_dir = ROOT / "app/src/main/res"
        default = (strings_dir / "values/strings.xml").read_text(encoding="utf-8")
        for key, expected in expected_defaults.items():
            match = re.search(rf'<string name="{key}">([^<]*)</string>', default)
            if match is None:
                self.fail(key)
            self.assertEqual(expected, match.group(1), key)
        seen = set()
        for path in sorted(strings_dir.glob("values*/strings.xml")):
            text = path.read_text(encoding="utf-8")
            for key in expected_defaults:
                match = re.search(rf'<string name="{key}">([^<]*)</string>', text)
                if match is None:
                    continue
                seen.add(key)
                value = match.group(1)
                with self.subTest(path=path, key=key):
                    self.assertIn("KestrelTV", value)
                    self.assertNotIn("Nuvio", value)
                    self.assertNotIn("நுவியோ", value)
                    self.assertNotIn("நூவியோ", value)
        self.assertEqual(set(expected_defaults), seen)

    def test_all_source_sets_app_name_is_exactly_kestreltv(self):
        app_name_files = []
        for path in sorted((ROOT / "app/src").glob("*/res/values*/strings*.xml")):
            text = path.read_text(encoding="utf-8")
            for match in re.finditer(r'<string name="app_name">([^<]*)</string>', text):
                app_name_files.append(path)
                self.assertEqual("KestrelTV", match.group(1), path)
        self.assertIn(ROOT / "app/src/main/res/values/strings.xml", app_name_files)
        debug_strings = ROOT / "app/src/debug/res/values/strings.xml"
        if debug_strings.exists():
            self.assertIn(
                '<string name="app_name">KestrelTV</string>',
                debug_strings.read_text(encoding="utf-8"),
            )
        for manifest in sorted((ROOT / "app/src").glob("*/AndroidManifest.xml")):
            for label in re.findall(r'android:label="([^"]*)"', manifest.read_text(encoding="utf-8")):
                self.assertEqual("@string/app_name", label, manifest)

    def test_attribution_strings_splash_and_palette(self):
        strings = (ROOT / "app/src/main/res/values/strings.xml").read_text(encoding="utf-8")
        colors = (ROOT / "app/src/main/res/values/colors.xml").read_text(encoding="utf-8")
        self.assertIn(
            '<string name="licenses_attributions_kestrel_title">KestrelTV</string>', strings
        )
        self.assertIn('name="licenses_attributions_kestrel_body"', strings)
        self.assertIn("independent fork of Nuvio TV", strings)
        self.assertIn("GNU General Public License v3.0", strings)
        self.assertIn('<string name="licenses_attributions_nuvio_title">Nuvio TV</string>', strings)
        self.assertIn('name="licenses_attributions_nuvio_body"', strings)
        self.assertIn("used by KestrelTV", strings)
        self.assertRegex(colors, r'<color name="splash_background">#0B0C0E</color>')
        self.assertRegex(colors, r'<color name="ic_launcher_background">#0B0C0E</color>')

        v31_theme = (ROOT / "app/src/main/res/values-v31/themes.xml").read_text(encoding="utf-8")
        self.assertIn("@color/splash_background", v31_theme)
        self.assertIn("@drawable/app_logo_mark", v31_theme)
        self.assertIn("@style/Theme.MyApplication", v31_theme)

        theme = (ROOT / "app/src/main/res/values/themes.xml").read_text(encoding="utf-8")
        self.assertIn("@drawable/splash_screen_background", theme)
        splash_background = (
            ROOT / "app/src/main/res/drawable/splash_screen_background.xml"
        ).read_text(encoding="utf-8")
        self.assertIn("@color/splash_background", splash_background)

    def test_asset_dimensions(self):
        expected = {
            "assets/brand/app_logo_mark.png": (1080, 1080),
            "assets/brand/app_logo_wordmark.png": (1085, 344),
            "assets/nuviotv.png": (1085, 344),
            "app/src/main/res/drawable/ic_launcher.png": (1080, 1080),
            "app/src/main/res/drawable/tv_banner.png": (1280, 720),
            "app/src/main/res/drawable-nodpi/app_logo_mark.png": (1080, 1080),
            "app/src/main/res/drawable-nodpi/tv_banner.png": (1920, 1080),
            "app/src/main/res/mipmap-xhdpi/banner.png": (320, 180),
        }
        for variant in WORDMARK_VARIANTS:
            suffix = f"_{variant}" if variant else ""
            expected[f"app/src/main/res/drawable-nodpi/app_logo_wordmark{suffix}.png"] = (1085, 344)
        for density, factor in DENSITIES.items():
            legacy = int(48 * factor)
            foreground = int(108 * factor)
            expected[f"app/src/main/res/mipmap-{density}/ic_launcher.png"] = (legacy, legacy)
            expected[f"app/src/main/res/mipmap-{density}/ic_launcher_foreground.png"] = (
                foreground, foreground,
            )
            expected[f"app/src/main/res/mipmap-{density}/ic_launcher_monochrome.png"] = (
                foreground, foreground,
            )
            for variant in LAUNCHER_VARIANTS[1:]:
                expected[f"app/src/main/res/mipmap-{density}/ic_launcher_{variant}.png"] = (
                    legacy, legacy,
                )
                expected[
                    f"app/src/main/res/mipmap-{density}/ic_launcher_{variant}_foreground.png"
                ] = (foreground, foreground)
        for variant in LAUNCHER_VARIANTS[1:]:
            expected[f"app/src/main/res/mipmap-xhdpi/banner_{variant}.png"] = (320, 180)
        for variant in LAUNCHER_VARIANTS:
            suffix = f"_{variant}" if variant else ""
            expected[f"app/src/main/res/drawable-nodpi/ic_launcher_raster{suffix}.png"] = (192, 192)
        for rel, size in expected.items():
            with self.subTest(rel=rel):
                self.assertEqual(size, png_size(ROOT / rel))

    def test_adaptive_icons_and_manifest(self):
        manifest = (ROOT / "app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
        self.assertIn('android:icon="@mipmap/ic_launcher"', manifest)
        self.assertIn('android:banner="@mipmap/banner"', manifest)
        self.assertGreaterEqual(manifest.count('android:label="@string/app_name"'), 7)
        for variant in LAUNCHER_VARIANTS:
            suffix = f"_{variant}" if variant else ""
            path = ROOT / f"app/src/main/res/mipmap-anydpi-v26/ic_launcher{suffix}.xml"
            self.assertTrue(path.exists(), path)
            text = path.read_text(encoding="utf-8")
            self.assertIn("<adaptive-icon", text, path)
            self.assertIn("@color/ic_launcher_background", text, path)
            self.assertIn(f"@mipmap/ic_launcher{suffix}_foreground", text, path)
            self.assertIn("@mipmap/ic_launcher_monochrome", text, path)

    def test_icons_and_splash_mark_keep_safe_zone(self):
        foreground = ROOT / "app/src/main/res/mipmap-xxxhdpi/ic_launcher_foreground.png"
        left, top, right, bottom = alpha_bbox(foreground, threshold=8)
        self.assertGreaterEqual(left, 0.17)
        self.assertGreaterEqual(top, 0.17)
        self.assertLessEqual(right, 0.83)
        self.assertLessEqual(bottom, 0.83)
        monochrome = ROOT / "app/src/main/res/mipmap-xxxhdpi/ic_launcher_monochrome.png"
        left, top, right, bottom = alpha_bbox(monochrome, threshold=8)
        self.assertGreaterEqual(left, 0.17)
        self.assertGreaterEqual(top, 0.17)
        self.assertLessEqual(right, 0.83)
        self.assertLessEqual(bottom, 0.83)
        mark = ROOT / "app/src/main/res/drawable-nodpi/app_logo_mark.png"
        left, top, right, bottom = alpha_bbox(mark, threshold=8)
        self.assertGreaterEqual(left, 0.15)
        self.assertGreaterEqual(top, 0.15)
        self.assertLessEqual(right, 0.85)
        self.assertLessEqual(bottom, 0.85)
        legacy = ROOT / "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png"
        left, top, right, bottom = color_bbox(
            legacy, lambda r, g, b: r > 170 and r - g > 40 and r - b > 30
        )
        self.assertGreaterEqual(left, 0.17)
        self.assertGreaterEqual(top, 0.17)
        self.assertLessEqual(right, 0.83)
        self.assertLessEqual(bottom, 0.83)

    def test_default_assets_use_kestrel_coral_palette(self):
        legacy = ROOT / "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png"
        _w, _h, pixels = decode_png_rgba(legacy)
        coral = [
            pixel for pixel in pixels
            if pixel[0] > 190 and 60 <= pixel[1] <= 195 and 70 <= pixel[2] <= 205
            and pixel[0] - pixel[1] > 45
        ]
        self.assertGreater(len(coral), 100)
        wordmark = ROOT / "app/src/main/res/drawable-nodpi/app_logo_wordmark.png"
        width, height, wordmark_pixels = decode_png_rgba(wordmark)
        coral_mark = 0
        for y in range(0, height, 2):
            row = y * width
            for x in range(0, min(width, 420), 2):
                red, green, blue, alpha = wordmark_pixels[row + x]
                if alpha > 128 and red > 190 and red - green > 45 and red - blue > 40:
                    coral_mark += 1
        self.assertGreater(coral_mark, 100)

    def test_generator_is_reproducible_and_font_license_is_documented(self):
        generator = ROOT / "scripts/branding/generate_tv_brand_assets.py"
        self.assertTrue(generator.exists(), generator)
        source = generator.read_text(encoding="utf-8")
        self.assertIn("app/src/main/res/font/inter_variable.ttf", source)
        self.assertIn("set_variation_by_name", source)
        for banned in (
            "WINDIR",
            "C:/Windows",
            "segseub",
            "segoeuib",
            "seguisb",
            "arialbd",
        ):
            self.assertNotIn(banned, source)
        license_text = (ROOT / "scripts/branding/licenses/Inter-OFL.txt").read_text(encoding="utf-8")
        self.assertIn("The Inter Project Authors", license_text)
        self.assertIn("SIL OPEN FONT LICENSE Version 1.1", license_text)
        font_note = (ROOT / "scripts/branding/FONT_LICENSE.md").read_text(encoding="utf-8")
        self.assertIn("JetBrains Sans", font_note)
        self.assertIn("Inter", font_note)
        self.assertIn("OFL", font_note)

    def test_local_web_pages_use_kestreltv_visible_labels(self):
        server_dir = ROOT / "app/src/main/java/com/nuvio/tv/core/server"
        for name in (
            "AddonWebPage.kt",
            "RepositoryWebPage.kt",
            "DebridFormatterWebPage.kt",
            "CustomPosterWebPage.kt",
            "StreamBadgeWebPage.kt",
        ):
            path = server_dir / name
            text = path.read_text(encoding="utf-8")
            self.assertNotIn('alt="NuvioTV"', text, path)
            self.assertNotIn('?: "NuvioTV"', text, path)

    def test_readme_documents_kestreltv_license_and_upstream(self):
        readme = (ROOT / "README.md").read_text(encoding="utf-8")
        self.assertIn('alt="KestrelTV"', readme)
        self.assertIn("KestrelTV", readme)
        self.assertIn("NuvioMedia/NuvioTV", readme)
        self.assertIn("GNU General Public License v3.0", readme)
        self.assertIn("scripts/branding/generate_tv_brand_assets.py", readme)
        self.assertNotIn("play.google.com/store/apps/details?id=com.nuvio.app", readme)
        self.assertNotIn("NuvioMedia/NuvioTV/releases/latest", readme)


if __name__ == "__main__":
    unittest.main()
