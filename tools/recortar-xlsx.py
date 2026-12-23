#!/usr/bin/env python3
"""Quita de los ean*.xlsx de assets lo que la app no lee: fotos, dibujos y tablas dinámicas.

Uso: python3 tools/recortar-xlsx.py
"""
import glob
import os
import posixpath
import re
import zipfile
from xml.dom import minidom

ASSETS = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets")
FUERA = ("xl/media/", "xl/drawings/", "xl/pivotCache/", "xl/pivotTables/")
# Elementos que solo apuntan a una parte quitada.
ELEMENTOS = "drawing|legacyDrawing|legacyDrawingHF|picture|pivotCache"


def recortar(ruta):
    with zipfile.ZipFile(ruta) as z:
        infos = z.infolist()
        partes = {i.filename: z.read(i) for i in infos}
    fuera = {n for n in partes if n.startswith(FUERA)}
    if not fuera:
        return False

    cambiadas = set()
    for nombre in [n for n in partes if n.endswith(".rels") and n not in fuera]:
        base = posixpath.dirname(posixpath.dirname(nombre))
        ids = []

        def quitar(m):
            relacion = m.group(0)
            destino = re.search(r'Target="([^"]*)"', relacion).group(1)
            if destino.startswith("/"):
                destino = destino[1:]
            else:
                destino = posixpath.normpath(posixpath.join(base, destino))
            if 'TargetMode="External"' in relacion or destino not in fuera:
                return relacion
            ids.append(re.search(r'Id="([^"]*)"', relacion).group(1))
            return ""

        texto = re.sub(r"<Relationship\b[^>]*?/>", quitar, partes[nombre].decode())
        if not ids:
            continue
        partes[nombre] = texto.encode()
        cambiadas.add(nombre)

        origen = posixpath.join(base, posixpath.basename(nombre)[: -len(".rels")])
        if origen not in partes:
            continue
        xml = partes[origen].decode()
        for i in ids:
            ref = rf'\s\w+:id="{i}"'
            xml = re.sub(rf"<(?:{ELEMENTOS})\b[^>]*?{ref}[^>]*?/>", "", xml)
            xml = re.sub(rf"(<pageSetup\b[^>]*?){ref}", r"\1", xml)
        partes[origen] = re.sub(r"<pivotCaches>\s*</pivotCaches>", "", xml).encode()
        cambiadas.add(origen)

    tipos = "[Content_Types].xml"
    partes[tipos] = re.sub(
        r'<Override\b[^>]*?PartName="/([^"]*)"[^>]*?/>',
        lambda m: "" if m.group(1) in fuera else m.group(0),
        partes[tipos].decode(),
    ).encode()

    for nombre in cambiadas | {tipos}:
        minidom.parseString(partes[nombre])  # falla si el recorte rompió el XML

    temporal = ruta + ".tmp"
    with zipfile.ZipFile(temporal, "w") as z:
        for info in infos:
            if info.filename not in fuera:
                z.writestr(info, partes[info.filename], zipfile.ZIP_DEFLATED, 9)
    os.replace(temporal, ruta)
    return True


antes = despues = cambiados = 0
for ruta in sorted(glob.glob(os.path.join(ASSETS, "ean*.xlsx"))):
    antes += os.path.getsize(ruta)
    cambiados += recortar(ruta)
    despues += os.path.getsize(ruta)
print(f"{cambiados} libros recortados: {antes // 1024} KB -> {despues // 1024} KB")
