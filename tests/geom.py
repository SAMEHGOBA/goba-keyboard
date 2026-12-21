#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Real key widths from the code's own math (KeyboardView.layoutKeys), today vs proposed grids."""

SIDE = 3.0            # dp, layoutKeys: side = dp(3)
GAP = 2.5             # dp, onDraw: gap = dp(2.5) between key rects

def rows_for(layout_rows, number_row=True, arrow_row=True):
    """Weights exactly as KeyboardView.rebuild builds them."""
    out = []
    if number_row:
        out.append(('number', [1.0] * 10))
    n = len(layout_rows)
    for i, cnt in enumerate(layout_rows):
        last = (i == n - 1 and n >= 3)
        ws = []
        if last:
            ws.append(1.4)                      # shift
        ws += [1.0] * cnt
        if last:
            ws.append(1.4)                      # delete
        out.append(('letters', ws))
    out.append(('bottom', [1.0, 0.85, 0.8, 7.0, 1.25]))   # ?123 emoji @ space enter
    if arrow_row:
        out.append(('arrows', [1.0, 1.0, 0.4, 1.0, 1.0]))
    return out

def today(layout_rows, width_dp, **kw):
    avail = width_dp - 2 * SIDE
    res = []
    for name, ws in rows_for(layout_rows, **kw):
        tw = sum(ws)
        res.append((name, [avail * w / tw for w in ws]))
    return res

def grid(layout_rows, cols, width_dp, **kw):
    """Every key is one column; the space bar takes the rest; shorter rows spread leftover as gaps."""
    avail = width_dp - 2 * SIDE
    col = avail / cols
    res = []
    for name, ws in rows_for(layout_rows, **kw):
        n = len(ws)
        if name == 'bottom':
            # ?123 emoji @ [space] enter -> space spans the remaining columns
            span = cols - (n - 1)
            widths = [col, col, col, col * span, col]
            leftover = avail - sum(widths)
        else:
            widths = [col] * n
            leftover = avail - sum(widths)
        gaps = leftover / (n - 1) if n > 1 else 0.0
        res.append((name, widths, gaps))
    return res

def show(title, layout_name, layout_rows, widths):
    print(title)
    for w in widths:
        if len(w) == 2:
            name, ks = w
            print(f"  {name:8s} {len(ks):2d} keys, each {ks[0]:5.1f}dp  (min {min(ks):.1f}, max {max(ks):.1f})")
        else:
            name, ks, g = w
            print(f"  {name:8s} {len(ks):2d} keys, each {ks[0]:5.1f}dp, gap {g:4.1f}dp")
    print()

for width in (360, 400):
    print('=' * 70)
    print(f'SCREEN WIDTH {width}dp   (avail {width - 2 * SIDE:.0f}dp after the 3dp side margins)')
    print('=' * 70)
    print('TODAY — Arabic PC layout (13/11/10 rows):')
    show('', 'ar-pc', [13, 11, 10], today([13, 11, 10], width))
    print('TODAY — English layout (10/9/7 rows):')
    show('', 'en', [10, 9, 7], today([10, 9, 7], width))

    print('PROPOSAL A — one column width, 13 columns, nothing moves:')
    show('', 'ar-pc', [13, 11, 10], grid([13, 11, 10], 13, width))
    print('PROPOSAL B — one column width, 12 columns, one symbol moves to long-press:')
    show('', 'ar-pc', [12, 11, 10], grid([12, 11, 10], 12, width))
    print('PROPOSAL C — one column width, 11 columns, two symbols move to long-press:')
    show('', 'ar-pc', [11, 11, 10], grid([11, 11, 10], 11, width))
    print()
