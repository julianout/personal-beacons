"""Draw the Personal Beacons industrial pixel art and NeoForge 1.21.1 models."""

import json
import random
from pathlib import Path

from PIL import Image, ImageColor, ImageDraw


ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/personalbeacons"
NAMESPACE = "personalbeacons"
STATES = ("incomplete", "inactive", "active")
SOOT = "#17191a"
EDGE = "#252728"
STEEL = "#515454"

# Low-saturation mineral colours and small signal lamps. The dark cobalt of
# Pladium and the pale cyan of Ionite stay distinct from their structural plate.
CRYSTALS = {
    "litherite": ("#087648", "#149158", 1),
    "erodium": ("#666088", "#806a9c", 2),
    "kyronite": ("#612044", "#8e3f67", 3),
    "pladium": ("#293e74", "#435b9c", 4),
    "ionite": ("#5fbcde", "#73d0e7", 5),
    "aethium": ("#343538", "#a9adae", 6),
    "lonsdaleite": ("#454443", "#8e8b82", None),
}

# Hand-drawn masks for stamped circuit symbols. Periods leave the metal bare.
MODULES = {
    "null": ("#676866", (".......", ".......", ".......", ".......", ".......", ".......", ".......")),
    "speed": ("#9f332a", (".......", ".x.....", ".xx....", "..xxx..", ".xx....", ".x.....", ".......")),
    "haste": ("#9b8a42", (".......", "..xxx..", ".x...x.", "....x..", "...x...", "..x....", ".......")),
    "strength": ("#883b30", (".x...x.", "..x.x..", "...x...", "..xxx..", "...x...", "..x.x..", ".x...x.")),
    "jump_boost": ("#777ca3", (".......", "...x...", "..x+x..", ".x.x.x.", "...x...", "..xxx..", ".......")),
    "regeneration": ("#9b473e", (".......", ".......", "xx.....", "..x.x..", "...x.xx", ".......", ".......")),
    "resistance": ("#93968c", (".......", ".xxxxx.", ".x..+x.", ".x...x.", "..x.x..", "...x...", ".......")),
    "fire_resistance": ("#ab5a37", (".......", "...x...", "..xx.x.", "..x.xx.", "..x+x..", "...x...", ".......")),
    "water_breathing": ("#538997", (".......", ".xx....", ".x.x...", "..x.xx.", "....x.x", ".....x.", ".......")),
    "invisibility": ("#939692", ("..x.x..", ".x...x.", ".......", "x.....x", ".......", ".x...x.", "..x.x..")),
    "night_vision": ("#786591", (".......", "..xxx..", ".x.+.x.", "x..+..x", ".x...x.", "..xxx..", ".......")),
    "health_boost": ("#a85256", (".......", "..xx...", "..xx...", "xxxxxx.", "xxxxxx.", "..xx...", "..xx...")),
    "absorption": ("#a39156", ("..xxx..", ".x...x.", "x..x..x", "x.x+x.x", "x..x..x", ".x...x.", "..xxx..")),
    "saturation": ("#a37c46", (".......", "...x...", ".x.x.x.", "..xxx..", "...x...", "...x...", "..xxx..")),
    "glowing": ("#b1b8ae", ("...x...", "...x...", "..x+x..", "xx+++xx", "..x+x..", "...x...", "...x...")),
    "luck": ("#598b46", (".......", ".x...x.", "..x.x..", "...+...", "..x.x..", ".x...x.", ".......")),
    "creative_flight": ("#acaba4", (".......", "x.....x", "xx...xx", ".x.x.x.", "..xxx..", "...x...", ".......")),
    "flight_speed": ("#b0a7a0", (".......", "x......", "xx....x", ".x.xx..", "..x...x", "...x...", ".......")),
    "shock_absorber": ("#398556", ("...x...", "..x+x..", ".x...x.", ".......", ".x...x.", "..xxx..", "xxxxxxx")),
    "filtered_magnet": ("#937fbd", (".xx.xx.", ".xx.xx.", ".x...x.", ".x...x.", ".x...x.", "..xxx..", ".......")),
    "purge": ("#aa6185", ("...x...", "..x.x..", ".x...x.", ".x.+.x.", ".x+++x.", "..xxx..", ".......")),
    "elytra_thrust": ("#6e91bf", ("....xx.", "...x+x.", "..x.x..", ".x.x...", ".xx....", "x.x....", "x......")),
    "adaptive_armor": ("#70a7ac", ("xxxxxxx", "x.....x", "x..+..x", "x.+++x.", ".x.+.x.", "..x.x..", "...x...")),
    "emergency_recall": ("#bc9657", ("..xxx..", ".x...x.", "x....+x", "x.x+++x", "x....+x", ".x...x.", "..xxx..")),
}

MINERAL_SHAPES = {
    "litherite": ((7, 1), (10, 2), (13, 5), (11, 12), (7, 14), (3, 10), (4, 5)),
    "erodium": ((6, 2), (12, 3), (14, 8), (10, 11), (8, 14), (4, 12), (2, 8)),
    "kyronite": ((9, 1), (13, 5), (12, 10), (9, 14), (4, 13), (2, 9), (5, 6)),
    "pladium": ((3, 6), (7, 3), (12, 3), (14, 7), (12, 10), (8, 13), (3, 12), (1, 9)),
    "ionite": ((7, 1), (11, 3), (13, 8), (10, 13), (6, 14), (3, 11), (2, 7)),
    "aethium": ((8, 1), (12, 4), (13, 9), (10, 13), (5, 14), (2, 10), (4, 6)),
    "lonsdaleite": ((6, 2), (10, 2), (13, 7), (12, 11), (8, 13), (4, 13), (2, 10), (3, 6)),
}

FACES = ("north", "south", "west", "east", "up", "down")


def rgb(color):
    return ImageColor.getrgb(color) if isinstance(color, str) else color[:3]


def shade(color, delta):
    return tuple(min(255, max(0, v + delta)) for v in rgb(color))


def blend(first, second, ratio):
    return tuple(round(x + (y - x) * ratio) for x, y in zip(rgb(first), rgb(second)))


def blank():
    image = Image.new("RGBA", (16, 16))
    return image, ImageDraw.Draw(image)


def surface(color, seed, coarse=5, fine=3):
    image, draw = blank()
    rng = random.Random(seed)
    patches = [[rng.randint(-coarse, coarse) for _ in range(5)] for _ in range(5)]
    for y in range(16):
        for x in range(16):
            grain = patches[(y + 1) // 4][(x + 2) // 4]
            draw.point((x, y), fill=shade(color, grain + rng.randint(-fine, fine)))
    return image, draw


def save(image, category, name):
    path = ASSETS / "textures" / category / f"{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)


def write_json(relative_path, data):
    path = ASSETS / f"{relative_path}.json"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


def plate_seams(draw, base):
    low, high = shade(base, -9), shade(base, 6)
    draw.line((0, 0, 6, 0), fill=high)
    draw.line((0, 10, 0, 3), fill=high)
    draw.line((9, 15, 15, 15, 15, 6), fill=low)
    draw.line((2, 3, 5, 3, 5, 6), fill=low)
    draw.line((13, 12, 10, 12, 10, 9), fill=low)
    draw.point((2, 2), fill=high)
    draw.point((13, 13), fill=high)


def frame(signal, tier, end):
    level = (47, 42, 38, 34, 30, 25)[tier - 1]
    base = (level, level + 1, level + 1)
    image, draw = surface(base, seed=243 + tier * 11 + end, coarse=4, fine=3)
    plate_seams(draw, base)
    upper = shade(base, 7)
    lower = shade(base, -10)
    if end:
        draw.line((2, 7, 5, 7, 5, 5, 10, 5, 10, 8, 13, 8), fill=upper)
        draw.line((2, 9, 5, 9, 5, 11, 10, 11, 10, 10, 13, 10), fill=lower)
        draw.line((7, 7, 8, 7, 8, 9), fill=lower)
        draw.line((7, 8, 7, 9), fill=upper)
    else:
        draw.line((1, 6, 4, 6, 4, 8, 11, 8, 11, 6, 14, 6), fill=upper)
        draw.line((1, 9, 4, 9, 4, 10, 11, 10, 11, 9, 14, 9), fill=lower)
        draw.line((6, 8, 6, 9, 9, 9, 9, 8), fill=lower)
    # Stagger the short recessed lamps for an original face and a readable tier.
    for x, y, direction in ((3, 4, 1), (11, 11, -1)):
        draw.rectangle((x - 1, y - 1, x + 1, y + 1), fill=lower)
        draw.point((x, y), fill=blend(signal, base, 0.18))
        draw.point((x + direction, y), fill=blend(signal, base, 0.56))
    for index in range(tier):
        x = 7 - tier + 2 * index
        draw.point((x, 13), fill=upper)
        draw.point((x, 14), fill=lower)
    return image


def panel(clear):
    if clear:
        image, draw = blank()
        draw.rectangle((0, 0, 15, 15), fill=(71, 74, 73, 62))
        draw.line((0, 12, 0, 0, 12, 0), fill=(134, 139, 137, 122))
        draw.line((3, 15, 15, 15, 15, 3), fill=(52, 55, 55, 147))
        for x, y in ((1, 2), (13, 1), (2, 13), (14, 12)):
            draw.point((x, y), fill=(147, 153, 151, 174))
        draw.line((4, 6, 6, 4), fill=(170, 175, 174, 76))
        draw.point((11, 10), fill=(122, 129, 128, 99))
        return image
    base = (43, 45, 45)
    image, draw = surface(base, 117, coarse=5)
    plate_seams(draw, base)
    draw.line((3, 8, 3, 5, 6, 5, 6, 4, 11, 4, 11, 7, 12, 7), fill="#323434")
    draw.line((12, 8, 12, 11, 9, 11, 9, 12, 4, 12, 4, 9, 3, 9), fill="#222424")
    draw.line((6, 8, 8, 8, 8, 7, 10, 7), fill="#383b3b")
    draw.line((6, 9, 9, 9, 9, 10, 10, 10), fill="#262727")
    return image


def module(name, color, stencil):
    base = (58, 60, 59)
    image, draw = surface(base, 392, coarse=5, fine=3)
    plate_seams(draw, base)
    draw.line((2, 7, 2, 5, 4, 5, 4, 3, 7, 3), fill="#474948")
    draw.line((8, 12, 11, 12, 11, 10, 13, 10, 13, 8), fill="#2b2d2c")
    draw.line((1, 12, 3, 12, 3, 14, 6, 14), fill="#414443")
    draw.line((9, 1, 12, 1, 12, 3, 14, 3), fill="#414443")
    for x, y in ((2, 9), (5, 2), (10, 13), (13, 6)):
        draw.point((x, y), fill="#252727")
        draw.point((x, y - 1), fill="#585b59")
    if name == "null":
        draw.line((6, 6, 9, 6, 9, 8), fill="#535553")
        draw.line((6, 7, 6, 9, 9, 9), fill="#303232")
        return image
    for y, row in enumerate(stencil, 4):
        for x, mark in enumerate(row, 4):
            if mark == ".":
                continue
            draw.point((x, y + 1), fill=blend(color, SOOT, 0.65))
    for y, row in enumerate(stencil, 4):
        for x, mark in enumerate(row, 4):
            if mark != ".":
                delta = 24 if mark == "+" else ((x * 11 + y * 7) % 17 - 8)
                draw.point((x, y), fill=shade(color, delta))
    return image


def crystal(name, color):
    image, draw = blank()
    points = MINERAL_SHAPES[name]
    dark = blend(color, "#0b1110", 0.74)
    draw.polygon(points, fill=blend(color, SOOT, 0.17), outline=dark)
    left = min(points)
    right = max(points)
    top = min(points, key=lambda p: p[1])
    bottom = max(points, key=lambda p: p[1])
    draw.polygon((top, (8, 5), (6, 10), left), fill=shade(color, 13), outline=blend(color, dark, 0.24))
    draw.polygon(((8, 5), right, bottom, (6, 10)), fill=blend(color, dark, 0.46))
    draw.line((top[0], top[1] + 1, 8, 5, 6, 9), fill=shade(color, 23))
    draw.line((8, 11, bottom[0], bottom[1] - 1), fill=shade(color, -5))
    draw.point((5, 7), fill=shade(color, 34))
    return image


def crystal_block(color, seed):
    image, draw = surface(color, seed + 867, coarse=8, fine=4)
    dark = shade(color, -10)
    lit = shade(color, 13)
    draw.polygon(((0, 2), (4, 0), (8, 2), (6, 4), (2, 5)), fill=lit)
    draw.polygon(((1, 9), (5, 7), (9, 10), (7, 14), (2, 13)), fill=shade(color, 6))
    draw.polygon(((10, 3), (14, 2), (16, 5), (16, 8), (12, 7)), fill=dark)
    draw.polygon(((11, 11), (15, 10), (15, 14), (13, 15)), fill=shade(color, 9))
    draw.line((5, 6, 8, 5, 9, 7), fill=dark)
    draw.line((7, 15, 9, 13, 10, 14), fill=dark)
    draw.point((12, 8), fill=lit)
    draw.point((3, 11), fill=lit)
    return image


def mica():
    image, draw = surface("#b2b4b1", 193, coarse=9, fine=4)
    draw.polygon(((1, 4), (8, 1), (12, 2), (7, 5), (2, 6)), fill="#bcbeb9")
    draw.polygon(((6, 9), (11, 6), (15, 8), (11, 10), (7, 12)), fill="#c1c3be")
    draw.line((1, 6, 5, 7, 8, 5), fill="#a2a4a0")
    draw.line((4, 12, 7, 13, 13, 11), fill="#a8aaa5")
    draw.line((0, 14, 4, 14, 8, 15), fill="#bcbdb9")
    return image


def baseplate():
    image, draw = surface("#2f3131", 710)
    plate_seams(draw, "#2f3131")
    for x in (2, 10):
        draw.line((x, 6, x + 3, 6), fill="#1e2020")
        draw.line((x, 7, x + 3, 7), fill="#3c3e3d")
        draw.line((x, 10, x + 3, 10), fill="#1e2020")
    return image


def gantry(signal, tier):
    base = blend("#555856", signal, 0.24)
    image, draw = surface(base, 99 + tier)
    draw.line((0, 7, 0, 0, 13, 0), fill=shade(base, 19))
    draw.line((15, 2, 15, 15, 2, 15), fill=shade(base, -23))
    draw.line((2, 2, 13, 2), fill=shade(base, -14))
    draw.line((2, 13, 13, 13), fill=shade(base, -14))
    draw.line((3, 3, 3, 12), fill=shade(base, 13))
    for index in range(tier):
        x = 2 + index * 2
        draw.point((x, 8), fill=blend(signal, base, 0.26))
    return image


def resonator_top(signal, state):
    image, draw = surface("#353837", 318)
    draw.rectangle((1, 1, 14, 14), outline="#1c1e1e")
    draw.line((2, 11, 2, 4, 5, 4, 5, 2, 11, 2), fill="#494c4a")
    draw.line((13, 4, 13, 11, 10, 11, 10, 13, 4, 13), fill="#202222")
    draw.rectangle((5, 5, 10, 10), fill="#1f2121")
    draw.line((6, 8, 8, 6, 9, 7, 7, 9, 6, 8),
              fill={"incomplete": "#444945", "inactive": "#936a37", "active": blend(signal, STEEL, 0.22)}[state])
    return image


def resonator_side(signal, state, step):
    image, draw = surface("#2c2e2e", 917)
    draw.line((1, 2, 14, 2), fill="#3e4140")
    draw.line((1, 13, 14, 13), fill="#191c1b")
    draw.rectangle((2, 6, 13, 9), fill="#1d201f")
    color = {"incomplete": "#353936", "inactive": "#98602d", "active": signal}[state]
    draw.line((3, 7, 12, 7), fill=blend(color, SOOT, 0.52))
    for x in (4, 6, 8, 10):
        lamp = shade(color, 34) if state == "active" and x == 4 + 2 * step else color
        draw.point((x, 8), fill=lamp)
    return image


def assembler():
    image, draw = blank()
    draw.polygon(((1, 13), (10, 4), (12, 6), (3, 15), (1, 15)), fill="#151818")
    draw.line((2, 13, 10, 5), fill="#4a4b49")
    draw.line((3, 13, 7, 9), fill="#2f3230")
    draw.polygon(((8, 4), (11, 1), (14, 1), (15, 3), (14, 6), (12, 8), (10, 6)),
                 fill="#19201c")
    draw.line((9, 4, 11, 2, 13, 2), fill="#515650")
    draw.line((12, 7, 14, 5, 14, 3), fill="#363c37")
    draw.polygon(((10, 4), (12, 3), (13, 4), (12, 6), (11, 5)), fill="#167b4d")
    draw.point((12, 4), fill="#4eb780")
    draw.line((2, 14, 4, 12), fill="#63645f")
    return image


def component(name):
    image, draw = blank()
    if name == "beacon_core":
        draw.polygon(((5, 2), (11, 2), (14, 5), (14, 11), (11, 14), (5, 14), (2, 11), (2, 5)),
                     fill="#212424", outline="#111414")
        draw.line((3, 10, 3, 5, 5, 3, 10, 3), fill="#656762")
        draw.rectangle((5, 5, 11, 11), fill="#343a36", outline="#161b18")
        draw.line((6, 9, 8, 6, 10, 8, 8, 10), fill="#397f5d")
        draw.point((8, 7), fill="#74ad88")
    elif name == "connector":
        draw.polygon(((3, 4), (10, 2), (13, 4), (13, 11), (8, 14), (3, 11)), fill="#371e1b", outline="#171816")
        draw.polygon(((3, 5), (10, 3), (12, 5), (9, 8), (3, 8)), fill="#813429")
        draw.line((4, 9, 8, 11, 12, 8), fill="#82827b")
        draw.line((6, 6, 8, 5, 9, 5), fill="#b47859")
    elif name == "interconnect":
        draw.polygon(((2, 5), (8, 2), (14, 5), (14, 11), (8, 14), (2, 11)), fill="#303231", outline="#161817")
        draw.polygon(((3, 5), (8, 3), (13, 5), (8, 8)), fill="#464947")
        draw.line((3, 7, 8, 10, 13, 7), fill="#5b3530")
        draw.line((4, 10, 6, 11, 6, 12), fill="#96958b")
        draw.point((11, 9), fill="#a54c3a")
    else:
        for y in (5, 8, 11):
            draw.line((1, y, 14, y), fill="#7b7060", width=2)
        draw.rectangle((3, 3, 12, 12), fill="#343635", outline="#191b1a")
        draw.line((4, 10, 4, 4, 11, 4), fill="#656662")
        if name == "speed_component":
            draw.line((6, 6, 9, 8, 6, 10), fill="#a04137", width=2)
        else:
            draw.line((6, 9, 6, 6, 9, 6, 9, 9, 8, 9), fill="#586b58")
            draw.point((7, 7), fill="#849080")
    return image


def terminal():
    image, draw = blank()
    draw.rounded_rectangle((3, 3, 12, 14), radius=2, fill="#323737", outline="#17191a")
    draw.line((5, 3, 5, 1, 7, 1), fill="#666b68")
    draw.line((4, 12, 4, 5, 5, 4, 10, 4), fill="#616765")
    draw.rectangle((5, 6, 10, 10), fill="#142420", outline="#242b2a")
    draw.line((6, 9, 7, 8, 8, 9, 9, 7), fill="#56a980")
    draw.point((10, 12), fill="#a38653")
    draw.line((6, 12, 8, 12), fill="#6c7570")
    return image


def element(start, end, texture, *, top=None, bottom=None, skip=(), cull=()):
    return {
        "from": start,
        "to": end,
        "faces": {
            face: {
                "texture": "#" + (top if face == "up" and top else bottom if face == "down" and bottom else texture),
                "uv": [0, 0, 16, 16],
                **({"cullface": face} if face in cull else {}),
            }
            for face in FACES if face not in skip
        },
    }


def controller_shell():
    elements = [
        element([0, 0, 0], [16, 3, 16], "base", cull=("down", "north", "south", "east", "west")),
        element([4, 3, 4], [12, 5, 12], "base", skip=("down",)),
        element([5, 5, 5], [11, 11, 11], "side", skip=("up", "down")),
        element([4, 11, 3], [12, 13, 13], "base", top="top"),
        element([6, 13, 6], [10, 14, 10], "side", top="top", skip=("down",)),
    ]
    for x in (1, 12):
        for z in (2, 11):
            elements.append(element([x, 3, z], [x + 3, 7, z + 3], "base", skip=("down",)))
            elements.append(element([x, 7, z], [x + 3, 13, z + 3], "trim", skip=("up", "down")))
        elements.append(element([x, 13, 1], [x + 3, 15, 15], "trim"))
    write_json("models/block/controller_shell", {
        "parent": "minecraft:block/block",
        "textures": {"particle": "#base"},
        "elements": elements,
    })


def block_model(name, parent, textures, *, transparent=False):
    data = {
        "parent": parent,
        "textures": {face: f"{NAMESPACE}:block/{texture}" for face, texture in textures.items()},
    }
    if transparent:
        data["render_type"] = "minecraft:translucent"
        data["ambientocclusion"] = False
    write_json(f"models/block/{name}", data)


def normal_block(name):
    model = f"{NAMESPACE}:block/{name}"
    write_json(f"blockstates/{name}", {"variants": {"": {"model": model}}})
    write_json(f"models/item/{name}", {"parent": model})


def item_model(name, image, handheld=False):
    save(image, "item", name)
    write_json(f"models/item/{name}", {
        "parent": "minecraft:item/handheld" if handheld else "minecraft:item/generated",
        "textures": {"layer0": f"{NAMESPACE}:item/{name}"},
    })


def draw_controller(tier, signal):
    controller = f"controller_{tier}"
    frame_id = f"frame_{tier}"
    trim = f"{controller}_trim"
    save(gantry(signal, tier), "block", trim)
    variants = {}
    for state in STATES:
        variant = f"{controller}_{state}"
        top = f"{variant}_top"
        side = f"{variant}_side"
        save(resonator_top(signal, state), "block", top)
        if state == "active":
            sequence = Image.new("RGBA", (16, 64))
            for step in range(4):
                sequence.alpha_composite(resonator_side(signal, state, step), (0, 16 * step))
            save(sequence, "block", side)
            write_json_animation(side)
        else:
            save(resonator_side(signal, state, 0), "block", side)
        block_model(variant, f"{NAMESPACE}:block/controller_shell", {
            "base": "metal_underside", "trim": trim, "top": top, "side": side,
        })
        variants[f"status={state}"] = {"model": f"{NAMESPACE}:block/{variant}"}
    write_json(f"blockstates/{controller}", {"variants": variants})
    write_json(f"models/item/{controller}", {"parent": f"{NAMESPACE}:block/{controller}_inactive"})
    save(frame(signal, tier, end=True), "block", f"{frame_id}_end")
    save(frame(signal, tier, end=False), "block", f"{frame_id}_side")
    block_model(frame_id, "minecraft:block/cube_column",
                {"side": f"{frame_id}_side", "end": f"{frame_id}_end"})
    normal_block(frame_id)


def write_json_animation(name):
    path = ASSETS / "textures" / "block" / f"{name}.png.mcmeta"
    path.write_text(json.dumps({"animation": {"frametime": 6}}, indent=2) + "\n", encoding="utf-8")


def draw_assets():
    controller_shell()
    save(baseplate(), "block", "metal_underside")
    for index, (name, (color, signal, tier)) in enumerate(CRYSTALS.items()):
        block = f"{name}_block"
        save(crystal_block(color, index), "block", block)
        block_model(block, "minecraft:block/cube_all", {"all": block})
        normal_block(block)
        item_model(f"{name}_crystal", crystal(name, color))
        if tier is not None:
            draw_controller(tier, signal)

    for name in ("panel", "panel_clear"):
        clear = name == "panel_clear"
        save(panel(clear), "block", name)
        block_model(name, "minecraft:block/cube_all", {"all": name}, transparent=clear)
        normal_block(name)
    save(mica(), "block", "mica")
    block_model("mica", "minecraft:block/cube_all", {"all": "mica"})
    normal_block("mica")

    for suffix, (color, stencil) in MODULES.items():
        assert len(stencil) == 7 and all(len(row) == 7 for row in stencil), suffix
        name = f"modifier_{suffix}"
        save(module(suffix, color, stencil), "block", name)
        block_model(name, "minecraft:block/cube_all", {"all": name})
        normal_block(name)

    item_model("assembler", assembler(), handheld=True)
    item_model("terminal", terminal())
    for name in ("beacon_core", "connector", "interconnect", "speed_component", "modifier_component"):
        item_model(name, component(name))


if __name__ == "__main__":
    draw_assets()
