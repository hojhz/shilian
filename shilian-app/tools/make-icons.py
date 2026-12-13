# -*- coding: utf-8 -*-
"""生成「食练」的安卓图标与启动图

输出：
  mipmap-*/ic_launcher.png            普通图标（48–192）
  mipmap-*/ic_launcher_round.png      圆形图标
  mipmap-*/ic_launcher_foreground.png 自适应图标前景（108dp 画布，内容占中间 72dp）
  drawable-*/ic_stat_icon.png         通知栏小图标（纯白剪影）
  drawable*/splash.png                启动图（浅底 + 居中标志）
"""
import os
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, '..', 'android', 'app', 'src', 'main', 'res')

ACCENT = (24, 24, 27)         # #18181B —— 与设计稿主色一致的黑底
INK = (24, 24, 27)            # #18181B
BG = (250, 250, 249)          # #FAFAF9
WHITE = (255, 255, 255)

DENS = {'mdpi': 1, 'hdpi': 1.5, 'xhdpi': 2, 'xxhdpi': 3, 'xxxhdpi': 4}


def font(size):
    for p in (r'C:\Windows\Fonts\msyhbd.ttc', r'C:\Windows\Fonts\msyh.ttc',
              r'C:\Windows\Fonts\simhei.ttf'):
        if os.path.exists(p):
            try:
                return ImageFont.truetype(p, size)
            except OSError:
                continue
    return ImageFont.load_default()


def draw_glyph(img, box, color):
    """在 box=(l,t,r,b) 里居中写「食」"""
    d = ImageDraw.Draw(img)
    l, t, r, b = box
    w, h = r - l, b - t
    size = int(h * 0.82)
    while size > 8:
        f = font(size)
        bb = d.textbbox((0, 0), '食', font=f)
        tw, th = bb[2] - bb[0], bb[3] - bb[1]
        if tw <= w * 0.92 and th <= h * 0.92:
            break
        size -= 2
    f = font(size)
    bb = d.textbbox((0, 0), '食', font=f)
    tw, th = bb[2] - bb[0], bb[3] - bb[1]
    x = l + (w - tw) / 2 - bb[0]
    y = t + (h - th) / 2 - bb[1]
    d.text((x, y), '食', font=f, fill=color)


def rounded_mask(size, radius):
    m = Image.new('L', (size, size), 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, size - 1, size - 1], radius=radius, fill=255)
    return m


def circle_mask(size):
    m = Image.new('L', (size, size), 0)
    ImageDraw.Draw(m).ellipse([0, 0, size - 1, size - 1], fill=255)
    return m


def launcher(size, round_icon=False):
    """蓝底白字。自适应图标要求内容落在中间 66%，普通图标可以铺满。"""
    ss = 4  # 超采样，边缘更干净
    S = size * ss
    img = Image.new('RGBA', (S, S), ACCENT + (255,))
    pad = int(S * (0.19 if round_icon else 0.10))
    draw_glyph(img, (pad, pad, S - pad, S - pad), WHITE)
    mask = circle_mask(S) if round_icon else rounded_mask(S, int(S * 0.22))
    img.putalpha(mask)
    return img.resize((size, size), Image.LANCZOS)


def foreground(size):
    """自适应图标前景：108dp 画布，安全区 72dp（中间 66%），背景透明。"""
    ss = 4
    S = size * ss
    img = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    inset = int(S * 0.17)
    draw_glyph(img, (inset, inset, S - inset, S - inset), WHITE)
    return img.resize((size, size), Image.LANCZOS)


def stat_icon(size):
    """通知栏小图标：必须是纯白剪影 + 透明背景，系统自己上色。"""
    ss = 4
    S = size * ss
    img = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    inset = int(S * 0.06)
    draw_glyph(img, (inset, inset, S - inset, S - inset), WHITE)
    return img.resize((size, size), Image.LANCZOS)


def splash(w, h):
    img = Image.new('RGB', (w, h), BG)
    d = ImageDraw.Draw(img)
    side = int(min(w, h) * 0.26)
    cx, cy = w // 2, h // 2 - int(side * 0.18)

    icon = launcher(side)
    img.paste(icon, (cx - side // 2, cy - side // 2), icon)

    fs = int(side * 0.30)
    f = font(fs)
    bb = d.textbbox((0, 0), '食练', font=f)
    tw, th = bb[2] - bb[0], bb[3] - bb[1]
    d.text((cx - tw / 2 - bb[0], cy + side // 2 + int(side * 0.16) - bb[1]),
           '食练', font=f, fill=INK)

    fs2 = int(side * 0.15)
    f2 = font(fs2)
    txt = '饮食与训练记录'
    bb2 = d.textbbox((0, 0), txt, font=f2)
    tw2 = bb2[2] - bb2[0]
    d.text((cx - tw2 / 2 - bb2[0], cy + side // 2 + int(side * 0.62) - bb2[1]),
           txt, font=f2, fill=(113, 113, 122))
    return img


def save(img, *parts):
    p = os.path.join(RES, *parts)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    img.save(p, 'PNG', optimize=True)
    return p


def main():
    n = 0
    for dens, k in DENS.items():
        base = int(48 * k)
        save(launcher(base), f'mipmap-{dens}', 'ic_launcher.png'); n += 1
        save(launcher(base, True), f'mipmap-{dens}', 'ic_launcher_round.png'); n += 1
        save(foreground(int(108 * k)), f'mipmap-{dens}', 'ic_launcher_foreground.png'); n += 1
        save(stat_icon(int(24 * k)), f'drawable-{dens}', 'ic_stat_icon.png'); n += 1

    # 启动图：竖屏 + 横屏，按常见屏幕比例出
    for dens, k in DENS.items():
        save(splash(int(360 * k), int(640 * k)), f'drawable-port-{dens}', 'splash.png'); n += 1
        save(splash(int(640 * k), int(360 * k)), f'drawable-land-{dens}', 'splash.png'); n += 1

    # drawable 兜底（平板等没命中密度时用）
    save(splash(480, 800), 'drawable', 'splash.png'); n += 1
    save(stat_icon(24), 'drawable', 'ic_stat_icon.png'); n += 1

    print(f'生成 {n} 张图')


if __name__ == '__main__':
    main()
