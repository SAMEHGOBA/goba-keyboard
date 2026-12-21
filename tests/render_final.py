#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
The shipped 2.38 keyboard, drawn from its own layout files and its own row math.

11-column grid for Arabic (shift on the bottom row, ذ on long-press of د, ث on long-press of ت),
10 columns for English, and the letter-size setting at 100% and 130%.
"""
from PIL import Image, ImageDraw, ImageFont

DENS = 2.0
W_DP = 360
SIDE = 3.0
GAP = 2.5
RADIUS = 8.0

ARF = '/usr/share/fonts/truetype/noto/NotoNaskhArabicUI-Regular.ttf'
ARB = '/usr/share/fonts/truetype/noto/NotoSansArabicUI-Bold.ttf'
LAT = '/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf'
LATB = '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'
TH = dict(bg='#1B1F27', key='#2C323E', special='#222833', text='#ECEFF4', sub='#9AA4B5', accent='#2DD4BF')

def px(dp): return int(round(dp * DENS))
def f(p, s): return ImageFont.truetype(p, max(6, px(s)))
def ar(s): return any('\u0600' <= c <= '\u06FF' for c in s)

def load(layout_id):
    path = f'/home/sandbox/miftah/app/src/main/assets/layouts/{layout_id}.txt'
    rows, body = [], False
    for line in open(path, encoding='utf-8'):
        line = line.strip()
        if line == '---':
            body = True
            continue
        if not body or not line:
            continue
        row = []
        for tok in line.split(' '):
            base = tok.split('/')[0]
            hint = tok.split('/')[1].split(':')[0] if '/' in tok else ''
            alts = tok.split(':')[1:] if ':' in tok else []
            row.append((base, hint, alts))
        rows.append(row)
    return rows

def plan(letter_rows):
    """(kind, keycount) per row, in draw order: number, letters..., bottom, arrows."""
    p = [('number', 10)]
    for i, row in enumerate(letter_rows):
        p.append(('letters', len(row) + (1 if i == len(letter_rows) - 1 else 0)))
    p.append(('bottom', 6))                      # shift ?123 emoji @ space enter
    p.append(('arrows', 5))
    return p

def cols_for(letter_rows):
    return max([10] + [len(r) + (1 if i == len(letter_rows) - 1 else 0) for i, r in enumerate(letter_rows)])

def draw(dr, y0, letter_rows, scale):
    avail = W_DP - 2 * SIDE
    cols = cols_for(letter_rows)
    col = avail / cols
    labs = [[(d, '', []) for d in '1234567890']]
    for i, row in enumerate(letter_rows):
        labs.append(row + ([('←', '', [])] if i == len(letter_rows) - 1 else []))
    labs.append([('↑', '', []), ('?123', '', []), ('😀', '', []), ('@', '', []), ('عربي', '', []), ('↵', '', [])])
    labs.append([('▲', '', []), ('▼', '', []), ('', '', []), ('◀', '', []), ('▶', '', [])])
    y = y0
    for idx, (kind, n) in enumerate(plan(letter_rows)):
        rh = 40.0 if kind in ('number', 'arrows') else 50.0
        if kind == 'arrows':
            widths = [avail / 4.0] * 5
            widths[2] = 0.0
            gaps = [0.0] * 5
        elif kind == 'bottom':
            widths = [col] * 5 + [col * (cols - 5)]
            gaps = [0.0] * 6
        else:
            widths = [col] * n
            left = avail - col * n
            gaps = ([left / (n - 1)] * (n - 1) + [0.0]) if (n > 1 and left > 0) else [0.0] * n
        x = SIDE
        for i in range(n):
            w = widths[i]
            base, hint, alts = labs[idx][i]
            x1 = x + w
            if base:
                special = kind in ('bottom', 'arrows')
                dr.rounded_rectangle([px(x + GAP), px(y + GAP), px(x1 - GAP), px(y + rh - GAP)],
                                     radius=px(RADIUS), fill=TH['special'] if special else TH['key'])
                size = rh * (0.34 if special or base in ('↑', '←') else 0.46) * scale
                font = f(ARF if ar(base) else LAT, size)
                while dr.textlength(base, font=font) > px(w - 10) and size > 8:
                    size -= 1
                    font = f(ARF if ar(base) else LAT, size)
                dr.text((px((x + x1) / 2), px(y + rh / 2)), base, font=font, fill=TH['text'], anchor='mm',
                        direction='rtl' if ar(base) else 'ltr', language='ar' if ar(base) else None)
                if hint and kind == 'letters':
                    hf = f(ARF if ar(hint) else LAT, rh * (0.30 if ar(hint) else 0.24))
                    dr.text((px(x1 - GAP * 2.5), px(y + GAP + rh * 0.16)), hint, font=hf,
                            fill=TH['text'] if ar(hint) else TH['sub'], anchor='ra',
                            direction='rtl' if ar(hint) else 'ltr', language='ar' if ar(hint) else None)
            x += w + gaps[i]
        y += rh
    return y

def panel(title, tag, sub, letter_rows, scale):
    H = 52 + 40 + 50 * len(letter_rows) + 50 + 40 + 8
    img = Image.new('RGB', (px(W_DP), px(H)), TH['bg'])
    dr = ImageDraw.Draw(img)
    dr.text((px(W_DP / 2), px(14)), title, font=f(ARB, 13), fill=TH['accent'], anchor='mm',
            direction='rtl', language='ar')
    dr.text((px(W_DP - SIDE), px(14)), tag, font=f(LATB, 9), fill=TH['sub'], anchor='rm')
    dr.text((px(W_DP / 2), px(32)), sub, font=f(ARF if ar(sub) else LAT, 10), fill=TH['sub'], anchor='mm',
            direction='rtl' if ar(sub) else 'ltr', language='ar' if ar(sub) else None)
    draw(dr, 52, letter_rows, scale)
    return img

def stack(imgs, path, caption):
    w = max(i.width for i in imgs)
    cap = px(24)
    h = sum(i.height for i in imgs) + 10 * (len(imgs) - 1) + cap
    out = Image.new('RGB', (w, h), '#0B0D11')
    dr = ImageDraw.Draw(out)
    y = 0
    for i in imgs:
        out.paste(i, (0, y))
        y += i.height + 10
    dr.text((w // 2, h - cap // 2), caption, font=f(ARB, 9), fill='#FBBF24', anchor='mm',
            direction='rtl', language='ar')
    out.save(path)
    print('wrote', path, out.size)

AR_ROWS = load('ar-pc')
EN_ROWS = load('en')

stack([panel('عربي', 'AR  100%', 'مرحبا إزيك عامل إيه النهاردة', AR_ROWS, 1.0),
       panel('عربي', 'AR  130%', 'مرحبا إزيك عامل إيه النهاردة', AR_ROWS, 1.3),
       panel('إنجليزي', 'EN  100%', 'the quick brown fox jumps', EN_ROWS, 1.0),
       panel('إنجليزي', 'EN  130%', 'the quick brown fox jumps', EN_ROWS, 1.3)],
      '/downloads/keys-2.38-final.png',
      'أرقام محسوبة من كود التطبيق، والنص فوق للتوضيح')
