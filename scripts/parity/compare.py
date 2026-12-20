"""Compare native-size RGB images. Optional --crop x y width height (no scaling)."""
import argparse
import json
import numpy as np
from PIL import Image, ImageDraw
from skimage.color import rgb2lab, deltaE_ciede2000
from skimage.metrics import structural_similarity
from fixture import OUT


def compare(state, crop=None):
    a, b = [Image.open(OUT / f"{state}.{side}.png").convert("RGB") for side in ("android", "desktop")]
    if crop:
        x, y, w, h = crop
        a, b = [im.crop((x, y, x+w, y+h)) for im in (a, b)]
        state += ".crop"
    if a.size != b.size:
        raise ValueError(f"Mismatch: {a.size} vs {b.size}")
    w, h = a.size
    sheet = Image.new("RGB", (w*2+4, h+26), "#333333")
    for i, (img, label) in enumerate(((a, "Android (reference)"), (b, "Desktop"))):
        sheet.paste(img, ((w+4)*i, 26))
        ImageDraw.Draw(sheet).text(((w+4)*i+6, 5), label, fill="white", font_size=15)
    sheet.save(OUT / f"{state}.pair.png")
    sheet.thumbnail((1600, 1600))
    sheet.save(OUT / f"{state}.preview.png")
    a, b = (np.array(im) for im in (a, b))
    score = structural_similarity(a, b, channel_axis=-1, data_range=255)
    delta = deltaE_ciede2000(rgb2lab(a/np.float32(255)), rgb2lab(b/np.float32(255)))
    heat = np.stack([delta*13, delta*4, delta], axis=-1)
    Image.fromarray(heat.clip(0, 255).astype("uint8")).save(OUT / f"{state}.heat.png")
    metrics = dict(state=state, width=w, height=h, ssim=round(float(score), 5),
                   deltaE_above_3_percent=round(float((delta > 3).mean()*100), 2))
    (OUT / f"{state}.json").write_text(json.dumps(metrics))
    print(metrics)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("states", nargs="+")
    parser.add_argument("--crop", type=int, nargs=4)
    args = parser.parse_args()
    for state in args.states:
        compare(state, args.crop)
