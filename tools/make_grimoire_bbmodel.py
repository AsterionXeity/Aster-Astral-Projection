# Writes blockbench/grimoire.bbmodel: the grimoire of client/GrimoireModel.java as a Blockbench model
# (modded entity, box UV, the sheet tools/make_grimoire.py draws embedded in it), with "open" and "close" animations.
# The boxes below are the same as in GrimoireModel.bake(): change both together.
import base64, json, math, os, uuid
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TEX = os.path.join(ROOT, 'common-res/assets/asterian_astral/textures/entity/')
P = 0.3  # the gold corners stand a little proud
# name, parent, pivot (in the parent), rotation in degrees, boxes: (u, v, x, y, z, w, h, d, inflate)
PARTS = [
    ('spine', None, (0, 0, 0), (0, 0, 0), [(150, 56, -23, -27, -6, 3, 54, 12, 0)]),
    ('front', None, (-20, 0, -5), (0, 0, 0), [(0, 0, 0, -27, -1, 40, 54, 2, 0), (168, 0, 1, -25, 1, 36, 50, 4, 0),
        (232, 56, 0, -27, -1.5, 9, 9, 3, P), (232, 56, 31, -27, -1.5, 9, 9, 3, P), (232, 56, 0, 18, -1.5, 9, 9, 3, P), (232, 56, 31, 18, -1.5, 9, 9, 3, P),
        (180, 56, 8, -16, -2.4, 24, 32, 1, 0)]),
    ('front_stone', 'front', (20, 0, -2.8), (0, 0, 45), [(232, 70, -4, -4, -1, 8, 8, 2, 0)]),
    ('back', None, (-20, 0, 5), (0, 0, 0), [(84, 0, 0, -27, -1, 40, 54, 2, 0), (0, 56, 1, -25, -5, 36, 50, 4, 0),
        (232, 56, 0, -27, -1.5, 9, 9, 3, P), (232, 56, 31, -27, -1.5, 9, 9, 3, P), (232, 56, 0, 18, -1.5, 9, 9, 3, P), (232, 56, 31, 18, -1.5, 9, 9, 3, P),
        (180, 90, 5, -15, 1.4, 30, 30, 1, 0)]),
    ('back_stone', 'back', (20, 0, 2.8), (0, 0, 45), [(112, 108, -2.5, -2.5, -1, 5, 5, 2, 0)]),
    ('leaf_a', None, (-20, 0, 0), (0, 0, 0), [(80, 56, 0, -25, 0, 35, 50, 0, 0)]),
    ('leaf_b', None, (-20, 0, 0), (0, 0, 0), [(80, 56, 0, -25, 0, 35, 50, 0, 0)]),
    ('drop_a', None, (-21.5, 27, -2.5), (0, 0, 0), [(104, 108, -0.5, 0, -0.5, 1, 10, 1, 0)]),
    ('crystal_a', 'drop_a', (0, 10, 0), (0, 45, 0), [(84, 108, -2, 0, -2, 4, 9, 4, 0)]),
    ('drop_b', None, (-21.5, 27, 2.5), (0, 0, 0), [(104, 108, -0.5, 0, -0.5, 1, 6, 1, 0)]),
    ('crystal_b', 'drop_b', (0, 6, 0), (0, 45, 0), [(84, 108, -2, 0, -2, 4, 9, 4, 0)]),
]
SWING = math.degrees(1.36)
LEAF = math.degrees(1.36 - 0.14)
# how far each part turns about its spine edge when the book lies open (the game's own angles)
OPEN = {'front': SWING, 'back': -SWING, 'leaf_a': LEAF, 'leaf_b': -LEAF + math.degrees(0.1)}

def uid(name):
    return str(uuid.uuid5(uuid.NAMESPACE_URL, 'asterian_astral/grimoire/' + name))

def r(v):
    return round(v, 4)

def faces(u, v, w, h, d):
    w, h, d = int(math.floor(w)), int(math.floor(h)), int(math.floor(d))
    lay = {'east': ((0, d), (d, h)), 'west': ((d + w, d), (d, h)), 'up': ((d + w, d), (-w, -d)), 'down': ((d + w * 2, 0), (-w, d)),
           'south': ((d * 2 + w, d), (w, h)), 'north': ((d, d), (w, h))}
    return {f: {'uv': [u + a[0], v + a[1], u + a[0] + s[0], v + a[1] + s[1]], 'texture': 0} for f, (a, s) in lay.items()}

pivots, groups, elements = {}, {}, []
for name, parent, piv, rot, boxes in PARTS:
    base = pivots[parent] if parent else (0, 0, 0)
    px, py, pz = base[0] + piv[0], base[1] + piv[1], base[2] + piv[2]
    pivots[name] = (px, py, pz)
    # Blockbench looks at the model the way the game shows it: x and y turned over, and 24 up
    origin = [r(-px), r(24 - py), r(pz)]
    kids = []
    for i, (u, v, x, y, z, w, h, d, inflate) in enumerate(boxes):
        n = name if len(boxes) == 1 else '%s_%d' % (name, i + 1)
        elements.append({'name': n, 'box_uv': True, 'rescale': False, 'locked': False, 'render_order': 'default', 'allow_mirror_modeling': True,
                         'from': [r(-(px + x + w)), r(24 - (py + y + h)), r(pz + z)], 'to': [r(-(px + x)), r(24 - (py + y)), r(pz + z + d)],
                         'autouv': 0, 'color': i % 8, 'inflate': inflate, 'origin': origin, 'uv_offset': [u, v], 'faces': faces(u, v, w, h, d), 'type': 'cube', 'uuid': uid('cube/' + n)})
        kids.append(uid('cube/' + n))
    groups[name] = {'name': name, 'origin': origin, 'rotation': [r(-rot[0]), r(-rot[1]), r(rot[2])], 'color': 0, 'uuid': uid('group/' + name), 'export': True,
                    'mirror_uv': False, 'isOpen': True, 'locked': False, 'visibility': True, 'autouv': 0, 'children': kids}
outliner = []
for name, parent, *_ in PARTS:
    (groups[parent]['children'] if parent else outliner).append(groups[name])

def texture(file, i):
    data = base64.b64encode(open(TEX + file, 'rb').read()).decode()
    return {'path': '', 'name': file, 'folder': 'entity', 'namespace': 'asterian_astral', 'id': str(i), 'width': 256, 'height': 128, 'uv_width': 256, 'uv_height': 128,
            'particle': False, 'layers_enabled': False, 'render_mode': 'default', 'render_sides': 'auto', 'frame_time': 1, 'frame_order_type': 'loop', 'frame_order': '',
            'frame_interpolate': False, 'visible': True, 'internal': True, 'saved': False, 'uuid': uid('texture/' + file), 'source': 'data:image/png;base64,' + data}

def animation(name, frm, to, loop):
    anims = {}
    for part, angle in OPEN.items():
        keys = [{'channel': 'rotation', 'data_points': [{'x': '0', 'y': str(r(angle * k)), 'z': '0'}], 'uuid': uid('key/%s/%s/%d' % (name, part, i)), 'time': t,
                 'color': -1, 'interpolation': 'catmullrom' if 0 < t < 1 else 'linear'} for i, (t, k) in enumerate(((0, frm), (1.0, to)))]
        anims[groups[part]['uuid']] = {'name': part, 'type': 'bone', 'keyframes': keys}
    return {'uuid': uid('anim/' + name), 'name': name, 'loop': loop, 'override': False, 'length': 1.0, 'snapping': 24, 'selected': False, 'anim_time_update': '',
            'blend_weight': '', 'start_delay': '', 'loop_delay': '', 'animators': anims}

model = {'meta': {'format_version': '4.10', 'model_format': 'modded_entity', 'box_uv': True}, 'name': 'grimoire', 'model_identifier': 'grimoire', 'modded_entity_entity_class': 'Entity',
         'modded_entity_version': '1.17', 'modded_entity_flip_y': True, 'visible_box': [4, 5, 0], 'variable_placeholders': '', 'variable_placeholder_buttons': [],
         'timeline_setups': [], 'unhandled_root_fields': {}, 'resolution': {'width': 256, 'height': 128}, 'elements': elements, 'outliner': outliner,
         'textures': [texture('grimoire.png', 0), texture('grimoire_glow.png', 1)], 'animations': [animation('open', 0, 1, 'hold'), animation('close', 1, 0, 'hold')]}
out = os.path.join(ROOT, 'blockbench/grimoire.bbmodel')
json.dump(model, open(out, 'w', encoding='utf-8'), separators=(',', ':'))
print('wrote', out, len(elements), 'boxes,', len(PARTS), 'groups,', os.path.getsize(out) // 1024, 'KB')
