#!/usr/bin/env python3
"""
Genera las fuentes Inter empaquetadas en la app.

El archivo original (inter.ttc) traía 36 faces (9 pesos x normal/itálico x
Inter/Inter Display) y pesaba ~13 MB, pero la app solo usa 4 pesos upright
del Inter de texto. Además, Android lee un .ttc desde res/font tomando solo
el primer face, así que los pesos declarados en Type.kt no se aplicaban.

Este script extrae esos 4 faces, deja únicamente los caracteres que la app
puede mostrar (latín + puntuación + símbolos de UI) y los deja como TTF
separados: uno por peso, para que Compose elija el archivo correcto.

Uso:
    python3 tools/subset-font.py [ruta/inter.ttc]

Salida:
    app/src/main/res/font/inter_regular.ttf
    app/src/main/res/font/inter_medium.ttf
    app/src/main/res/font/inter_semibold.ttf
    app/src/main/res/font/inter_bold.ttf
"""

import subprocess
import sys
from pathlib import Path

from fontTools.ttLib import TTFont

ROOT = Path(__file__).resolve().parent.parent
SRC = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "app/src/main/res/font/inter.ttc"
OUT_DIR = ROOT / "app/src/main/res/font"

# Face dentro del .ttc -> peso de Compose. Índices verificados con fontTools
# sobre el .ttc original (name ID 4 == "Inter Regular"/"Medium"/"SemiBold"/"Bold").
FACES = {
    0: ("inter_regular.ttf", "Regular", 400),
    10: ("inter_medium.ttf", "Medium", 500),
    12: ("inter_semibold.ttf", "SemiBold", 600),
    14: ("inter_bold.ttf", "Bold", 700),
}

# Latín + puntuación + símbolos. El contenido dinámico (nombres de locales,
# marcas y descripciones de producto) viene de Excel/red, así que se cubre
# todo el rango latino, no solo los caracteres que aparecen en el código.
UNICODES = ",".join(
    [
        "U+0020-007E",  # ASCII imprimible
        "U+00A0-00FF",  # Latin-1: á é í ñ ó ú ¿ ¡ × ° ·
        "U+0100-017F",  # Latin Extended-A
        "U+02BB-02BC, U+02C6-02DC",  # comillas/acentos sueltos
        "U+0300-036F",  # diacríticos combinantes
        "U+1E00-1EFF",  # Latin Extended Additional ( vietnamita)
        "U+2000-206F",  # punctuation: — “ ” ‘ ’ … ‰ •
        "U+2070-209F",  # superíndices y subíndices
        "U+20A0-20CF",  # símbolos de moneda
        "U+2100-214F",  # letterlike: ™ № ℃
        "U+2150-218F",  # formas de número: ½ ¼ ¾
        "U+2190-21FF",  # flechas: → ← ↻
        "U+2200-22FF",  # operadores matemáticos: ÷ ± ≤ ≥
        "U+25A0-25FF",  # formas geométricas: ▲ ● ◆
        "U+2600-26FF",  # símbolos varios: ✓ ★ ⚠
        "U+2700-27BF",  # dingbats
        "U+2B00-2BFF",  # flechas y bloques extra
    ]
)

# tnum (dígitos de ancho fijo) lo usa Type.kt; pnum/zero/frac/numr/dnom
# mantienen los dígitos tabulares y las fracciones de Inter.
FEATURES = ",".join(
    [
        "kern", "liga", "clig", "calt", "ccmp", "locl", "mark", "mkmk",
        "rlig", "rvrn", "palt", "paltc", "tnum", "pnum", "zero", "frac",
        "numr", "dnom", "case",
    ]
)


def normalize_names(path: Path, family: str, style: str) -> None:
    """Deja los cuatro archivos en la misma familia 'Inter'.

    Sin esto, Medium y SemiBold quedaban como familias propias
    ('Inter Medium') y el sistema no los agrupaba con 'Inter'.
    """
    font = TTFont(path)
    name = font["name"]
    postscript = f"Inter-{style}" if style != "Regular" else "Inter"
    for record in list(name.names):
        if record.nameID in (1, 16):
            name.setName(family, record.nameID, record.platformID, record.platEncID, record.langID)
        elif record.nameID in (2, 17):
            name.setName(style, record.nameID, record.platformID, record.platEncID, record.langID)
        elif record.nameID == 4:
            name.setName(f"{family} {style}", record.nameID, record.platformID, record.platEncID, record.langID)
        elif record.nameID == 6:
            name.setName(postscript, record.nameID, record.platformID, record.platEncID, record.langID)
    # macStyle bold solo en el peso 700.
    font["head"].macStyle = 1 if style == "Bold" else 0
    font.save(path)


def main() -> int:
    if not SRC.exists():
        print(
            f"No existe la fuente origen: {SRC}\n"
            "Descarga Inter (https://rsms.me/inter/) y pasa el .ttc como argumento:\n"
            "    python3 tools/subset-font.py ruta/inter.ttc",
            file=sys.stderr,
        )
        return 1

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    total = 0
    for index, (filename, style, weight) in FACES.items():
        out = OUT_DIR / filename
        cmd = [
            "pyftsubset",
            str(SRC),
            f"--font-number={index}",
            f"--output-file={out}",
            f"--unicodes={UNICODES}",
            f"--layout-features={FEATURES}",
            "--name-IDs=0,1,2,3,4,5,6,16,17",
            "--name-legacy",
            "--notdef-outline",
            "--recommended-glyphs",
            "--drop-tables+=DSIG",
            "--no-hinting",
        ]
        subprocess.run(cmd, check=True)
        normalize_names(out, "Inter", style)
        size = out.stat().st_size
        total += size
        print(f"{filename:24s} face={index:2d} peso={weight} {size/1024:8.1f} KB")

    print(f"\nTotal: {total/1024/1024:.2f} MB")
    print(f"Original: {SRC.stat().st_size/1024/1024:.2f} MB")
    print(f"Ahorro: {(SRC.stat().st_size - total)/1024/1024:.2f} MB")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
