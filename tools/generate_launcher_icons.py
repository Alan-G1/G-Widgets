#!/usr/bin/env python3
"""Generate Android launcher icon resources from the untouched original logo.png.

The source artwork is never edited. Only transparent padding/canvas and scaled
resource copies are produced for Android's launcher density and adaptive-icon APIs.
"""
from pathlib import Path
from PIL import Image, ImageChops

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app" / "src" / "main" / "res"
SOURCE = RES / "drawable-nodpi" / "logo.png"
BG = (23, 25, 35, 255)  # existing app dark blue-grey
WHITE = (255, 255, 255, 255)

def require_transparency(img: Image.Image) -> None:
    if img.mode not in ("RGBA", "LA"):
        raise SystemExit("logo.png must have an alpha channel; refusing to flatten or alter it.")
    alpha = img.getchannel("A")
    lo, hi = alpha.getextrema()
    if lo == 255:
        raise SystemExit("logo.png has no transparent pixels; refusing to treat a fake background as transparency.")
    if hi == 0:
        raise SystemExit("logo.png is fully transparent.")

def trim_transparent(img: Image.Image) -> Image.Image:
    alpha = img.getchannel("A")
    bbox = alpha.getbbox()
    if not bbox:
        raise SystemExit("logo.png contains no visible pixels.")
    return img.crop(bbox)

def contain(img: Image.Image, box: int) -> Image.Image:
    copy = img.copy()
    copy.thumbnail((box, box), Image.Resampling.LANCZOS)
    return copy

def centered(canvas_size: int, artwork: Image.Image) -> Image.Image:
    canvas = Image.new("RGBA", (canvas_size, canvas_size), (0, 0, 0, 0))
    x = (canvas_size - artwork.width) // 2
    y = (canvas_size - artwork.height) // 2
    canvas.alpha_composite(artwork, (x, y))
    return canvas

def main() -> None:
    if not SOURCE.is_file():
        raise SystemExit(f"Missing original source: {SOURCE}")
    original = Image.open(SOURCE).convert("RGBA")
    require_transparency(original)
    artwork = trim_transparent(original)

    # Adaptive icons use a 108 dp canvas; the 66 dp centered safe zone is kept
    # clear so Android's circle/squircle/rounded-square masks do not cut the logo.
    adaptive_px = 432  # 108 dp at xxxhdpi
    safe_px = 264      # 66 dp at xxxhdpi
    fg_art = contain(artwork, safe_px)
    foreground = centered(adaptive_px, fg_art)

    # 432 px represents 108 dp only in xxxhdpi. Using drawable-nodpi would
    # make Android treat the 432 px bitmap as 432 dp and crop the artwork.
    drawable = RES / "drawable-xxxhdpi"
    drawable.mkdir(parents=True, exist_ok=True)
    foreground.save(drawable / "ic_launcher_foreground.png", optimize=True)

    # Android themed icons tint this alpha silhouette. Preserve the exact logo
    # silhouette and transparent cut-outs; only its RGB is made monochrome white.
    alpha = foreground.getchannel("A")
    monochrome = Image.new("RGBA", foreground.size, (255, 255, 255, 0))
    monochrome.putalpha(alpha)
    monochrome.save(drawable / "ic_launcher_monochrome.png", optimize=True)

    # Legacy density-specific fallback icons: original logo, proportional,
    # centered on the same dark brand background.
    for density, size in {
        "mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192
    }.items():
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        margin = round(size * 0.14)
        art = contain(artwork, size - 2 * margin)
        icon = Image.new("RGBA", (size, size), BG)
        icon.alpha_composite(art, ((size - art.width) // 2, (size - art.height) // 2))
        icon.save(folder / "ic_launcher.png", optimize=True)

    print("Launcher icons generated from original transparent logo.png.")
    print(f"Source: {original.width}x{original.height}; visible artwork: {artwork.width}x{artwork.height}")
    print("Adaptive canvas: 108dp; artwork constrained to centered 66dp safe zone.")

if __name__ == "__main__":
    main()
