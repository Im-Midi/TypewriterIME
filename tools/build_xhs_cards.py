#!/usr/bin/env python3
"""
Builds 6 vertical 3:4 (1242x1656) Xiaohongshu (RED) swipe cards for TypewriterIME v1.3.0
from full-DPI 1440x2872 Pixel 4 XL screenshots in docs/screenshots/.
Uses pure Chinese/Latin typography + custom drawn vector pills (zero emoji tofu glyphs).
"""

import os
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SHOT_DIR = os.path.join(ROOT, "docs", "screenshots")
OUT_DIR = os.path.join(ROOT, "docs", "xiaohongshu", "cards")

W, H = 1242, 1656

FONT_BOLD = r"C:\Windows\Fonts\msyhbd.ttc"
FONT_REG = r"C:\Windows\Fonts\msyh.ttc"
FONT_SERIF = r"C:\Windows\Fonts\georgia.ttf"


def fnt(path: str, size: int) -> ImageFont.FreeTypeFont:
    return ImageFont.truetype(path, size)


def make_gradient(w: int, h: int, top_rgb: tuple, bot_rgb: tuple) -> Image.Image:
    # Fast 1px strip stretched horizontally
    strip = Image.new("RGB", (1, h))
    px = strip.load()
    for y in range(h):
        t = y / max(1, h - 1)
        px[0, y] = (
            int(top_rgb[0] * (1 - t) + bot_rgb[0] * t),
            int(top_rgb[1] * (1 - t) + bot_rgb[1] * t),
            int(top_rgb[2] * (1 - t) + bot_rgb[2] * t),
        )
    return strip.resize((w, h), Image.NEAREST)


def round_img(img: Image.Image, radius: int) -> Image.Image:
    rgba = img.convert("RGBA")
    mask = Image.new("L", rgba.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, rgba.width - 1, rgba.height - 1], radius=radius, fill=255)
    rgba.putalpha(mask)
    return rgba


def paste_card(
    canvas: Image.Image,
    img: Image.Image,
    x: int,
    y: int,
    radius: int = 30,
    bezel_px: int = 0,
    bezel_color: tuple = (26, 30, 38),
    shadow_alpha: int = 64,
    shadow_blur: int = 28,
    shadow_dy: int = 18,
) -> None:
    if bezel_px > 0:
        bw = img.width + bezel_px * 2
        bh = img.height + bezel_px * 2
        framed = Image.new("RGBA", (bw, bh), (0, 0, 0, 0))
        ImageDraw.Draw(framed).rounded_rectangle(
            [0, 0, bw - 1, bh - 1], radius=radius + bezel_px, fill=(*bezel_color, 255)
        )
        framed.alpha_composite(round_img(img, radius), (bezel_px, bezel_px))
        card = framed
        card_r = radius + bezel_px
    else:
        card = round_img(img, radius)
        card_r = radius

    pad = shadow_blur * 2 + 24
    sh = Image.new("RGBA", (card.width + pad * 2, card.height + pad * 2), (0, 0, 0, 0))
    ImageDraw.Draw(sh).rounded_rectangle(
        [pad, pad + shadow_dy, pad + card.width, pad + card.height + shadow_dy],
        radius=card_r,
        fill=(16, 22, 36, shadow_alpha),
    )
    sh = sh.filter(ImageFilter.GaussianBlur(shadow_blur))

    tmp = canvas.convert("RGBA")
    tmp.alpha_composite(sh, (x - pad, y - pad))
    tmp.alpha_composite(card, (x, y))
    canvas.paste(tmp.convert("RGB"))


def draw_centered(draw: ImageDraw.ImageDraw, cx: int, y: int, text: str, font_obj, fill):
    bb = draw.textbbox((0, 0), text, font=font_obj)
    tw = bb[2] - bb[0]
    draw.text((cx - tw // 2, y), text, font=font_obj, fill=fill)
    return tw, bb[3] - bb[1]


def draw_pill(
    draw: ImageDraw.ImageDraw,
    cx: int,
    y: int,
    text: str,
    font_obj,
    bg_fill,
    text_fill,
    pad_x: int = 26,
    pad_y: int = 10,
    border_fill=None,
) -> tuple:
    bb = draw.textbbox((0, 0), text, font=font_obj)
    tw = bb[2] - bb[0]
    th = bb[3] - bb[1]
    pw = tw + pad_x * 2
    ph = th + pad_y * 2 + 4
    x0 = cx - pw // 2
    y0 = y
    draw.rounded_rectangle(
        [x0, y0, x0 + pw, y0 + ph],
        radius=ph // 2,
        fill=bg_fill,
        outline=border_fill,
        width=2 if border_fill else 0,
    )
    draw.text((x0 + pad_x, y0 + pad_y - bb[1] // 2 + 2), text, font=font_obj, fill=text_fill)
    return pw, ph


def draw_page_footer(draw: ImageDraw.ImageDraw, page_num: int, total: int = 6, dark: bool = False):
    col_muted = (150, 160, 178) if dark else (126, 136, 152)
    col_dot_on = (224, 194, 134) if dark else (30, 36, 46)
    col_dot_off = (64, 72, 86) if dark else (196, 204, 216)

    draw.text((76, H - 72), "TypewriterIME  ·  v1.3.0  MIT Open Source", font=fnt(FONT_REG, 22), fill=col_muted)
    # Page indicator dots on bottom right
    start_x = W - 76 - total * 24
    cy = H - 58
    for i in range(total):
        x = start_x + i * 24
        if i + 1 == page_num:
            draw.rounded_rectangle([x - 4, cy - 5, x + 16, cy + 5], radius=5, fill=col_dot_on)
        else:
            r = 5
            cx_d = x + (10 if i + 1 > page_num else 2)
            draw.ellipse([cx_d - r, cy - r, cx_d + r, cy + r], fill=col_dot_off)


def load_shot(name: str, y0: int, y1: int) -> Image.Image:
    im = Image.open(os.path.join(SHOT_DIR, name)).convert("RGB")
    return im.crop((0, y0, im.width, y1))


# ==============================================================================
# CARD 1: HERO COVER (3:4 Viral Minimalist Magazine Cover)
# ==============================================================================
def build_card_1_cover():
    bg = make_gradient(W, H, (246, 248, 252), (223, 230, 241))
    draw = ImageDraw.Draw(bg)

    # Top editorial pill badge
    draw_pill(
        draw, W // 2, 74,
        "免费开源  ·  Android 机械打字机输入法",
        fnt(FONT_BOLD, 25),
        bg_fill=(26, 31, 40),
        text_fill=(248, 250, 252),
        pad_x=32, pad_y=12,
    )

    # Big punchy 2-line cover headline
    draw_centered(draw, W // 2, 166, "把复古机械打字机", fnt(FONT_BOLD, 88), (20, 25, 34))
    draw_centered(draw, W // 2, 276, "装进手机里了！", fnt(FONT_BOLD, 88), (20, 25, 34))

    # Red Braun accent underline beneath second line
    draw.rounded_rectangle([W // 2 - 140, 386, W // 2 + 140, 396], radius=5, fill=(208, 42, 42))

    # 3 crisp benefit tags
    tags = ["PBR 金属亚克力", "19 轴真实连杆", "0 联网纯离线"]
    tag_f = fnt(FONT_BOLD, 24)
    centers = [W // 2 - 335, W // 2, W // 2 + 335]
    for cx, t in zip(centers, tags):
        draw_pill(draw, cx, 428, t, tag_f, bg_fill=(255, 255, 255), text_fill=(44, 52, 66), pad_x=24, pad_y=10, border_fill=(206, 214, 226))

    # Background side peeks (Remington Noir left, Leica Night right)
    left_peek = load_shot("02_remington_noir_ghost.png", 1590, 2872).resize((540, 480), Image.LANCZOS)
    right_peek = load_shot("04_leica_night.png", 1590, 2872).resize((540, 480), Image.LANCZOS)
    paste_card(bg, left_peek, -175, 760, radius=28, bezel_px=10, bezel_color=(32, 36, 44), shadow_alpha=55, shadow_blur=24)
    paste_card(bg, right_peek, W - 560 + 175, 760, radius=28, bezel_px=10, bezel_color=(22, 25, 31), shadow_alpha=68, shadow_blur=24)

    # Center Hero Olivetti Day keyboard (with toolbar peek!)
    hero = load_shot("01_olivetti_day_en.png", 1365, 2872).resize((916, 958), Image.LANCZOS)
    paste_card(bg, hero, (W - 940) // 2, 522, radius=36, bezel_px=12, bezel_color=(22, 26, 33), shadow_alpha=96, shadow_blur=38, shadow_dy=24)

    draw = ImageDraw.Draw(bg)
    draw_centered(draw, W // 2, 1528, "左右滑动看细节  ·  还有免安装网页版可以直接按", fnt(FONT_BOLD, 24), (72, 82, 98))
    draw_page_footer(draw, 1)

    out = os.path.join(OUT_DIR, "01_xhs_cover.jpg")
    bg.save(out, quality=93, subsampling=0)
    print("Saved:", out)


# ==============================================================================
# CARD 2: MACRO PBR CRAFT (Metal Bezels, Satin Acrylic, Braun Red, Clamps)
# ==============================================================================
def build_card_2_macro():
    bg = make_gradient(W, H, (246, 248, 252), (229, 234, 243))
    draw = ImageDraw.Draw(bg)

    draw_pill(draw, 224, 68, "01 / 材质细节控狂喜", fnt(FONT_BOLD, 23), (212, 42, 42), (255, 255, 255), pad_x=24, pad_y=9)
    draw.text((76, 134), "拒绝扁平假皮肤", font=fnt(FONT_BOLD, 62), fill=(20, 25, 34))
    draw.text((76, 212), "微距级滚边金属 × 丝缎哑光亚克力", font=fnt(FONT_REG, 34), fill=(76, 86, 102))

    full_img = Image.open(os.path.join(SHOT_DIR, "01_olivetti_day_en.png")).convert("RGB")
    deck = full_img.crop((0, 1592, 1440, 2872)).resize((1066, 947), Image.LANCZOS)
    # Wait: 947 tall leaves room for 2 macro boxes below? Let's scale deck to 1066x710 (or 880x780 centered) -> actually 820x728 leaves plenty of space!
    # Better: crop deck 1592..2765 (skip empty bottom utility bar for super punchy hardware focus!) -> 1440x1173 -> 1066x868 -> still tall;
    # Use 860x700 centered? No, full width 1070 looks way cleaner: crop 1592..2745 = 1440x1153 -> resize to 830x664 centered? Wait:
    # Let's check vertical budget: header ends y=275, footer starts y=1575 => 1300px height!
    # Upper deck: 860x700 (y=294..994), lower 2 macro cards: each 520x350 (y=1044..1394) + captions y=1412..1515! SUPER BALANCED!
    deck = full_img.crop((0, 1592, 1440, 2712)).resize((880, 684), Image.LANCZOS)
    paste_card(bg, deck, (W - 896) // 2, 300, radius=28, bezel_px=8, bezel_color=(28, 33, 41), shadow_alpha=70, shadow_blur=24)

    # 2 side-by-side macro insets below
    m1 = full_img.crop((845, 2095, 1438, 2478)).resize((524, 338), Image.LANCZOS)
    m2 = full_img.crop((330, 2365, 1110, 2760)).resize((524, 338), Image.LANCZOS)

    lx, rx, my = 76, 636, 1054
    paste_card(bg, m1, lx, my, radius=22, bezel_px=5, bezel_color=(204, 212, 224), shadow_alpha=54, shadow_blur=18, shadow_dy=12)
    paste_card(bg, m2, rx, my, radius=22, bezel_px=5, bezel_color=(204, 212, 224), shadow_alpha=54, shadow_blur=18, shadow_dy=12)

    draw = ImageDraw.Draw(bg)
    draw.text((lx + 6, my + 368), "11.5% 纤细滚边 + 博朗红退格", font=fnt(FONT_BOLD, 25), fill=(26, 32, 42))
    draw.text((lx + 6, my + 406), "三段式零畸变胶囊，全键盘严格同高", font=fnt(FONT_REG, 22), fill=(88, 98, 114))
    draw.text((lx + 6, my + 438), "按下 N 键自然景深下沉，无丑陋气泡", font=fnt(FONT_REG, 22), fill=(88, 98, 114))

    draw.text((rx + 6, my + 368), "冲压钢平衡卡扣 + 微回位弹簧", font=fnt(FONT_BOLD, 25), fill=(26, 32, 42))
    draw.text((rx + 6, my + 406), "空格按下双卡扣同步向下压缩", font=fnt(FONT_REG, 22), fill=(88, 98, 114))
    draw.text((rx + 6, my + 438), "按住左右滑光标，卡扣跟着手指平移", font=fnt(FONT_REG, 22), fill=(88, 98, 114))

    draw_page_footer(draw, 2)
    out = os.path.join(OUT_DIR, "02_xhs_macro_craft.jpg")
    bg.save(out, quality=93, subsampling=0)
    print("Saved:", out)


# ==============================================================================
# CARD 3: KINEMATICS & FFT TWO-STAGE ACOUSTICS
# ==============================================================================
def build_card_3_kinematics_sound():
    bg = make_gradient(W, H, (246, 248, 252), (228, 234, 243))
    draw = ImageDraw.Draw(bg)

    draw_pill(draw, 240, 68, "02 / 会呼吸的机械手感", fnt(FONT_BOLD, 23), (26, 31, 40), (255, 255, 255), pad_x=24, pad_y=9)
    draw.text((76, 134), "19 根连杆真实下坠", font=fnt(FONT_BOLD, 62), fill=(20, 25, 34))
    draw.text((76, 212), "连回车都有清脆的黄铜铃「叮——」", font=fnt(FONT_REG, 34), fill=(76, 86, 102))

    # Wide crisp crop focusing on top 15 CNC comb slots + upper/mid rows showing depressed N pulling shaft down!
    full_img = Image.open(os.path.join(SHOT_DIR, "01_olivetti_day_en.png")).convert("RGB")
    kin_crop = full_img.crop((24, 1795, 1416, 2515)).resize((1074, 555), Image.LANCZOS)
    paste_card(bg, kin_crop, (W - 1090) // 2, 286, radius=24, bezel_px=8, bezel_color=(28, 33, 41), shadow_alpha=68, shadow_blur=24)

    # 4 crisp white spec cards in a 2x2 grid below
    cards = [
        ("01", "真实连杆下坠 + 弹簧回弹", "按下键帽 0.935× 透视下沉，对应钢杆在\n顶部黑槽内向下拉动，松手带微幅回弹超调\n与摇臂轻摆，每一击都有真实的金属重量。"),
        ("02", "FFT 标定双段机械按键音", "按下 12ms 干脆 6.75kHz 脆响 + 机身闷击，\n松手补上 8ms 弹簧回弹嘀声；回车自带\n齿条快速归位拉链音 + 黄铜铃「叮——」。"),
        ("03", "办公室静音纯震档也超爽", "深度适配安卓 X 轴线性马达，支持一键切\n换：沉浸打字机 / 办公室纯震 / 深夜静谧，\n在工位或地铁静音打字一样清脆跟手。"),
        ("04", "不用装 App 也能先按个爽", "同步做了零依赖浏览器交互体验台，电脑\n和手机点开就能直接按，还能开启 0.25×\n慢放模式细看连杆与空格卡扣的联动！"),
    ]

    draw = ImageDraw.Draw(bg)
    cw, ch = 524, 288
    gap_x, gap_y = 42, 34
    start_x, start_y = 76, 898

    for idx, (num, title, desc) in enumerate(cards):
        col = idx % 2
        row = idx // 2
        x0 = start_x + col * (cw + gap_x)
        y0 = start_y + row * (ch + gap_y)

        # Soft white card
        draw.rounded_rectangle([x0, y0, x0 + cw, y0 + ch], radius=24, fill=(255, 255, 255), outline=(212, 219, 230), width=2)
        # Small dark index badge
        badge_bg = (208, 42, 42) if idx == 1 else (28, 34, 44)
        draw.rounded_rectangle([x0 + 28, y0 + 28, x0 + 82, y0 + 66], radius=12, fill=badge_bg)
        draw_centered(draw, x0 + 55, y0 + 32, num, fnt(FONT_BOLD, 22), (255, 255, 255))

        draw.text((x0 + 98, y0 + 31), title, font=fnt(FONT_BOLD, 27), fill=(22, 28, 38))
        draw.multiline_text((x0 + 28, y0 + 96), desc, font=fnt(FONT_REG, 22), fill=(76, 86, 102), spacing=14)

    draw_page_footer(draw, 3)
    out = os.path.join(OUT_DIR, "03_xhs_kinematics_sound.jpg")
    bg.save(out, quality=93, subsampling=0)
    print("Saved:", out)


# ==============================================================================
# CARD 4: THREE INDUSTRIAL COLORWAYS
# ==============================================================================
def build_card_4_themes():
    bg = make_gradient(W, H, (245, 247, 251), (225, 231, 241))
    draw = ImageDraw.Draw(bg)

    draw_pill(draw, 224, 68, "03 / 三套经典配色", fnt(FONT_BOLD, 23), (26, 31, 40), (255, 255, 255), pad_x=24, pad_y=9)
    draw.text((76, 134), "白陶瓷、炭黑、暗夜金", font=fnt(FONT_BOLD, 60), fill=(20, 25, 34))
    draw.text((76, 210), "支持跟随系统深色模式自动切换，深夜不刺眼", font=fnt(FONT_REG, 31), fill=(76, 86, 102))

    # 3 crisp horizontal keyboard rows showing the mechanical decks cleanly!
    # Crop each from y=1760..2740 (1440 x 980 -> resize 560 x 381) placed on left, rich typography card on right!
    themes = [
        ("01_olivetti_day_en.png", "奥利维蒂银白", "Olivetti Day", "喷砂浅灰铝机身 + 乳白丝缎亚克力\n抛光滚边不锈钢 + 博朗红退格键", (255, 255, 255), (24, 30, 40), (88, 98, 114), (208, 42, 42)),
        ("02_remington_noir_ghost.png", "雷明顿熊猫黑键", "Remington Noir", "冷银哑光面板 + 炭黑圆润亚克力键\n拉丝钢边连杆 + 低调酒红退格键", (245, 247, 250), (24, 30, 40), (88, 98, 114), (146, 38, 48)),
        ("04_leica_night.png", "徕卡暗夜黑金", "Leica Night", "深空黑氧化机身 + 哑光黑曜石圆键\n拉丝香槟金包边与黄铜杆 + 琥珀红退格", (22, 26, 33), (242, 232, 210), (176, 166, 148), (212, 174, 104)),
    ]

    row_y = 286
    row_h = 392
    gap_y = 34
    for fname, title, sub_en, desc, card_bg, t_col, d_col, acc_col in themes:
        # Container card
        draw = ImageDraw.Draw(bg)
        x0, w_card = 76, W - 152
        draw.rounded_rectangle([x0, row_y, x0 + w_card, row_y + row_h], radius=28, fill=card_bg, outline=(204, 212, 224) if card_bg[0] > 100 else (46, 52, 62), width=2)

        # Keyboard deck thumbnail on left side of card
        deck = load_shot(fname, 1745, 2710).resize((534, 358), Image.LANCZOS)
        paste_card(bg, deck, x0 + 12, row_y + 17, radius=22, bezel_px=0, shadow_alpha=36, shadow_blur=12, shadow_dy=6)

        # Typography on right side of card
        draw = ImageDraw.Draw(bg)
        tx = x0 + 576
        draw.rounded_rectangle([tx, row_y + 52, tx + 44, row_y + 60], radius=4, fill=acc_col)
        draw.text((tx, row_y + 82), title, font=fnt(FONT_BOLD, 42), fill=t_col)
        draw.text((tx, row_y + 144), sub_en, font=fnt(FONT_SERIF, 25), fill=acc_col)
        draw.multiline_text((tx, row_y + 206), desc, font=fnt(FONT_REG, 24), fill=d_col, spacing=14)

        row_y += row_h + gap_y

    draw_page_footer(draw, 4)
    out = os.path.join(OUT_DIR, "04_xhs_three_themes.jpg")
    bg.save(out, quality=93, subsampling=0)
    print("Saved:", out)


# ==============================================================================
# CARD 5: HAUNTED GHOST TYPEWRITER EASTER EGG
# ==============================================================================
def build_card_5_ghost():
    bg = make_gradient(W, H, (244, 246, 250), (222, 228, 238))
    draw = ImageDraw.Draw(bg)

    draw_pill(draw, 224, 68, "04 / 超有梗隐藏彩蛋", fnt(FONT_BOLD, 23), (30, 35, 44), (255, 255, 255), pad_x=24, pad_y=9)
    draw.text((76, 134), "住进键盘里的小幽灵", font=fnt(FONT_BOLD, 62), fill=(20, 25, 34))
    draw.text((76, 212), "“我只管说话，小幽灵自动替我哒哒敲字”", font=fnt(FONT_REG, 32), fill=(76, 86, 102))

    # Full crisp upper Notes + Ghost keyboard screenshot (crop y=160..2872 -> show poetic English ghost text + cursive waveform + keys!)
    # Let's crop nicely: y=140..2872 is 1440x2732 (too narrow if scaled to 960h). Instead crop y=360..1120? No, keep continuous real UI from y=980..2872?
    # Better: compose the top note header & body cleanly OR crop y=1355..2872 (toolbar + cursive waveform + full Remington keyboard = 1440x1517 -> 930x980!)
    # Wait: 930x980 fits y=282..1262 cleanly, leaving y=1294..1545 (250px) for a super stylish explanation card!
    ghost_shot = load_shot("02_remington_noir_ghost.png", 1360, 2872).resize((914, 960), Image.LANCZOS)
    paste_card(bg, ghost_shot, (W - 934) // 2, 282, radius=32, bezel_px=10, bezel_color=(26, 30, 38), shadow_alpha=78, shadow_blur=28, shadow_dy=18)

    # Bottom crisp story card with custom-drawn cute vector ghost icon
    draw = ImageDraw.Draw(bg)
    cx0, cy0, cw, ch = 76, 1296, W - 152, 250
    draw.rounded_rectangle([cx0, cy0, cx0 + cw, cy0 + ch], radius=28, fill=(255, 255, 255), outline=(208, 216, 228), width=2)

    # Cute minimal vector ghost inside rounded dark badge
    gx, gy = cx0 + 44, cy0 + 58
    draw.rounded_rectangle([gx, gy, gx + 124, gy + 124], radius=28, fill=(26, 31, 40))
    # Ghost silhouette (head semicircle + wavy bottom)
    draw.ellipse([gx + 30, gy + 24, gx + 94, gy + 88], fill=(248, 250, 252))
    draw.rectangle([gx + 30, gy + 56, gx + 94, gy + 94], fill=(248, 250, 252))
    for k in range(3):
        bx = gx + 30 + k * 21
        draw.ellipse([bx, gy + 84, bx + 22, gy + 104], fill=(248, 250, 252))
    # Cute eyes
    draw.ellipse([gx + 46, gy + 48, gx + 56, gy + 60], fill=(26, 31, 40))
    draw.ellipse([gx + 68, gy + 48, gx + 78, gy + 60], fill=(26, 31, 40))

    tx = gx + 158
    draw.text((tx, cy0 + 38), "点亮右上角小幽灵图标触发！", font=fnt(FONT_BOLD, 30), fill=(22, 28, 38))
    draw.multiline_text(
        (tx, cy0 + 90),
        "候选栏立刻变成复古手写连笔草书墨水波形；\n调用系统本地语音识别，说话时键盘上的实体圆键会\n自己一个个按下去、拉动连杆并伴随清脆敲击声！",
        font=fnt(FONT_REG, 24),
        fill=(76, 86, 102),
        spacing=12,
    )

    draw_page_footer(draw, 5)
    out = os.path.join(OUT_DIR, "05_xhs_ghost_mode.jpg")
    bg.save(out, quality=93, subsampling=0)
    print("Saved:", out)


# ==============================================================================
# CARD 6: MODERN CHINESE ENGINE + ZERO INTERNET PRIVACY + OPEN SOURCE
# ==============================================================================
def build_card_6_chinese_privacy():
    bg = make_gradient(W, H, (246, 248, 252), (226, 232, 242))
    draw = ImageDraw.Draw(bg)

    draw_pill(draw, 254, 68, "05 / 日常主力 + 零联网隐私", fnt(FONT_BOLD, 23), (208, 42, 42), (255, 255, 255), pad_x=24, pad_y=9)
    draw.text((76, 134), "好看更能日常盲打", font=fnt(FONT_BOLD, 62), fill=(20, 25, 34))
    draw.text((76, 212), "全拼整句 / 双拼 / 九宫格 + 0 网络权限开源", font=fnt(FONT_REG, 32), fill=(76, 86, 102))

    # Side-by-side 2-up cards: Left = 26-key Full Pinyin, Right = Retro 9-key T9
    py_shot = load_shot("03_chinese_pinyin.png", 1525, 2872).resize((516, 483), Image.LANCZOS)
    t9_shot = load_shot("05_retro_t9.png", 1525, 2872).resize((516, 483), Image.LANCZOS)

    lx, rx, ty = 76, 636, 304
    paste_card(bg, py_shot, lx, ty, radius=24, bezel_px=7, bezel_color=(28, 33, 41), shadow_alpha=66, shadow_blur=22, shadow_dy=14)
    paste_card(bg, t9_shot, rx, ty, radius=24, bezel_px=7, bezel_color=(28, 33, 41), shadow_alpha=66, shadow_blur=22, shadow_dy=14)

    draw = ImageDraw.Draw(bg)
    draw_centered(draw, lx + 265, ty + 518, "26 键全拼整句 + 3 套双拼", fnt(FONT_BOLD, 26), (26, 32, 42))
    draw_centered(draw, lx + 265, ty + 556, "视觉圆键 + 底层防误触无缝矩形热区", fnt(FONT_REG, 21), (88, 98, 114))

    draw_centered(draw, rx + 265, ty + 518, "博朗收银机风复古 9 宫格", fnt(FONT_BOLD, 26), (26, 32, 42))
    draw_centered(draw, rx + 265, ty + 556, "圆角宽键帽 + 左侧音节快筛条", fnt(FONT_REG, 21), (88, 98, 114))

    # Bottom Dark Metallic Privacy & Open-Source Trust Card
    bx0, by0, bw, bh = 76, 956, W - 152, 578
    draw.rounded_rectangle([bx0, by0, bx0 + bw, by0 + bh], radius=32, fill=(22, 26, 34), outline=(54, 62, 76), width=2)

    # Top gold accent bar
    draw.rounded_rectangle([bx0 + 48, by0 + 46, bx0 + 120, by0 + 54], radius=4, fill=(222, 186, 114))
    draw.text((bx0 + 48, by0 + 74), "为什么你可以放心把它当主力输入法？", font=fnt(FONT_BOLD, 34), fill=(246, 242, 232))

    bullets = [
        ("0 网络权限", "AndroidManifest 零 INTERNET 权限，CI 自动审计拦截，杜绝隐私上传"),
        ("纯离线词库", "内置 9,500 单字 + 52,000 词组 + 1 万英文词，支持小鹤/自然码/微软双拼"),
        ("实用小工具", "上滑输符号 + 空格滑移光标 + 打孔便签纸风离线剪贴板，整包仅 2.68 MB"),
        ("MIT 开源", "完整源码与免安装网页试玩已开源：GitHub 搜索 Im-Midi / TypewriterIME"),
    ]

    yy = by0 + 150
    for tag, text in bullets:
        draw.rounded_rectangle([bx0 + 48, yy + 4, bx0 + 216, yy + 48], radius=12, fill=(42, 49, 62))
        draw_centered(draw, bx0 + 132, yy + 10, tag, fnt(FONT_BOLD, 22), (232, 198, 130))
        draw.text((bx0 + 236, yy + 10), text, font=fnt(FONT_REG, 23), fill=(214, 220, 232))
        yy += 94

    draw_page_footer(draw, 6)
    out = os.path.join(OUT_DIR, "06_xhs_chinese_privacy.jpg")
    bg.save(out, quality=93, subsampling=0)
    print("Saved:", out)


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    build_card_1_cover()
    build_card_2_macro()
    build_card_3_kinematics_sound()
    build_card_4_themes()
    build_card_5_ghost()
    build_card_6_chinese_privacy()


if __name__ == "__main__":
    main()
