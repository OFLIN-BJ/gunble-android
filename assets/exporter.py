"""Convertit les dessins de ce dossier en drawables Android.

    python assets/exporter.py

À relancer après une retouche de logoCover.svg, glob.svg, iconeMenu.svg ou des icônes de it/homeSearching.svg.
"""
import re
from pathlib import Path

ICI = Path(__file__).parent
RES = ICI.parent / "app/src/main/res"
JETON = re.compile(r"([A-Za-z])|([-+]?(?:\d+\.?\d*|\.\d+)(?:e[-+]?\d+)?)")
ARITE = dict(M=2, L=2, H=1, V=1, C=6, S=4, Q=4, T=2, A=7, Z=0)


def n(x):
    return f"{float(x):.2f}".rstrip("0").rstrip(".").replace("-0", "0", 1) if abs(float(x)) < 0.005 else f"{float(x):.2f}".rstrip("0").rstrip(".")


def chemin(d):
    """Tracé réécrit avec des espaces ; les arcs de rayon nul (Illustrator) sont retirés ou remplacés par des droites."""
    jetons = [m.group(0) for m in JETON.finditer(d)]
    out, i, cmd = [], 0, ""
    while i < len(jetons):
        if jetons[i].isalpha():
            cmd, i = jetons[i], i + 1
            if cmd in "Zz":
                out.append("Z")
                continue
        a = ARITE[cmd.upper()]
        v, i = jetons[i:i + a], i + a
        assert len(v) == a, (cmd, v)
        if cmd in "Aa" and (float(v[0]) == 0 or float(v[1]) == 0):
            if cmd == "a" and float(v[5]) == 0 and float(v[6]) == 0:
                continue
            out.append(("L" if cmd == "A" else "l") + " ".join(map(n, v[5:])))
        else:
            out.append(cmd + " ".join(map(n, v)))
        if cmd == "M":
            cmd = "L"
        elif cmd == "m":
            cmd = "l"
    return " ".join(out)


def couleur(c, opacite=1.0):
    c = (c or "#000").lstrip("#")
    if len(c) == 3:
        c = "".join(x * 2 for x in c)
    return f"#{round(float(opacite) * 255):02X}{c.upper()}"


def attrs(balise):
    return dict(re.findall(r'([\w:-]+)="([^"]*)"', balise))


class Svg:
    def __init__(self, nom):
        self.s = (ICI / nom).read_text(encoding="utf-8")
        self.style = {}
        for sel, regles in re.findall(r"([^{}]+)\{([^}]*)\}", re.search(r"<style>(.*?)</style>", self.s, re.S).group(1)):
            for c in sel.split(","):
                self.style.setdefault(c.strip().lstrip("."), {}).update(
                    dict(r.split(":", 1) for r in regles.split(";") if ":" in r))
        self.deg = {}
        for m in re.finditer(r"<linearGradient ([^>]*?)(/>|>(.*?)</linearGradient>)", self.s, re.S):
            a = attrs(m.group(1))
            arrets = [(float(x.get("offset", 0)), x.get("stop-color", "#000"), float(x.get("stop-opacity", 1)))
                      for x in map(attrs, re.findall(r"<stop([^>]*)/>", m.group(3) or ""))]
            self.deg[a["id"]] = (a, arrets)

    def degrade(self, ref):
        a, arrets = self.deg[ref]
        dx = dy = 0.0
        heritage = a.get("xlink:href", "").lstrip("#")
        base = self.deg[heritage][0] if heritage else a
        arrets = arrets or self.deg[heritage][1]
        t = re.match(r"translate\(([-\d.]+)[ ,]+([-\d.]+)\)", a.get("gradientTransform") or base.get("gradientTransform", ""))
        if t:
            dx, dy = float(t.group(1)), float(t.group(2))
        # un stop transparent garde la couleur de son voisin, sinon Android assombrit le fondu
        items = "".join(f'<item android:offset="{o:g}" android:color="{couleur(c, op)}" />' for o, c, op in arrets)
        x1, y1, x2, y2 = (float(a[k]) for k in ("x1", "y1", "x2", "y2"))
        return (f'<gradient android:type="linear" android:startX="{n(x1 + dx)}" android:startY="{n(y1 + dy)}" '
                f'android:endX="{n(x2 + dx)}" android:endY="{n(y2 + dy)}">{items}</gradient>')

    def formes(self):
        corps = self.s[self.s.find("</defs>"):]
        for m in re.finditer(r"<(path|rect|circle) ([^>]*)/>", corps):
            a = attrs(m.group(2))
            f = {k: float(a.get(k, 0)) for k in ("x", "y", "width", "height", "cx", "cy", "r")}
            if m.group(1) == "path":
                d = chemin(a["d"])
            elif m.group(1) == "circle":
                d = f'M{n(f["cx"] - f["r"])} {n(f["cy"])} a{n(f["r"])} {n(f["r"])} 0 1 1 {n(2 * f["r"])} 0 a{n(f["r"])} {n(f["r"])} 0 1 1 {n(-2 * f["r"])} 0 Z'
            else:
                d = f'M{n(f["x"])} {n(f["y"])} h{n(f["width"])} v{n(f["height"])} h{n(-f["width"])} Z'
            yield m.group(1), a, d, self.style.get(a.get("class", ""), {})

    def dessiner(self, d, st):
        def peinture(prop, genre):
            v = st.get(prop, "#000" if prop == "fill" else "none")
            if v == "none":
                return "", ""
            g = re.match(r"url\(#(.+)\)", v)
            if g:
                return "", f'<aapt:attr name="android:{genre}Color">{self.degrade(g.group(1))}</aapt:attr>'
            return f' android:{genre}Color="{couleur(v)}"', ""
        af, ef = peinture("fill", "fill")
        at, et = peinture("stroke", "stroke")
        o = st.get("opacity")
        if o:
            af += f' android:fillAlpha="{o}"' if af or ef else ""
            at += f' android:strokeAlpha="{o}"' if at or et else ""
        if at or et:
            at += f' android:strokeWidth="{st.get("stroke-width", "1").rstrip("px")}"'
        return f'<path android:pathData="{d}"{af}{at}>{ef}{et}</path>' if ef or et else f'<path android:pathData="{d}"{af}{at} />'


def vecteur(nom, l, h, corps, dx=0.0, dy=0.0, dp=None):
    g = f'<group android:translateX="{n(dx)}" android:translateY="{n(dy)}">\n' if dx or dy else "<group>\n"
    (RES / "drawable").mkdir(parents=True, exist_ok=True)
    (RES / f"drawable/{nom}.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<!-- Produit par assets/exporter.py -->\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"\n'
        f'    android:width="{n(dp or l)}dp" android:height="{n((dp or l) * h / l)}dp" '
        f'android:viewportWidth="{n(l)}" android:viewportHeight="{n(h)}">\n{g}' + "\n".join(corps) + "\n</group>\n</vector>\n",
        encoding="utf-8", newline="\n")
    print(nom)


logo = Svg("logoCover.svg")
vecteur("logo", 1909, 768, [logo.dessiner(d, st) for _, _, d, st in logo.formes()], -49, -48, dp=160)

globe = Svg("glob.svg")
vecteur("globe", 599.33, 803.42, [globe.dessiner(d, st) for t, _, d, st in globe.formes() if t != "rect"], dp=360)

# icônes : les tracés noirs (sans classe) de la maquette, chacun dans le rond gris le plus proche
it = Svg("it/homeSearching.svg")
formes = list(it.formes())
ronds = [(float(a["cx"]), float(a["cy"])) for t, a, _, _ in formes if t == "circle"]
noirs = [d for t, a, d, _ in formes if t == "path" and "class" not in a]
for nom, rond in zip(("ic_verifier", "ic_questions", "ic_profil", "ic_reglages"), ronds):
    def ecart(d):
        x, y = map(float, re.match(r"M([-\d.]+) ([-\d.]+)", d).groups())
        return (x - rond[0]) ** 2 + (y - rond[1]) ** 2
    d = min(noirs, key=ecart)
    vecteur(nom, 42, 42, [f'<path android:fillColor="#FF000000" android:pathData="{d}" />'], 21 - rond[0], 21 - rond[1])

g = [d for _, _, d, _ in Svg("iconeMenu.svg").formes()]
kt = ICI.parent / "app/src/main/java/bj/gunble/app/TraceG.kt"
kt.write_text("package bj.gunble.app\n\n/** Le G du logo, en deux morceaux. Produit par assets/exporter.py. */\ninternal val TRACE_G = listOf(\n"
              + "".join(f'    "{d}",\n' for d in g) + ")\n", encoding="utf-8", newline="\n")

# icône du lanceur : le G blanc sur fond noir
L, H = 528.28 - 79, 1055.0 - 24.15
def lanceur(haut):
    k = haut / H
    return (f'<group android:scaleX="{k:.5f}" android:scaleY="{k:.5f}" android:translateX="{54 - (79 + L / 2) * k:.3f}" '
            f'android:translateY="{54 - (24.15 + H / 2) * k:.3f}">' + "".join(f'\n<path android:fillColor="#FFFFFFFF" android:pathData="{d}" />' for d in g) + "\n</group>")
ENTETE = ('<?xml version="1.0" encoding="utf-8"?>\n<!-- Produit par assets/exporter.py -->\n<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
          '    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n')
(RES / "drawable/ic_gunble_g.xml").write_text(ENTETE + lanceur(50) + "\n</vector>\n", encoding="utf-8", newline="\n")
(RES / "drawable/ic_gunble.xml").write_text(
    ENTETE + '<path android:fillColor="#FF000000" android:pathData="M24 0 h60 a24 24 0 0 1 24 24 v60 a24 24 0 0 1 -24 24 h-60 a24 24 0 0 1 -24 -24 v-60 a24 24 0 0 1 24 -24 Z" />\n'
    + lanceur(74) + "\n</vector>\n", encoding="utf-8", newline="\n")
