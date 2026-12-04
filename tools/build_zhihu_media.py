#!/usr/bin/env python3
"""
Builds 4 magazine-grade editorial images tailored for Zhihu articles
from the full-DPI 1440x2872 Pixel 4 XL screenshots in docs/screenshots/.
"""

import os
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SHOT_DIR = os.path.join(ROOT, "docs", "screenshots")
OUT_DIR = os.path.join(ROOT, "docs", "zhihu", "images")

FONT_BOLD = r"C:\Windows\Fonts\msyhbd.ttc"
FONT_REG = r"C:\Windows\Fonts\msyh.ttc"
FONT_SERIF = r"C:\Windows\Fonts\georgia.ttf"


def font(path: str, size: int) -> ImageFont.FreeTypeFont:
    return ImageFont.truetype(path, size)


def make_gradient_bg(w: int, h: int, top_rgb: tuple, bot_rgb: tuple) -> Image.Image:
    base = Image.new("RGB", (w, h))
    px = base.load()
    for y in range(h):
        t = y / max(1, h - 1)
        r = int(top_rgb[0] * (1 - t) + bot_rgb[0] * t)
        g = int(top_rgb[1] * (1 - t) + bot_rgb[1] * t)
        b = int(top_rgb[2] * (1 - t) + bot_rgb[2] * t)
        for x in range(w):
            px[x, y] = (r, g, b)
    return base


def round_corners(img: Image.Image, radius: int) -> Image.Image:
    rgba = img.convert("RGBA")
    mask = Image.new("L", rgba.size, 0)
    d = ImageDraw.Draw(mask)
    d.rounded_rectangle([0, 0, rgba.width - 1, rgba.height - 1], radius=radius, fill=255)
    rgba.putalpha(mask)
    return rgba


def paste_card_with_shadow(
    canvas: Image.Image,
    card_img: Image.Image,
    x: int,
    y: int,
    radius: int = 28,
    bezel_px: int = 0,
    bezel_color: tuple = (26, 30, 36),
    shadow_alpha: int = 58,
    shadow_blur: int = 26,
    shadow_dy: int = 16,
) -> None:
    if bezel_px > 0:
        bw = card_img.width + bezel_px * 2
        bh = card_img.height + bezel_px * 2
        framed = Image.new("RGBA", (bw, bh), (0, 0, 0, 0))
        fd = ImageDraw.Draw(framed)
        fd.rounded_rectangle([0, 0, bw - 1, bh - 1], radius=radius + bezel_px, fill=(*bezel_color, 255))
        inner = round_corners(card_img, radius)
        framed.alpha_composite(inner, (bezel_px, bezel_px))
        card = framed
        card_r = radius + bezel_px
    else:
        card = round_corners(card_img, radius)
        card_r = radius

    pad = shadow_blur * 2 + 20
    sh = Image.new("RGBA", (card.width + pad * 2, card.height + pad * 2), (0, 0, 0, 0))
    sd = ImageDraw.Draw(sh)
    sd.rounded_rectangle(
        [pad, pad + shadow_dy, pad + card.width, pad + card.height + shadow_dy],
        radius=card_r,
        fill=(18, 24, 38, shadow_alpha),
    )
    sh = sh.filter(ImageFilter.GaussianBlur(shadow_blur))

    tmp = canvas.convert("RGBA")
    tmp.alpha_composite(sh, (x - pad, y - pad))
    tmp.alpha_composite(card, (x, y))
    canvas.paste(tmp.convert("RGB"))


def draw_centered_text(draw: ImageDraw.ImageDraw, cx: int, y: int, text: str, fnt, fill):
    bbox = draw.textbbox((0, 0), text, font=fnt)
    tw = bbox[2] - bbox[0]
    draw.text((cx - tw // 2, y), text, font=fnt, fill=fill)


def load_deck(filename: str, y0: int = 1588, y1: int = 2872) -> Image.Image:
    im = Image.open(os.path.join(SHOT_DIR, filename)).convert("RGB")
    return im.crop((0, y0, im.width, y1))


def build_cover_16x9():
    w, h = 1920, 1080
    bg = make_gradient_bg(w, h, (244, 246, 250), (221, 227, 237))
    draw = ImageDraw.Draw(bg)

    # Subtle top title block
    draw_centered_text(draw, w // 2, 54, "TypewriterIME · 打字机输入法", font(FONT_BOLD, 56), (24, 29, 38))
    draw_centered_text(
        draw,
        w // 2,
        134,
        "微距级 PBR 金属亚克力材质  ·  19 轴机械连杆真实联动  ·  零网络权限 MIT 开源",
        font(FONT_REG, 27),
        (82, 92, 108),
    )

    # 3 keyboard decks: Left = Remington Noir (Ghost), Right = Leica Night, Center Hero = Olivetti Day
    left_deck = load_deck("02_remington_noir_ghost.png", 1592, 2872).resize((580, 515), Image.LANCZOS)
    right_deck = load_deck("04_leica_night.png", 1592, 2872).resize((580, 515), Image.LANCZOS)
    hero_deck = load_deck("01_olivetti_day_en.png", 1592, 2872).resize((730, 648), Image.LANCZOS)

    paste_card_with_shadow(bg, left_deck, 68, 322, radius=26, bezel_px=10, bezel_color=(32, 36, 44), shadow_alpha=62, shadow_blur=26)
    paste_card_with_shadow(bg, right_deck, w - 68 - 600, 322, radius=26, bezel_px=10, bezel_color=(24, 27, 33), shadow_alpha=72, shadow_blur=26)
    paste_card_with_shadow(bg, hero_deck, (w - 754) // 2, 240, radius=32, bezel_px=12, bezel_color=(22, 25, 31), shadow_alpha=95, shadow_blur=36, shadow_dy=22)

    # Subtle bottom theme tags
    draw = ImageDraw.Draw(bg)
    draw_centered_text(draw, 368, 886, "雷明顿黑键 · 幽灵草书波形", font(FONT_REG, 23), (72, 80, 94))
    draw_centered_text(draw, w // 2, 944, "奥利维蒂银白 · 博朗红退格（Olivetti Day）", font(FONT_BOLD, 26), (28, 34, 44))
    draw_centered_text(draw, w - 368, 886, "徕卡暗夜黑金 · 香槟金拉杆", font(FONT_REG, 23), (72, 80, 94))

    out = os.path.join(OUT_DIR, "00_zhihu_cover_16x9.jpg")
    bg.save(out, quality=92, subsampling=0)
    print("Saved:", out, bg.size)


def build_macro_hardware_detail():
    w, h = 1600, 980
    bg = make_gradient_bg(w, h, (246, 248, 252), (229, 234, 242))
    draw = ImageDraw.Draw(bg)

    draw.text((54, 34), "实物级 PBR 质感与 19 轴机械连杆细节特写", font=font(FONT_BOLD, 34), fill=(24, 30, 40))
    draw.text(
        (54, 82),
        "左：完整 10 列 × 19 轴对齐键盘实拍    右：高倍局部放大（观察滚边金属、红色退格、按下 N 键连杆下坠与底部弹簧卡扣）",
        font=font(FONT_REG, 20),
        fill=(88, 98, 114),
    )

    full_img = Image.open(os.path.join(SHOT_DIR, "01_olivetti_day_en.png")).convert("RGB")
    deck = full_img.crop((0, 1592, 1440, 2872)).resize((896, 796), Image.LANCZOS)
    paste_card_with_shadow(bg, deck, 52, 134, radius=24, bezel_px=8, bezel_color=(28, 32, 39), shadow_alpha=68, shadow_blur=24)

    macro1 = full_img.crop((845, 2095, 1438, 2478)).resize((556, 359), Image.LANCZOS)
    macro2 = full_img.crop((330, 2365, 1110, 2760)).resize((556, 282), Image.LANCZOS)

    rx = 986
    paste_card_with_shadow(bg, macro1, rx, 136, radius=18, bezel_px=4, bezel_color=(200, 208, 220), shadow_alpha=54, shadow_blur=18, shadow_dy=10)
    paste_card_with_shadow(bg, macro2, rx, 578, radius=18, bezel_px=4, bezel_color=(200, 208, 220), shadow_alpha=54, shadow_blur=18, shadow_dy=10)

    draw = ImageDraw.Draw(bg)
    # Crisp subtle accent border around macro cards + clear captions
    draw.text((rx + 4, 512), "特写 1 · 11.5% 纤细滚边金属 + 博朗红退格 + 按下 N 键景深下沉", font=font(FONT_BOLD, 18), fill=(36, 44, 56))
    draw.text((rx + 4, 538), "所有圆键与胶囊键严格同高，消除厚重暗沟，红键视觉干净克制", font=font(FONT_REG, 16), fill=(92, 102, 118))

    draw.text((rx + 4, 878), "特写 2 · 空格底部冲压钢平衡卡扣 + 微螺旋回位弹簧", font=font(FONT_BOLD, 18), fill=(36, 44, 56))
    draw.text((rx + 4, 904), "按下空格双卡扣向下压缩，按住左右滑动时光标与卡扣同步平移", font=font(FONT_REG, 16), fill=(92, 102, 118))

    out = os.path.join(OUT_DIR, "01_macro_hardware_detail.jpg")
    bg.save(out, quality=92, subsampling=0)
    print("Saved:", out, bg.size)


def build_three_themes_triptych():
    w, h = 1860, 920
    bg = make_gradient_bg(w, h, (245, 247, 251), (226, 232, 241))
    draw = ImageDraw.Draw(bg)

    draw_centered_text(draw, w // 2, 34, "三套经典复古工业配色 · 一键切换", font(FONT_BOLD, 38), (24, 30, 40))
    draw_centered_text(
        draw,
        w // 2,
        88,
        "相同 PBR 实拍贴图与 19 轴物理引擎，分别呈现白陶瓷、炭黑钢与暗夜黑金三种截然不同的质感氛围",
        font(FONT_REG, 22),
        (86, 96, 112),
    )

    items = [
        ("01_olivetti_day_en.png", "奥利维蒂银白 · Olivetti Day", "乳白丝缎亚克力 × 抛光不锈钢 × 博朗红退格"),
        ("02_remington_noir_ghost.png", "雷明顿黑键 · Remington Noir", "炭黑哑光圆键 × 顶部幽灵草书墨水波形"),
        ("04_leica_night.png", "徕卡暗夜黑金 · Leica Night", "深空黑铝机身 × 拉丝香槟金连杆 × 琥珀红退格"),
    ]

    card_w = 548
    crop_y0 = 1365
    card_h = int(card_w * (2872 - crop_y0) / 1440)  # 573
    gap = 42
    bezel = 9
    total_w = 3 * (card_w + bezel * 2) + 2 * gap
    start_x = (w - total_w) // 2
    top_y = 152

    for idx, (fname, title, sub) in enumerate(items):
        deck = load_deck(fname, crop_y0, 2872).resize((card_w, card_h), Image.LANCZOS)
        x = start_x + idx * (card_w + bezel * 2 + gap)
        bezel_c = (20, 23, 29) if idx == 2 else (30, 35, 43)
        paste_card_with_shadow(bg, deck, x, top_y, radius=24, bezel_px=bezel, bezel_color=bezel_c, shadow_alpha=68, shadow_blur=24, shadow_dy=16)

        draw = ImageDraw.Draw(bg)
        cx = x + (card_w + bezel * 2) // 2
        draw_centered_text(draw, cx, top_y + card_h + bezel * 2 + 28, title, font(FONT_BOLD, 24), (26, 32, 42))
        draw_centered_text(draw, cx, top_y + card_h + bezel * 2 + 64, sub, font(FONT_REG, 18), (88, 98, 114))

    out = os.path.join(OUT_DIR, "02_three_themes_triptych.jpg")
    bg.save(out, quality=92, subsampling=0)
    print("Saved:", out, bg.size)


def build_chinese_pinyin_and_t9():
    w, h = 1600, 1080
    bg = make_gradient_bg(w, h, (245, 247, 251), (228, 233, 242))
    draw = ImageDraw.Draw(bg)

    draw_centered_text(draw, w // 2, 36, "符合现代国人输入习惯的纯离线中文引擎", font(FONT_BOLD, 36), (24, 30, 40))
    draw_centered_text(
        draw,
        w // 2,
        88,
        "内置 MIT 开源词库（9,500 单字 + 52,000 词组 + 9,899 英文词），支持全拼整句、简拼、小鹤/自然码/微软双拼与复古九宫格",
        font(FONT_REG, 20),
        (86, 96, 112),
    )

    crop_y0 = 1380
    card_w = 684
    card_h = int(card_w * (2872 - crop_y0) / 1440)  # 708
    bezel = 10
    gap = 64
    total_w = 2 * (card_w + bezel * 2) + gap
    start_x = (w - total_w) // 2
    top_y = 152

    pairs = [
        ("03_chinese_pinyin.png", "26 键全拼整句 + 超级简拼 + 3 套双拼", "视觉圆键防误触矩形热区 · 正在输入 ni'hao'shi'jie → 你好世界"),
        ("05_retro_t9.png", "复古博朗收银机风 9 宫格（T9）", "宽体圆角亚克力键帽 · 左侧音节快筛（64426 → 你好）"),
    ]

    for idx, (fname, title, sub) in enumerate(pairs):
        deck = load_deck(fname, crop_y0, 2872).resize((card_w, card_h), Image.LANCZOS)
        x = start_x + idx * (card_w + bezel * 2 + gap)
        paste_card_with_shadow(bg, deck, x, top_y, radius=26, bezel_px=bezel, bezel_color=(28, 33, 41), shadow_alpha=68, shadow_blur=24, shadow_dy=16)

        draw = ImageDraw.Draw(bg)
        cx = x + (card_w + bezel * 2) // 2
        draw_centered_text(draw, cx, top_y + card_h + bezel * 2 + 26, title, font(FONT_BOLD, 24), (26, 32, 42))
        draw_centered_text(draw, cx, top_y + card_h + bezel * 2 + 62, sub, font(FONT_REG, 18), (88, 98, 114))

    out = os.path.join(OUT_DIR, "03_chinese_pinyin_and_t9.jpg")
    bg.save(out, quality=92, subsampling=0)
    print("Saved:", out, bg.size)


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    build_cover_16x9()
    build_macro_hardware_detail()
    build_three_themes_triptych()
    build_chinese_pinyin_and_t9()


if __name__ == "__main__":
    main()
