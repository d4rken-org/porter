import hashlib
import math
import re
from pathlib import Path
import struct
import unittest
from xml.etree import ElementTree
import zlib


ROOT = Path(__file__).resolve().parents[2]
MANAGER = ROOT / "manager/src/main/res/drawable-xxxhdpi"
MASCOT = ROOT / "manager/src/main/res/drawable"
COMPAT = ROOT / "compat/src/main/res/drawable-xxxhdpi"
ASSETS = ROOT / "docs/assets"
MINT = (0xDC, 0xFF, 0xEE)
NEAR_BLACK = (0x06, 0x0D, 0x20)


def chunks(data):
    offset = 8
    while offset < len(data):
        length = struct.unpack(">I", data[offset:offset + 4])[0]
        yield data[offset + 4:offset + 8], data[offset + 8:offset + 8 + length]
        offset += length + 12


def header(path):
    """Width, height, bit depth, colour type and interlace method from IHDR."""
    for kind, payload in chunks(path.read_bytes()):
        if kind == b"IHDR":
            width, height, depth, colour, _, _, interlace = struct.unpack(">IIBBBBB", payload)
            return width, height, depth, colour, interlace
    raise AssertionError(f"{path} has no IHDR chunk")


def first_pixel(path):
    """The top-left RGB triple, read without reconstructing any PNG filter.

    Every filter type predicts from pixels above and to the left, and both are
    zero at the start of the first scanline, so the first pixel is always
    stored unfiltered.
    """
    depth, colour, interlace = header(path)[2:]
    assert (depth, colour, interlace) == (8, 2, 0), \
        f"{path} is depth {depth}, colour type {colour}, interlace {interlace}, not 8-bit RGB"
    scanlines = zlib.decompress(b"".join(p for k, p in chunks(path.read_bytes()) if k == b"IDAT"))
    return tuple(scanlines[1:4])


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


class ArtworkAssetsTest(unittest.TestCase):
    files = {
        "manager launcher": MANAGER / "ic_launcher.png",
        "manager background": MANAGER / "porter_background.png",
        "manager foreground": MANAGER / "porter_foreground.png",
        "manager monochrome": MANAGER / "porter_monochrome.png",
        "compat launcher": COMPAT / "ic_porter.png",
        "compat background": COMPAT / "porter_background.png",
        "compat foreground": COMPAT / "porter_foreground.png",
        "compat monochrome": COMPAT / "porter_monochrome.png",
        "website icon": ASSETS / "porter-icon.png",
        "website favicon": ASSETS / "favicon.png",
    }

    def test_every_generated_asset_is_checked_in(self):
        missing = sorted(name for name, path in self.files.items() if not path.is_file())
        self.assertEqual([], missing)

    def test_companion_launcher_icon_is_distinguishable_from_porters(self):
        self.assertNotEqual(digest(MANAGER / "ic_launcher.png"), digest(COMPAT / "ic_porter.png"))
        self.assertNotEqual(digest(MANAGER / "porter_background.png"), digest(COMPAT / "porter_background.png"))

    def test_modules_carry_their_own_foreground_and_monochrome_layers(self):
        self.assertNotEqual(digest(MANAGER / "porter_foreground.png"), digest(COMPAT / "porter_foreground.png"))
        self.assertNotEqual(digest(MANAGER / "porter_monochrome.png"), digest(COMPAT / "porter_monochrome.png"))

    def test_website_icon_is_porters_and_not_the_companions(self):
        self.assertEqual(digest(MANAGER / "ic_launcher.png"), digest(ASSETS / "porter-icon.png"))

    def test_plates_keep_their_assigned_colours(self):
        self.assertEqual(MINT, first_pixel(MANAGER / "porter_background.png"))
        self.assertEqual(NEAR_BLACK, first_pixel(COMPAT / "porter_background.png"))

    def test_favicon_keeps_its_browser_size(self):
        self.assertEqual((32, 32), header(ASSETS / "favicon.png")[:2])


ANDROID = "{http://schemas.android.com/apk/res/android}"
OCCASIONS = ("halloween", "stpatricks", "aprilfools", "oktoberfest", "xmas", "newyear")
MASCOT_LAYERS = {"porter_mascot_body", "porter_mascot_hand",
                 *(f"porter_mascot_face_{mood}" for mood in ("neutral", "happy", "unhappy")),
                 *(f"porter_mascot_hat_{name}" for name in ("cap", *OCCASIONS)),
                 *(f"porter_mascot_prop_{name}" for name in ("key", *OCCASIONS))}


def mascot_layer(name):
    return ElementTree.parse(MASCOT / f"{name}.xml").getroot()


PATH_TOKEN = re.compile(r"[A-Za-z]|[+-]?(?:\d+\.?\d*|\.\d+)(?:[eE][+-]?\d+)?")
PATH_SEPARATORS = re.compile(r"[\s,]*")
ARITY = {"M": 2, "L": 2, "H": 1, "V": 1, "C": 6, "S": 4, "Q": 4, "T": 2, "A": 7, "Z": 0}
STEPS = 24


def ring_area(ring):
    return sum(x1 * y2 - x2 * y1 for (x1, y1), (x2, y2) in zip(ring, ring[1:] + ring[:1])) / 2


class FlatPath:
    """One <path> flattened to polygons in viewport coordinates; rings are (points, closed)."""

    def __init__(self, rings, evenodd=False, stroke=0.0, filled=True):
        self.rings, self.evenodd, self.stroke, self.filled = rings, evenodd, stroke, filled

    def points(self):
        return [p for ring, _ in self.rings for p in ring]

    def painted(self):
        """A fill counts when a ring encloses area, a stroke when it has a segment of nonzero length."""
        if self.filled and any(abs(ring_area(ring)) > 1e-6 for ring, _ in self.rings):
            return True
        return self.stroke > 0 and any(p != q for p, q in self.edges(fill=False))

    def edges(self, fill):
        """Fill always closes a ring; a stroke closes only the rings that end in Z."""
        for ring, closed in self.rings:
            yield from zip(ring, ring[1:])
            if (fill or closed) and len(ring) > 2:
                yield ring[-1], ring[0]

    def contains(self, point):
        x, y = point
        winding = 0
        for (x1, y1), (x2, y2) in self.edges(fill=True):
            if (y1 <= y) != (y2 <= y):
                cross = x1 + (y - y1) * (x2 - x1) / (y2 - y1)
                if cross > x:
                    winding += 1 if y2 > y1 else -1
        return winding % 2 == 1 if self.evenodd else winding != 0


def flatten(data):
    """Path data to (points, closed) rings; curves and arcs are sampled at STEPS points each."""
    tokens = PATH_TOKEN.findall(data)
    if PATH_SEPARATORS.fullmatch(PATH_TOKEN.sub(" ", data)) is None:
        raise ValueError(f"unsupported characters in path data {data!r}")
    rings, ring, i = [], [], 0
    x = y = sx = sy = 0.0
    last_ctrl, last_cmd, cmd = None, "", ""
    while i < len(tokens):
        if tokens[i].isalpha():
            cmd = tokens[i]
            i += 1
            if cmd.upper() not in ARITY:
                raise ValueError(f"unsupported command {cmd!r} in {data!r}")
            if cmd in "Zz":
                if ring:
                    rings.append((ring, True))
                ring, (x, y), last_cmd = [], (sx, sy), "Z"
                continue
        elif cmd in ("", "Z", "z"):
            raise ValueError(f"number without a drawing command in {data!r}")
        up = cmd.upper()
        values = tokens[i:i + ARITY[up]]
        if len(values) < ARITY[up] or any(t.isalpha() for t in values):
            raise ValueError(f"{cmd} needs {ARITY[up]} numbers in {data!r}")
        args = [float(t) for t in values]
        i += ARITY[up]
        rel = cmd.islower()
        if up != "M" and not ring:
            ring = [(x, y)]

        def pt(k):
            return (args[k] + x, args[k + 1] + y) if rel else (args[k], args[k + 1])

        if up == "M":
            if ring:
                rings.append((ring, False))
            x, y = pt(0)
            sx, sy, ring = x, y, [(x, y)]
            cmd = "l" if rel else "L"
            last_ctrl = None
        elif up in "LHV":
            if up == "L":
                x, y = pt(0)
            elif up == "H":
                x = args[0] + x if rel else args[0]
            else:
                y = args[0] + y if rel else args[0]
            ring.append((x, y))
            last_ctrl = None
        elif up in "CSQT":
            if up == "C":
                c1, c2, end = pt(0), pt(2), pt(4)
            elif up == "S":
                c1 = (2 * x - last_ctrl[0], 2 * y - last_ctrl[1]) if last_cmd in "CS" and last_ctrl else (x, y)
                c2, end = pt(0), pt(2)
            elif up == "Q":
                q, end = pt(0), pt(2)
            else:
                q = (2 * x - last_ctrl[0], 2 * y - last_ctrl[1]) if last_cmd in "QT" and last_ctrl else (x, y)
                end = pt(0)
            if up in "QT":
                c1 = (x + 2 / 3 * (q[0] - x), y + 2 / 3 * (q[1] - y))
                c2 = (end[0] + 2 / 3 * (q[0] - end[0]), end[1] + 2 / 3 * (q[1] - end[1]))
                last_ctrl = q
            else:
                last_ctrl = c2
            for k in range(1, STEPS + 1):
                t = k / STEPS
                a, b, c, d = (1 - t) ** 3, 3 * (1 - t) ** 2 * t, 3 * (1 - t) * t ** 2, t ** 3
                ring.append((a * x + b * c1[0] + c * c2[0] + d * end[0], a * y + b * c1[1] + c * c2[1] + d * end[1]))
            x, y = end
        elif up == "A":
            if args[3] not in (0, 1) or args[4] not in (0, 1):
                raise ValueError(f"arc flags must be 0 or 1 in {data!r}")
            end = pt(5)
            ring.extend(arc((x, y), args[0], args[1], args[2], args[3], args[4], end))
            x, y = end
            last_ctrl = None
        last_cmd = up
    if ring:
        rings.append((ring, False))
    return rings


def arc(start, rx, ry, rotation, large, sweep, end):
    """SVG endpoint arc sampled through its centre parameterisation (SVG 1.1, F.6.5)."""
    (x1, y1), (x2, y2) = start, end
    if rx == 0 or ry == 0 or start == end:
        return [end]
    phi = math.radians(rotation)
    cos, sin = math.cos(phi), math.sin(phi)
    dx, dy = (x1 - x2) / 2, (y1 - y2) / 2
    xp, yp = cos * dx + sin * dy, -sin * dx + cos * dy
    rx, ry = abs(rx), abs(ry)
    scale = xp ** 2 / rx ** 2 + yp ** 2 / ry ** 2
    if scale > 1:
        rx, ry = rx * math.sqrt(scale), ry * math.sqrt(scale)
    num = rx ** 2 * ry ** 2 - rx ** 2 * yp ** 2 - ry ** 2 * xp ** 2
    coef = math.sqrt(max(0.0, num / (rx ** 2 * yp ** 2 + ry ** 2 * xp ** 2)))
    if large == sweep:
        coef = -coef
    cxp, cyp = coef * rx * yp / ry, -coef * ry * xp / rx
    cx, cy = cos * cxp - sin * cyp + (x1 + x2) / 2, sin * cxp + cos * cyp + (y1 + y2) / 2
    theta = math.atan2((yp - cyp) / ry, (xp - cxp) / rx)
    delta = math.atan2((-yp - cyp) / ry, (-xp - cxp) / rx) - theta
    if sweep and delta < 0:
        delta += 2 * math.pi
    elif not sweep and delta > 0:
        delta -= 2 * math.pi
    points = []
    for k in range(1, STEPS + 1):
        a = theta + delta * k / STEPS
        ex, ey = rx * math.cos(a), ry * math.sin(a)
        points.append((cos * ex - sin * ey + cx, sin * ex + cos * ey + cy))
    return points


def group_matrix(group):
    """Android's VectorDrawable group transform as an affine (a, b, c, d, e, f)."""
    get = lambda key, default: float(group.get(ANDROID + key, default))
    px, py = get("pivotX", 0), get("pivotY", 0)
    sx, sy = get("scaleX", 1), get("scaleY", 1)
    rotation = math.radians(get("rotation", 0))
    cos, sin = math.cos(rotation), math.sin(rotation)
    a, b, c, d = cos * sx, sin * sx, -sin * sy, cos * sy
    e = get("translateX", 0) + px - (a * px + c * py)
    f = get("translateY", 0) + py - (b * px + d * py)
    return a, b, c, d, e, f


def compose(outer, inner):
    a, b, c, d, e, f = outer
    A, B, C, D, E, F = inner
    return a * A + c * B, b * A + d * B, a * C + c * D, b * C + d * D, a * E + c * F + e, b * E + d * F + f


def element_paths(root):
    result = []

    def walk(element, matrix):
        for child in element:
            if child.tag == "group":
                walk(child, compose(matrix, group_matrix(child)))
            elif child.tag == "path":
                a, b, c, d, e, f = matrix
                rings = [([(a * x + c * y + e, b * x + d * y + f) for x, y in ring], closed)
                         for ring, closed in flatten(child.get(ANDROID + "pathData"))]
                stroke = 0.0
                if child.get(ANDROID + "strokeColor") and float(child.get(ANDROID + "strokeAlpha", 1)) > 0:
                    stroke = float(child.get(ANDROID + "strokeWidth", 0)) * math.sqrt(abs(a * d - b * c))
                filled = child.get(ANDROID + "fillColor") is not None and float(child.get(ANDROID + "fillAlpha", 1)) > 0
                result.append(FlatPath(rings, child.get(ANDROID + "fillType") == "evenOdd", stroke, filled))
            else:
                raise ValueError(f"unsupported element <{child.tag}>")

    walk(root, (1, 0, 0, 1, 0, 0))
    return result


def layer_paths(name):
    return element_paths(mascot_layer(name))


def segments_cross(p1, p2, p3, p4):
    def side(a, b, c):
        return (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])
    d1, d2 = side(p3, p4, p1), side(p3, p4, p2)
    d3, d4 = side(p1, p2, p3), side(p1, p2, p4)
    return d1 * d2 < 0 and d3 * d4 < 0


def point_segment_distance(p, a, b):
    dx, dy = b[0] - a[0], b[1] - a[1]
    length = dx * dx + dy * dy
    t = 0.0 if length == 0 else max(0.0, min(1.0, ((p[0] - a[0]) * dx + (p[1] - a[1]) * dy) / length))
    return math.hypot(p[0] - a[0] - t * dx, p[1] - a[1] - t * dy)


def segment_distance(p1, p2, p3, p4):
    if segments_cross(p1, p2, p3, p4):
        return 0.0
    return min(point_segment_distance(p1, p3, p4), point_segment_distance(p2, p3, p4),
               point_segment_distance(p3, p1, p2), point_segment_distance(p4, p1, p2))


def box(path, pad=0.0):
    points = path.points()
    return (min(x for x, _ in points) - pad, min(y for _, y in points) - pad,
            max(x for x, _ in points) + pad, max(y for _, y in points) + pad)


def boxes_meet(a, b):
    return not (a[2] < b[0] or b[2] < a[0] or a[3] < b[1] or b[3] < a[1])


def overlaps(one, other):
    """True when two flattened paths share painted area (touching edges may count): a fill edge
    crossing, one fill inside the other, or a stroke running within half its width of the other."""
    if not boxes_meet(box(one, (one.stroke + other.stroke) / 2), box(other)):
        return False
    if one.filled and other.filled:
        if any(other.contains(p) for p in one.points()) or any(one.contains(p) for p in other.points()):
            return True
        if any(segments_cross(p, q, r, t) for p, q in one.edges(fill=True) for r, t in other.edges(fill=True)):
            return True
    for path, against in ((one, other), (other, one)):
        if not path.stroke:
            continue
        if against.filled and (any(against.contains(p) for p in path.points()) or any(
                segment_distance(p, q, r, t) < path.stroke / 2
                for p, q in path.edges(fill=False) for r, t in against.edges(fill=True))):
            return True
        if against.stroke and any(segment_distance(p, q, r, t) < (path.stroke + against.stroke) / 2
                                  for p, q in path.edges(fill=False) for r, t in against.edges(fill=False)):
            return True
    return False


class MascotLayersTest(unittest.TestCase):
    """The mascot is a stack of vector layers drawn into one square: see .github/artwork/README.md."""

    def test_every_layer_exists_and_nothing_else_claims_the_prefix(self):
        found = {path.stem for path in MASCOT.glob("porter_mascot_*.xml")}
        self.assertEqual(MASCOT_LAYERS, found)

    def test_every_layer_shares_the_viewport(self):
        for name in sorted(MASCOT_LAYERS):
            root = mascot_layer(name)
            self.assertEqual(("430", "430"), (root.get(ANDROID + "viewportWidth"),
                                              root.get(ANDROID + "viewportHeight")), name)

    def test_every_layer_stays_inside_the_viewport(self):
        for name in sorted(MASCOT_LAYERS):
            paths = layer_paths(name)
            self.assertTrue(any(path.painted() for path in paths), f"{name} draws nothing")
            for path in paths:
                points = path.points()
                pad = path.stroke / 2
                self.assertGreaterEqual(min(x for x, _ in points) - pad, 0, name)
                self.assertGreaterEqual(min(y for _, y in points) - pad, 0, name)
                self.assertLessEqual(max(x for x, _ in points) + pad, 430, name)
                self.assertLessEqual(max(y for _, y in points) + pad, 430, name)

    def test_no_hat_covers_an_eye(self):
        for mood in ("neutral", "happy", "unhappy"):
            eyes = [path for path in layer_paths(f"porter_mascot_face_{mood}") if path.painted()]
            self.assertEqual(2, len(eyes), mood)
            for hat in sorted(n for n in MASCOT_LAYERS if n.startswith("porter_mascot_hat_")):
                for hat_path in layer_paths(hat):
                    for eye in eyes:
                        self.assertFalse(overlaps(hat_path, eye), f"{hat} covers an eye of {mood}")

    def test_faces_differ(self):
        faces = [tuple(p.get(ANDROID + "pathData") for p in mascot_layer(f"porter_mascot_face_{mood}").iter("path"))
                 for mood in ("neutral", "happy", "unhappy")]
        self.assertEqual(3, len(set(faces)))


def square(x, y, size=10, **kwargs):
    return FlatPath([([(x, y), (x + size, y), (x + size, y + size), (x, y + size)], True)], **kwargs)


class MascotGeometryTest(unittest.TestCase):
    """The checks above are only as good as these helpers, so each one has to be seen failing."""

    def test_relative_and_absolute_commands_agree(self):
        self.assertEqual(flatten("M10 10H20V20H10Z"), flatten("m10 10h10v10h-10z"))
        self.assertEqual([([(0, 0), (100, 0)], False)], flatten("M0,0 L1e+2 0"))

    def test_a_subpath_after_z_starts_at_the_closed_subpath_start(self):
        (_, (second, _)) = flatten("M250 150H240V140Z L330 130 L330 170Z")
        self.assertEqual((250, 150), second[0])

    def test_malformed_path_data_fails_instead_of_looping(self):
        # The last is valid SVG (compact arc flags) that this checker does not support.
        for data in ("M10 10L20 20Z 30 30", "M0 0L10", "M0 0 # L1 1", "M0 0X1 1", "M0 0A1 1 0 011 1"):
            with self.assertRaises(ValueError, msg=data):
                flatten(data)

    def test_arcs_stay_on_their_circle(self):
        (ring, closed), = flatten("M1 20A10 10 0 1 0 21 20A10 10 0 1 0 1 20Z")
        self.assertTrue(closed)
        for x, y in ring:
            self.assertAlmostEqual(10, math.hypot(x - 11, y - 20), places=6)
        self.assertAlmostEqual(10, min(y for _, y in ring), places=1)
        self.assertAlmostEqual(30, max(y for _, y in ring), places=1)

    def test_group_transforms_follow_android_order(self):
        group = ElementTree.fromstring(
            f'<group xmlns:android="{ANDROID[1:-1]}" android:pivotX="10" android:pivotY="0" '
            'android:rotation="90" android:scaleX="2" android:scaleY="3" android:translateX="5" />')
        a, b, c, d, e, f = group_matrix(group)
        x, y = 20, 0  # 10 right of the pivot: scaled to 20, turned clockwise to below it, then moved 5 right
        for actual, expected in zip((a * x + c * y + e, b * x + d * y + f), (15, 20)):
            self.assertAlmostEqual(expected, actual)

    def test_overlap_needs_shared_area(self):
        self.assertTrue(overlaps(square(0, 0), square(5, 5)))
        self.assertTrue(overlaps(square(0, 0, 30), square(10, 10)))
        wide = FlatPath([([(0, 10), (40, 10), (40, 20), (0, 20)], True)])
        tall = FlatPath([([(15, 0), (25, 0), (25, 30), (15, 30)], True)])
        self.assertTrue(overlaps(wide, tall))
        self.assertFalse(overlaps(square(0, 0), square(20, 0)))
        self.assertFalse(overlaps(square(0, 0), square(12, 12)))

    def test_a_stroke_counts_by_its_width_and_does_not_close(self):
        line = FlatPath([([(0, 0), (40, 0), (40, 40)], False)], stroke=4, filled=False)
        self.assertTrue(overlaps(line, square(15, 1)))
        self.assertFalse(overlaps(line, square(15, 3)))
        self.assertFalse(overlaps(line, square(15, 20, 5)))

    def test_only_visible_geometry_counts_as_painted(self):
        def painted(attributes):
            root = ElementTree.fromstring(f'<vector xmlns:android="{ANDROID[1:-1]}"><path {attributes} /></vector>')
            return element_paths(root)[0].painted()
        self.assertTrue(painted('android:fillColor="#000" android:pathData="M0 0L10 0L10 10Z"'))
        self.assertFalse(painted('android:fillColor="#000" android:pathData="M10 10L20 20L30 30Z"'))
        self.assertFalse(painted('android:fillColor="#000" android:fillAlpha="0" android:pathData="M0 0L10 0L10 10Z"'))
        self.assertTrue(painted('android:strokeColor="#000" android:strokeWidth="2" android:pathData="M0 0L10 0"'))
        self.assertFalse(painted('android:pathData="M0 0L10 0L10 10Z"'))

    def test_a_hat_moved_onto_an_eye_is_caught(self):
        hat = mascot_layer("porter_mascot_hat_cap")
        moved = ElementTree.fromstring(
            f'<vector xmlns:android="{ANDROID[1:-1]}"><group android:translateY="90" /></vector>')
        moved.find("group").extend(list(hat))
        eyes = layer_paths("porter_mascot_face_neutral")
        self.assertTrue(any(overlaps(h, e) for h in element_paths(moved) for e in eyes))


if __name__ == "__main__":
    unittest.main()
