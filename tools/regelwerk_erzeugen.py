"""Setzt die Verfassung und erzeugt PDF und Navigation aus demselben Dokument.

Aufruf: python3 tools/regelwerk_erzeugen.py
Benötigt pdflatex und pypdf. --pruefen prüft ausschließlich vorhandene Ergebnisse.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess

from pypdf import PdfReader
from pypdf.generic import ArrayObject, Destination, Fit, TextStringObject

ROOT = Path(__file__).resolve().parents[1]
DOCS = ROOT / "docs"
BUILD = ROOT / "build/regelwerk"
RAW = ROOT / "apps/android/src/main/res/raw"
OUTPUT = ROOT / "output/pdf/fiatstandard-verfassung-des-lebensraums.pdf"


def dateipruefsumme(pfad: Path) -> str:
    return hashlib.sha256(pfad.read_bytes()).hexdigest()


def navigation(pdf: Path, aux: Path) -> dict:
    reader = PdfReader(pdf)
    names = reader.named_destinations

    def ziel(dest):
        if isinstance(dest, (str, TextStringObject)):
            dest = names[str(dest)]
        elif isinstance(dest, ArrayObject):
            dest = Destination("Verweis", dest[0], Fit(str(dest[1]), tuple(dest[2:])))
        page = reader.get_destination_page_number(dest)
        assert page is not None and 0 <= page < len(reader.pages), dest
        height = float(reader.pages[page].mediabox.height)
        top = float(dest.top) if dest.top is not None else height
        # Die Artikelmarke liegt unmittelbar unter der Überschrift.
        return {"seite": page, "hoehe": round(max(0, min(1, (height - top - 36) / height)), 6)}

    labels = {}
    for line in aux.read_text().splitlines():
        m = re.match(r"\\newlabel\{([^}]+)\}\{\{[^}]*\}\{[^}]*\}\{.*\}\{([^}]+)\}\{\}\}", line)
        if m:
            labels[m[1]] = m[2]
    entries = [{"kennung": "inhalt", "titel": "Inhaltsverzeichnis", **ziel(names[labels["inhalt"]])}]
    entries.append({"kennung": "praeambel", "titel": "Präambel", **ziel(names[labels["praeambel"]])})
    articles = re.findall(r"\\artikel\{([^}]+)\}\{([^}]+)\}", (DOCS / "verfassung-artikel.tex").read_text())
    for number, (label, title) in enumerate(articles, 1):
        assert labels[label] == f"artikel.{number}", (label, labels[label])
        entries.append({"kennung": label, "titel": f"Artikel {number}: {title}", **ziel(names[labels[label]])})
    for label, title in [("anhang:bedienung", "Bedienung und Auslegungshilfen"), ("anhang:begriffe", "Begriffsverzeichnis")]:
        entries.append({"kennung": label, "titel": title, **ziel(names[labels[label]])})

    pages = []
    for page in reader.pages:
        width, height = float(page.mediabox.width), float(page.mediabox.height)
        links = []
        for ref in page.get("/Annots", []):
            annotation = ref.get_object()
            if annotation.get("/Subtype") != "/Link":
                continue
            action = annotation.get("/A", {})
            dest = annotation.get("/Dest")
            if action.get("/S") == "/GoTo":
                dest = action["/D"]
            if dest is None:
                raise ValueError("Nicht unterstützter Verweis im Regelwerk")
            x1, y1, x2, y2 = map(float, annotation["/Rect"])
            links.append({"links": x1 / width, "oben": (height - y2) / height,
                          "breite": (x2 - x1) / width, "hoehe": (y2 - y1) / height,
                          "ziel": ziel(dest)})
        pages.append({"verhaeltnis": height / width, "verweise": links})
    return {"pruefsumme": dateipruefsumme(pdf), "abschnitte": entries, "seiten": pages}


def pruefen():
    data = json.loads((RAW / "handbuch_abschnitte.json").read_text())
    pdf = RAW / "handbuch.pdf"
    assert data["pruefsumme"] == dateipruefsumme(pdf), "PDF und Navigation gehören nicht zusammen"
    assert OUTPUT.read_bytes() == pdf.read_bytes(), "Ausgabe und eingebundenes PDF unterscheiden sich"
    reader = PdfReader(pdf)
    assert len(data["seiten"]) == len(reader.pages)
    assert len({e["kennung"] for e in data["abschnitte"]}) == len(data["abschnitte"])
    for entry in data["abschnitte"]:
        assert 0 <= entry["seite"] < len(reader.pages)
        if entry["kennung"].startswith("art:"):
            heading = entry["titel"].split(":", 1)[0]
            assert heading in reader.pages[entry["seite"]].extract_text(), entry
    kotlin = (ROOT / "apps/android/src/main/java/de/teutonstudio/zentralbank/schnittstelle/ausgabe/Handbuch.kt").read_text()
    keys = set(re.findall(r'^    [A-Z_]+\("([^"]+)"\)', kotlin, re.M))
    assert keys and keys <= {e["kennung"] for e in data["abschnitte"]}, "Abschnittsziel fehlt"
    for page in data["seiten"]:
        for link in page["verweise"]:
            assert 0 <= link["ziel"]["seite"] < len(reader.pages)
    pruefe_gitter()
    print(f"Geprüft: {len(reader.pages)} Seiten, {len(data['abschnitte'])} Abschnittsziele, "
          f"{sum(len(p['verweise']) for p in data['seiten'])} Verweise; PDF-Prüfsumme stimmt.")


def pruefe_gitter():
    def ecken(i, j, t):
        return {(i + 1, j), (i, j + 1), (i + 1, j + 1) if t else (i, j)}
    dreiecke = {(i, j, t): ecken(i, j, t) for i in range(-5, 6) for j in range(-5, 6) for t in (0, 1)}
    erwartet = {key for key, e in dreiecke.items() if (0, 0) in e}
    quelle = (DOCS / "regelwerk-einzugsfelder.tex").read_text()
    for stufe, name in enumerate(("i", "ii", "iii")):
        if stufe:
            erwartet = {k for k, e in dreiecke.items() if any(len(e & dreiecke[n]) >= 2 for n in erwartet)}
        macro = re.search(r"\\newcommand\{\\einzugsfelder" + name + r"\}\{%(.*?)(?=\\newcommand|\Z)", quelle, re.S).group(1)
        felder = [tuple(map(int, gruppe)) for gruppe in re.findall(r"\\gitterdreieck\{(-?\d+)\}\{(-?\d+)\}\{([01])\}", macro)]
        assert len(felder) == len(set(felder)) == (6, 12, 24)[stufe]
        assert set(felder) == erwartet, f"Falsche Feldmenge in Einzugsstufe {stufe + 1}"


def erzeugen():
    BUILD.mkdir(parents=True, exist_ok=True)
    env = dict(os.environ, SOURCE_DATE_EPOCH="1789776000", FORCE_SOURCE_DATE="1", TZ="UTC")
    # Konvergenzprüfung erfasst Inhaltsverzeichnis und sämtliche Querverweise.
    previous = None
    for _ in range(5):
        result = subprocess.run(["pdflatex", "-interaction=nonstopmode", "-halt-on-error",
                                 f"-output-directory={BUILD}", "handbuch.tex"],
                                cwd=DOCS, env=env, capture_output=True, text=True, errors="replace")
        if result.returncode:
            raise RuntimeError(result.stdout[-6000:])
        current = (BUILD / "handbuch.aux").read_bytes()
        if current == previous:
            break
        previous = current
    else:
        raise RuntimeError("Querverweise erreichen keinen stabilen Stand")
    log = (BUILD / "handbuch.log").read_text(errors="replace")
    for bad in ["undefined references", "multiply defined", "Overfull", "has been referenced but does not exist", "destination with the same identifier"]:
        if bad in log:
            raise RuntimeError(f"Satzprüfung fehlgeschlagen: {bad}")
    pdf = BUILD / "handbuch.pdf"
    data = navigation(pdf, BUILD / "handbuch.aux")
    RAW.mkdir(parents=True, exist_ok=True)
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(pdf, RAW / "handbuch.pdf")
    shutil.copyfile(pdf, OUTPUT)
    (RAW / "handbuch_abschnitte.json").write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n")
    pruefen()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--pruefen", action="store_true")
    args = parser.parse_args()
    pruefen() if args.pruefen else erzeugen()
