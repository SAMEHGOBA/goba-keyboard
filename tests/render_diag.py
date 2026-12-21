#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Renders the diagnostics screen (DiagActivity) the way its code lays it out.

This is not a device screenshot: no emulator is available here. It is drawn from the same
numbers the Java uses (dp/sp values, paddings, margins, colours, text sizes) and the same
strings read out of DiagActivity.java, so it shows the real composition of the screen.
"""
import re
from PIL import Image, ImageDraw, ImageFont

SRC = '/home/sandbox/miftah/app/src/main/java/com/miftah/keyboard/DiagActivity.java'
DENS = 2.625          # 420 dpi phone
W = 1080              # screen width in px
AR = '/usr/share/fonts/truetype/noto/NotoSansArabicUI-Regular.ttf'
ARB = '/usr/share/fonts/truetype/noto/NotoSansArabicUI-Bold.ttf'
MONO = '/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf'

BG = '#0F1216'
CARD = '#1B2129'
TEXT = '#E9EEF4'
SUB = '#9BA6B4'
ACCENT = '#2DD4BF'
STATUS = '#0F766E'

def px(v):            # dp -> px
    return int(round(v * DENS))

def sp(v):            # sp -> px (font size)
    return int(round(v * DENS))

def font(path, size):
    return ImageFont.truetype(path, size)

def strings():
    """The Arabic strings exactly as they are in the Java source."""
    s = open(SRC, encoding='utf-8').read()
    note = re.search(r'TextView note = text\("(.*?)", 12\.5f', s, re.S).group(1)
    note = note.replace('"\n                + "', '')
    title = re.search(r'text\("التشخيص", 19', s)
    send = re.search(r'send\.setText\("(.*?)"\)', s).group(1)
    clear = re.search(r'clear\.setText\("(.*?)"\)', s).group(1)
    back = re.search(r'text\("(رجوع)", 14', s).group(1)
    return dict(note=note, title='التشخيص', send=send, clear=clear, back=back)

REPORT = open('/tmp/diag_sample.txt', encoding='utf-8').read().rstrip('\n')

def wrap_rtl(draw, txt, f, maxw):
    words, lines, cur = txt.split(' '), [], ''
    for w in words:
        t = (cur + ' ' + w).strip()
        if draw.textlength(t, font=f, direction='rtl', language='ar') <= maxw:
            cur = t
        else:
            if cur:
                lines.append(cur)
            cur = w
    if cur:
        lines.append(cur)
    return lines

def render(full=False):
    st = strings()
    H = 2160 if not full else 4200
    img = Image.new('RGB', (W, H), BG)
    dr = ImageDraw.Draw(img)
    dr.rectangle([0, 0, W, px(24)], fill=STATUS)          # status bar
    # banner: everything below is sample data (main's rule, Dec 20)
    ban_h = px(30)
    dr.rectangle([0, px(24), W, px(24) + ban_h], fill='#7C2D12')
    bf2 = font(ARB, sp(12))
    dr.text((W // 2, px(24) + ban_h // 2), 'بيانات عيّنة: مفيش كراش حقيقي ولا عمليات حقيقية',
            font=bf2, fill='#FED7AA', anchor='mm', direction='rtl', language='ar')

    y = px(24) + ban_h
    # ---- top bar: back on the right (RTL), title next to it
    bar_top = y + px(8)
    back_f = font(ARB, sp(14))
    title_f = font(ARB, sp(19))
    pad_r = px(16) + px(14)                                # 16 outer + 14 right padding of the label
    bw = dr.textlength(st['back'], font=back_f, direction='rtl', language='ar')
    dr.text((W - pad_r, bar_top + px(8)), st['back'], font=back_f, fill=ACCENT,
            anchor='ra', direction='rtl', language='ar')
    dr.text((W - pad_r - bw - px(20), bar_top + px(6)), st['title'], font=title_f, fill=TEXT,
            anchor='ra', direction='rtl', language='ar')
    y = bar_top + max(px(8) * 2 + sp(14) * 1.6, sp(19) * 1.6) + px(6)

    # ---- note
    note_f = font(AR, sp(12.5))
    nx0, nx1 = px(18), W - px(18)
    ny = y + px(2)
    for line in wrap_rtl(dr, st['note'], note_f, nx1 - nx0):
        dr.text((nx1, ny), line, font=note_f, fill=SUB, anchor='ra', direction='rtl', language='ar')
        ny += int(sp(12.5) * 1.45)
    y = ny + px(10)

    # ---- two outlined buttons come first (v2.37 order)
    cx0, cx1 = px(12), W - px(12)
    by = y + px(6)
    for label in (st['send'], st['clear']):
        h = px(40)
        dr.rounded_rectangle([cx0, by, cx1, by + h], radius=px(20), outline=ACCENT, width=max(2, px(0.6)))
        bf = font(ARB, sp(15))
        dr.text(((cx0 + cx1) // 2, by + h // 2), label, font=bf, fill=ACCENT,
                anchor='mm', direction='rtl', language='ar')
        by += h + px(6)

    # ---- report card
    cy0 = by + px(4)
    pad_in = px(12)
    mono_f = font(MONO, sp(11.5))
    lh = int(sp(11.5) * 1.30)
    # Android wraps a TextView; do the same so the render shows what the phone shows
    inner = (cx1 - cx0) - pad_in * 2
    lines = []
    for raw in REPORT.split('\n'):
        if raw == '':
            lines.append('')
            continue
        cur = ''
        for ch in raw:
            if dr.textlength(cur + ch, font=mono_f) <= inner:
                cur += ch
            else:
                lines.append(cur)
                cur = ch
        lines.append(cur)
    card_h = pad_in * 2 + lh * len(lines)
    cy1 = cy0 + card_h
    dr.rounded_rectangle([cx0, cy0, cx1, cy1], radius=px(12), fill=CARD)
    ty = cy0 + pad_in
    for line in lines:
        if ty + lh > H and not full:
            break
        dr.text((cx0 + pad_in, ty), line, font=mono_f, fill=TEXT)   # LTR
        ty += lh

    return img

if __name__ == '__main__':
    render(False).save('/downloads/diag-2.37-sample-screen.png')
    render(True).save('/downloads/diag-2.37-sample-full.png')
    print('wrote /downloads/diag-2.37-sample-screen.png and /downloads/diag-2.37-sample-full.png')
