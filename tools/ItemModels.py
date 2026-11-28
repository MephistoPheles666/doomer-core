"""Generates the burn-down stages of both cigarettes and the held beer bottle. Run from the project folder."""
import json
import pathlib
import struct
import zlib

ASSETS = pathlib.Path('src/main/resources/assets/doomercore')
MODELS = ASSETS / 'models/item'
STAGES = 30
# The burning end of a fresh cigarette's paper, and how far down it gets. CigaretteGrip.lengthShare matches this.
PAPER_TOP, PAPER_END = 14.3, 5.0

FILTER, FILTER_END = [0.1, 0.1, 3.9, 3.9], [4.1, 4.1, 7.9, 7.9]
PAPER, PAPER_CUT = [4.1, 0.1, 7.9, 3.9], [0.1, 4.1, 3.9, 7.9]
ASH, EMBER = [8.1, 0.1, 11.9, 3.9], [12.1, 0.1, 15.9, 3.9]


def save(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2) + '\n', encoding='utf-8')


def box(low, high, side, up=None, down=None, glow=False, texture='#all'):
    faces = {face: {'texture': texture, 'uv': side} for face in ('north', 'south', 'east', 'west')}
    faces['up'] = {'texture': texture, 'uv': up or side}
    faces['down'] = {'texture': texture, 'uv': down or side}
    element = {'from': [round(v, 3) for v in low], 'to': [round(v, 3) for v in high], 'faces': faces}
    if glow:
        element['light_emission'] = 15
    return element


def segment(y0, y1, uv, **more):
    return box([7.65, y0, 7.65], [8.35, y1, 8.35], uv, **more)


def cigarette(stage, lit):
    top = PAPER_TOP - (PAPER_TOP - PAPER_END) * stage / STAGES
    parts = [segment(1, 4.2, FILTER, down=FILTER_END), segment(4.2, top, PAPER)]
    if lit:
        parts += [segment(top, top + .15, EMBER, glow=True), segment(top + .15, top + .6, ASH),
                  segment(top + .6, top + .7, EMBER, up=ASH, glow=True)]
    else:
        parts += [segment(top, top + .6, ASH), segment(top + .6, top + .7, PAPER_CUT)]
    return {'parent': 'doomercore:item/cigarette_base', 'elements': parts}


def cigarettes():
    full = json.loads((MODELS / 'cigarette.json').read_text(encoding='utf-8'))
    # Twice as thick in the inventory, so that the burning down can be read at icon size.
    full['display']['gui']['scale'] = [1.9, .95, 1.9]
    save(MODELS / 'cigarette.json', full)
    save(MODELS / 'cigarette_base.json', {key: full[key] for key in ('textures', 'gui_light', 'display')})
    for kind in ('lit', 'stub'):
        for stage in range(STAGES + 1):
            save(MODELS / f'cigarette_burn/{kind}_{stage}.json', cigarette(stage, kind == 'lit'))

    def by_damage(kind):
        def model(stage):
            return {'type': 'minecraft:model', 'model': f'doomercore:item/cigarette_burn/{kind}_{stage}'}
        return {'type': 'minecraft:range_dispatch', 'property': 'minecraft:damage', 'normalize': True,
                'entries': [{'threshold': round(stage / (STAGES + 1), 5), 'model': model(stage)}
                            for stage in range(1, STAGES + 1)],
                'fallback': model(0)}

    save(ASSETS / 'items/lit_cigarette.json', {'model': by_damage('lit')})
    save(ASSETS / 'items/cigarette.json', {'model': {
        'type': 'minecraft:condition', 'property': 'minecraft:damaged', 'on_true': by_damage('stub'),
        'on_false': {'type': 'minecraft:model', 'model': 'doomercore:item/cigarette'}}})


def png(path, pixels):
    height, width = len(pixels), len(pixels[0])
    raw = b''.join(b'\0' + bytes(v for pixel in row for v in pixel) for row in pixels)

    def chunk(kind, data):
        return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data))

    path.write_bytes(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', width, height, 8, 6, 0, 0, 0))
                     + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))


def rgb(code):
    return tuple(int(code[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


def bottle():
    """The colours are those of the flat inventory picture."""
    canvas = [[(0, 0, 0, 0)] * 16 for _ in range(16)]
    keys = {'s': '8b8e55', 'g': '59603a', 'd': '32412e', 'n': '444c32', 'c': '8f8b73', 'l': 'b6ab88', 'k': '504e3c',
            'b': '26362b', 'y': 'c99a3a', 'w': 'd9cfae', 'o': '161d16'}

    def paint(x, y, rows):
        for dy, row in enumerate(rows):
            for dx, key in enumerate(row):
                canvas[y + dy][x + dx] = rgb(keys[key])

    paint(0, 0, ['dsggd', 'dsggd', 'dsggd', 'dsggg', 'dsggd', 'dgggd', 'dsggd', 'dggdd'])  # body glass
    paint(5, 0, ['wwwww', 'llyll', 'kyyyk', 'llyll', 'lllll'])                             # label with barley
    paint(0, 8, ['dsn', 'dsn', 'dnn', 'dsn'])                                              # neck glass
    paint(3, 8, ['bbbbb', 'bdddb', 'bdddb', 'bdddb', 'bbbbb'])                             # bottom
    paint(8, 8, ['ccc', 'ncn'])                                                            # lip
    paint(8, 10, ['ccc', 'coc', 'ccc'])                                                    # open mouth
    png(ASSETS / 'textures/item/beer_bottle.png', canvas)

    def part(low, high, side, up=None, down=None):
        return box(low, high, side, up=up, down=down, texture='#bottle')

    glass, neck, floor = [0, 0, 5, 8], [0, 8, 3, 12], [3, 8, 8, 13]
    # Turned so that the bottle stands upright in the hanging fist.
    hand = {'rotation': [90, 0, 0], 'translation': [0, 1, 1.5], 'scale': [.5, .5, .5]}
    first = {'rotation': [0, 20, 0], 'translation': [-.5, 5.6, 0], 'scale': [.4, .4, .4]}
    save(MODELS / 'beer_bottle.json', {
        'textures': {'bottle': 'doomercore:item/beer_bottle', 'particle': 'doomercore:item/beer_bottle'},
        'gui_light': 'front',
        'elements': [
            part([5.5, 1, 5.5], [10.5, 1.8, 10.5], [0, 7, 5, 8], down=floor, up=glass),
            part([5.5, 1.8, 5.5], [10.5, 9, 10.5], glass, up=floor),
            part([5.35, 3, 5.35], [10.65, 7.2, 10.65], [5, 0, 10, 5], up=[5, 4, 10, 5], down=[5, 4, 10, 5]),
            part([6.1, 9, 6.1], [9.9, 10.4, 9.9], [0, 0, 4, 2]),
            part([6.9, 10.4, 6.9], [9.1, 13.8, 9.1], neck),
            part([6.7, 13.8, 6.7], [9.3, 14.6, 9.3], [8, 8, 11, 10], up=[8, 10, 11, 13])],
        'display': {'thirdperson_righthand': hand, 'thirdperson_lefthand': hand,
                    'firstperson_righthand': first, 'firstperson_lefthand': first}})
    save(ASSETS / 'items/beer.json', {'model': {
        'type': 'minecraft:select', 'property': 'minecraft:display_context',
        'cases': [{'when': ['gui', 'ground', 'fixed'], 'model': {'type': 'minecraft:model', 'model': 'doomercore:item/beer'}}],
        'fallback': {'type': 'minecraft:model', 'model': 'doomercore:item/beer_bottle'}}})


if __name__ == '__main__':
    cigarettes()
    bottle()
    for old in ('lit_cigarette.json', 'cigarette_stub.json'):
        (MODELS / old).unlink(missing_ok=True)
    print('generated')
