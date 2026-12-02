"""Profile icons: aarav, lakshmi and angus are drawn by hand; the rest are composed from parts, each with its own look.
  python avatars/make.py   -> avatars/<id>.svg, android-assets/avatars/<id>.webp and avatars/all.png"""
from pathlib import Path
from PIL import Image
from render import png, D

INK = "#221A16"
SK = {1: ("#FBD9BF", "#E9B592", "#D9997A"), 2: ("#F2C39C", "#D9A078", "#C08560"), 3: ("#D9A06C", "#BC8050", "#9C6238"), 4: ("#C4854F", "#A96B3B", "#884E2A"), 5: ("#A66A3C", "#8A522B", "#6C3D1E")}
HANDMADE = {"aarav", "lakshmi", "angus"}

# ---- hair: (behind the face, in front of it). h = colour, s = highlight
CAP = '<path d="M71 102c-6-42 12-72 49-72s55 30 49 72c-5-6-8-14-9-24-18-2-30-9-38-20-10 14-24 20-40 22-2 9-5 16-11 22z" fill="{h}"/>'
PART = '<path d="M120 40c-34 0-52 25-49 68 10-8 15-19 19-31 14-6 24-16 30-30 6 14 16 24 30 30 4 12 9 23 19 31 3-43-15-68-49-68z" fill="{h}"/>'
SIDE = '<path d="M71 106c-5-46 14-74 51-74 38 0 53 30 47 74-6-8-10-18-11-30-26 0-46-8-58-20-4 16-16 22-20 28-3 8-5 16-9 22z" fill="{h}"/>'
FRINGE = '<path d="M71 108c-5-46 14-74 49-74s54 28 49 74c-4-6-7-14-8-22H79c-1 8-4 16-8 22z" fill="{h}"/><path d="M92 86V70M108 86V68M124 86V68M140 86V70" stroke="{s}" stroke-width="2.5" stroke-linecap="round"/>'
HI = '<path d="M92 50c12-12 34-18 52-8" fill="none" stroke="{s}" stroke-width="4" stroke-linecap="round"/>'
HAIR = {
    "short": ("", CAP + HI),
    "sidepart": ("", '<path d="M70 98c-8-34 6-64 42-70 34-6 64 14 58 70-5-4-8-12-9-22-12-4-18-10-22-18-14 14-38 12-56 18-2 10-6 18-13 22z" fill="{h}"/>' + HI),
    "quiff": ("", '<path d="M72 98c-6-22-4-38 2-46-2-14 16-28 36-26 24-8 52 4 58 24 6 14 4 34 0 48-5-6-8-12-9-22-22-8-44-8-76-2-2 10-6 18-11 24z" fill="{h}"/><path d="M86 52c16-14 40-18 62-6M84 62c20-10 40-12 60-6" fill="none" stroke="{s}" stroke-width="3.5" stroke-linecap="round"/>'),
    "curlyshort": ("", "".join(f'<circle cx="{x}" cy="{y}" r="{r}" fill="{{h}}"/>' for x, y, r in ((78, 86, 13), (76, 68, 15), (86, 52, 16), (102, 42, 17), (121, 38, 18), (140, 43, 17), (155, 53, 16), (164, 69, 15), (162, 87, 13), (104, 58, 14), (122, 56, 14), (140, 60, 13))) + '<g fill="none" stroke="{s}" stroke-width="3" stroke-linecap="round"><path d="M84 54c4-6 10-6 14-2M112 42c4-6 12-6 16 0M140 50c5-5 12-3 14 3"/></g>'),
    "buzz": ("", '<path d="M73 98c-4-40 12-64 47-64s51 24 47 64c-4-6-6-12-7-20-8-16-24-20-40-20s-32 4-40 20c-1 8-3 14-7 20z" fill="{h}" opacity=".85"/>'),
    "bald": ("", '<path d="M71 116c-3-10-3-22 0-32 5 6 7 20 6 32zM169 116c3-10 3-22 0-32-5 6-7 20-6 32z" fill="{h}"/><path d="M92 56c10-10 22-12 32-11" fill="none" stroke="#fff" stroke-width="5" stroke-linecap="round" opacity=".35"/>'),
    "spiky": ("", '<path d="M70 100c-4-20-2-34 2-44l-4-14 16 4 4-18 16 10 10-18 12 16 14-14 6 18 18-8-2 18 12 2-6 14c4 10 4 22 2 34-5-6-8-12-9-22-26-8-52-8-82 0-1 10-4 16-9 22z" fill="{h}"/>'),
    "long": ('<path d="M62 116c-4-56 22-88 58-88s62 32 58 88c-2 40 2 60 8 84H54c6-24 10-44 8-84z" fill="{h}"/>', PART + '<path d="M120 42v10" stroke="{s}" stroke-width="2.5"/>'),
    "longside": ('<path d="M62 116c-4-56 22-88 58-88s62 32 58 88c-2 40 4 56 2 92H60c-2-36 4-52 2-92z" fill="{h}"/>', SIDE + '<path d="M96 50c14-12 34-14 50-6" fill="none" stroke="{s}" stroke-width="4" stroke-linecap="round"/>'),
    "bob": ('<path d="M62 112c-4-52 22-84 58-84s62 32 58 84c-1 24-2 42-12 52H74c-10-10-11-28-12-52z" fill="{h}"/>', FRINGE),
    "bobside": ('<path d="M62 112c-4-52 22-84 58-84s62 32 58 84c-1 24-4 40-16 48H78c-12-8-15-24-16-48z" fill="{h}"/>', SIDE + HI),
    "wavy": ('<path d="M66 70c8-28 30-42 54-42s46 14 54 42c8 8 8 20 4 28 10 10 8 24 2 32 10 10 8 26 0 34 6 14-2 28-16 30H76c-14-2-22-16-16-30-8-8-10-24 0-34-6-8-8-22 2-32-4-8-4-20 4-28z" fill="{h}"/>', PART + '<path d="M74 132c-4 10-4 20 0 30M166 132c4 10 4 20 0 30" fill="none" stroke="{s}" stroke-width="3.5" stroke-linecap="round"/>'),
    "curly": ("".join(f'<circle cx="{x}" cy="{y}" r="{r}" fill="{{h}}"/>' for x, y, r in ((74, 62, 22), (62, 86, 20), (58, 112, 20), (62, 138, 20), (74, 158, 18), (166, 62, 22), (178, 86, 20), (182, 112, 20), (178, 138, 20), (166, 158, 18), (96, 44, 24), (120, 38, 26), (144, 44, 24))), "".join(f'<circle cx="{x}" cy="{y}" r="{r}" fill="{{h}}"/>' for x, y, r in ((80, 76, 13), (92, 62, 14), (108, 54, 14), (126, 54, 14), (144, 60, 14), (158, 74, 13))) + '<g fill="none" stroke="{s}" stroke-width="3" stroke-linecap="round"><path d="M62 108c-4-6-2-12 4-14M174 108c4-6 2-12-4-14M100 40c4-6 12-6 16 0M66 140c-4-4-4-10 0-14M176 140c4-4 4-10 0-14"/></g>'),
    "bun": ('<circle cx="120" cy="26" r="22" fill="{h}"/><path d="M106 24c6-10 20-12 28-2" fill="none" stroke="{s}" stroke-width="3.5" stroke-linecap="round"/>', PART + '<path d="M120 40v12" stroke="{s}" stroke-width="2.5"/>'),
    "lowbun": ('<circle cx="170" cy="138" r="22" fill="{h}"/><path d="M66 108c-4-46 20-76 54-76s58 30 54 76c-1 20-5 36-18 42H84c-13-6-17-22-18-42z" fill="{h}"/><path d="M160 136c4-10 18-10 22 0" fill="none" stroke="{s}" stroke-width="3" stroke-linecap="round"/>', PART),
    "ponytail": ('<path d="M150 40c36-6 52 22 44 62-4 24 2 40 12 52-24 2-40-12-40-38 0-28-4-46-18-58z" fill="{h}"/><path d="M180 62c8 18 2 40 4 62" fill="none" stroke="{s}" stroke-width="3.5" stroke-linecap="round"/>', SIDE + '<path d="M144 38l14 12" stroke="#FF5A1F" stroke-width="7" stroke-linecap="round"/>'),
    "pixie": ("", '<path d="M70 112c-8-48 12-82 52-82 38 0 54 32 48 80-4-4-8-10-10-18 2-10 0-18-4-24-16 16-44 22-70 20-6 8-8 16-16 24z" fill="{h}"/>' + HI),
    "plait": ('<path d="M66 108c-4-46 20-76 54-76s58 30 54 76c-1 20-5 36-18 42H84c-13-6-17-22-18-42z" fill="{h}"/><g fill="{h}" stroke="{s}" stroke-width="2.5"><ellipse cx="66" cy="154" rx="14" ry="13"/><ellipse cx="61" cy="176" rx="14" ry="13"/><ellipse cx="60" cy="198" rx="13" ry="13"/><ellipse cx="62" cy="220" rx="12" ry="13"/></g>', PART + '<path d="M120 40v12" stroke="{s}" stroke-width="2.5"/>'),
    "twinplait": ('<path d="M66 108c-4-46 20-76 54-76s58 30 54 76c-1 20-5 36-18 42H84c-13-6-17-22-18-42z" fill="{h}"/>' + "".join(f'<g fill="{{h}}" stroke="{{s}}" stroke-width="2.5"><ellipse cx="{x}" cy="154" rx="13" ry="13"/><ellipse cx="{x}" cy="176" rx="12" ry="13"/><ellipse cx="{x}" cy="198" rx="12" ry="13"/></g><circle cx="{x}" cy="140" r="6" fill="#FF5A1F"/>' for x in (66, 174)), FRINGE),
}


def lips(c, smile):
    return f'<path d="M104 141c8-4 12-3 16-1 4-2 8-3 16 1-7 12-25 12-32 0z" fill="{c}"/><path d="M104 141c10 {4 if smile else 2} 22 {4 if smile else 2} 32 0" fill="none" stroke="#6E1226" stroke-width="2"/>' if not smile else f'<path d="M102 138c12 5 24 5 36 0-2 16-34 16-36 0z" fill="{c}"/><path d="M106 141c9 3 19 3 28 0-3 6-25 6-28 0z" fill="#fff"/>'


CLOTH = {
    "shirt": '<path d="M22 250c2-46 36-64 74-68h48c38 4 72 22 74 68z" fill="{a}"/>',
    "collar": '<path d="M97 178l23 32-12 14-22-38zM143 178l-23 32 12 14 22-38z" fill="{b}"/>',
    "vneck": '<path d="M96 182l24 34 24-34 12 4-36 52-36-52z" fill="{b}"/>',
    "round": '<path d="M94 184c8 24 44 24 52 0l10 2c-8 36-64 36-72 0z" fill="{b}"/>',
    "suit": '<path d="M100 184h40l-20 56z" fill="#fff"/><path d="M96 180l24 58-30-14-8-34zM144 180l-24 58 30-14 8-34z" fill="{b}"/><path d="M114 202h12l-3 10 5 28h-16l5-28z" fill="{c}"/>',
    "turtle": '<path d="M96 172c14 12 34 12 48 0l4 22c-16 12-40 12-56 0z" fill="{b}"/>',
    "hoodie": '<path d="M78 190c8-14 22-18 42-18s34 4 42 18c-10 26-26 34-42 34s-32-8-42-34z" fill="{b}"/><path d="M96 186c8 26 40 26 48 0z" fill="{k}"/><path d="M106 214v22M134 214v22" stroke="#fff" stroke-width="4" stroke-linecap="round"/>',
    "sari": '<path d="M22 250c2-38 28-56 60-62l22-3c10 22 40 44 92 65z" fill="{b}"/><path d="M86 188c16 26 54 48 104 62" fill="none" stroke="{c}" stroke-width="6"/><path d="M76 192c16 27 50 47 88 58" fill="none" stroke="{c}" stroke-width="2.5"/>',
    "dupatta": '<path d="M78 182c-14 18-30 40-34 68h34c2-26 10-44 28-58zM162 182c14 18 30 40 34 68h-34c-2-26-10-44-28-58z" fill="{b}"/><path d="M52 250c4-24 14-40 24-54M188 250c-4-24-14-40-24-54" fill="none" stroke="{c}" stroke-width="3.5"/>',
    "kurta": '<path d="M100 180c4 14 12 20 20 20s16-6 20-20l10 4c-4 20-16 28-30 28s-26-8-30-28z" fill="{b}"/><path d="M120 208v40" stroke="{b}" stroke-width="5"/><circle cx="120" cy="222" r="3" fill="{c}"/><circle cx="120" cy="236" r="3" fill="{c}"/>',
    "nehru": '<path d="M97 176c12 12 34 12 46 0l6 20c-16 10-42 10-58 0z" fill="{b}"/><path d="M120 204v44" stroke="{k2}" stroke-width="3"/><g fill="{c}"><circle cx="120" cy="212" r="3.5"/><circle cx="120" cy="228" r="3.5"/></g>',
    "stripes": '<g stroke="{b}" stroke-width="7"><path d="M34 214h172M26 232h188M60 196h120"/></g><path d="M96 182c8 22 40 22 48 0z" fill="{k}"/>',
}


def face(v):
    k, k2, k3 = SK[v["skin"]]
    w, h, s = v["sex"] == "w", v["hair"], v.get("shine") or "#5A443A"
    f = lambda t: t.format(h=v["hc"], s=s, a=v["a"], b=v["b"], c=v.get("c", "#FFD34E"), k=k, k2=k2)
    o = ['<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 240 240"><defs><clipPath id="c"><circle cx="120" cy="120" r="120"/></clipPath></defs><g clip-path="url(#c)">',
         f'<rect width="240" height="240" fill="{v["bg"]}"/><g transform="translate(120 126) scale({1.1 if h in ("bun", "curly", "spiky") else 1.16}) translate(-120 -122)">',
         '<g fill="none" stroke="#fff" stroke-opacity=".2" stroke-width="7"><circle cx="120" cy="112" r="88"/></g>', f(HAIR[h][0]), f(CLOTH["shirt"])]
    if h in ("plait", "twinplait"): o += [f(CLOTH[x]) for x in v["cloth"]]
    o += [f'<path d="M100 146h40v36c0 14-9 24-20 24s-20-10-20-24z" fill="{k2}"/><path d="M100 160c10 14 30 14 40 0v10c-10 14-30 14-40 0z" fill="{k3}"/>']
    if h not in ("plait", "twinplait"): o += [f(CLOTH[x]) for x in v["cloth"]]
    if v.get("necklace"): o.append(f'<path d="M98 184c8 24 36 24 44 0" fill="none" stroke="{v["necklace"]}" stroke-width="4.5" stroke-dasharray="1 7" stroke-linecap="round"/>')
    if not w: o.append(f'<ellipse cx="73" cy="112" rx="9" ry="14" fill="{k2}"/><ellipse cx="167" cy="112" rx="9" ry="14" fill="{k2}"/>')
    o.append(f'<path d="{"M77 88c0-30 19-46 43-46s43 16 43 46v26c0 32-19 54-43 54s-43-22-43-54z" if w else "M75 84c0-28 20-42 45-42s45 14 45 42v30c0 32-20 52-45 52s-45-20-45-52z"}" fill="{k}"/>')
    b = v.get("beard", "")
    if b == "stubble": o.append(f'<path d="M75 112v4c0 31 20 50 45 50s45-19 45-50v-4c-3 12-8 20-16 21-9 1-18-3-29-3s-20 4-29 3c-8-1-13-9-16-21z" fill="{k2}"/>')
    if b == "full": o.append(f'<path d="M72 106c2 10 6 16 12 19 9 5 17 0 36 0s27 5 36 0c6-3 10-9 12-19 4 36-4 76-48 76s-52-40-48-76z" fill="{v["hc"]}"/>')
    if b == "goatee": o.append(f'<path d="M102 134c-4 24 4 36 18 36s22-12 18-36c-6-6-30-6-36 0z" fill="{v["hc"]}"/>')
    if b in ("tache", "full", "goatee"): o.append(f'<path d="M94 130c6-9 18-10 26-3 8-7 20-6 26 3-9 4-19 4-26 0-7 4-17 4-26 0z" fill="{v["hc"]}"/>')
    o.append(f(HAIR[h][1]))
    g = v.get("grey", v["hc"]) if v["hc"] != "#EDEAE4" else "#B9B4AA"
    if w:
        e = v.get("eye", INK)
        o.append(f'<path d="M87 97c6-5 14-5 20-2M133 95c6-3 14-3 20 2" fill="none" stroke="{g if v["skin"] < 3 else INK}" stroke-width="3.8" stroke-linecap="round"/>'
                 f'<path d="M86 112c6-8 17-8 22 0-5 5-16 5-22 0zM132 112c5-8 16-8 22 0-6 5-17 5-22 0z" fill="#fff"/><circle cx="97" cy="110" r="5.4" fill="{e}"/><circle cx="143" cy="110" r="5.4" fill="{e}"/><circle cx="99" cy="108" r="1.6" fill="#fff"/><circle cx="145" cy="108" r="1.6" fill="#fff"/>'
                 f'<path d="M84 112c7-9 19-9 24-1M132 111c5-8 17-8 24 1" fill="none" stroke="{INK}" stroke-width="3.4" stroke-linecap="round"/><g fill="#E0563F" opacity=".26"><ellipse cx="91" cy="128" rx="10" ry="6"/><ellipse cx="149" cy="128" rx="10" ry="6"/></g>')
        o.append(lips(v.get("lips", "#C2344F"), v.get("smile", False)))
    else:
        o.append(f'<path d="M85 96c6-5 15-5 22-2M133 94c7-3 16-3 22 2" fill="none" stroke="{g}" stroke-width="5" stroke-linecap="round"/><ellipse cx="97" cy="109" rx="4.6" ry="5.6" fill="{v.get("eye", INK)}"/><ellipse cx="143" cy="109" rx="4.6" ry="5.6" fill="{v.get("eye", INK)}"/><circle cx="98.6" cy="107" r="1.4" fill="#fff"/><circle cx="144.6" cy="107" r="1.4" fill="#fff"/>')
        o.append('<path d="M103 141c10 8 24 8 34 0-5 14-29 14-34 0z" fill="#fff"/>' + f'<path d="M103 141c10 8 24 8 34 0" fill="none" stroke="{INK}" stroke-width="3" stroke-linecap="round"/>' if v.get("smile", True) else f'<path d="M106 144c9 5 19 5 28 0" fill="none" stroke="{INK}" stroke-width="3.4" stroke-linecap="round"/>')
    o.append(f'<path d="M121 109c2 8 5 13 4 16-1 3-6 3-9 2" fill="none" stroke="{k3}" stroke-width="3" stroke-linecap="round"/>')
    if v.get("bindi"): o.append(f'<circle cx="120" cy="85" r="{4.4 if v["bindi"] != "#141414" else 3.4}" fill="{v["bindi"]}"/>')
    if v.get("nose"): o.append('<circle cx="127" cy="124" r="2.3" fill="#FFD34E"/>')
    if v.get("jhumka"): o.append("".join(f'<g fill="{v["jhumka"]}"><circle cx="{x}" cy="127" r="4"/><path d="M{x - 7} 133h14l-3 10h-8z"/><circle cx="{x}" cy="147" r="3"/></g>' for x in (76, 164)))
    if v.get("hoop"): o.append("".join(f'<circle cx="{x}" cy="136" r="9" fill="none" stroke="{v["hoop"]}" stroke-width="3.5"/>' for x in (74, 166)))
    if v.get("stud"): o.append("".join(f'<circle cx="{x}" cy="130" r="4.5" fill="{v["stud"]}"/>' for x in (77, 163)))
    if v.get("glasses"):
        sh = "".join(f'<circle cx="{x}" cy="109" r="16"/>' if v["glasses"][0] == "o" else f'<rect x="{x - 18}" y="96" width="36" height="27" rx="8"/>' for x in (96, 144))
        o.append(f'<g fill="#fff" fill-opacity=".25" stroke="{v["glasses"][1:]}" stroke-width="4">{sh}</g><path d="M113 106c4-3 10-3 14 0M78 105l-6-2M162 105l6-2" fill="none" stroke="{v["glasses"][1:]}" stroke-width="4" stroke-linecap="round"/>')
    if v.get("flower"): o.append("".join(f'<circle cx="{165 + 8 * __import__("math").cos(i * 1.2566):.1f}" cy="{72 + 8 * __import__("math").sin(i * 1.2566):.1f}" r="7" fill="{v["flower"]}"/>' for i in range(5)) + '<circle cx="165" cy="72" r="5" fill="#FFD34E"/>')
    if v.get("marigold"): o.append("".join(f'<circle cx="{x}" cy="{y}" r="8" fill="#FF9F1C" stroke="#E07A00" stroke-width="2"/>' for x, y in ((84, 44), (98, 35), (113, 30), (128, 30), (143, 35), (157, 44))))
    if v.get("tikka"): o.append('<path d="M120 46v24" stroke="#FFD34E" stroke-width="3"/><circle cx="120" cy="75" r="6" fill="#FFD34E"/><circle cx="120" cy="75" r="2.6" fill="#D81E3A"/>')
    if v.get("cap"): o.append(f'<path d="M70 84c-2-38 18-58 50-58s52 20 50 58c-28-8-72-8-100 0z" fill="{v["cap"]}"/><path d="M70 84c24-10 76-10 100 0 18 2 24 8 26 14-30-6-92-12-126-6z" fill="{v["cap"]}" stroke="#00000033" stroke-width="3"/><circle cx="120" cy="28" r="5" fill="#fff"/>')
    if v.get("headband"): o.append(f'<path d="M78 72c12-22 72-22 84 0" fill="none" stroke="{v["headband"]}" stroke-width="10" stroke-linecap="round"/>')
    if v.get("phones"): o.append(f'<path d="M66 108c-6-56 20-84 54-84s60 28 54 84" fill="none" stroke="{v["phones"]}" stroke-width="9"/><rect x="56" y="96" width="20" height="36" rx="10" fill="{v["phones"]}"/><rect x="164" y="96" width="20" height="36" rx="10" fill="{v["phones"]}"/>')
    if v.get("mole"): o.append(f'<circle cx="143" cy="134" r="2.2" fill="{INK}"/>')
    return "\n".join(o) + "</g></g></svg>"


B, BR = "#1C1416", "#4A2C1A"
P = {
    "meera": dict(sex="w", skin=3, hair="long", hc=B, bg="#FF8FA3", a="#6A1B9A", b="#F9C74F", cloth=["round"], bindi="#141414", hoop="#FFD34E", smile=True),
    "rohan": dict(sex="m", skin=3, hair="quiff", hc=B, bg="#3DCCC7", a="#E4572E", b="#FFE8D6", cloth=["hoodie"], phones="#FFD34E"),
    "vikram": dict(sex="m", skin=4, hair="sidepart", hc="#2B2B2E", bg="#B8C0FF", a="#22223B", b="#33334F", c="#D62839", cloth=["suit"], beard="tache", smile=False),
    "ananya": dict(sex="w", skin=3, hair="bun", hc=B, bg="#F9A03F", a="#1B998B", b="#D7263D", c="#FFE66D", cloth=["sari"], bindi="#D81E3A", nose=1, jhumka="#FFD34E", lips="#B3243F"),
    "kabir": dict(sex="m", skin=3, hair="curlyshort", hc="#231815", bg="#90BE6D", a="#C1666B", b="#9E4A50", c="#FFD34E", cloth=["kurta"], beard="full", shine="#4F3B33"),
    "riya": dict(sex="w", skin=2, hair="longside", hc=B, bg="#E63946", a="#B00020", b="#FFFFFF", c="#D62839", cloth=["sari"], bindi="#D81E3A", jhumka="#FFD34E", necklace="#FFD34E", lips="#D62839", smile=True),
    "simran": dict(sex="w", skin=2, hair="plait", hc=BR, bg="#5E60CE", a="#FF5DA2", b="#FFD166", c="#E63973", cloth=["dupatta"], tikka=1, stud="#FFD34E", smile=True, shine="#7A5238"),
    "jinal": dict(sex="w", skin=3, hair="lowbun", hc=B, bg="#06AED5", a="#F86624", b="#2EC4B6", c="#FFD34E", cloth=["sari"], bindi="#FF5A1F", jhumka="#E9ECEF", necklace="#E9ECEF"),
    "dhruvi": dict(sex="w", skin=3, hair="twinplait", hc=B, bg="#FFD23F", a="#3A86FF", b="#FFFFFF", cloth=["stripes"], smile=True, lips="#E05780"),
    "aditi": dict(sex="w", skin=2, hair="bobside", hc="#2A1B18", bg="#9BC53D", a="#5F0F40", b="#F2E9E4", cloth=["collar"], glasses="o#7A1E3A", smile=True, lips="#B3243F"),
    "kavya": dict(sex="w", skin=4, hair="wavy", hc=B, bg="#F15BB5", a="#00897B", b="#FFF1C9", cloth=["vneck"], flower="#FFFFFF", nose=1, hoop="#FFD34E", smile=True),
    "divya": dict(sex="w", skin=4, hair="bun", hc=B, bg="#7B2CBF", a="#FFB703", b="#2A9D8F", c="#FFE66D", cloth=["sari"], marigold=1, bindi="#D81E3A", jhumka="#FFD34E"),
    "sravani": dict(sex="w", skin=4, hair="curly", hc="#1F1512", bg="#4CC9F0", a="#EF476F", b="#FFFFFF", cloth=["round"], headband="#FFD34E", smile=True, shine="#4A332B"),
    "nandini": dict(sex="w", skin=5, hair="plait", hc=B, bg="#80B918", a="#9D0208", b="#F48C06", c="#FFE66D", cloth=["sari"], bindi="#D81E3A", nose=1, jhumka="#FFD34E", necklace="#FFD34E", smile=True),
    "hf_alpha": dict(sex="w", skin=2, hair="long", hc="#3A2016", bg="#00B4D8", a="#FFD166", b="#E85D75", c="#FFD34E", cloth=["dupatta"], bindi="#D81E3A", jhumka="#FFD34E", smile=True, shine="#7A5238"),
    "hf_beta": dict(sex="w", skin=2, hair="ponytail", hc=B, bg="#FFC6FF", a="#4361EE", b="#FFD34E", cloth=["vneck"], stud="#FF5A1F", smile=True),
    "hm_omega": dict(sex="m", skin=3, hair="short", hc=B, bg="#F3722C", a="#2D6A9F", b="#1E4D78", c="#FFD34E", cloth=["kurta"], smile=True),
    "hm_psi": dict(sex="m", skin=4, hair="sidepart", hc="#55504E", bg="#43AA8B", a="#6B2737", b="#4F1A28", c="#FFD34E", cloth=["nehru"], beard="full", smile=False, shine="#8C8682", grey="#3B3735"),
    "daniel": dict(sex="m", skin=1, hair="short", hc="#6B4423", bg="#4D96FF", a="#2D3142", b="#F7F1E3", cloth=["collar"], beard="stubble", eye="#2C5F8A", shine="#96683E"),
    "emma": dict(sex="w", skin=1, hair="longside", hc="#E8B04A", bg="#FF6B6B", a="#2A9D8F", b="#FFFFFF", cloth=["round"], eye="#2F7F6F", lips="#D6455D", smile=True, shine="#F8D58A"),
    "james": dict(sex="m", skin=5, hair="buzz", hc="#17100D", bg="#FFCA3A", a="#1D3557", b="#12243D", c="#E63946", cloth=["suit"], beard="goatee"),
    "claire": dict(sex="w", skin=1, hair="bob", hc="#7A2E1D", bg="#8AC926", a="#FFD6DC", b="#1D3557", cloth=["stripes"], eye="#3B6B35", lips="#C1121F", shine="#A8503A"),
    "liam": dict(sex="m", skin=1, hair="buzz", hc="#C98A3B", bg="#EF233C", a="#4A4E69", b="#F2E9E4", cloth=["turtle"], cap="#1D3557", eye="#3A6EA5", shine="#E8B970"),
    "ethan": dict(sex="m", skin=2, hair="spiky", hc="#2B1B12", bg="#70D6FF", a="#FF70A6", b="#FFFFFF", cloth=["hoodie"]),
    "henry": dict(sex="m", skin=1, hair="bald", hc="#8C8C8C", bg="#A78BFA", a="#3D5A40", b="#2C4230", c="#FFD34E", cloth=["suit"], beard="full", glasses="r#3B2F2F", smile=False),
    "sofia": dict(sex="w", skin=3, hair="curly", hc="#3B1F14", bg="#FFADAD", a="#FF5A1F", b="#FFE8D6", cloth=["vneck"], hoop="#FFD34E", lips="#B3243F", smile=True, mole=1, shine="#6E4630"),
    "max": dict(sex="m", skin=2, hair="curlyshort", hc="#A0522D", bg="#2EC4B6", a="#FFBF69", b="#FFFFFF", cloth=["stripes"], glasses="o#1D3557", shine="#C87B52"),
    "olivia": dict(sex="w", skin=1, hair="pixie", hc="#D9D4CC", bg="#E07A5F", a="#3D405B", b="#F2CC8F", cloth=["turtle"], glasses="r#B3243F", stud="#FFFFFF", lips="#B5495B", grey="#8C867C", shine="#F5F2EC"),
    "grace": dict(sex="w", skin=5, hair="bun", hc="#17100D", bg="#B5E48C", a="#7209B7", b="#FFD34E", cloth=["round"], headband="#FF5A1F", hoop="#FFD34E", lips="#9D2449", smile=True, shine="#4A332B"),
}

if __name__ == "__main__":
    for k, v in P.items(): (D / f"{k}.svg").write_text(face(v), encoding="utf-8", newline="\n")
    ids = sorted(HANDMADE) + list(P)
    out = D.parent / "android-assets" / "avatars"; out.mkdir(exist_ok=True)
    W = Image.new("RGB", (8 * 170, 4 * 170), "white")
    for i, k in enumerate(ids):
        png(k, 256).save(out / f"{k}.webp", quality=86)
        a = png(k, 160); W.paste(a, (i % 8 * 170 + 5, i // 8 * 170 + 5), a)
    W.save(D / "all.png"); print(len(ids), sum(f.stat().st_size for f in out.iterdir()) // 1000, "KB")
