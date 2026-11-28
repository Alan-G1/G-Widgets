#!/usr/bin/env python3
"""Generate Android launcher icon resources from the two supplied, untouched PNGs.

logo.png supplies the regular adaptive/legacy icon.
screenshots/logo2.png supplies the Android themed (monochrome) icon.
Only transparent padding, canvas placement, and the monochrome tint mask are
handled here; neither source artwork is redrawn or geometrically modified.
"""
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app" / "src" / "main" / "res"
COLOR_SOURCE = RES / "drawable-nodpi" / "logo.png"
MONO_SOURCE = ROOT / "screenshots" / "logo2.png"
BG = (23, 25, 35, 255)


def load_transparent_artwork(path: Path) -> tuple[Image.Image, Image.Image]:
    if not path.is_file():
        raise SystemExit(f"Missing supplied icon source: {path}")
    original = Image.open(path).convert("RGBA")
    alpha = original.getchannel("A")
    alpha_min, alpha_max = alpha.getextrema()
    if alpha_min == 255:
        raise SystemExit(f"{path} has no transparent pixels; refusing to flatten its background.")
    if alpha_max == 0:
        raise SystemExit(f"{path} is fully transparent.")
    bbox = alpha.getbbox()
    if bbox is None:
        raise SystemExit(f"{path} contains no visible artwork.")
    return original, original.crop(bbox)


def contain(img: Image.Image, box: int) -> Image.Image:
    result = img.copy()
    result.thumbnail((box, box), Image.Resampling.LANCZOS)
    return result


def centered(canvas_size: int, artwork: Image.Image) -> Image.Image:
    canvas = Image.new("RGBA", (canvas_size, canvas_size), (0, 0, 0, 0))
    x = (canvas_size - artwork.width) // 2
    y = (canvas_size - artwork.height) // 2
    canvas.alpha_composite(artwork, (x, y))
    return canvas


def main() -> None:
    color_original, color_artwork = load_transparent_artwork(COLOR_SOURCE)
    mono_original, mono_artwork = load_transparent_artwork(MONO_SOURCE)

    # Android adaptive icon canvas: 108 dp. Keep all visible artwork inside
    # the centered 66 dp safe zone so launcher masks cannot clip it.
    adaptive_px = 432  # 108 dp at xxxhdpi
    safe_px = 264      # 66 dp at xxxhdpi
    color_foreground = centered(adaptive_px, contain(color_artwork, safe_px))
    mono_canvas = centered(adaptive_px, contain(mono_artwork, safe_px))

    generated = RES / "drawable-xxxhdpi"
    generated.mkdir(parents=True, exist_ok=True)
    color_foreground.save(generated / "ic_launcher_foreground.png", optimize=True)

    # The system applies the user's chosen theme color to this alpha mask.
    # Take the mask from the supplied logo2.png, not from logo.png.
    mono_mask = mono_canvas.getchannel("A")
    monochrome = Image.new("RGBA", mono_canvas.size, (255, 255, 255, 0))
    monochrome.putalpha(mono_mask)
    monochrome.save(generated / "ic_launcher_monochrome.png", optimize=True)

    # Legacy launcher fallback: logo.png centered on the existing brand color.
    for density, size in {
        "mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192
    }.items():
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        margin = round(size * 0.14)
        art = contain(color_artwork, size - 2 * margin)
        icon = Image.new("RGBA", (size, size), BG)
        icon.alpha_composite(art, ((size - art.width) // 2, (size - art.height) // 2))
        icon.save(folder / "ic_launcher.png", optimize=True)

    print("Launcher icons generated from the two supplied transparent PNGs.")
    print(f"Color source: {color_original.width}x{color_original.height}; artwork: {color_artwork.width}x{color_artwork.height}")
    print(f"Monochrome source: {mono_original.width}x{mono_original.height}; artwork: {mono_artwork.width}x{mono_artwork.height}")
    print("Adaptive canvas: 108dp; both artworks constrained to centered 66dp safe zone.")
    print("Themed icon alpha mask source: screenshots/logo2.png")


if __name__ == "__main__":
    main()
