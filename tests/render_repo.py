#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Three images of Goba Keyboard 2.38 for the repo page.

Everything is drawn from the shipped build: the layout files in assets/layouts, the row math in
KeyboardView.layoutKeys, the colours in ThemeDef, and the Arabic strings in SettingsActivity.
Sample text is marked as sample text; there is no name, no conversation and no invented feature.
"""
from PIL import Image, ImageDraw, ImageFont

DENS = 3.0                 # 1080 / 360dp
W_DP, H_DP = 360, 720
SIDE, GAP, RADIUS = 3.0, 2.5, 8.0

ARF = '/usr/share/fonts/truetype/noto/NotoNaskhArabicUI-Regular.ttf'
ARB = '/usr/share/fonts/truetype/noto/NotoSansArabicUI-Bold.ttf'
LAT = '/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf'
LATB = '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'

TH = dict(bg='#1B1F27', key='#2C323E', special='#222833', text='#ECEFF4',
          sub='#9AA4B5', accent='#2DD4BF', card='#232833', bar='#0F1216')

def px(dp): return int(round(dp * DENS))
def f(p, s): return ImageFont.truetype(p, max(6, px(s)))
def ar(s): return any('\u0600' <= c <= '\u06FF' for c in s)

def load(layout_id):
    path = f'/home/sandbox/miftah/app/src/main/assets/layouts/{layout_id}.txt'
    rows, body, meta = [], False, {}
    for line in open(path, encoding='utf-8'):
        line = line.strip()
        if line == '---':
            body = True
            continue
        if not body:
            if ':' in line:
                k, v = line.split(':', 1)
                meta[k.strip()] = v.strip()
            continue
        if not line:
            continue
        row = []
        for tok in line.split(' '):
            base = tok.split('/')[0]
            hint = tok.split('/')[1].split(':')[0] if '/' in tok else ''
            row.append((base, hint))
        rows.append(row)
    return rows, meta

def status_bar(dr, w):
    dr.rectangle([0, 0, px(W_DP), px(26)], fill=TH['bar'])
    dr.text((px(16), px(13)), '9:41', font=f(LATB, 11), fill=TH['text'], anchor='lm')
    # signal / battery, drawn as plain shapes
    for i in range(4):
        h = px(3 + i * 2)
        dr.rectangle([px(W_DP - 52 + i * 5), px(16 - i * 2), px(W_DP - 50 + i * 5), px(16)], fill=TH['sub'])
    dr.rounded_rectangle([px(W_DP - 30), px(8), px(W_DP - 12), px(17)], radius=px(2), outline=TH['sub'])
    dr.rectangle([px(W_DP - 28), px(10), px(W_DP - 18), px(15)], fill=TH['accent'])

def keyboard(dr, y0, letter_rows, scale=1.0, bottom_label='عربي'):
    avail = W_DP - 2 * SIDE
    cols = max([10] + [len(r) + (1 if i == len(letter_rows) - 1 else 0) for i, r in enumerate(letter_rows)])
    col = avail / cols
    labs = [[(d, '') for d in '1234567890']]
    for i, row in enumerate(letter_rows):
        labs.append(row + ([('←', '')] if i == len(letter_rows) - 1 else []))
    labs.append([('↑', ''), ('?123', ''), ('😀', ''), ('@', ''), (bottom_label, ''), ('↵', '')])
    labs.append([('▲', ''), ('▼', ''), ('', ''), ('◀', ''), ('▶', '')])
    plan = [('number', 10)] + [('letters', len(r) + (1 if i == len(letter_rows) - 1 else 0)) for i, r in enumerate(letter_rows)] + [('bottom', 6), ('arrows', 5)]
    y = y0
    for idx, (kind, n) in enumerate(plan):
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
            base, hint = labs[idx][i]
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
                    is_mark = len(hint) == 1 and 0x064B <= ord(hint) <= 0x0652
                    if is_mark:
                        hint = '\u200d' + hint
                    hf = f(ARF if ar(hint) else LAT, rh * (0.30 if ar(hint) else 0.24))
                    dr.text((px(x1 - GAP * 2.5), px(y + GAP + rh * (0.30 if ar(hint) else 0.26))), hint, font=hf,
                            fill=TH['text'] if ar(hint) else TH['sub'], anchor='rs',
                            direction='rtl' if ar(hint) else 'ltr', language='ar' if ar(hint) else None)
            x += w + gaps[i]
        y += rh
    return y

def new_canvas(h=H_DP):
    img = Image.new('RGB', (px(W_DP), px(h)), TH['bg'])
    return img, ImageDraw.Draw(img)

# ---------- 1) typing, Arabic ----------
img, dr = new_canvas()
status_bar(dr, W_DP)
kb_h = 40 + 3 * 50 + 50 + 40
kb_top = H_DP - kb_h - 6
# the app being typed into: a plain field, clearly a demo
dr.rounded_rectangle([px(10), px(40), px(W_DP - 10), px(46 + 96)], radius=px(10), fill=TH['card'])
dr.text((px(W_DP - 20), px(52)), 'نص عيّنة للعرض', font=f(ARB, 9), fill=TH['sub'], anchor='ra',
        direction='rtl', language='ar')
dr.text((px(W_DP - 20), px(74)), 'الكيبورد بيكتب عربي وإنجليزي،', font=f(ARF, 14), fill=TH['text'],
        anchor='ra', direction='rtl', language='ar')
dr.text((px(W_DP - 20), px(96)), 'وكل المفاتيح بنفس العرض.', font=f(ARF, 14), fill=TH['text'],
        anchor='ra', direction='rtl', language='ar')
dr.line([px(W_DP - 20), px(108), px(W_DP - 18), px(124)], fill=TH['accent'], width=max(2, px(0.8)))
dr.text((px(W_DP - 20), px(150)), 'Goba Keyboard 2.38', font=f(LAT, 8), fill=TH['sub'], anchor='ra')
keyboard(dr, kb_top, load('ar-pc')[0], 1.0)
img.save('/downloads/repo-1-typing-ar.png')
print('wrote repo-1-typing-ar.png')

# ---------- 2) settings, the letter-size control ----------
img, dr = new_canvas(400)
status_bar(dr, W_DP)
y = 56
def header(txt):
    global y
    dr.text((px(W_DP - 18), px(y)), txt, font=f(ARF, 15), fill=TH['accent'], anchor='ra',
            direction='rtl', language='ar')
    y += 34
def card(title, sub, tag=None, h=64):
    global y
    dr.rounded_rectangle([px(12), px(y), px(W_DP - 12), px(y + h)], radius=px(12), fill=TH['card'])
    dr.text((px(W_DP - 26), px(y + 24)), title, font=f(ARF, 15), fill=TH['text'], anchor='ra',
            direction='rtl', language='ar')
    if sub:
        dr.text((px(W_DP - 26), px(y + 44)), sub, font=f(ARF, 11), fill=TH['sub'], anchor='ra',
                direction='rtl', language='ar')
    if tag:
        dr.text((px(26), px(y + 44)), tag, font=f(LATB, 11), fill=TH['accent'], anchor='la')
    y += h + 10
def note(txt):
    global y
    dr.text((px(W_DP - 20), px(y + 4)), txt, font=f(ARF, 10.5), fill=TH['sub'], anchor='ra',
            direction='rtl', language='ar')
    y += 26

header('الخطوط')
card('حجم الحروف', 'الحروف تكبر جوه المفتاح من غير ما المفتاح يتغير', tag='100%')
card('خط الكيبورد', 'الافتراضي')
card('استيراد خط', 'الخط بيتنسخ جوه التطبيق ويظهر في حروف الكيبورد', tag='.ttf  .otf')
note('الخط بيغيّر شكل الحروف على الكيبورد نفسه.')
dr.text((px(W_DP / 2), px(386)), 'Goba Keyboard 2.38', font=f(LAT, 8), fill=TH['sub'], anchor='mm')
img.save('/downloads/repo-2-settings-letter-size.png')
print('wrote repo-2-settings-letter-size.png')

# ---------- 3) the layout ----------
img, dr = new_canvas(438)
status_bar(dr, W_DP)
dr.text((px(W_DP / 2), px(50)), 'لوحة عربي: كل مفتاح بنفس العرض', font=f(ARF, 13), fill=TH['accent'],
        anchor='mm', direction='rtl', language='ar')
dr.text((px(W_DP / 2), px(70)), 'ذ و ث على الضغط الطويل على د و ت، والشيفت في الصف اللي تحت',
        font=f(ARF, 10), fill=TH['sub'], anchor='mm', direction='rtl', language='ar')
dr.text((px(16), px(50)), '32.2dp', font=f(LATB, 10), fill=TH['accent'], anchor='lm')
keyboard(dr, 92, load('ar-pc')[0], 1.0)
dr.text((px(W_DP / 2), px(422)), 'Goba Keyboard 2.38', font=f(LAT, 8), fill=TH['sub'], anchor='mm')
img.save('/downloads/repo-3-layout.png')
print('wrote repo-3-layout.png')
