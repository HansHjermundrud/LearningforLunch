"""Draw the village cast from their palettes on Minecraft 1.21.1 villager UVs.

Run with Python 3. No image inputs or optional dependencies.
"""
from pathlib import Path
import json
import random
import struct
import zlib

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/vecino"
PALETTES = {
    # complexion, hair, iris, garment
    "mine_ines_01": ("efaa77", "743822", "604022", "313544"),
    "baker": ("f6b488", "e8dfcf", "5b7152", "b5856a"),
    "guard": ("b26745", "281a22", "332538", "42558a"),
    "thief": ("ec9c67", "3a2a2b", "77512f", "324642"),
    "farmer": ("995132", "593626", "372538", "ab71aa"),
    "trader": ("ba6946", "302123", "465944", "924630"),
    "parody": ("f8bc85", "cfc1b5", "41629c", "452750"),
    "potter": ("f7b88e", "a13c24", "55412b", "286864"),
    "musician": ("c57f55", "241921", "3a2824", "c98626"),
    "visitor": ("e6a66f", "a74728", "375636", "215054"),
    "visitor_sailor": ("efa268", "c98243", "3a5344", "244369"),
    "visitor_weaver": ("ac603e", "281e29", "38222d", "822643"),
}


def draw(sheet):
    key = sheet["id"]
    skin, hair, eye, cloth = PALETTES[key]
    accent = sheet["color"][1:]
    rng = random.Random(sheet["seed"])
    rows = [bytearray(256) for _ in range(64)]

    def fill(x, y, width, height, color, shade=0, grain=0):
        rgb = bytes.fromhex(color)
        for line in rows[y:y + height]:
            for u in range(x, x + width):
                delta = shade + rng.randint(-grain, grain)
                line[u * 4:u * 4 + 4] = bytes(max(0, min(255, c + delta)) for c in rgb) + b"\xff"

    # Head, ears, curls and the separate projecting nose.
    fill(8, 0, 8, 8, hair, 6, 10)
    fill(16, 0, 8, 8, skin, -22, 3)
    fill(0, 8, 32, 10, hair, -6, 10)
    fill(8, 10, 8, 8, skin, grain=4)
    for x in range(8, 16):
        fill(x, 9, 1, rng.randint(1, 3), hair, grain=12)
    for x in (5, 16):
        fill(x, 13, 3, 4, skin, -16, 6)
        fill(x + 1, 14, 1, 2, skin, -28)
        if key in ("musician", "visitor_weaver", "potter"):
            fill(x + 1, 16, 1, 2, "ffc65b")
    for x in (9, 13):
        fill(x, 12, 2, 1, hair, -22)
        fill(x, 13, 2, 2, "fff4df")
        fill(x + int(x == 9), 13, 1, 2, eye)
        fill(x, 15, 2, 1, skin, -19)
        if key == "visitor":
            fill(x - 1, 13, 1, 2, "381f24")
            fill(x, 15, 2, 1, "381f24")
    fill(10, 16, 4, 1, "884338")
    fill(24, 0, 8, 6, skin, -14, 5)
    fill(26, 2, 2, 3, skin, 4)
    fill(26, 5, 2, 1, skin, -35)
    if key in ("trader", "visitor_sailor", "parody"):
        fill(8, 15, 8, 2, hair, grain=8)
        fill(11, 16, 2, 1, "492d31")
        if key == "trader":
            fill(8, 17, 8, 1, hair, -12)
            fill(16, 0, 8, 8, hair, grain=9)

    # Sparse hat layer leaves room for profession details.
    hat = {"guard": "304378", "visitor_weaver": "6552a0",
           "farmer": "d9a347", "visitor_sailor": "202e49", "parody": "643069"}.get(key)
    if hat:
        fill(40, 0, 8, 8, hat, grain=7)
        fill(32, 8, 32, 2, hat, grain=8)
        fill(32, 10, 32, 1, hat, -28)
        if key in ("guard", "visitor_sailor"):
            fill(43, 9, 2, 2, "ffd36e")
    elif key in ("baker", "potter", "musician"):
        for x in range(32, 64, 2):
            fill(x, 8, 2, rng.randint(2, 3), hair, 7, 11)

    # Tunic, layered coat, crossed arms, worn boots.
    fill(16, 20, 28, 18, cloth, -9, 7)
    fill(0, 38, 28, 26, cloth, grain=6)
    for x in range(0, 28, 4):
        fill(x, 44, 1, 20, cloth, -14, 4)
    fill(0, 61, 28, 2, accent, -11)
    fill(0, 54, 28, 2, "513633", grain=6)
    fill(9, 54, 2, 2, "e9ab5f")
    fill(44, 22, 16, 12, cloth, grain=7)
    fill(44, 31, 16, 2, accent, grain=5)
    fill(40, 38, 24, 8, skin, -9, 5)
    fill(48, 42, 1, 4, skin, -32)
    fill(0, 22, 16, 16, "353142", grain=5)
    fill(0, 33, 16, 5, "52332b", grain=8)
    fill(0, 33, 16, 1, "82563d")
    fill(4, 36, 4, 1, "98684a", grain=6)
    if key in ("baker", "potter"):
        fill(7, 45, 6, 15, "f0e8cf", grain=6)
        fill(8, 54, 4, 2, accent)
    if key in ("mine_ines_01", "thief", "visitor_weaver"):
        fill(0, 44, 28, 2, accent, grain=8)
        fill(7, 45, 2, 6, accent, -8, 7)
        fill(8, 17, 8, 1, accent, -12)
    if key in ("mine_ines_01", "visitor_weaver"):
        for x in ([23] if key == "mine_ines_01" else [20, 25]):
            for y in range(7):
                fill(x + y % 2, 44 + y, 2, 1, hair, y % 2 * 12, 4)
            fill(x, 51, 2, 1, accent)
    return rows


def encode(rows):
    def chunk(tag, payload):
        return (struct.pack(">I", len(payload)) + tag + payload
                + struct.pack(">I", zlib.crc32(tag + payload)))
    pixels = b"".join(b"\0" + line for line in rows)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 64, 64, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(pixels, 9)) + chunk(b"IEND", b""))


if __name__ == "__main__":
    destination = ROOT / "textures/entity/locals"
    destination.mkdir(parents=True, exist_ok=True)
    for name in ("cast", "visitors"):
        for sheet in json.loads((ROOT / f"{name}.json").read_text("utf-8")):
            (destination / (sheet["id"] + ".png")).write_bytes(encode(draw(sheet)))
