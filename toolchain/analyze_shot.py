"""Report pixel statistics per horizontal band of a screenshot.

Usage: python toolchain/analyze_shot.py dist/f-02-stereo.png
"""
import sys
from PIL import Image
import statistics

path = sys.argv[1]
im = Image.open(path).convert("RGB")
w, h = im.size
print(f"{path}: {w}x{h}")

# Ignore the middle window (system dialog) by sampling left/right thirds only.
bands = [0.02, 0.12, 0.25, 0.40, 0.55, 0.65, 0.75, 0.85, 0.93, 0.98]
for frac in bands:
    y = min(h - 1, int(frac * h))
    px = []
    for x in range(0, w, 3):
        if w * 0.28 < x < w * 0.72:
            continue  # skip anr dialog
        px.append(im.getpixel((x, y)))
    lum = [0.2126 * p[0] + 0.7152 * p[1] + 0.0722 * p[2] for p in px]
    lum.sort()
    print(
        f"y={frac:4.2f} row={y:4d} "
        f"mean=[{statistics.mean(p[0] for p in px):5.1f} {statistics.mean(p[1] for p in px):5.1f} {statistics.mean(p[2] for p in px):5.1f}] "
        f"max={max(lum):5.1f} p99={lum[int(len(lum)*0.99)]:5.1f} "
        f">25={sum(1 for l in lum if l > 25)}"
    )
