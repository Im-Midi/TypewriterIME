#!/usr/bin/env python3
"""
PBR Sprite Slicer & Softbox Shadow Baker for TypewriterIME v1.2.0.
Processes orthographic 90-degree Nano Banana studio renders into clean RGBA sprites
in app/src/main/res/drawable-nodpi/ using OpenCV, NumPy, SciPy, and Pillow.
"""

import base64
import io
import json
import os
import sys
import cv2
import numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_DIR = os.path.join(ROOT, "app", "src", "main", "res", "drawable-nodpi")
BRAIN_DIR = r"C:\Users\Administrator\.gemini\antigravity\brain\7a5348a9-bf53-4e2a-8abb-d9848665a345"
SCRATCH_DIR = os.path.join(BRAIN_DIR, "scratch")

IMG_OLIVETTI = os.path.join(BRAIN_DIR, "vintage_typewriter_keycaps_blank_1796385178684.jpg")
IMG_DARK = os.path.join(BRAIN_DIR, "vintage_typewriter_keycaps_blank_triangle_1796385176620.jpg")
IMG_HARDWARE = os.path.join(BRAIN_DIR, "typewriter_metal_hardware_flatlay_1796385178319.jpg")


def load_rgb(path: str) -> np.ndarray:
    img = Image.open(path).convert("RGB")
    return np.array(img, dtype=np.uint8)


def save_rgba(arr: np.ndarray, name: str) -> None:
    os.makedirs(OUT_DIR, exist_ok=True)
    out_path = os.path.join(OUT_DIR, name)
    Image.fromarray(arr.astype(np.uint8), mode="RGBA").save(out_path, optimize=True)
    print(f"Saved {name}: {arr.shape[1]}x{arr.shape[0]} ({os.path.getsize(out_path)} bytes)")


def detect_circle_in_roi(rgb: np.ndarray, x0: int, y0: int, x1: int, y1: int) -> tuple[float, float, float]:
    """Finds exact circular keycap center & outer rim radius inside a region of interest."""
    roi = rgb[y0:y1, x0:x1]
    h, w = roi.shape[:2]
    # Background color estimated from ROI corners
    corners = np.concatenate([
        roi[:12, :12].reshape(-1, 3),
        roi[:12, -12:].reshape(-1, 3),
        roi[-12:, :12].reshape(-1, 3),
        roi[-12:, -12:].reshape(-1, 3),
    ], axis=0).astype(np.float32)
    bg = np.median(corners, axis=0)

    # Strong rim/object mask: pixels noticeably distinct from flat studio grey background
    # Use high-gradient + strong color diff to avoid soft cast drop shadow on lower-right!
    gray = cv2.cvtColor(roi, cv2.COLOR_RGB2GRAY)
    gx = cv2.Sobel(gray, cv2.CV_32F, 1, 0, ksize=3)
    gy = cv2.Sobel(gray, cv2.CV_32F, 0, 1, ksize=3)
    grad = np.hypot(gx, gy)

    # Step A: Find precise circle center via Hough/gradient near ROI center
    blurred = cv2.GaussianBlur(gray, (5, 5), 1.2)
    min_r = int(min(w, h) * 0.28)
    max_r = int(min(w, h) * 0.48)
    circles = cv2.HoughCircles(
        blurred, cv2.HOUGH_GRADIENT, dp=1.0, minDist=min_r,
        param1=90, param2=35, minRadius=min_r, maxRadius=max_r
    )
    if circles is not None and len(circles[0]) > 0:
        rcx, rcy = w * 0.5, h * 0.5
        best = max(circles[0], key=lambda c: c[2] - 0.35 * np.hypot(c[0] - rcx, c[1] - rcy))
        cx, cy = float(best[0]), float(best[1])
    else:
        cx, cy = w * 0.5, h * 0.5

    # Step B: Find the OUTERMOST metallic bezel perimeter (NOT the dark inner acrylic crimp lip!)
    # Use upper-left half of circle (angles pi..2*pi and 0.75*pi..pi) where there is ZERO cast drop shadow!
    clean_angles = np.linspace(np.pi * 0.85, np.pi * 1.90, 120)
    ca, sa = np.cos(clean_angles), np.sin(clean_angles)
    bg_diff = np.linalg.norm(roi.astype(np.float32) - bg[None, None, :], axis=2)

    # Refine center slightly using top-left/bottom-right symmetry of outer gradient
    outer_r = float(min_r)
    for tr in np.linspace(max_r, min_r, int(max_r - min_r) * 2 + 1):
        xs = np.clip((cx + tr * ca).astype(np.int32), 0, w - 1)
        ys = np.clip((cy + tr * sa).astype(np.int32), 0, h - 1)
        # Outermost chrome rim has sharp gradient AND clearly differs from studio background
        hit_ratio = float(np.mean((bg_diff[ys, xs] > 14.0) | (grad[ys, xs] > 26.0)))
        if hit_ratio >= 0.80:
            outer_r = float(tr)
            break

    # Fine-tune (cx, cy, outer_r) within +-5px to maximize gradient right along the outer metallic bezel rim
    all_angles = np.linspace(0, 2 * np.pi, 180, endpoint=False)
    aa_c, aa_s = np.cos(all_angles), np.sin(all_angles)
    best_sc = -1.0
    best_params = (cx, cy, outer_r)
    for dcx in np.linspace(-5, 5, 11):
        for dcy in np.linspace(-5, 5, 11):
            tcx, tcy = cx + dcx, cy + dcy
            for dr in np.linspace(-3, 4, 15):
                tr = outer_r + dr
                xs = np.clip((tcx + tr * aa_c).astype(np.int32), 0, w - 1)
                ys = np.clip((tcy + tr * aa_s).astype(np.int32), 0, h - 1)
                sc = float(np.mean(grad[ys, xs]))
                if sc > best_sc:
                    best_sc = sc
                    best_params = (tcx, tcy, tr)

    fx, fy, fr = best_params
    print(f"  Detected OUTER bezel in ROI ({x0},{y0})-({x1},{y1}): cx={x0+fx:.1f}, cy={y0+fy:.1f}, r={fr:.1f}")
    return x0 + fx, y0 + fy, fr - 1.0


def extract_circular_keycap(rgb: np.ndarray, cx: float, cy: float, r: float, out_size: int = 256) -> np.ndarray:
    """Crops and resamples a circular keycap onto an anti-aliased 256x256 RGBA sprite."""
    # Oversample 2x for ultra-smooth anti-aliased edge
    work = out_size * 2
    yy, xx = np.mgrid[0:work, 0:work].astype(np.float32)
    half = (work - 1) * 0.5
    nx = (xx - half) / (half - 2.0)
    ny = (yy - half) / (half - 2.0)

    src_x = (cx + nx * r).astype(np.float32)
    src_y = (cy + ny * r).astype(np.float32)
    sampled = cv2.remap(rgb, src_x, src_y, interpolation=cv2.INTER_CUBIC, borderMode=cv2.BORDER_REFLECT)

    dist = np.hypot(nx, ny)
    # Crisp 1.2px subpixel edge feather
    alpha = np.clip((1.0 - dist) / (2.4 / half), 0.0, 1.0)
    rgba_hi = np.dstack([sampled, (alpha * 255.0).astype(np.uint8)])

    pil_small = Image.fromarray(rgba_hi, mode="RGBA").resize((out_size, out_size), Image.Resampling.LANCZOS)
    return np.array(pil_small, dtype=np.uint8)


def synthesize_amber_brass_keycap(leica_circle: np.ndarray, crimson_circle: np.ndarray) -> np.ndarray:
    """Combines Leica brushed champagne-brass bezel with rich warm amber-crimson acrylic dish."""
    h, w = leica_circle.shape[:2]
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    c = (w - 1) * 0.5
    dist = np.hypot(xx - c, yy - c) / c

    # Smooth transition inside the inner crimp lip (~0.755..0.805 radius)
    dish_mask = np.clip((0.795 - dist) / 0.04, 0.0, 1.0)[:, :, None]

    # Warm the crimson acrylic slightly toward Leica burnt amber-vermilion
    amber = crimson_circle[:, :, :3].astype(np.float32).copy()
    amber[:, :, 0] = np.clip(amber[:, :, 0] * 1.02, 0, 255)
    amber[:, :, 1] = np.clip(amber[:, :, 1] * 1.38 + 14.0, 0, 255)
    amber[:, :, 2] = np.clip(amber[:, :, 2] * 0.72, 0, 255)

    out = leica_circle.copy().astype(np.float32)
    out[:, :, :3] = out[:, :, :3] * (1.0 - dish_mask) + amber * dish_mask
    return np.clip(out, 0, 255).astype(np.uint8)


def synthesize_stadium_pill(circle_rgba: np.ndarray, pill_w: int = 512) -> np.ndarray:
    """
    Constructs a mathematically seamless 512x256 3-slice stadium pill from a 256x256 circular keycap:
    - Left [0..128] = exact left semicircle
    - Right [384..512] = exact right semicircle
    - Center [128..384] = smooth cosine-blended horizontal extrusion of central vertical band
    """
    h, w = circle_rgba.shape[:2]
    half = w // 2
    mid_w = pill_w - w

    # Average a narrow 6px strip centered at x = half to eliminate noise bands when extruded
    left_edge = circle_rgba[:, half - 3:half, :].astype(np.float32).mean(axis=1)
    right_edge = circle_rgba[:, half:half + 3, :].astype(np.float32).mean(axis=1)

    t = np.linspace(0.0, 1.0, mid_w, dtype=np.float32)[None, :, None]
    blend = 0.5 - 0.5 * np.cos(np.pi * t)
    center_strip = left_edge[:, None, :] * (1.0 - blend) + right_edge[:, None, :] * blend

    pill = np.concatenate([
        circle_rgba[:, :half, :],
        np.clip(center_strip, 0, 255).astype(np.uint8),
        circle_rgba[:, half:, :]
    ], axis=1)
    return pill


def synthesize_rounded_square(circle_rgba: np.ndarray, out_w: int = 300, out_h: int = 240, corner_r: float = 52.0) -> np.ndarray:
    """
    Conformal superellipse/rounded-rect mapping of circular PBR chrome-and-acrylic keycap
    for Retro 9-Key T9 cash-register wide keycaps.
    """
    h_src, w_src = circle_rgba.shape[:2]
    c_src = (w_src - 1) * 0.5
    yy, xx = np.mgrid[0:out_h, 0:out_w].astype(np.float32)
    hw = (out_w - 4.0) * 0.5
    hh = (out_h - 4.0) * 0.5
    cx = (out_w - 1) * 0.5
    cy = (out_h - 1) * 0.5

    dx = xx - cx
    dy = yy - cy
    # Signed distance to rounded rectangle (0 on boundary, negative inside)
    qx = np.abs(dx) - (hw - corner_r)
    qy = np.abs(dy) - (hh - corner_r)
    outside = np.hypot(np.maximum(qx, 0.0), np.maximum(qy, 0.0))
    inside = np.minimum(np.maximum(qx, qy), 0.0)
    sdf = outside + inside - corner_r  # 0 at outer rim, -hh at center

    # Preserve exact millimeter metallic bezel thickness around entire perimeter!
    # Map distance-from-edge [0..bezel_px] 1:1 to circle's outer radial band, and smoothly map interior
    # Normal direction along angle from center
    angle = np.arctan2(dy, dx)
    # Distance inward from outer boundary (0 at rim, positive inward)
    inward = -sdf
    max_in = min(hw, hh)
    # Normalized radius in source circle: 1.0 at rim, 0.0 at center
    norm_r = np.clip(1.0 - inward / max_in, 0.0, 1.0)
    # Keep bezel thickness proportional to height rather than stretching horizontally
    src_x = (c_src + norm_r * c_src * np.cos(angle)).astype(np.float32)
    src_y = (c_src + norm_r * c_src * np.sin(angle)).astype(np.float32)

    rgb = cv2.remap(circle_rgba[:, :, :3], src_x, src_y, interpolation=cv2.INTER_CUBIC, borderMode=cv2.BORDER_REPLICATE)
    alpha = np.clip((-sdf) / 1.8, 0.0, 1.0)
    return np.dstack([rgb, (alpha * 255.0).astype(np.uint8)])


def bake_softbox_shadow(shape: str, w: int, h: int, pad: int, pressed: bool) -> np.ndarray:
    """
    Bakes studio multi-radius Gaussian softbox drop shadows:
    - Tight dark ambient-occlusion core directly under keycap
    - Lush diffused overhead-left softbox penumbra falling down-right
    """
    cw, ch = w + pad * 2, h + pad * 2
    mask = np.zeros((ch, cw), dtype=np.float32)
    yy, xx = np.mgrid[0:ch, 0:cw].astype(np.float32)
    cx, cy = (cw - 1) * 0.5, (ch - 1) * 0.5

    if shape == "circle":
        r = min(w, h) * 0.49
        mask[np.hypot(xx - cx, yy - cy) <= r] = 1.0
    elif shape == "pill":
        r = h * 0.49
        half_mid = (w - h) * 0.5
        dx = np.maximum(np.abs(xx - cx) - half_mid, 0.0)
        mask[np.hypot(dx, yy - cy) <= r] = 1.0
    else:  # rounded square
        cr = 48.0
        hw, hh = w * 0.49, h * 0.49
        qx = np.abs(xx - cx) - (hw - cr)
        qy = np.abs(yy - cy) - (hh - cr)
        sdf = np.hypot(np.maximum(qx, 0.0), np.maximum(qy, 0.0)) + np.minimum(np.maximum(qx, qy), 0.0) - cr
        mask[sdf <= 0.0] = 1.0

    def shifted_blur(src: np.ndarray, dx_px: float, dy_px: float, sigma: float) -> np.ndarray:
        M = np.float32([[1, 0, dx_px], [0, 1, dy_px]])
        shifted = cv2.warpAffine(src, M, (cw, ch), flags=cv2.INTER_LINEAR, borderValue=0.0)
        return gaussian_filter(shifted, sigma=sigma)

    if pressed:
        core = shifted_blur(mask, 1.5, 4.0, 5.5) * 0.52
        ambient = shifted_blur(mask, 2.5, 7.0, 11.0) * 0.24
    else:
        core = shifted_blur(mask, 3.0, 9.5, 8.0) * 0.36
        ambient = shifted_blur(mask, 6.5, 19.0, 20.0) * 0.32

    alpha = np.clip(core + ambient, 0.0, 0.85)
    out = np.zeros((ch, cw, 4), dtype=np.uint8)
    # Cool neutral studio shadow color (#121620)
    out[:, :, 0] = 18
    out[:, :, 1] = 22
    out[:, :, 2] = 32
    out[:, :, 3] = (alpha * 255.0).astype(np.uint8)
    return out


def extract_hardware_sprites(hw_rgb: np.ndarray) -> None:
    """
    Extracts real Nano Banana CNC-milled comb slot, brushed cylindrical stainless-steel rod,
    stamped stainless-steel spring U-bracket clamp, and seamless bead-blasted aluminum micro-grain!
    """
    H, W = hw_rgb.shape[:2]
    print(f"Processing hardware flat-lay: {W}x{H}")

    # 1. Seamless bead-blasted anodized aluminum micro-grain tiles (pure clean left margin y=10%..52%, x=1%..9%)
    grain_crop = hw_rgb[int(H * 0.12):int(H * 0.52), int(W * 0.015):int(W * 0.095)]
    grain_gray = cv2.cvtColor(grain_crop, cv2.COLOR_RGB2GRAY).astype(np.float32)
    # High-pass pure isotropic fine bead-blast micro-grain (zero low-freq shadows or seams)
    low = gaussian_filter(grain_gray, sigma=4.5)
    detail = np.clip(grain_gray - low, -6.0, 6.0)
    tile_quad = np.block([
        [detail, detail[:, ::-1]],
        [detail[::-1, :], detail[::-1, ::-1]]
    ])
    tile_256 = cv2.resize(tile_quad, (256, 256), interpolation=cv2.INTER_AREA)

    # Day anodized bead-blasted silver tile (#DCE0E6 +/- subtle pure micro-grain)
    day_r = np.clip(221.0 + tile_256 * 0.85, 0, 255)
    day_g = np.clip(225.0 + tile_256 * 0.85, 0, 255)
    day_b = np.clip(231.0 + tile_256 * 0.85, 0, 255)
    day_tile = np.dstack([day_r, day_g, day_b, np.full((256, 256), 255.0)]).astype(np.uint8)
    save_rgba(day_tile, "pbr_chassis_grain_day.png")

    # Night anodized dark Leica charcoal tile (#191C22 +/- subtle pure micro-grain)
    nt_r = np.clip(25.0 + tile_256 * 0.55, 0, 255)
    nt_g = np.clip(28.0 + tile_256 * 0.55, 0, 255)
    nt_b = np.clip(34.0 + tile_256 * 0.55, 0, 255)
    night_tile = np.dstack([nt_r, nt_g, nt_b, np.full((256, 256), 255.0)]).astype(np.uint8)
    save_rgba(night_tile, "pbr_chassis_grain_night.png")

    # 2. Detect the 10 CNC-milled vertical comb slots in top half (y=6%..38%)
    top_band = hw_rgb[int(H * 0.06):int(H * 0.39), :]
    top_gray = cv2.cvtColor(top_band, cv2.COLOR_RGB2GRAY)
    # Find dark vertical slot columns via vertical profile
    col_profile = top_gray[int(top_band.shape[0] * 0.15):int(top_band.shape[0] * 0.65), :].mean(axis=0)
    dark_cols = np.where(col_profile < 115)[0]
    # Split into contiguous slot runs
    splits = np.where(np.diff(dark_cols) > 10)[0] + 1
    runs = np.split(dark_cols, splits)
    runs = [r for r in runs if len(r) >= 15]
    print(f"  Detected {len(runs)} CNC comb slots in top half")

    # Pick the clean center slot (index ~4 or 5)
    slot_run = runs[len(runs) // 2]
    scx = int((slot_run[0] + slot_run[-1]) * 0.5)
    slot_w = int(slot_run[-1] - slot_run[0])

    # Extract CNC-milled empty slot cavity + chamfered metallic bevel (cleanly feathered alpha around bevel)
    pad_x = int(slot_w * 0.38)
    slot_crop = hw_rgb[int(H * 0.062):int(H * 0.378), scx - slot_w // 2 - pad_x: scx + slot_w // 2 + pad_x]
    # Replace the inner chrome rod inside the slot with the deep dark slot recess so our movable rod sits cleanly inside it!
    sh, sw = slot_crop.shape[:2]
    slot_clean = slot_crop.copy().astype(np.float32)
    # Build smooth capsule alpha around the milled slot + chamfer lip
    sy, sx = np.mgrid[0:sh, 0:sw].astype(np.float32)
    scx_l, scy_l = (sw - 1) * 0.5, (sh - 1) * 0.5
    cap_rx = slot_w * 0.64
    cap_ry = sh * 0.45
    dy_c = np.maximum(np.abs(sy - scy_l) - (cap_ry - cap_rx), 0.0)
    dist_slot = np.hypot(sx - scx_l, dy_c) / cap_rx
    # Feather outer bevel into transparency smoothly so it blends cleanly onto any chassis!
    slot_alpha = np.clip((1.16 - dist_slot) / 0.24, 0.0, 1.0)
    # Smoothly darken the very center vertical core inside the cavity so moving rod doesn't double-up on a static rod
    inner_core = np.clip((0.68 - dist_slot) / 0.14, 0.0, 1.0)
    dark_cav = np.zeros_like(slot_clean)
    # Subtle top-to-bottom dark recess gradient inside milled aluminum slot
    grad_y = (sy / max(sh - 1, 1))[:, :, None]
    dark_cav[:, :, 0] = 14.0 + grad_y[:, :, 0] * 26.0
    dark_cav[:, :, 1] = 17.0 + grad_y[:, :, 0] * 28.0
    dark_cav[:, :, 2] = 22.0 + grad_y[:, :, 0] * 32.0
    slot_clean = slot_clean * (1.0 - inner_core[:, :, None]) + dark_cav * inner_core[:, :, None]

    slot_rgba = np.dstack([np.clip(slot_clean, 0, 255), (slot_alpha * 255.0)]).astype(np.uint8)
    slot_small = np.array(Image.fromarray(slot_rgba, "RGBA").resize((64, 152), Image.Resampling.LANCZOS))
    save_rgba(slot_small, "pbr_slot_unit.png")

    # Dark Leica version of the CNC slot (deep anodized charcoal chamfer rim)
    slot_nt = slot_small.astype(np.float32).copy()
    slot_nt[:, :, :3] = np.clip(slot_nt[:, :, :3] * 0.28, 0, 255)
    save_rgba(slot_nt.astype(np.uint8), "pbr_slot_unit_night.png")

    # 3. Extract the real gleaming cylindrical brushed stainless-steel wire rod (from y=39%..53% below the slot!)
    rod_band = hw_rgb[int(H * 0.39):int(H * 0.53), scx - 24: scx + 24]
    rb_gray = cv2.cvtColor(rod_band, cv2.COLOR_RGB2GRAY)
    # Locate exact rod cylinder horizontal center & edges using high horizontal gradient
    rod_gx = np.abs(cv2.Sobel(rb_gray, cv2.CV_32F, 1, 0, ksize=3)).mean(axis=0)
    # Find left edge & right edge of the steel wire rod
    peak_l = int(np.argmax(rod_gx[:24]))
    peak_r = int(24 + np.argmax(rod_gx[24:]))
    if peak_r - peak_l < 6:
        peak_l, peak_r = 16, 32
    rod_strip = rod_band[:, peak_l:peak_r + 1, :]  # real brushed stainless steel cylinder!
    # Also grab the real curved steel hook top inside the slot (top 22% of slot)
    rod_resized = cv2.resize(rod_strip, (28, 256), interpolation=cv2.INTER_CUBIC)
    # Create clean cylindrical alpha mask with rounded top & bottom caps + soft 1px side AA
    ry, rx = np.mgrid[0:256, 0:28].astype(np.float32)
    rcx_r = 13.5
    rad_r = 12.2
    dy_cap = np.maximum(np.maximum(rad_r - ry, ry - (255.0 - rad_r)), 0.0)
    r_dist = np.hypot(rx - rcx_r, dy_cap)
    r_alpha = np.clip((rad_r + 0.6 - r_dist) / 1.4, 0.0, 1.0)
    # Add subtle real curved specular highlight at top arch of steel wire
    top_arch = np.exp(-((ry - 10.0) ** 2) / 36.0) * np.exp(-((rx - 11.0) ** 2) / 28.0) * 48.0
    rod_rgb = np.clip(rod_resized.astype(np.float32) + top_arch[:, :, None], 0, 255)
    steel_rod_rgba = np.dstack([rod_rgb, r_alpha * 255.0]).astype(np.uint8)
    save_rgba(steel_rod_rgba, "pbr_steel_rod.png")

    # Warm brushed champagne-brass rod for Leica Night
    brass = steel_rod_rgba.astype(np.float32).copy()
    lum = 0.299 * brass[:, :, 0] + 0.587 * brass[:, :, 1] + 0.114 * brass[:, :, 2]
    brass[:, :, 0] = np.clip(lum * 1.06 + 16.0, 0, 255)
    brass[:, :, 1] = np.clip(lum * 0.90 + 6.0, 0, 255)
    brass[:, :, 2] = np.clip(lum * 0.56, 0, 255)
    save_rgba(brass.astype(np.uint8), "pbr_brass_rod.png")

    # 4. Extract the real stamped stainless-steel spring U-bracket clamp from bottom-left (y=68%..93%, x=8%..49%)
    clamp_roi = hw_rgb[int(H * 0.68):int(H * 0.94), int(W * 0.08):int(W * 0.49)]
    ch, cw = clamp_roi.shape[:2]
    c_gray = cv2.cvtColor(clamp_roi, cv2.COLOR_RGB2GRAY)

    # Precise GrabCut + edge-guided metallic silhouette extraction (excludes soft cast shadows on background!)
    gc_mask = np.full((ch, cw), cv2.GC_PR_BGD, dtype=np.uint8)
    # Definite background: outer margins and bottom-right shadow zone
    gc_mask[:12, :] = cv2.GC_BGD
    gc_mask[-10:, :] = cv2.GC_BGD
    gc_mask[:, :8] = cv2.GC_BGD
    gc_mask[:, -8:] = cv2.GC_BGD

    # Strong metallic edges (stamped steel plate, screws, coiled spring, 4 vertical wire prongs)
    edges = cv2.Canny(c_gray, 45, 130)
    # Dilate edges slightly to connect the stamped steel frame & prongs, but NOT the smooth soft shadow
    k_small = cv2.getStructuringElement(cv2.MORPH_RECT, (5, 5))
    edge_band = cv2.dilate(edges, k_small, iterations=1)
    # Definite foreground: upper stamped metal bracket body (excluding open center hole) + strong metallic ridges
    gc_mask[edge_band > 0] = cv2.GC_PR_FGD
    # Seed definite FG on the solid stamped metal left/right pillars and bottom flange
    gc_mask[int(ch * 0.14):int(ch * 0.54), int(cw * 0.18):int(cw * 0.34)] = cv2.GC_FGD
    gc_mask[int(ch * 0.14):int(ch * 0.54), int(cw * 0.68):int(cw * 0.84)] = cv2.GC_FGD
    gc_mask[int(ch * 0.48):int(ch * 0.62), int(cw * 0.12):int(cw * 0.88)] = cv2.GC_FGD
    # Definite background between the 4 vertical prongs in the lower band (y=66%..95%) where soft shadow lives
    lower_edges = cv2.dilate(edges[int(ch * 0.64):, :], cv2.getStructuringElement(cv2.MORPH_RECT, (5, 3)), iterations=1)
    lower_bg = (lower_edges == 0)
    gc_mask[int(ch * 0.64):, :][lower_bg] = cv2.GC_BGD

    bgd_model = np.zeros((1, 65), np.float64)
    fgd_model = np.zeros((1, 65), np.float64)
    cv2.grabCut(clamp_roi, gc_mask, None, bgd_model, fgd_model, 5, cv2.GC_INIT_WITH_MASK)

    fg_bin = np.where((gc_mask == cv2.GC_FGD) | (gc_mask == cv2.GC_PR_FGD), 255, 0).astype(np.uint8)
    # Keep metallic prongs cleanly by unioning tight edge envelope of prongs + largest metal body component
    num_lbl, labels, stats, _ = cv2.connectedComponentsWithStats(fg_bin, connectivity=8)
    fg_main = np.zeros_like(fg_bin)
    for lid in range(1, num_lbl):
        if stats[lid, cv2.CC_STAT_AREA] > 600:
            fg_main[labels == lid] = 255

    ys, xs = np.where(fg_main > 0)
    if len(ys) > 0:
        by0, by1 = max(0, ys.min() - 4), min(ch, ys.max() + 5)
        bx0, bx1 = max(0, xs.min() - 4), min(cw, xs.max() + 5)
        clamp_crop = clamp_roi[by0:by1, bx0:bx1]
        mask_crop = fg_main[by0:by1, bx0:bx1].astype(np.float32) / 255.0
        mask_smooth = gaussian_filter(mask_crop, sigma=0.9)
        mask_alpha = np.clip((mask_smooth - 0.15) / 0.70, 0.0, 1.0)
        clamp_rgba = np.dstack([clamp_crop, (mask_alpha * 255.0).astype(np.uint8)])
    else:
        clamp_rgba = np.dstack([clamp_roi, np.full((ch, cw), 255, dtype=np.uint8)])

    clamp_small = np.array(Image.fromarray(clamp_rgba, "RGBA").resize((240, 152), Image.Resampling.LANCZOS))

    def composite_contoured_shadow(fg_rgba: np.ndarray, shadow_strength: float) -> np.ndarray:
        """Bakes a contoured multi-radius studio softbox shadow right around the 4 prongs and stamped ears."""
        pad = 22
        fh, fw = fg_rgba.shape[:2]
        cw_s, ch_s = fw + pad * 2, fh + pad * 2
        alpha_f = np.zeros((ch_s, cw_s), dtype=np.float32)
        alpha_f[pad:pad + fh, pad:pad + fw] = fg_rgba[:, :, 3].astype(np.float32) / 255.0
        M = np.float32([[1, 0, 4.5], [0, 1, 7.5]])
        shifted = cv2.warpAffine(alpha_f, M, (cw_s, ch_s), flags=cv2.INTER_LINEAR, borderValue=0.0)
        sh_a = np.clip(gaussian_filter(shifted, sigma=6.5) * shadow_strength, 0.0, 0.72)

        # Porter-Duff source-over: fg_rgba over cool dark contoured shadow
        fg_pad = np.zeros((ch_s, cw_s, 4), dtype=np.float32)
        fg_pad[pad:pad + fh, pad:pad + fw] = fg_rgba.astype(np.float32)
        fa = fg_pad[:, :, 3:4] / 255.0
        sa = sh_a[:, :, None]
        out_a = fa + sa * (1.0 - fa)
        sh_rgb = np.array([16.0, 20.0, 28.0], dtype=np.float32)[None, None, :]
        out_rgb = (fg_pad[:, :, :3] * fa + sh_rgb * sa * (1.0 - fa)) / np.maximum(out_a, 1e-5)
        out = np.concatenate([np.clip(out_rgb, 0, 255), np.clip(out_a * 255.0, 0, 255)], axis=2)
        return out.astype(np.uint8)

    save_rgba(composite_contoured_shadow(clamp_small, 0.44), "pbr_carriage_clamp.png")

    # Warm brushed champagne-brass clamp for Leica Night (with contoured shadow!)
    clamp_brass = clamp_small.astype(np.float32).copy()
    clum = 0.299 * clamp_brass[:, :, 0] + 0.587 * clamp_brass[:, :, 1] + 0.114 * clamp_brass[:, :, 2]
    clamp_brass[:, :, 0] = np.clip(clum * 1.06 + 10.0, 0, 255)
    clamp_brass[:, :, 1] = np.clip(clum * 0.89 + 4.0, 0, 255)
    clamp_brass[:, :, 2] = np.clip(clum * 0.54, 0, 255)
    save_rgba(composite_contoured_shadow(clamp_brass.astype(np.uint8), 0.65), "pbr_carriage_clamp_night.png")


def build_contact_sheet() -> None:
    """Renders a visual QA sheet of all extracted RGBA sprites on a checkerboard so we can verify zero halos."""
    os.makedirs(SCRATCH_DIR, exist_ok=True)
    names = [
        "pbr_key_circle_olivetti.png",
        "pbr_key_circle_crimson.png",
        "pbr_key_circle_noir.png",
        "pbr_key_circle_wine.png",
        "pbr_key_circle_leica.png",
        "pbr_key_circle_amber.png",
        "pbr_key_pill_olivetti.png",
        "pbr_key_pill_crimson.png",
        "pbr_key_pill_noir.png",
        "pbr_key_sq_olivetti.png",
        "pbr_slot_unit.png",
        "pbr_steel_rod.png",
        "pbr_carriage_clamp.png",
        "pbr_carriage_clamp_night.png",
    ]
    sheet = Image.new("RGB", (1120, 820), (218, 222, 228))
    # Subtle checkerboard to inspect alpha cleanliness
    arr = np.array(sheet)
    for y in range(0, 820, 20):
        for x in range(0, 1120, 20):
            if ((x // 20) + (y // 20)) % 2 == 0:
                arr[y:y+20, x:x+20] = (206, 211, 218)
    sheet = Image.fromarray(arr)

    positions = [
        (20, 20, 150, 150), (190, 20, 150, 150), (360, 20, 150, 150),
        (530, 20, 150, 150), (700, 20, 150, 150), (870, 20, 150, 150),
        (20, 210, 320, 160), (360, 210, 320, 160), (700, 210, 320, 160),
        (20, 410, 200, 160),
        (260, 410, 80, 190),
        (370, 410, 36, 220),
        (450, 420, 280, 178),
        (760, 420, 280, 178),
    ]
    for name, (x, y, tw, th) in zip(names, positions):
        p = os.path.join(OUT_DIR, name)
        if not os.path.exists(p):
            continue
        im = Image.open(p).convert("RGBA").resize((tw, th), Image.Resampling.LANCZOS)
        sheet.paste(im, (x, y), im)

    out_qa = os.path.join(SCRATCH_DIR, "pbr_sprites_contact_sheet.png")
    sheet.save(out_qa)
    print(f"Saved contact sheet preview -> {out_qa}")


def reprofile_thin_bezel_satin_acrylic(
    circle_rgba: np.ndarray,
    dish_target_rgb: tuple[float, float, float],
    dish_blend: float,
    src_inner_r: float = 0.785,
    dst_inner_r: float = 0.878,
    rim_brightness: float = 1.04
) -> np.ndarray:
    """
    Re-profiles a 256x256 Nano Banana circular keycap to match the sleek, delicate
    ~11.5% rolled metallic collar + smooth flat-concave matte-satin acrylic dish
    seen in the 2560p reference videos (eliminating thick tin-can rims and dark moats!).
    """
    h, w = circle_rgba.shape[:2]
    c = (w - 1) * 0.5
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    dx = (xx - c) / c
    dy = (yy - c) / c
    r = np.hypot(dx, dy)
    ang = np.arctan2(dy, dx)

    # Radially compress the outer metallic bezel [src_inner_r..1.0] into sleek [dst_inner_r..1.0],
    # and gently expand the clean inner acrylic dish [0..src_inner_r] into [0..dst_inner_r]!
    r_src = np.where(
        r <= dst_inner_r,
        (r / dst_inner_r) * (src_inner_r * 0.94),
        src_inner_r + ((r - dst_inner_r) / max(1.0 - dst_inner_r, 1e-4)) * (1.0 - src_inner_r)
    )
    r_src = np.clip(r_src, 0.0, 1.0)
    sx = (c + r_src * c * np.cos(ang)).astype(np.float32)
    sy = (c + r_src * c * np.sin(ang)).astype(np.float32)
    remapped = cv2.remap(circle_rgba[:, :, :3], sx, sy, interpolation=cv2.INTER_CUBIC, borderMode=cv2.BORDER_REPLICATE).astype(np.float32)

    # Refine the inner acrylic dish into smooth matte-satin cast acrylic with soft top-left studio lighting
    # and clean perimeter edge highlight (eliminates harsh black crimp moat & bulbous ketchup glare!)
    dish_mask = np.clip((dst_inner_r - 0.012 - r) / 0.025, 0.0, 1.0)[:, :, None]
    # Subtle concave satin lighting across acrylic dish: gentle top-left diffuse lift & soft bottom-right bounce
    satin_base = np.zeros_like(remapped)
    # Soft studio dish shading: slightly cooler top-left concavity, silky warm glow lower-right
    dish_grad = (-dx * 0.35 - dy * 0.45) * 6.0 + (r * r) * (-7.5)
    # Subtle inner acrylic specular rim glow right inside bezel
    inner_glow = np.exp(-((r - (dst_inner_r - 0.045)) ** 2) / 0.0022) * (0.55 - 0.45 * dy) * 14.0
    for ch_i in range(3):
        satin_base[:, :, ch_i] = np.clip(dish_target_rgb[ch_i] + dish_grad + inner_glow, 0, 255)

    # Blend real Nano Banana studio micro-texture with clean satin acrylic profile
    acrylic_mix = remapped * (1.0 - dish_blend) + satin_base * dish_blend

    # Slightly brighten/refine metallic bezel rim & add crisp fine hairline inner groove
    bezel_part = np.clip(remapped * rim_brightness, 0, 255)
    combined = bezel_part * (1.0 - dish_mask) + acrylic_mix * dish_mask

    # Crisp delicate inner seating hairline at r = dst_inner_r (subtle 0.012 width, NOT a thick black trench!)
    hairline = np.exp(-((r - dst_inner_r) ** 2) / 0.00016)[:, :, None]
    combined = combined * (1.0 - hairline * 0.36)

    # Keep ultra-clean anti-aliased outer circular alpha
    alpha = np.clip((0.992 - r) / 0.016, 0.0, 1.0)
    return np.dstack([np.clip(combined, 0, 255), alpha * 255.0]).astype(np.uint8)


def export_web_demo_sprites() -> None:
    """Exports compact retina WebP Base64 sprites (~70KB total) for the interactive live HTML demo page."""
    os.makedirs(SCRATCH_DIR, exist_ok=True)
    specs = [
        ("circle_olivetti", "pbr_key_circle_olivetti.png", (128, 128)),
        ("pill_olivetti", "pbr_key_pill_olivetti.png", (256, 128)),
        ("pill_crimson", "pbr_key_pill_crimson.png", (256, 128)),
        ("circle_noir", "pbr_key_circle_noir.png", (128, 128)),
        ("pill_noir", "pbr_key_pill_noir.png", (256, 128)),
        ("pill_wine", "pbr_key_pill_wine.png", (256, 128)),
        ("circle_leica", "pbr_key_circle_leica.png", (128, 128)),
        ("pill_leica", "pbr_key_pill_leica.png", (256, 128)),
        ("pill_amber", "pbr_key_pill_amber.png", (256, 128)),
        ("slot_day", "pbr_slot_unit.png", (48, 114)),
        ("slot_night", "pbr_slot_unit_night.png", (48, 114)),
        ("steel_rod", "pbr_steel_rod.png", (20, 180)),
        ("brass_rod", "pbr_brass_rod.png", (20, 180)),
        ("clamp_day", "pbr_carriage_clamp.png", (180, 124)),
        ("clamp_night", "pbr_carriage_clamp_night.png", (180, 124)),
    ]
    bundle = {}
    total_chars = 0
    for key, fname, size in specs:
        im = Image.open(os.path.join(OUT_DIR, fname)).convert("RGBA").resize(size, Image.Resampling.LANCZOS)
        buf = io.BytesIO()
        im.save(buf, format="WEBP", quality=86, method=6)
        b64 = "data:image/webp;base64," + base64.b64encode(buf.getvalue()).decode("ascii")
        bundle[key] = b64
        total_chars += len(b64)
    out_json = os.path.join(SCRATCH_DIR, "web_sprites_b64.json")
    with open(out_json, "w", encoding="utf-8") as f:
        json.dump(bundle, f)
    print(f"Exported {len(bundle)} WebP Base64 sprites to {out_json} (total {total_chars // 1024} KB)")


def main() -> None:
    # 1. Load Image 1 (Olivetti White Acrylic + Braun Crimson Acrylic)
    rgb1 = load_rgb(IMG_OLIVETTI)
    h1, w1 = rgb1.shape[:2]
    print(f"Loaded Olivetti/Crimson sheet: {w1}x{h1}")
    cx_w, cy_w, r_w = detect_circle_in_roi(rgb1, 0, int(h1 * 0.2), w1 // 2, int(h1 * 0.8))
    cx_r, cy_r, r_r = detect_circle_in_roi(rgb1, w1 // 2, int(h1 * 0.2), w1, int(h1 * 0.8))

    key_olivetti_raw = extract_circular_keycap(rgb1, cx_w, cy_w, r_w, 256)
    key_crimson_raw = extract_circular_keycap(rgb1, cx_r, cy_r, r_r, 256)

    # Re-profile to sleek 11.5% thin chrome bezel + smooth flat-concave matte-satin acrylic (matching Video 2!)
    key_olivetti = reprofile_thin_bezel_satin_acrylic(
        key_olivetti_raw, (244.0, 245.0, 248.0), dish_blend=0.58, src_inner_r=0.77, dst_inner_r=0.882, rim_brightness=1.06
    )
    key_crimson = reprofile_thin_bezel_satin_acrylic(
        key_crimson_raw, (232.0, 50.0, 42.0), dish_blend=0.72, src_inner_r=0.77, dst_inner_r=0.882, rim_brightness=1.06
    )
    save_rgba(key_olivetti, "pbr_key_circle_olivetti.png")
    save_rgba(key_crimson, "pbr_key_circle_crimson.png")

    # 2. Load Image 2 (Remington Charcoal, Wine-Red, Leica Obsidian-Brass)
    rgb2 = load_rgb(IMG_DARK)
    h2, w2 = rgb2.shape[:2]
    print(f"Loaded Dark/Leica sheet: {w2}x{h2}")
    cx_n, cy_n, r_n = detect_circle_in_roi(rgb2, 0, 0, w2 // 2, int(h2 * 0.55))
    cx_wn, cy_wn, r_wn = detect_circle_in_roi(rgb2, w2 // 2, 0, w2, int(h2 * 0.55))
    cx_l, cy_l, r_l = detect_circle_in_roi(rgb2, int(w2 * 0.2), int(h2 * 0.45), int(w2 * 0.8), h2)

    key_noir_raw = extract_circular_keycap(rgb2, cx_n, cy_n, r_n, 256)
    key_wine_raw = extract_circular_keycap(rgb2, cx_wn, cy_wn, r_wn, 256)
    key_leica_raw = extract_circular_keycap(rgb2, cx_l, cy_l, r_l, 256)

    key_noir = reprofile_thin_bezel_satin_acrylic(
        key_noir_raw, (39.0, 42.0, 47.0), dish_blend=0.52, src_inner_r=0.79, dst_inner_r=0.882, rim_brightness=1.05
    )
    key_wine = reprofile_thin_bezel_satin_acrylic(
        key_wine_raw, (124.0, 26.0, 41.0), dish_blend=0.62, src_inner_r=0.79, dst_inner_r=0.882, rim_brightness=1.05
    )
    key_leica = reprofile_thin_bezel_satin_acrylic(
        key_leica_raw, (33.0, 37.0, 44.0), dish_blend=0.48, src_inner_r=0.79, dst_inner_r=0.882, rim_brightness=1.04
    )
    key_amber = reprofile_thin_bezel_satin_acrylic(
        synthesize_amber_brass_keycap(key_leica_raw, key_crimson_raw),
        (206.0, 68.0, 34.0), dish_blend=0.68, src_inner_r=0.79, dst_inner_r=0.882, rim_brightness=1.04
    )

    save_rgba(key_noir, "pbr_key_circle_noir.png")
    save_rgba(key_wine, "pbr_key_circle_wine.png")
    save_rgba(key_leica, "pbr_key_circle_leica.png")
    save_rgba(key_amber, "pbr_key_circle_amber.png")

    # 3. Synthesize Zero-Seam 512x256 3-Slice Stadium Pills for all 6 keycap materials
    for tag, arr in [
        ("olivetti", key_olivetti),
        ("crimson", key_crimson),
        ("noir", key_noir),
        ("wine", key_wine),
        ("leica", key_leica),
        ("amber", key_amber),
    ]:
        save_rgba(synthesize_stadium_pill(arr, 512), f"pbr_key_pill_{tag}.png")

    # 4. Synthesize Cash-Register Rounded-Square PBR Keycaps for Retro 9-Key T9
    for tag, arr in [("olivetti", key_olivetti), ("noir", key_noir), ("leica", key_leica)]:
        save_rgba(synthesize_rounded_square(arr, 300, 240, 52.0), f"pbr_key_sq_{tag}.png")

    # 5. Extract CNC Comb Slot, Brushed Steel Wire Rod, Stamped Metal Spring Clamp, & Micro-Grain
    rgb3 = load_rgb(IMG_HARDWARE)
    extract_hardware_sprites(rgb3)

    # 6. Pre-bake Studio Softbox Multi-Radius Gaussian Shadow Sprites
    save_rgba(bake_softbox_shadow("circle", 256, 256, 48, pressed=False), "pbr_shadow_circle_rest.png")
    save_rgba(bake_softbox_shadow("circle", 256, 256, 48, pressed=True), "pbr_shadow_circle_pressed.png")
    save_rgba(bake_softbox_shadow("pill", 512, 256, 48, pressed=False), "pbr_shadow_pill_rest.png")
    save_rgba(bake_softbox_shadow("pill", 512, 256, 48, pressed=True), "pbr_shadow_pill_pressed.png")
    save_rgba(bake_softbox_shadow("sq", 300, 240, 44, pressed=False), "pbr_shadow_sq_rest.png")
    save_rgba(bake_softbox_shadow("sq", 300, 240, 44, pressed=True), "pbr_shadow_sq_pressed.png")

    build_contact_sheet()
    export_web_demo_sprites()
    print("All refined thin-bezel PBR sprites and web assets built successfully!")


if __name__ == "__main__":
    main()
