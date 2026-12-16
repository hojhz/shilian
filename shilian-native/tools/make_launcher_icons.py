# -*- coding: utf-8 -*-
"""食练 · 把选定的 5 号方案（营养三环）生成 Android 启动图标全套资源。

输出：
  res/mipmap-<density>/ic_launcher.png            旧版方形（圆角蒙版）
  res/mipmap-<density>/ic_launcher_round.png      旧版圆形（圆形蒙版）
  res/mipmap-<density>/ic_launcher_foreground.png 自适应前景（透明底，安全区 66dp 内）
  res/drawable/ic_launcher_background.xml         自适应背景（深色渐变）
  res/mipmap-anydpi-v26/ic_launcher*.xml          指向新背景
  icon-concepts/final-preview.png                 三种启动器蒙版效果预览
"""
import math
import os
from PIL import Image, ImageDraw
import numpy as np

RES = r"D:\shilian\shilian-native\app\src\main\res"
PREVIEW = r"D:\shilian\shilian-native\icon-concepts\final-preview.png"

BG_START = (30, 30, 36)     # #1E1E24
BG_END = (12, 12, 15)       # #0C0C0F
DOT = (246, 246, 240, 255)

# 三环：coral / amber / mint
SEGS = [((255, 122, 107), -85, 17), ((255, 209, 102), 33, 135), ((94, 234, 212), 151, 253)]

# 512 设计坐标系里的尺寸（环外沿 154/256 ≈ 0.60，落在 66dp 安全区内）
CX = CY = 256.0
RING_R = 132.0
RING_W = 44.0
DOT_R = 24.0

DENSITIES = {
    "mdpi": 1.0, "hdpi": 1.5, "xhdpi": 2.0, "xxhdpi": 3.0, "xxxhdpi": 4.0,
}


def gradient(w, c0, c1, angle=135.0):
    yy, xx = np.mgrid[0:w, 0:w].astype(np.float32)
    a = math.radians(angle)
    t = xx * math.cos(a) + yy * math.sin(a)
    t = (t - t.min()) / float(t.max() - t.min())
    arr = (np.array(c0, dtype=np.float32) * (1 - t[..., None]) +
           np.array(c1, dtype=np.float32) * t[..., None])
    return Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGB")


def draw_icon(size, with_bg=True):
    """返回 size×size 的 RGBA 图（4 倍超采样后缩小）。"""
    ss = 4
    W = size * ss
    k = W / 512.0
    img = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    if with_bg:
        img.paste(gradient(W, BG_START, BG_END, 135).convert("RGBA"), (0, 0))

    cx, cy, r, w, dr = CX * k, CY * k, RING_R * k, RING_W * k, DOT_R * k
    for col, a0, a1 in SEGS:
        m = Image.new("L", (W, W), 0)
        md = ImageDraw.Draw(m)
        md.arc([cx - r, cy - r, cx + r, cy + r], a0, a1, fill=255, width=int(round(w)))
        layer = Image.new("RGBA", (W, W), col + (255,))
        img.paste(layer, (0, 0), m)

    d = ImageDraw.Draw(img)
    d.ellipse([cx - dr, cy - dr, cx + dr, cy + dr], fill=DOT)
    return img.resize((size, size), Image.LANCZOS)


def mask_rounded(img, rad_ratio=0.225):
    s = img.size[0]
    m = Image.new("L", (s, s), 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, s - 1, s - 1], radius=int(round(s * rad_ratio)), fill=255)
    out = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    out.paste(img, (0, 0), m)
    return out


def mask_circle(img):
    s = img.size[0]
    m = Image.new("L", (s, s), 0)
    ImageDraw.Draw(m).ellipse([0, 0, s - 1, s - 1], fill=255)
    out = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    out.paste(img, (0, 0), m)
    return out


BG_XML = """<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <gradient
        android:angle="315"
        android:startColor="#1E1E24"
        android:endColor="#0C0C0F"
        android:type="linear" />
</shape>
"""

ADAPTIVE_XML = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@mipmap/ic_launcher_foreground" />
</adaptive-icon>
"""


def main():
    # 1) 每密度生成：旧版方/圆图标 + 自适应前景
    for dens, mult in DENSITIES.items():
        ddir = os.path.join(RES, "mipmap-" + dens)
        os.makedirs(ddir, exist_ok=True)
        legacy_size = int(48 * mult)       # 48dp 的 legacy 图标
        fg_size = int(108 * mult)          # 108dp 的自适应画布

        legacy = draw_icon(legacy_size, with_bg=True)
        mask_rounded(legacy).save(os.path.join(ddir, "ic_launcher.png"))
        mask_circle(legacy).save(os.path.join(ddir, "ic_launcher_round.png"))
        draw_icon(fg_size, with_bg=False).save(os.path.join(ddir, "ic_launcher_foreground.png"))

    # 2) 自适应背景 + 两个 anydpi 配置
    ddir = os.path.join(RES, "drawable")
    os.makedirs(ddir, exist_ok=True)
    with open(os.path.join(ddir, "ic_launcher_background.xml"), "w", encoding="utf-8", newline="\n") as f:
        f.write(BG_XML)

    adir = os.path.join(RES, "mipmap-anydpi-v26")
    os.makedirs(adir, exist_ok=True)
    for name in ("ic_launcher.xml", "ic_launcher_round.xml"):
        with open(os.path.join(adir, name), "w", encoding="utf-8", newline="\n") as f:
            f.write(ADAPTIVE_XML)

    # 3) 预览：三种蒙版
    base = draw_icon(512, with_bg=True)
    canvas = Image.new("RGB", (3 * 256, 300), (242, 242, 244))
    shapes = [(mask_rounded(base), "圆角方形"), (mask_circle(base), "圆形"), (base, "方形")]
    for i, (im, _) in enumerate(shapes):
        th = im.resize((216, 216), Image.LANCZOS)
        canvas.paste(th, (i * 256 + 20, 24), th)
    canvas.save(PREVIEW)
    print("done")


if __name__ == "__main__":
    main()
