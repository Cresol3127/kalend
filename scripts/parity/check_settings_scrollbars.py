"""Check 1200x850, 1x scale Views captures from a private desktop run."""
import subprocess
import sys


def thumb_bounds(image, x):
    pixels = subprocess.check_output([
        "magick", image, "-crop", f"1x850+{x}+0", "+repage",
        "-depth", "8", "gray:-",
    ])
    assert len(pixels) == 850, "Expected a 1200x850 screenshot"
    rows = [y for y, value in enumerate(pixels) if abs(value - pixels[0]) > 12]
    assert rows, f"No scrollbar at x={x}"
    return min(rows), max(rows)


def check(top, bottom):
    # 64 dp app bar, two independent tracks. Both thumbs should travel
    # equally far from each edge and leave space around the titles.
    for x in (383, 1111):
        start, end = thumb_bounds(top, x)
        lower_start, lower_end = thumb_bounds(bottom, x)
        assert 24 <= start - 64 <= 40, (x, "top inset", start - 64)
        assert abs((start - 64) - (849 - lower_end)) <= 2, (x, "uneven insets")
        assert lower_start > start and lower_end > end, (x, "thumb did not move")


if __name__ == "__main__":
    check(*sys.argv[1:])
