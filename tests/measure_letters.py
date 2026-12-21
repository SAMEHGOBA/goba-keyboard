#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""How big can an Arabic letter actually get before the app's overflow guard shrinks it back?

The app draws a letter at rowHeight * 0.46 (rowHeight = 50dp), then runs
    while (measureText(label) > keyWidth - gap*4) size -= 1dp
with gap = 2.5dp, so the usable text width is keyWidth - 10dp.
Measured with Noto Naskh Arabic UI, the closest match here to Android's Arabic default.
"""
from PIL import ImageFont, ImageDraw, Image

DENS = 4          # measure at high resolution for accuracy
F = '/usr/share/fonts/truetype/noto/NotoNaskhArabicUI-Regular.ttf'
LETTERS = list("ذضصثقفغعهخحجد") + list("شسيبلاتنمكط") + list("ئءؤرلاىةوزظ") + ["لا"]
BASE = 23.0       # dp: 50dp row * 0.46

def font(dp_size):
    return ImageFont.truetype(F, int(round(dp_size * DENS)))

def ink(ch, dp_size):
    """Ink box of one letter in dp (width, height)."""
    img = Image.new('L', (600, 400), 0)
    dr = ImageDraw.Draw(img)
    f = font(dp_size)
    dr.text((200, 200), ch, font=f, fill=255, anchor='mm', direction='rtl', language='ar')
    box = img.getbbox()
    if not box:
        return (0.0, 0.0)
    return ((box[2] - box[0]) / DENS, (box[3] - box[1]) / DENS)

print(f'{"key width":>10} {"usable":>7} {"scale":>6} {"font dp":>8} {"widest letter":>14} {"ink w":>6} {"ink h":>6} {"fit":>5}')
for keyw in (27.2, 29.5, 32.2):
    usable = keyw - 10.0
    for scale in (100, 115, 130):
        size = BASE * scale / 100.0
        widths = [(ink(ch, size)[0], ch) for ch in LETTERS]
        widths.sort(reverse=True)
        widest, ch = widths[0]
        h = ink(ch, size)[1]
        fit = sum(1 for w, _ in widths if w <= usable)
        print(f'{keyw:10.1f} {usable:7.1f} {scale:5d}% {size:8.1f} {ch:>14} {widest:6.1f} {h:6.1f} {fit:3d}/{len(LETTERS)}')

print()
print('the five widest letters at 100% and at 130%:')
for scale in (100, 130):
    size = BASE * scale / 100.0
    widths = sorted(((ink(ch, size)[0], ch, ink(ch, size)[1]) for ch in LETTERS), reverse=True)[:5]
    print(f'  {scale}% (font {size:.1f}dp): ' + ', '.join(f'{ch} {w:.1f}dp' for w, ch, _ in widths))

print()
print('letter height against key height (50dp row, 27.2dp key):')
for scale in (100, 115, 130):
    size = BASE * scale / 100.0
    hs = [ink(ch, size)[1] for ch in LETTERS]
    print(f'  {scale}%: glyph height {min(hs):.1f}-{max(hs):.1f}dp of a 50dp row '
          f'({min(hs)/50*100:.0f}%-{max(hs)/50*100:.0f}%)')
