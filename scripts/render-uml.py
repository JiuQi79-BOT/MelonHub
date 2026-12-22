"""Render MelonHub's constrained PlantUML class and sequence sources.

The file names and diagrams live in doc/uml. PlantUML handles the package map
and the persistence overview. This layout pass keeps class centres, message
endpoints and activation boundaries deterministic on the remaining pages.
"""

from html import escape
from math import hypot
from pathlib import Path
import re
import sys

from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parents[1]
UML = ROOT / "doc/uml"
INK, LINE, TEAL = "#15314e", "#415f7d", "#006e66"
RED = "#a23c2d"


def rect(x, y, w, h, fill="white", stroke=LINE, width=1.5):
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" fill="{fill}" stroke="{stroke}" stroke-width="{width}"/>'


def label(x, y, text, limit, size=16, color=INK, bold=False, align="middle"):
    weight = 700 if bold else 400
    return f'<text x="{x}" y="{y}" text-anchor="{align}" data-limit="{limit}" font-size="{size}" font-weight="{weight}" fill="{color}">{escape(text)}</text>'


def segment(a, b, color=LINE, dash=False):
    style = ' stroke-dasharray="7 5"' if dash else ""
    return f'<line x1="{a[0]}" y1="{a[1]}" x2="{b[0]}" y2="{b[1]}" stroke="{color}" stroke-width="1.7"{style}/>'


def arrow(a, b, kind, color=LINE):
    dx, dy = b[0] - a[0], b[1] - a[1]
    length = hypot(dx, dy)
    ux, uy = dx / length, dy / length
    depth = 18 if kind == "..|>" else 12
    points = " ".join(
        f"{b[0]-d*ux-h*uy:.2f},{b[1]-d*uy+h*ux:.2f}"
        for d, h in ((depth, -depth / 2), (0, 0), (depth, depth / 2))
    )
    tag, fill = {"..|>": ("polygon", "white"), "->": ("polygon", color)}.get(
        kind, ("polyline", "none")
    )
    return (
        segment(a, b, color, kind in ("..>", "..|>", "-->>"))
        + f'<{tag} points="{points}" stroke="{color}" stroke-width="1.8" fill="{fill}"/>'
    )


def svg(title, w, h, items):
    return "\n".join(
        [
            f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}" font-family="Microsoft YaHei, Noto Sans CJK SC, sans-serif">',
            f"<title>{escape(title)}</title>",
            rect(0, 0, w, h, "white", "none"),
            rect(28, 18, 5, 25, TEAL, "none"),
            label(46, 39, title, w - 100, 23, INK, True, "start"),
            *items,
            "</svg>",
        ]
    )


# A cell is a fixed-size class compartment. Coordinates are its centre.
W, H = 390, 184
GRID = {
    k: (790 + x * 560, 442 + y * 280)
    for y, row in enumerate([("NW", "N", "NE"), ("W", "C", "E"), ("SW", "S", "SE")], -1)
    for x, k in enumerate(row, -1)
}


def assert_no_overlap(boxes):
    for name, (x, y) in boxes.items():
        for other, (u, v) in boxes.items():
            if name != other and abs(x - u) < W + 30 and abs(y - v) < H + 30:
                raise ValueError(f"Overlapping classes: {name}, {other}")


def clip(a, b):
    dx, dy = b[0] - a[0], b[1] - a[1]
    scale = 0.5 / max(abs(dx) / W, abs(dy) / H)
    return a[0] + scale * dx, a[1] + scale * dy


def assert_edges_clear_of_boxes(boxes, source, target, a, b):
    for name, (x, y) in boxes.items():
        if name in (source, target):
            continue
        low, high = 0, 1
        for p, q, c, r in zip(a, b, (x, y), (W / 2 + 5, H / 2 + 5)):
            if q == p:
                if abs(p - c) > r:
                    break
            else:
                lo, hi = sorted(((c - r - p) / (q - p), (c + r - p) / (q - p)))
                low, high = max(low, lo), min(high, hi)
            if low > high:
                break
        else:
            raise ValueError(f"{source} -> {target} crosses {name}")


def draw_class(title, lines):
    cells, edges, items = {}, [], []
    notes = []
    source = iter(lines)
    for line in source:
        if line.startswith("' cell "):
            cell = line.split()[-1].strip("'")
            kind, name, _ = next(source).split()
            x, y = GRID[cell]
            cells[name] = (x, y)
            fields, ops = [], []
            members = fields
            for row in source:
                if row == "}":
                    break
                if row == "--":
                    members = ops
                else:
                    members.append(row)
            selected = cell == "C"
            border = TEAL if selected else LINE
            top, left = y - H // 2, x - W // 2
            items.extend(
                [
                    rect(left, top, W, H),
                    rect(
                        left, top, W, 54, "#def4ef" if selected else "#edf4fa", border
                    ),
                    rect(left, top, W, H, "none", border, 2.6 if selected else 1.6),
                ]
            )
            if kind == "interface":
                items.append(label(x, top + 19, "«interface»", W - 22, 14, LINE))
            items.append(
                label(
                    x,
                    top + (42 if kind == "interface" else 34),
                    name,
                    W - 22,
                    19,
                    border,
                    True,
                )
            )
            divider = top + 54 + max(22, min(104, 22 * len(fields) + 10))
            items.append(segment((left, divider), (left + W, divider), border))
            for group, start, stop in [
                (fields, top + 54, divider),
                (ops, divider, top + H),
            ]:
                if len(group) * 18 > stop - start:
                    raise ValueError(f"Too many members: {name}")
                for i, row in enumerate(group):
                    yy = (start + stop) / 2 + (i - (len(group) - 1) / 2) * 22 + 6
                    items.append(
                        label(
                            left + 14,
                            yy,
                            row.replace("{static} ", "static "),
                            W - 28,
                            16,
                            INK,
                            False,
                            "start",
                        )
                    )
        elif line.startswith("note bottom of"):
            for row in source:
                if row == "end note":
                    break
                notes.append(row)
        else:
            a, kind, b, role = re.fullmatch(
                r"(\w+) (\.\.>|-->|\.\.\|>) (\w+)(?: : (\w+))?", line
            ).groups()
            if (kind == "-->") != bool(role):
                raise ValueError(line)
            edges.append((a, b, kind, role))
    assert_no_overlap(cells)
    if GRID["C"] not in cells.values():
        raise ValueError(title)
    for source, target, kind, role in edges:
        p, q = cells[source], cells[target]
        a, b = clip(p, q), clip(q, p)
        assert_edges_clear_of_boxes(cells, source, target, a, b)
        items.append(arrow(a, b, kind))
        if role:
            x, y = (a[0] + b[0]) / 2, (a[1] + b[1]) / 2
            if a[1] == b[1]:
                items.append(label(x, y - 12, role, 150, 17, TEAL, True))
            else:
                offset = 76 if (a[0] - b[0]) * (a[1] - b[1]) > 0 else 19
                items.append(label(x - offset, y - 6, role, 134, 16, TEAL, True, "end"))
    if notes:
        items.append(label(790, 856, "关联表    " + " ".join(notes), 1490, 16, LINE))
    return svg(title, 1580, 884, items)


def draw_sequence(title, lines):
    headers, tracks, frames, bars, messages = [], [], [], [], []
    xs, active, opened = {}, {}, []
    y, calls = 136, 0
    pending = None
    for line in lines:
        if line == "hide footbox":
            continue
        if line.startswith("participant "):
            name, key = re.fullmatch(r'participant "(.*)" as (\w+)', line).groups()
            x = 167 + len(xs) * 310
            xs[key] = x
            headers.append(
                rect(x - 147, 63, 294, 61, "#def4ef" if key == "service" else "#eef4fa")
            )
            parts = name.split("\\n")
            if len(parts) == 2:
                headers.append(label(x, 85, parts[0], 272, 14, TEAL))
            headers.append(
                label(x, 110 if len(parts) == 2 else 100, parts[-1], 274, 16, INK, True)
            )
        elif line.startswith("activate "):
            key = line.split()[1]
            if key in active or (key != "obj" and key != pending):
                raise ValueError(line)
            active[key] = y
            pending = None
        elif line.startswith("deactivate "):
            key = line.split()[1]
            start = active.pop(key)
            y += 21
            bars.append(
                rect(
                    xs[key] - 7,
                    start,
                    14,
                    y - start,
                    "#c4eee5" if key == "service" else "#dceaf8",
                    TEAL if key == "service" else LINE,
                )
            )
        elif line.startswith(("opt ", "loop ")):
            y += 22
            opened.append((y, line, []))
            y += 9
        elif line == "end":
            top, caption, keys = opened.pop()
            if not keys:
                raise ValueError(caption)
            y += 22
            left, right = min(keys) - 91, max(keys) + 46
            frames.extend(
                [
                    rect(left, top, right - left, y - top, "none", "#8096a8", 1.4),
                    rect(left, top, 65, 27, "#eef4fa", "#8096a8"),
                    label(left + 32, top + 19, caption.split()[0], 52, 15, INK, True),
                    label(
                        left + 110,
                        top + 20,
                        caption.split(" ", 1)[1],
                        262,
                        16,
                        TEAL,
                        True,
                        "start",
                    ),
                ]
            )
        else:
            a, kind, b, msg = re.fullmatch(
                r"(\w+) (->|-->>) (\w+) : (.*)", line
            ).groups()
            reply = kind == "-->>"
            if pending or a not in active or (b in active) != reply:
                raise ValueError(line)
            if not reply:
                calls += 1
                if not msg.startswith(f"{calls}. "):
                    raise ValueError(line)
                pending = b
            elif re.match(r"\d+\.", msg):
                raise ValueError(line)
            y += 50
            for _, _, keys in opened:
                keys.extend([xs[a], xs[b]])
            direction = 1 if xs[b] > xs[a] else -1
            start, end = xs[a] + 7 * direction, xs[b] - 7 * direction
            color = (
                RED
                if "Exception" in msg or "Conflict" in msg
                else TEAL if reply else INK
            )
            messages.extend(
                [
                    arrow((start, y), (end, y), kind, color),
                    label(
                        (start + end) / 2, y - 10, msg, abs(end - start) - 24, 17, color
                    ),
                ]
            )
    if opened or active or pending:
        raise ValueError(f"Unclosed activation or frame: {title}")
    for x in xs.values():
        tracks.append(segment((x, 124), (x, y + 12), "#a3b5c5", True))
    return svg(
        title, 310 * len(xs) + 24, y + 34, tracks + frames + headers + bars + messages
    )


# Use the browser's installed fonts for the same measurement and rasterisation.
FIT = """svg => {
  for(const t of svg.querySelectorAll('text')) {
    const width=t.getComputedTextLength(), max=Number(t.dataset.limit);
    const size=Number(t.getAttribute('font-size'));
    if(width>max) t.setAttribute('font-size',(size*max/width).toFixed(2));
    if (t.getComputedTextLength()>max+1 || Number(t.getAttribute('font-size'))<11)
      throw new Error('Text does not fit: '+t.textContent);
    t.removeAttribute('data-limit');
  }
  return svg.outerHTML;
}"""


def main():
    raw = Path(sys.argv[1])
    with sync_playwright() as playwright:
        browser = playwright.chromium.launch(channel="msedge")
        page = browser.new_page(viewport={"width": 2400, "height": 1800})
        for file in sorted(UML.glob("*.puml")):
            sources = re.findall(
                r"@startuml(.*?)@enduml", file.read_text(encoding="utf8"), re.S
            )
            for i, source in enumerate(sources):
                name = file.stem + (f"_{i:03}" if i else "")
                if name in ("packages", "domain-model"):
                    for suffix in (".svg", ".png"):
                        (UML / (name + suffix)).write_bytes(
                            (raw / (name + suffix)).read_bytes()
                        )
                    continue
                lines = [
                    l.strip()
                    for l in source.splitlines()
                    if l.strip() and not l.startswith("skinparam ")
                ]
                title = lines.pop(0).removeprefix("title ")
                draw = draw_sequence if name.endswith("-sequence") else draw_class
                page.set_content(
                    '<meta charset="utf-8"><style>body{margin:0}svg{display:block}</style>'
                    + draw(title, lines)
                )
                picture = page.locator("svg")
                (UML / (name + ".svg")).write_text(
                    picture.evaluate(FIT) + "\n", encoding="utf8", newline="\n"
                )
                picture.screenshot(path=UML / (name + ".png"))
        browser.close()


if __name__ == "__main__":
    main()
