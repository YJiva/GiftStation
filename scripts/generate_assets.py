#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
生成「礼物驿站」内置背景图、应用图标和 Android TV Banner。

用法（在项目根目录）：
    python scripts/generate_assets.py

依赖 Pillow 与 numpy。生成结果已经提交在 res/ 目录中，
只有当你想调整视觉素材时才需要重新运行本脚本。
"""

import math
import os
import random

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont


ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "src", "main", "res")
W, H = 1920, 1080

FONT_CANDIDATES_BOLD = [
    r"C:\Windows\Fonts\msyhbd.ttc",
    r"C:\Windows\Fonts\msyh.ttc",
    r"C:\Windows\Fonts\simhei.ttf",
    "/System/Library/Fonts/PingFang.ttc",
    "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc",
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
]
FONT_CANDIDATES_REGULAR = [
    r"C:\Windows\Fonts\msyh.ttc",
    r"C:\Windows\Fonts\simhei.ttf",
    "/System/Library/Fonts/PingFang.ttc",
    "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
    "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
]


def find_font(candidates):
    for path in candidates:
        if os.path.exists(path):
            return path
    return None


def font(size, bold=True):
    path = find_font(FONT_CANDIDATES_BOLD if bold else FONT_CANDIDATES_REGULAR)
    if path:
        try:
            return ImageFont.truetype(path, size)
        except Exception:
            pass
    return ImageFont.load_default()


def ensure_dir(path):
    os.makedirs(path, exist_ok=True)


def vertical_gradient(width, height, stops):
    """stops: [(position 0..1, (r,g,b)), ...]"""
    stops = [(p, np.array(c, dtype=np.float32)) for p, c in stops]
    yy = np.linspace(0.0, 1.0, height, dtype=np.float32)
    grad = np.zeros((height, 3), dtype=np.float32)
    for i in range(len(stops) - 1):
        p0, c0 = stops[i]
        p1, c1 = stops[i + 1]
        mask = (yy >= p0) & (yy <= p1)
        if not np.any(mask):
            continue
        t = (yy[mask] - p0) / max(1e-6, p1 - p0)
        grad[mask] = c0[None, :] * (1.0 - t[:, None]) + c1[None, :] * t[:, None]
    arr = np.tile(grad[:, None, :], (1, width, 1))
    return Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGB")


def radial_glow(image, cx, cy, radius, color, strength=0.8, power=2.0):
    arr = np.asarray(image).astype(np.float32)
    h, w = arr.shape[:2]
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    dist = np.sqrt((xx - cx) ** 2 + (yy - cy) ** 2) / float(radius)
    alpha = np.clip(1.0 - dist, 0.0, 1.0) ** power * strength
    col = np.array(color, dtype=np.float32)
    arr = arr * (1.0 - alpha[..., None]) + col[None, None, :] * alpha[..., None]
    return Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGB")


def vignette(image, strength=0.55, power=2.2):
    arr = np.asarray(image).astype(np.float32)
    h, w = arr.shape[:2]
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    nx = (xx - w / 2.0) / (w / 2.0)
    ny = (yy - h / 2.0) / (h / 2.0)
    edge = np.clip(np.sqrt(nx * nx + ny * ny) / 1.35, 0.0, 1.0) ** power
    arr = arr * (1.0 - strength * edge[..., None])
    return Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGB")


def blend(base, layer):
    return Image.alpha_composite(base.convert("RGBA"), layer).convert("RGB")


def glow_layer(base, layer, radius=18, opacity=0.75):
    blurred = layer.filter(ImageFilter.GaussianBlur(radius))
    return blend(blend(base, blurred), layer)


def make_star_layer(width, height, rng, count, max_y=0.8, max_radius=2.4, alpha_range=(90, 235)):
    layer = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    for _ in range(count):
        x = rng.uniform(0, width)
        y = rng.uniform(0, height * max_y)
        r = rng.uniform(0.7, max_radius)
        a = rng.randint(*alpha_range)
        color = rng.choice([(255, 255, 255), (255, 244, 214), (214, 228, 255)])
        draw.ellipse((x - r, y - r, x + r, y + r), fill=color + (a,))
        if r > 2.0 and rng.random() < 0.35:
            draw.line((x - r * 3, y, x + r * 3, y), fill=color + (a // 2,), width=1)
            draw.line((x, y - r * 3, x, y + r * 3), fill=color + (a // 2,), width=1)
    return layer


def make_snow_layer(width, height, rng, count, max_radius=3.4, max_y=1.0):
    layer = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    for _ in range(count):
        x = rng.uniform(-20, width + 20)
        y = rng.uniform(0, height * max_y)
        r = rng.uniform(0.8, max_radius)
        a = rng.randint(80, 210)
        draw.ellipse((x - r, y - r, x + r, y + r), fill=(255, 255, 255, a))
    return layer


def bokeh_layer(width, height, rng, count, palette, rmin=12, rmax=90, alpha_range=(18, 70), height_frac=1.0):
    layer = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    for _ in range(count):
        x = rng.uniform(0, width)
        y = rng.uniform(0, height * height_frac)
        r = rng.uniform(rmin, rmax)
        color = rng.choice(palette)
        draw.ellipse((x - r, y - r, x + r, y + r), fill=color + (rng.randint(*alpha_range),))
    return layer.filter(ImageFilter.GaussianBlur(2))


def draw_snow_hills(base, layers):
    layer = Image.new("RGBA", base.size, (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    w, h = base.size
    xs = np.arange(0, w + 8, 8)
    for base_y, amp, color, alpha, freq, phase in layers:
        ys = (base_y
              - amp * np.sin(xs / w * math.pi * 2 * freq + phase)
              - amp * 0.34 * np.sin(xs / w * math.pi * 2 * freq * 2.4 + phase * 1.9))
        points = [(int(x), int(y)) for x, y in zip(xs, ys)] + [(w, h), (0, h)]
        draw.polygon(points, fill=color + (alpha,))
    return blend(base, layer)


def draw_tree(base, x, base_y, height, width, rng, lights=True, glow=True):
    layer = Image.new("RGBA", base.size, (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    trunk_w = width * 0.12
    draw.rectangle((x - trunk_w / 2, base_y - height * 0.14, x + trunk_w / 2, base_y + height * 0.03),
                   fill=(43, 28, 19, 255))
    tiers = [
        (0.20, 0.26, 0.78),
        (0.46, 0.52, 1.0),
        (0.72, 0.30, 0.82),
    ]
    greens = [(20, 79, 63), (17, 92, 71), (23, 104, 80)]
    for top_frac, bottom_frac, width_frac in tiers:
        top_y = base_y - height * (1.0 - top_frac * 0.62)
        bottom_y = base_y - height * (1.0 - bottom_frac * 0.62)
        half = width * 0.5 * width_frac
        draw.polygon([(x, top_y), (x - half, bottom_y), (x + half, bottom_y)],
                     fill=greens[min(2, int(bottom_frac * 2))] + (255,))
    if lights:
        light_layer = Image.new("RGBA", base.size, (0, 0, 0, 0))
        ldraw = ImageDraw.Draw(light_layer)
        light_colors = [(255, 208, 112), (255, 112, 90), (112, 224, 255), (255, 248, 217)]
        for _ in range(int(height / 14)):
            yy = base_y - rng.uniform(0.08, 0.92) * height
            frac = (base_y - yy) / max(1.0, height)
            half = width * (0.18 + 0.32 * frac)
            xx = x + rng.uniform(-half, half)
            r = max(2.0, height * 0.009)
            color = rng.choice(light_colors)
            ldraw.ellipse((xx - r, yy - r, xx + r, yy + r), fill=color + (235,))
        star_x, star_y = x, base_y - height * 0.96
        s = max(8.0, height * 0.035)
        ldraw.polygon([(star_x, star_y - s), (star_x + s * 0.3, star_y - s * 0.3),
                       (star_x + s, star_y), (star_x + s * 0.3, star_y + s * 0.3),
                       (star_x, star_y + s), (star_x - s * 0.3, star_y + s * 0.3),
                       (star_x - s, star_y), (star_x - s * 0.3, star_y - s * 0.3)],
                      fill=(255, 230, 160, 255))
        if glow:
            base = blend(blend(base, light_layer.filter(ImageFilter.GaussianBlur(10))), light_layer)
        else:
            base = blend(base, light_layer)
    return blend(base, layer)


def draw_layered_tree(base, x, base_y, height, width, rng, dim=False):
    """有分层树冠和暖色彩灯的大圣诞树，用于新的礼物主题场景。"""
    layer = Image.new("RGBA", base.size, (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    trunk_width = width * 0.075
    trunk_height = height * 0.17
    trunk_color = (44, 28, 18, 255) if not dim else (30, 24, 22, 255)
    draw.rectangle((x - trunk_width / 2, base_y - trunk_height, x + trunk_width / 2, base_y),
                   fill=trunk_color)

    foliage_top = base_y - height
    foliage_height = height * 0.88
    tiers = 5
    greens = [(20, 94, 67), (17, 86, 60), (14, 77, 54), (12, 68, 47), (10, 58, 40)]
    if dim:
        greens = [(14, 58, 47), (12, 52, 42), (10, 47, 38), (9, 42, 34), (8, 36, 30)]

    # 从下层往上画，上层树冠压住下层的中心，形成圣诞树的分层枝叶
    for i in range(tiers - 1, -1, -1):
        top = foliage_top + foliage_height * (0.02 + i * 0.15)
        bottom = foliage_top + foliage_height * (0.34 + i * 0.15)
        half = width * 0.5 * (0.32 + i * 0.17)
        draw.polygon([(x, top), (x - half, bottom), (x + half, bottom)],
                     fill=greens[i] + (255,))
    base_image = blend(base, layer)

    light_layer = Image.new("RGBA", base.size, (0, 0, 0, 0))
    light_draw = ImageDraw.Draw(light_layer)
    light_colors = [(255, 214, 132), (255, 248, 220), (255, 132, 98),
                    (122, 218, 255), (255, 176, 74)]
    for _ in range(int(height / 12)):
        y = foliage_top + foliage_height * rng.uniform(0.12, 0.90)
        frac = (y - foliage_top) / foliage_height
        half = width * 0.5 * min(0.95, 0.24 + frac * 0.72)
        x_l = x + rng.uniform(-half * 0.72, half * 0.72)
        radius = max(2.0, height * 0.0085)
        color = rng.choice(light_colors)
        light_draw.ellipse((x_l - radius, y - radius, x_l + radius, y + radius),
                           fill=color + (235,))
    star_y = foliage_top + height * 0.018
    star_r = max(10.0, height * 0.036)
    star_points = []
    for k in range(8):
        angle = math.pi / 4 * k - math.pi / 2
        radius = star_r if k % 2 == 0 else star_r * 0.32
        star_points.append((x + math.cos(angle) * radius, star_y + math.sin(angle) * radius))
    light_draw.polygon(star_points, fill=(255, 233, 170, 255))

    base_image = blend(base_image, light_layer.filter(ImageFilter.GaussianBlur(max(8, int(height * 0.015)))))
    base_image = blend(base_image, light_layer)
    return base_image


def draw_balloon(base, x, y, rx, ry, color, string_color=(255, 255, 255, 105)):
    layer = Image.new("RGBA", base.size, (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    draw.line((x, y + ry, x + rx * 0.10, y + ry * 2.3), fill=string_color, width=2)
    draw.ellipse((x - rx, y - ry, x + rx, y + ry), fill=color + (235,))
    draw.ellipse((x - rx * 0.62, y - ry * 0.66, x - rx * 0.12, y - ry * 0.08),
                 fill=(255, 255, 255, 62))
    draw.polygon([(x - rx * 0.14, y + ry * 0.95), (x + rx * 0.14, y + ry * 0.95),
                  (x, y + ry * 1.12)], fill=color + (245,))
    return blend(base, layer)


def draw_lantern(base, x, y, rx, ry, glow=True):
    layer = Image.new("RGBA", base.size, (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    draw.line((x, 0, x, y - ry), fill=(255, 200, 110, 130), width=2)
    draw.ellipse((x - rx, y - ry, x + rx, y + ry), fill=(196, 32, 42, 255))
    draw.ellipse((x - rx * 0.68, y - ry * 0.86, x + rx * 0.68, y + ry * 0.86),
                 outline=(255, 176, 90, 160), width=max(3, int(rx * 0.06)))
    draw.rectangle((x - rx * 0.42, y - ry * 1.08, x + rx * 0.42, y - ry * 0.90),
                   fill=(230, 174, 87, 255))
    draw.rectangle((x - rx * 0.42, y + ry * 0.90, x + rx * 0.42, y + ry * 1.07),
                   fill=(230, 174, 87, 255))
    for i in range(-2, 3):
        lx = x + i * rx * 0.16
        length = ry * (1.0 + 0.15 * math.sin(i * 1.3))
        draw.line((lx, y + ry * 1.08, lx + i * 2, y + ry * 1.08 + length),
                  fill=(255, 205, 110, 200), width=2)
    core = Image.new("RGBA", base.size, (0, 0, 0, 0))
    cdraw = ImageDraw.Draw(core)
    cdraw.ellipse((x - rx * 0.75, y - ry * 0.75, x + rx * 0.75, y + ry * 0.75),
                  fill=(255, 132, 60, 95))
    if glow:
        base = blend(base, core.filter(ImageFilter.GaussianBlur(30)))
    return blend(base, layer)


def finalize(image, name, quality=90):
    output = uniform_brightness(image)
    output = vignette(output, strength=0.58, power=2.0)
    ensure_dir(os.path.join(RES, "drawable-nodpi"))
    path = os.path.join(RES, "drawable-nodpi", name)
    output.save(path, "JPEG", quality=quality, optimize=True, progressive=True)
    print("wrote", path, os.path.getsize(path))


def uniform_brightness(image):
    return image.convert("RGB")


def make_christmas():
    rng = random.Random(20261225)
    image = vertical_gradient(W, H, [
        (0.0, (7, 18, 38)),
        (0.45, (16, 46, 88)),
        (0.75, (42, 92, 137)),
        (1.0, (96, 141, 169)),
    ])
    image = radial_glow(image, 1580, 190, 420, (255, 226, 160), 0.45, 2.2)
    image = radial_glow(image, 300, 1020, 650, (70, 132, 185), 0.20, 2.0)
    image = blend(image, make_star_layer(W, H, rng, 300, max_y=0.7))
    image = blend(image, make_snow_layer(W, H, rng, 130, max_radius=2.6))
    # 远处的雪山
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    far = [(0, 890), (260, 710), (420, 800), (650, 650), (860, 790), (1080, 690),
           (1320, 810), (1540, 700), (1770, 800), (1920, 760), (1920, 1080), (0, 1080)]
    draw.polygon(far, fill=(44, 85, 122, 255))
    image = blend(image, layer)
    # 月亮
    moon = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    md = ImageDraw.Draw(moon)
    md.ellipse((1500, 110, 1660, 270), fill=(255, 246, 217, 255))
    image = glow_layer(image, moon, radius=32, opacity=0.5)
    # 中景雪坡与圣诞树
    image = draw_snow_hills(image, [
        (880, 46, (41, 81, 117), 255, 1.1, 0.6),
    ])
    image = draw_tree(image, 250, 930, 360, 250, rng)
    image = draw_tree(image, 430, 890, 270, 185, rng)
    image = draw_tree(image, 1660, 930, 380, 255, rng)
    image = draw_tree(image, 1850, 895, 270, 185, rng)
    image = draw_tree(image, 1240, 850, 180, 125, rng, glow=False)
    # 前景雪地
    image = draw_snow_hills(image, [
        (965, 46, (197, 218, 235), 255, 0.9, 2.1),
        (1015, 28, (231, 241, 249), 255, 1.6, 4.2),
    ])
    # 前景松枝与礼物盒
    image = blend(image, make_snow_layer(W, H, rng, 85, max_radius=4.0))
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    boxes = [(470, 900, 110, 90, (183, 32, 44)), (610, 930, 90, 70, (222, 157, 58)),
             (1440, 900, 120, 88, (39, 117, 99)), (1580, 936, 84, 76, (183, 32, 44))]
    for bx, by, bw, bh, color in boxes:
        draw.rectangle((bx, by, bx + bw, by + bh), fill=color + (255,))
        draw.rectangle((bx + bw * 0.42, by, bx + bw * 0.58, by + bh),
                       fill=(244, 206, 132, 255))
        draw.rectangle((bx, by + bh * 0.38, bx + bw, by + bh * 0.50),
                       fill=(244, 206, 132, 255))
    image = blend(image, layer)
    finalize(image, "bg_christmas.jpg", quality=91)


def make_newyear():
    rng = random.Random(20260101)
    image = vertical_gradient(W, H, [
        (0.0, (57, 8, 14)),
        (0.45, (122, 14, 22)),
        (0.78, (156, 28, 30)),
        (1.0, (86, 9, 17)),
    ])
    image = radial_glow(image, 980, 420, 700, (255, 146, 80), 0.20, 2.2)
    image = blend(image, bokeh_layer(W, H, rng, 90, [(255, 198, 105), (255, 116, 80),
                                                     (255, 232, 185)], 10, 70, (12, 52), 0.95))
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    for _ in range(46):
        cx = rng.uniform(80, W - 80)
        cy = rng.uniform(80, H * 0.62)
        r = rng.uniform(14, 55)
        draw.ellipse((cx - r, cy - r, cx + r, cy + r), outline=(255, 199, 118, 36),
                     width=rng.randint(2, 5))
    for _ in range(8):
        cx = rng.uniform(150, W - 150)
        cy = rng.uniform(120, H * 0.56)
        radius = rng.uniform(110, 250)
        color = rng.choice([(255, 205, 120), (255, 142, 102), (255, 232, 184)])
        layer2 = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        ldraw = ImageDraw.Draw(layer2)
        count = 40
        for i in range(count):
            angle = math.pi * 2 * i / count + rng.uniform(-0.025, 0.025)
            inner = radius * rng.uniform(0.12, 0.30)
            outer = radius * rng.uniform(0.75, 1.0)
            x0 = cx + math.cos(angle) * inner
            y0 = cy + math.sin(angle) * inner
            x1 = cx + math.cos(angle) * outer
            y1 = cy + math.sin(angle) * outer
            ldraw.line((x0, y0, x1, y1), fill=color + (190,), width=3)
            dot = max(2.0, radius * 0.022)
            ldraw.ellipse((x1 - dot, y1 - dot, x1 + dot, y1 + dot),
                          fill=(255, 244, 210, 220))
        glow = layer2.filter(ImageFilter.GaussianBlur(8))
        image = blend(blend(image, glow), layer2)
    image = blend(image, layer)
    image = draw_lantern(image, 150, 150, 65, 88)
    image = draw_lantern(image, 370, 86, 48, 66)
    image = draw_lantern(image, 1780, 140, 62, 86)
    image = draw_lantern(image, 1600, 78, 42, 58)
    # 金色祥云线条
    cloud = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    cdraw = ImageDraw.Draw(cloud)
    for cx, cy, scale in [(300, 740, 1.0), (1480, 680, 0.85), (820, 880, 0.65)]:
        for dx, dy, r in [(-70, 0, 46), (0, -18, 62), (78, 2, 50), (140, 10, 32)]:
            cdraw.arc((cx + dx * scale - r * scale, cy + dy * scale - r * scale,
                       cx + dx * scale + r * scale, cy + dy * scale + r * scale),
                      190, 350, fill=(255, 205, 120, 85), width=max(3, int(5 * scale)))
    image = blend(image, cloud)
    # 底部金色飘带
    ribbon = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    rdraw = ImageDraw.Draw(ribbon)
    for y0, color, width in [(960, (255, 206, 124, 80), 5), (1010, (255, 226, 168, 50), 3)]:
        pts = []
        for x in range(0, W + 20, 20):
            pts.append((x, y0 + 22 * math.sin(x / 280.0) + 10 * math.sin(x / 97.0)))
        rdraw.line(pts, fill=color, width=width)
    image = blend(image, ribbon)
    finalize(image, "bg_newyear.jpg", quality=91)


def make_birthday():
    rng = random.Random(20260520)
    image = vertical_gradient(W, H, [
        (0.0, (31, 13, 54)),
        (0.42, (78, 32, 95)),
        (0.72, (155, 60, 112)),
        (1.0, (74, 27, 72)),
    ])
    image = radial_glow(image, 1280, 320, 650, (255, 116, 164), 0.22, 2.2)
    image = radial_glow(image, 380, 500, 480, (255, 194, 110), 0.18, 2.0)
    image = blend(image, bokeh_layer(W, H, rng, 85, [(255, 205, 130), (255, 149, 188),
                                                     (196, 162, 255), (137, 222, 206)],
                                     11, 88, (16, 58), 0.95))
    image = blend(image, make_star_layer(W, H, rng, 140, max_y=0.6, max_radius=1.8))
    # 彩带
    ribbon = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    rdraw = ImageDraw.Draw(ribbon)
    for _ in range(34):
        x = rng.uniform(0, W)
        y = rng.uniform(0, H)
        length = rng.uniform(40, 150)
        angle = rng.uniform(-0.9, 0.9)
        x2 = x + math.cos(angle) * length
        y2 = y + math.sin(angle) * length
        color = rng.choice([(255, 211, 130), (255, 137, 174), (155, 225, 209),
                            (156, 193, 255), (221, 180, 255)])
        rdraw.line((x, y, x2, y2), fill=color + (110,), width=rng.randint(3, 8))
    image = blend(image, ribbon)
    # 气球簇
    balloons = [
        (250, 760, 78, 98, (255, 122, 154)),
        (380, 690, 64, 82, (255, 200, 87)),
        (130, 620, 58, 74, (123, 220, 181)),
        (1700, 700, 82, 104, (138, 180, 248)),
        (1560, 610, 62, 80, (197, 138, 249)),
        (1830, 580, 56, 70, (255, 159, 104)),
        (1080, 870, 68, 86, (255, 122, 154)),
        (940, 900, 50, 64, (255, 200, 87)),
    ]
    for x, y, rx, ry, color in balloons:
        image = draw_balloon(image, x, y, rx, ry, color)
    # 底部桌面剪影与蜡烛
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    draw.rectangle((0, 1000, W, H), fill=(35, 19, 45, 235))
    for cx, colors in [(760, [(255, 167, 200), (255, 223, 152)]), (1010, [(157, 222, 255), (255, 223, 152)]),
                       (1260, [(197, 168, 255), (255, 223, 152)])]:
        draw.rectangle((cx - 26, 880, cx + 26, 1000), fill=(244, 225, 199, 255))
        draw.rectangle((cx - 26, 900, cx + 26, 930), fill=colors[0] + (255,))
        draw.rectangle((cx - 26, 960, cx + 26, 990), fill=colors[0] + (255,))
        draw.ellipse((cx - 8, 842, cx + 8, 880), fill=(255, 224, 150, 255))
    for _ in range(50):
        x = rng.uniform(0, W)
        y = rng.uniform(880, 1050)
        r = rng.uniform(4, 13)
        color = rng.choice([(255, 205, 130), (255, 137, 174), (155, 225, 209), (156, 193, 255)])
        draw.ellipse((x - r, y - r, x + r, y + r), fill=color + (110,))
    image = glow_layer(image, layer, radius=4, opacity=0.4)
    finalize(image, "bg_birthday.jpg", quality=90)


def make_winter():
    rng = random.Random(20261201)
    image = vertical_gradient(W, H, [
        (0.0, (5, 15, 30)),
        (0.4, (13, 38, 62)),
        (0.72, (42, 86, 117)),
        (1.0, (99, 133, 155)),
    ])
    image = radial_glow(image, 1480, 230, 440, (197, 226, 255), 0.28, 2.2)
    image = blend(image, make_star_layer(W, H, rng, 240, max_y=0.66, max_radius=2.2))
    # 极光
    aurora = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    adraw = ImageDraw.Draw(aurora)
    for layer_index, color in enumerate([(72, 232, 183), (123, 132, 255), (255, 143, 196)]):
        for band in range(2):
            pts = []
            for x in range(0, W + 20, 20):
                y = 240 + layer_index * 95 + 70 * math.sin(x / 260.0 + layer_index)
                y += band * 28
                pts.append((x, y))
            pts += [(W, pts[-1][1] + 90), (0, pts[0][1] + 90)]
            adraw.polygon(pts, fill=color + (22,))
    image = blend(image, aurora.filter(ImageFilter.GaussianBlur(42)))
    # 雪山
    mountains = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    draw = ImageDraw.Draw(mountains)
    ridges = [
        ([(0, 840), (180, 700), (300, 760), (520, 610), (700, 760), (900, 650),
          (1120, 790), (1320, 620), (1540, 760), (1740, 650), (1920, 750), (1920, 1080), (0, 1080)],
         (32, 63, 93, 255)),
        ([(0, 940), (240, 800), (430, 880), (640, 760), (840, 880), (1080, 790),
          (1300, 880), (1520, 790), (1720, 870), (1920, 810), (1920, 1080), (0, 1080)],
         (26, 51, 78, 255)),
    ]
    for pts, color in ridges:
        draw.polygon(pts, fill=color)
    image = blend(image, mountains)
    # 山脊积雪
    snow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    sdraw = ImageDraw.Draw(snow)
    for pts, _ in ridges:
        for i in range(1, len(pts) - 2, 2):
            x, y = pts[i]
            sdraw.polygon([(x - 70, y + 35), (x, y), (x + 80, y + 38), (x + 20, y + 26),
                           (x - 20, y + 32)], fill=(183, 211, 232, 150))
    image = blend(image, snow)
    image = draw_snow_hills(image, [
        (955, 30, (172, 202, 224), 255, 1.0, 1.2),
        (1010, 22, (228, 241, 251), 255, 1.5, 3.5),
    ])
    image = blend(image, make_snow_layer(W, H, rng, 160, max_radius=3.8))
    # 冰湖反光
    image = radial_glow(image, 960, 1040, 700, (190, 224, 246), 0.16, 2.5)
    finalize(image, "bg_winter.jpg", quality=91)


def make_festival():
    rng = random.Random(20261001)
    image = vertical_gradient(W, H, [
        (0.0, (5, 21, 24)),
        (0.45, (9, 49, 50)),
        (0.75, (20, 84, 74)),
        (1.0, (7, 33, 36)),
    ])
    image = radial_glow(image, 420, 350, 600, (255, 191, 93), 0.24, 2.2)
    image = radial_glow(image, 1540, 620, 500, (86, 213, 181), 0.18, 2.2)
    image = blend(image, bokeh_layer(W, H, rng, 100, [(255, 205, 120), (255, 236, 189),
                                                     (99, 222, 187), (255, 148, 103)],
                                     9, 76, (14, 65), 0.95))
    # 金色丝带 / 弧形线条
    ribbon = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    draw = ImageDraw.Draw(ribbon)
    for i, (color, width) in enumerate([((255, 204, 115, 85), 7), ((255, 236, 185, 50), 4),
                                       ((103, 225, 190, 45), 5)]):
        pts = []
        for x in range(-20, W + 30, 18):
            y = 560 + i * 90 + 110 * math.sin(x / 340.0 + i * 0.8) + 36 * math.sin(x / 120.0 + i)
            pts.append((x, y))
        draw.line(pts, fill=color, width=width)
    image = blend(image, ribbon.filter(ImageFilter.GaussianBlur(1)))
    # 悬挂的金色圆环
    rings = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    rdraw = ImageDraw.Draw(rings)
    for cx, cy, r in [(270, 180, 72), (500, 120, 42), (1650, 260, 88), (1430, 130, 50)]:
        rdraw.line((cx, 0, cx, cy - r), fill=(255, 214, 140, 120), width=3)
        rdraw.ellipse((cx - r, cy - r, cx + r, cy + r), outline=(255, 207, 124, 215),
                      width=max(4, int(r * 0.11)))
    image = glow_layer(image, rings, radius=10, opacity=0.5)
    # 底部礼盒剪影
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    boxes = [(140, 920, 110, 100, (186, 53, 62)), (270, 965, 80, 70, (226, 168, 84)),
             (1560, 940, 105, 95, (30, 126, 110)), (1690, 975, 72, 65, (186, 53, 62))]
    for bx, by, bw, bh, color in boxes:
        draw.rectangle((bx, by, bx + bw, by + bh), fill=color + (255,))
        draw.rectangle((bx + bw * 0.42, by, bx + bw * 0.58, by + bh),
                       fill=(244, 206, 132, 255))
        draw.rectangle((bx, by + bh * 0.38, bx + bw, by + bh * 0.50),
                       fill=(244, 206, 132, 255))
    image = blend(image, layer)
    image = blend(image, make_star_layer(W, H, rng, 110, max_y=0.8, max_radius=2.2))
    finalize(image, "bg_festival.jpg", quality=90)


def make_christmas_gift_scene():
    """当前唯一启用的主题场景：圣诞夜、彩灯圣诞树与雪地，不画礼物盒，
    礼物盒完全由首页根据本地祝福数量动态绘制。
    """
    rng = random.Random(20261225)
    image = vertical_gradient(W, H, [
        (0.0, (7, 16, 32)),
        (0.35, (11, 32, 52)),
        (0.68, (30, 56, 68)),
        (0.86, (74, 41, 43)),
        (1.0, (41, 20, 26)),
    ])
    image = radial_glow(image, 1430, 560, 760, (255, 177, 86), 0.26, 2.2)
    image = radial_glow(image, 210, 930, 620, (88, 132, 154), 0.18, 2.2)
    image = blend(image, bokeh_layer(
        W, H, rng, 52,
        [(255, 187, 92), (255, 123, 85), (255, 229, 172)],
        8, 62, (8, 38), 0.92))
    image = blend(image, make_star_layer(W, H, rng, 260, max_y=0.75, max_radius=2.2))

    # 远处的深色松林轮廓，不抢礼物盒的视觉
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    for x, base, height, width in [
        (90, 880, 250, 160), (250, 830, 180, 125), (1080, 860, 150, 100),
        (1730, 900, 300, 190), (1880, 860, 220, 150),
    ]:
        draw.polygon([
            (x, base - height),
            (x - width * 0.45, base - height * 0.42),
            (x - width * 0.25, base - height * 0.48),
            (x - width * 0.60, base),
            (x + width * 0.60, base),
            (x + width * 0.25, base - height * 0.48),
            (x + width * 0.45, base - height * 0.42),
        ], fill=(15, 35, 37, 230))
    image = blend(image, layer.filter(ImageFilter.GaussianBlur(0.6)))

    image = draw_snow_hills(image, [
        (900, 36, (24, 50, 70), 255, 1.1, 1.2),
        (960, 30, (57, 87, 111), 255, 0.9, 2.5),
        (1010, 18, (153, 180, 199), 255, 1.5, 4.2),
    ])

    # 大圣诞树和左侧的小树
    image = draw_layered_tree(image, 1430, 930, 760, 540, rng)
    image = draw_layered_tree(image, 310, 945, 330, 230, rng, dim=True)

    image = draw_snow_hills(image, [
        (1030, 16, (193, 215, 231), 255, 1.0, 0.8),
    ])
    image = blend(image, make_snow_layer(W, H, rng, 120, max_radius=3.2))
    finalize(image, "bg_christmas.jpg", quality=90)


def rounded_mask(size, radius):
    mask = Image.new("L", (size, size), 0)
    md = ImageDraw.Draw(mask)
    md.rounded_rectangle((0, 0, size - 1, size - 1), radius=radius, fill=255)
    return mask


def draw_gift_icon(draw, cx, cy, scale):
    # 礼物盒主体
    bw, bh = 230 * scale, 160 * scale
    bx, by = cx - bw / 2, cy - bh / 2 + 36 * scale
    draw.rounded_rectangle((bx, by, bx + bw, by + bh), radius=22 * scale,
                           fill=(255, 243, 220, 255))
    draw.rounded_rectangle((bx - 20 * scale, by - 48 * scale, bx + bw + 20 * scale, by + 8 * scale),
                           radius=16 * scale, fill=(255, 231, 191, 255))
    draw.rectangle((bx + bw * 0.42, by - 48 * scale, bx + bw * 0.58, by + bh),
                   fill=(238, 173, 80, 255))
    draw.rectangle((bx, by + bh * 0.41, bx + bw, by + bh * 0.53),
                   fill=(238, 173, 80, 255))
    # 蝴蝶结
    draw.ellipse((cx - 150 * scale, by - 135 * scale, cx - 20 * scale, by - 28 * scale),
                 fill=(255, 198, 92, 255))
    draw.ellipse((cx + 20 * scale, by - 135 * scale, cx + 150 * scale, by - 28 * scale),
                 fill=(255, 198, 92, 255))
    draw.ellipse((cx - 100 * scale, by - 105 * scale, cx - 48 * scale, by - 55 * scale),
                 fill=(255, 226, 164, 255))
    draw.ellipse((cx + 48 * scale, by - 105 * scale, cx + 100 * scale, by - 55 * scale),
                 fill=(255, 226, 164, 255))
    draw.ellipse((cx - 28 * scale, by - 86 * scale, cx + 28 * scale, by - 34 * scale),
                 fill=(255, 213, 130, 255))


def make_icon():
    size = 512
    bg = vertical_gradient(size, size, [
        (0.0, (255, 190, 104)),
        (0.42, (211, 70, 84)),
        (1.0, (74, 22, 47)),
    ])
    bg = radial_glow(bg, 130, 110, 280, (255, 235, 193), 0.20, 2.2)
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    draw_gift_icon(draw, 256, 280, 1.0)
    for x, y, r in [(100, 120, 8), (430, 100, 6), (410, 380, 8), (80, 390, 5)]:
        draw.ellipse((x - r, y - r, x + r, y + r), fill=(255, 246, 214, 220))
    icon = blend(bg, layer)
    icon = vignette(icon, 0.25, 2.0)
    icon.putalpha(rounded_mask(size, 116))
    target_sizes = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
    for density, px in target_sizes.items():
        folder = os.path.join(RES, "mipmap-" + density)
        ensure_dir(folder)
        out = icon.resize((px, px), Image.LANCZOS)
        path = os.path.join(folder, "ic_launcher.png")
        out.save(path, "PNG", optimize=True)
        print("wrote", path)


def make_banner():
    width, height = 320, 180
    image = vertical_gradient(width, height, [
        (0.0, (25, 13, 43)),
        (0.55, (61, 22, 54)),
        (1.0, (26, 17, 38)),
    ])
    image = radial_glow(image, 85, 80, 150, (255, 177, 83), 0.30, 2.0)
    image = radial_glow(image, 260, 30, 130, (151, 83, 160), 0.22, 2.0)
    rng = random.Random(2026)
    base = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    image = blend(image, make_star_layer(width, height, rng, 26, max_y=1.0, max_radius=1.6,
                                         alpha_range=(80, 200)))
    layer = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    draw_gift_icon(draw, 82, 96, 0.42)
    image = blend(image, layer)
    layer = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    title_font = font(38, bold=True)
    sub_font = font(15, bold=False)
    draw.text((160, 44), "礼物驿站", font=title_font, fill=(255, 250, 240, 255))
    draw.text((162, 96), "把祝福送上大屏幕", font=sub_font, fill=(255, 210, 122, 235))
    draw.line((162, 122, 292, 122), fill=(255, 210, 122, 120), width=1)
    image = blend(image, layer)
    image = vignette(image, 0.35, 2.0)
    folder = os.path.join(RES, "drawable-xhdpi")
    ensure_dir(folder)
    path = os.path.join(folder, "tv_banner.png")
    image.save(path, "PNG", optimize=True)
    print("wrote", path)


def main():
    ensure_dir(os.path.join(RES, "drawable-nodpi"))
    # 目前只启用圣诞主题；其他主题背景函数保留，后续注册新主题时再按需调用。
    make_christmas_gift_scene()
    make_icon()
    make_banner()


if __name__ == "__main__":
    main()
