# -*- coding: utf-8 -*-
"""食练 · App 图标概念稿生成器（候选用，不直接进 APK）
输出：D:\\shilian\\shilian-native\\icon-concepts\\icon-1..6.png + sheet.png
"""
import math
import os
from PIL import Image, ImageDraw, ImageFont
import numpy as np

OUT = r"D:\shilian\shilian-native\icon-concepts"
os.makedirs(OUT, exist_ok=True)

N = 512          # 最终边长
SS = 4           # 超采样倍数
S = N * SS

FONT_BOLD = r"C:\Windows\Fonts\msyhbd.ttc"
FONT_DENG = r"C:\Windows\Fonts\Dengb.ttf"


def hx(s):
    s = s.lstrip("#")
    return tuple(int(s[i:i + 2], 16) for i in (0, 2, 4))


def gradient(size, stops, angle=135.0):
    """线性渐变. stops=[(0,'#..'),(0.5,'#..'),(1,'#..')]; angle 为渐变方向(度)."""
    yy, xx = np.mgrid[0:size, 0:size].astype(np.float32)
    a = math.radians(angle)
    t = xx * math.cos(a) + yy * math.sin(a)
    t = (t - t.min()) / float(t.max() - t.min())
    arr = np.zeros((size, size, 3), dtype=np.float32)
    for i in range(len(stops) - 1):
        p0, c0 = stops[i][0], hx(stops[i][1])
        p1, c1 = stops[i + 1][0], hx(stops[i + 1][1])
        m = (t >= p0) & (t <= p1)
        if p1 <= p0:
            continue
        k = ((t - p0) / (p1 - p0))[m][:, None]
        arr[m] = np.array(c0, dtype=np.float32) * (1 - k) + np.array(c1, dtype=np.float32) * k
    # 超出范围夹紧
    arr[t < stops[0][0]] = np.array(hx(stops[0][1]), dtype=np.float32)
    arr[t > stops[-1][0]] = np.array(hx(stops[-1][1]), dtype=np.float32)
    return Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGB").resize((size, size))


def radial(size, c_in, c_out, r=0.75, cx=0.5, cy=0.5):
    yy, xx = np.mgrid[0:size, 0:size].astype(np.float32)
    dx = (xx / size - cx)
    dy = (yy / size - cy)
    d = np.sqrt(dx * dx + dy * dy) / r
    d = np.clip(d, 0, 1)[..., None]
    a = np.array(hx(c_in), dtype=np.float32)
    b = np.array(hx(c_out), dtype=np.float32)
    arr = a * (1 - d) + b * d
    return Image.fromarray(arr.astype(np.uint8), "RGB")


def base(stops=None, angle=135.0):
    img = gradient(S, stops or [(0, "#26262C"), (1, "#0E0E10")], angle).convert("RGBA")
    return img, ImageDraw.Draw(img)


def E(d, cx, cy, rx, ry, fill):
    d.ellipse([(cx - rx) * SS, (cy - ry) * SS, (cx + rx) * SS, (cy + ry) * SS], fill=fill)


def RR(d, x0, y0, x1, y1, r, fill):
    d.rounded_rectangle([x0 * SS, y0 * SS, x1 * SS, y1 * SS], radius=r * SS, fill=fill)


def LN(d, pts, w, fill, cap=True):
    for i in range(len(pts) - 1):
        x0, y0 = pts[i]
        x1, y1 = pts[i + 1]
        d.line([x0 * SS, y0 * SS, x1 * SS, y1 * SS], fill=fill, width=int(w * SS))
    if cap:
        for (x, y) in (pts[0], pts[-1]):
            E(d, x, y, w / 2, w / 2, fill)


def ARC_MASK(mask_draw, bbox, start, end, w, fill=255):
    x0, y0, x1, y1 = bbox
    mask_draw.arc([x0 * SS, y0 * SS, x1 * SS, y1 * SS], start, end, fill=fill, width=int(w * SS))


def paste_grad(img, mask, stops, angle=135.0):
    g = gradient(S, stops, angle).convert("RGBA")
    img.paste(g, (0, 0), mask)


def text_center(d, text, size, cx, cy, fill, font=FONT_BOLD, index=0):
    f = ImageFont.truetype(font, int(size * SS), index=index)
    bb = d.textbbox((0, 0), text, font=f)
    w = bb[2] - bb[0]
    h = bb[3] - bb[1]
    d.text((cx * SS - w / 2 - bb[0], cy * SS - h / 2 - bb[1]), text, font=f, fill=fill)
    return w / SS, h / SS


def save(img, name):
    out = img.resize((N, N), Image.LANCZOS).convert("RGBA")
    out.save(os.path.join(OUT, name))
    return out


# ---------------------------------------------------------------- 1 墨环·食
def icon1():
    img, d = base([(0, "#2B2B32"), (1, "#0D0D0F")], 135)
    mask = Image.new("L", (S, S), 0)
    md = ImageDraw.Draw(mask)
    cx, cy, r, w = 256, 256, 172, 30
    ARC_MASK(md, (cx - r, cy - r, cx + r, cy + r), -70, 205, w)
    # 端头圆
    for ang in (-70, 205):
        x = cx + r * math.cos(math.radians(ang))
        y = cy + r * math.sin(math.radians(ang))
        E(md, x, y, w / 2, w / 2, 255)
    paste_grad(img, mask, [(0, "#D7F45B"), (1, "#43E0B0")], 60)
    # 食
    text_center(d, "食", 196, 256, 250, (247, 247, 242, 255))
    return save(img, "icon-1.png")


# ---------------------------------------------------------------- 2 碗与哑铃
def icon2():
    img, d = base([(0, "#FF9550"), (1, "#FF6A35")], 160)
    # 高光圆
    g = radial(S, "#FFC07A", "#FF6A35", 1.1, 0.28, 0.12)
    # 把它叠加为背景的亮部（只覆盖上半）
    img.paste(g, (0, 0))
    img = Image.eval(img, lambda v: v)  # no-op
    img2 = gradient(S, [(0, "#FF9A55"), (0.55, "#FF7A40"), (1, "#F25B2A")], 145).convert("RGBA")
    img = img2
    d = ImageDraw.Draw(img)
    white = (255, 255, 255, 255)
    # 哑铃（上）
    RR(d, 152, 132, 360, 166, 17, white)          # 横杆
    RR(d, 112, 84, 160, 210, 20, white)           # 左外片
    RR(d, 352, 84, 400, 210, 20, white)           # 右外片
    RR(d, 150, 108, 176, 186, 10, white)          # 左内片
    RR(d, 336, 108, 362, 186, 10, white)          # 右内片
    # 碗
    d.pieslice([120 * SS, 196 * SS, 392 * SS, 440 * SS], 0, 180, fill=white)
    # 碗口（与碗体衔接）
    RR(d, 104, 304, 408, 338, 17, white)
    # 碗脚
    RR(d, 208, 430, 304, 452, 9, white)
    return save(img, "icon-2.png")


# ---------------------------------------------------------------- 3 落日哑铃
def icon3():
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    img.paste(gradient(S, [(0, "#1D1D22"), (1, "#0B0B0D")], 135).convert("RGBA"), (0, 0))
    sun = radial(S, "#FFB24D", "#F0442E", 0.34, 0.5, 0.5)
    m = Image.new("L", (S, S), 0)
    E(ImageDraw.Draw(m), 256, 256, 180, 180, 255)
    img.paste(sun.convert("RGBA"), (0, 0), m)
    d = ImageDraw.Draw(img)
    ink = (18, 18, 21, 255)
    # 哑铃剪影（保持深色，压在落日上）
    RR(d, 150, 236, 362, 276, 20, ink)
    RR(d, 104, 196, 148, 316, 22, ink)
    RR(d, 364, 196, 408, 316, 22, ink)
    RR(d, 140, 214, 164, 298, 12, ink)
    RR(d, 348, 214, 372, 298, 12, ink)
    return save(img, "icon-3.png")


# ---------------------------------------------------------------- 4 叉与哑铃
def icon4():
    img, d = base([(0, "#144A3A"), (1, "#08241D")], 135)
    cream = (246, 242, 229, 255)
    lime = (214, 244, 90, 255)
    # 叉
    for x in (160, 192, 224):
        RR(d, x - 9, 108, x + 9, 232, 9, cream)
    RR(d, 148, 224, 236, 252, 12, cream)
    RR(d, 183, 244, 201, 404, 9, cream)
    # 哑铃（竖）
    RR(d, 316, 150, 336, 362, 10, lime)
    RR(d, 274, 120, 378, 164, 14, lime)
    RR(d, 274, 348, 378, 392, 14, lime)
    RR(d, 292, 158, 308, 184, 7, lime)
    RR(d, 292, 328, 308, 354, 7, lime)
    return save(img, "icon-4.png")


# ---------------------------------------------------------------- 5 营养三环
def icon5():
    img, d = base([(0, "#1E1E24"), (1, "#0C0C0F")], 135)
    cx, cy, r, w = 256, 256, 144, 46
    segs = [("#FF7A6B", -85, 17), ("#FFD166", 33, 135), ("#5EEAD4", 151, 253)]
    for col, a0, a1 in segs:
        m = Image.new("L", (S, S), 0)
        md = ImageDraw.Draw(m)
        ARC_MASK(md, (cx - r, cy - r, cx + r, cy + r), a0, a1, w)
        layer = Image.new("RGBA", (S, S), (0, 0, 0, 0))
        layer.paste(Image.new("RGBA", (S, S), hx(col) + (255,)), (0, 0), m)
        img.alpha_composite(layer)
        d = ImageDraw.Draw(img)
    # 中心小圆点
    E(d, 256, 256, 26, 26, (246, 246, 240, 255))
    return save(img, "icon-5.png")


# ---------------------------------------------------------------- 6 食 + 哑铃下划线
def icon6():
    img, d = base([(0, "#FDFBF6"), (1, "#EFE6D5")], 145)
    ink = (24, 24, 27, 255)
    text_center(d, "食", 212, 256, 222, ink)
    orange = (255, 116, 58, 255)
    RR(d, 170, 384, 342, 408, 12, orange)
    RR(d, 136, 356, 158, 436, 11, orange)
    RR(d, 354, 356, 376, 436, 11, orange)
    RR(d, 160, 368, 176, 424, 7, orange)
    RR(d, 336, 368, 352, 424, 7, orange)
    return save(img, "icon-6.png")


# ---------------------------------------------------------------- 展示
def rounded(im, rad=0.225):
    im = im.convert("RGBA")
    m = Image.new("L", im.size, 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, im.size[0] - 1, im.size[1] - 1],
                                        radius=int(im.size[0] * rad), fill=255)
    out = Image.new("RGBA", im.size, (0, 0, 0, 0))
    out.paste(im, (0, 0), m)
    return out


def sheet(icons, labels, path, bg="#F2F2F4"):
    cell_w, cell_h = 300, 330
    cols, rows = 3, 2
    W, H = cols * cell_w, rows * cell_h
    canvas = Image.new("RGB", (W, H), hx(bg))
    d = ImageDraw.Draw(canvas)
    f = ImageFont.truetype(r"C:\Windows\Fonts\msyh.ttc", 20)
    for i, (im, lab) in enumerate(zip(icons, labels)):
        col, row = i % cols, i // cols
        x0 = col * cell_w
        y0 = row * cell_h
        big = rounded(im.resize((180, 180), Image.LANCZOS))
        canvas.paste(big, (x0 + 20, y0 + 26), big)
        small = rounded(im.resize((64, 64), Image.LANCZOS))
        canvas.paste(small, (x0 + 214, y0 + 84), small)
        d.text((x0 + 20, y0 + 226), lab, font=f, fill=hx("#22222A"))
    canvas.save(path)
    return canvas


if __name__ == "__main__":
    icons = [icon1(), icon2(), icon3(), icon4(), icon5(), icon6()]
    labels = ["1 墨环·食", "2 碗与哑铃", "3 落日哑铃", "4 叉与哑铃", "5 营养三环", "6 食·哑铃下划线"]
    sheet(icons, labels, os.path.join(OUT, "sheet.png"))
    print("done", OUT)
