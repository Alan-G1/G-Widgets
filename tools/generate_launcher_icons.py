#!/usr/bin/env python3
"""Install the two user-supplied launcher PNGs as Android icon resources."""
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app" / "src" / "main" / "res"
FOREGROUND_SOURCE = ROOT / "screenshots" / "ic_launcher_foreground.png"
MONOCHROME_SOURCE = ROOT / "screenshots" / "ic_launcher_monochrome.png"
BACKGROUND = (23, 25, 35, 255)


def open_rgba(path: Path) -> Image.Image:
    if not path.is_file():
        raise SystemExit(f"Missing supplied icon file: {path}")
    image = Image.open(path).convert("RGBA")
    alpha = image.getchannel("A")
    if alpha.getextrema() == (0, 0):
        raise SystemExit(f"Icon file is fully transparent: {path}")
    if alpha.getextrema() == (255, 255):
        raise SystemExit(f"Icon file has no transparency: {path}")
    return image


def main() -> None:
    foreground = open_rgba(FOREGROUND_SOURCE)
    monochrome = open_rgba(MONOCHROME_SOURCE)

    # Keep the supplied artwork unchanged for adaptive and themed icons.
    adaptive_dir = RES / "drawable-xxxhdpi"
    adaptive_dir.mkdir(parents=True, exist_ok=True)
    foreground.save(adaptive_dir / "ic_launcher_foreground.png")
    monochrome.save(adaptive_dir / "ic_launcher_monochrome.png")

    # The app's settings header uses the same new foreground artwork.
    header_dir = RES / "drawable-nodpi"
    header_dir.mkdir(parents=True, exist_ok=True)
    foreground.save(header_dir / "header_logo.png")

    # Older launchers use a square bitmap on the established dark brand color.
    # Only the canvas/background changes; the supplied foreground artwork stays intact.
    art = foreground.copy()
    art.thumbnail((164, 164), Image.Resampling.LANCZOS)
    for density, size in {
        "mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192
    }.items():
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        icon = Image.new("RGBA", (size, size), BACKGROUND)
        scaled = art.copy()
        scaled.thumbnail((round(size * 0.72), round(size * 0.72)), Image.Resampling.LANCZOS)
        icon.alpha_composite(scaled, ((size - scaled.width) // 2, (size - scaled.height) // 2))
        icon.save(folder / "ic_launcher.png", optimize=True)

    print("Launcher and header icons generated only from screenshots/ic_launcher_foreground.png")
    print("Themed icon generated only from screenshots/ic_launcher_monochrome.png")
    print(f"Supplied icon dimensions: {foreground.width}x{foreground.height}")


if __name__ == "__main__":
    main()
