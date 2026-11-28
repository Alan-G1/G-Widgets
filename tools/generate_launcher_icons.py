#!/usr/bin/env python3
"""Build Android icon resources from the two PNGs supplied in screenshots/."""
from pathlib import Path
from PIL import Image, ImageChops, ImageEnhance, ImageOps

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app" / "src" / "main" / "res"
FOREGROUND_SOURCE = ROOT / "screenshots" / "ic_launcher_foreground.png"
MONOCHROME_SOURCE = ROOT / "screenshots" / "ic_launcher_monochrome.png"
BACKGROUND = (23, 25, 35, 255)


def read_source(path: Path) -> Image.Image:
    if not path.is_file():
        raise SystemExit(f"Missing supplied icon file: {path}")
    return Image.open(path).convert("RGBA")


def remove_flat_matte(image: Image.Image, background: tuple[int, int, int], gain: int = 6) -> Image.Image:
    """Turn a flat exported matte into transparency while retaining antialiased edges."""
    rgb = image.convert("RGB")
    bg = Image.new("RGB", image.size, background)
    difference = ImageChops.difference(rgb, bg).convert("L")
    alpha = difference.point(lambda value: min(255, value * gain))
    result = image.copy()
    result.putalpha(alpha)
    return result


def make_foreground(source: Image.Image) -> Image.Image:
    alpha = source.getchannel("A")
    if alpha.getextrema() != (255, 255):
        return source
    # The supplied foreground was exported on a flat dark canvas. Remove only
    # that canvas, sampled from the corner, and keep the candle artwork.
    corner = source.getpixel((0, 0))[:3]
    return remove_flat_matte(source, corner, gain=6)


def make_monochrome(source: Image.Image) -> Image.Image:
    alpha = source.getchannel("A")
    if alpha.getextrema() != (255, 255):
        # Keep the user's supplied transparency and artwork as-is.
        return source
    # The supplied monochrome artwork was exported on white. Convert its
    # embossed gray relief into an alpha mask for Android's theme tint.
    gray = ImageOps.grayscale(source.convert("RGB"))
    mask = ImageOps.invert(gray).point(lambda value: min(255, value * 5))
    result = Image.new("RGBA", source.size, (255, 255, 255, 0))
    result.putalpha(mask)
    return result


def main() -> None:
    foreground_source = read_source(FOREGROUND_SOURCE)
    monochrome_source = read_source(MONOCHROME_SOURCE)
    foreground = make_foreground(foreground_source)
    monochrome = make_monochrome(monochrome_source)

    adaptive_dir = RES / "drawable-xxxhdpi"
    adaptive_dir.mkdir(parents=True, exist_ok=True)
    foreground.save(adaptive_dir / "ic_launcher_foreground.png", optimize=True)
    monochrome.save(adaptive_dir / "ic_launcher_monochrome.png", optimize=True)

    header_dir = RES / "drawable-nodpi"
    header_dir.mkdir(parents=True, exist_ok=True)
    foreground.save(header_dir / "header_logo.png", optimize=True)

    # Legacy launcher fallback, generated from the same new foreground file.
    for density, size in {
        "mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192
    }.items():
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        art = foreground.copy()
        art.thumbnail((round(size * 0.72), round(size * 0.72)), Image.Resampling.LANCZOS)
        icon = Image.new("RGBA", (size, size), BACKGROUND)
        icon.alpha_composite(art, ((size - art.width) // 2, (size - art.height) // 2))
        icon.save(folder / "ic_launcher.png", optimize=True)

    print("Color icon and app header source: screenshots/ic_launcher_foreground.png")
    print("Themed icon source: screenshots/ic_launcher_monochrome.png")
    print("Old logo.png/logo2.png files are not used.")


if __name__ == "__main__":
    main()
