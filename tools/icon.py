"""Dibuja el icono del mod: horizonte en ruinas al atardecer. Uso: python3 tools/icon.py"""
import random
import struct
import zlib
from pathlib import Path

R = random.Random(7)
N = 64
px = {}
sky = [(38, 34, 58), (72, 48, 74), (122, 66, 78), (178, 92, 74), (222, 132, 78), (240, 176, 98)]
for y in range(N):
    q = y / 46 * (len(sky) - 1)
    for x in range(N):
        i = min(len(sky) - 1, int(q + ((x + y) % 2) * .5))
        px[x, y] = sky[i]
for y in range(N):
    for x in range(N):
        if (x - 44) ** 2 + (y - 32) ** 2 <= 64: px[x, y] = (255, 226, 150)


def tower(x0, w, top, base, col, lit, broken=0, skew=0):
    for x in range(w):
        t = top + (R.randint(0, broken) if broken else 0) + (x * skew)
        for y in range(int(t), N):
            c = col if x > 1 else tuple(int(v * 1.25) for v in col)
            if x > 1 and x < w - 1 and x % 3 != 0 and y % 4 in (1, 2) and y > t + 1:
                c = lit if R.random() < .1 else tuple(int(v * .55) for v in col)
            if 0 <= x0 + x < N: px[x0 + x, y] = c


tower(2, 11, 26, 0, (74, 58, 78), (255, 200, 110), 3)
tower(50, 12, 22, 0, (70, 54, 74), (255, 200, 110), 4)
tower(24, 10, 12, 0, (58, 50, 70), (255, 206, 120), 5)
tower(12, 13, 30, 0, (46, 44, 60), (255, 206, 120), 2)
tower(35, 13, 24, 0, (44, 42, 58), (255, 206, 120), 0, 1.0)
# grúa
for y in range(4, 16): px[27, y] = (222, 170, 54)
for x in range(20, 40): px[x, 5] = (222, 170, 54)
for y in range(6, 11): px[37, y] = (40, 38, 50)
# calle, hiedra y arbustos
for x in range(N):
    h = 56 + (1 if x % 7 < 3 else 0)
    for y in range(h, N): px[x, y] = (40, 42, 48) if (x + y * 3) % 11 else (56, 58, 64)
for x in range(4, 60, 9):
    for k in range(4): px[x + k, 60] = (226, 184, 72)
for _ in range(46):
    x, y = R.choice([(R.randint(2, 62), R.randint(52, 57)), (R.randint(13, 24), R.randint(31, 50)), (R.randint(24, 33), R.randint(16, 30))])
    for dx, dy in ((0, 0), (1, 0), (0, 1), (1, 1), (0, -1)):
        if 0 <= x + dx < N and y + dy < 58: px[x + dx, y + dy] = R.choice([(62, 104, 52), (80, 128, 60), (48, 84, 46)])
out = Path(__file__).resolve().parent.parent
K = 4
rows = b"".join(b"\0" + bytes(min(255, v) for x in range(N * K) for v in px[x // K, y // K]) for y in range(N * K))


def chunk(t, d): return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))


(out / "src/main/resources/fallencities.png").write_bytes(
    b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", N * K, N * K, 8, 2, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b""))
