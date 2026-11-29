#!/usr/bin/env python3
"""Build resources from the user's two supplied PNG images, stored losslessly as WebP.

No generated/redrawn artwork: the source RGBA pixels are verified before processing.
The opaque foreground matte is separated for Android's adaptive icon layers.
"""
from pathlib import Path
import hashlib
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app" / "src" / "main" / "res"
FOREGROUND_SOURCE = ROOT / "tools" / "icon-assets" / "ic_launcher_foreground.webp"
MONOCHROME_SOURCE = ROOT / "tools" / "icon-assets" / "ic_launcher_monochrome.webp"
FOREGROUND_RGBA_SHA256 = "9d1f478ebd7481224ac7160e76debc68e1d18f2a50488fcac9e697b860fe5367"
MONOCHROME_RGBA_SHA256 = "49d0de2831c4a65350d8cb525070041f3c4fe3008e723ca281ea15c166cc7152"
BACKGROUND = (33, 33, 33, 255)


def read_source(path: Path, expected_hash: str) -> Image.Image:
    with Image.open(path) as source:
        image = source.convert("RGBA")
    if image.size != (432, 432) or hashlib.sha256(image.tobytes()).hexdigest() != expected_hash:
        raise SystemExit(f"Source image pixels differ from the supplied original: {path}")
    return image


def separate_flat_matte(source: Image.Image) -> Image.Image:
    """Recover the alpha of the supplied flat-color logo from its original pixel values."""
    # The provided file uses a flat #212121 background and #B3C6D8 logo.
    # This is matte separation, not vectorization or redrawing.
    bg = source.getpixel((0, 0))[:3]
    logo = (179, 198, 216)
    delta = tuple(c - b for c, b in zip(logo, bg))
    norm = sum(d * d for d in delta)
    result = Image.new("RGBA", source.size)
    result.putdata([
        (*logo, max(0, min(255, round(255 * sum((c - b) * d for c, b, d in
            zip(pixel[:3], bg, delta)) / norm))))
        for pixel in source.getdata()
    ])
    return result


def main() -> None:
    foreground_source = read_source(FOREGROUND_SOURCE, FOREGROUND_RGBA_SHA256)
    monochrome = read_source(MONOCHROME_SOURCE, MONOCHROME_RGBA_SHA256)
    foreground = separate_flat_matte(foreground_source)

    adaptive_dir = RES / "drawable-xxxhdpi"
    adaptive_dir.mkdir(parents=True, exist_ok=True)
    foreground.save(adaptive_dir / "ic_launcher_foreground.png", optimize=True)
    monochrome.save(adaptive_dir / "ic_launcher_monochrome.png", optimize=True)

    header_dir = RES / "drawable-nodpi"
    header_dir.mkdir(parents=True, exist_ok=True)
    foreground.save(header_dir / "header_logo.png", optimize=True)

    # Legacy icons retain the original PNG's framing and background.
    for density, size in {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}.items():
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        foreground_source.resize((size, size), Image.Resampling.LANCZOS).save(
            folder / "ic_launcher.png", optimize=True)

    print("Both user-supplied icon images verified; generated Android resources.")


if __name__ == "__main__":
    main()
