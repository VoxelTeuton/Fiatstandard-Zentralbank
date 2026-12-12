"""Eingefrorene Kotlin-Referenz fuer den optionalen Offlinevergleich bereitstellen."""
from pathlib import Path
import hashlib
import json
import shutil
import zipfile

root = Path.cwd()
vorlage = Path(__file__).resolve().parent
ziel = root / "tools/simulation/build/bot-gegnervergleich"
src = ziel / "src"
archiv = vorlage / "referenz-vor-baureserve.zip"
if not (root / "gradlew").is_file():
    raise SystemExit("Im Repository-Stamm ausfuehren.")
if hashlib.sha256(archiv.read_bytes()).hexdigest() != "08da1771298496a15068dcf460bb3476451a6e0b5faf9580a63180558c6c2c7b":
    raise SystemExit("Referenzarchiv stimmt nicht mit der festgelegten Pruefsumme ueberein.")
with zipfile.ZipFile(archiv) as z:
    manifest = json.loads(z.read("referenz-sha256.json"))
    for name, sha in manifest.items():
        if Path(name).name != name or not name.endswith(".kt"):
            raise SystemExit("Ungueltiger Referenzdateiname.")
        daten = z.read("referenz/" + name)
        if hashlib.sha256(daten).hexdigest() != sha:
            raise SystemExit("Ungueltige Referenzpruefsumme: " + name)
        pfad = src / "referenz" / name
        if pfad.exists() and pfad.read_bytes() != daten:
            raise SystemExit("Lokale Referenz wurde veraendert: " + str(pfad))
        pfad.parent.mkdir(parents=True, exist_ok=True)
        pfad.write_bytes(daten)
    for name in ("quellen-sha256.json", "referenz-sha256.json"):
        (ziel / name).write_bytes(z.read(name))
shutil.copyfile(vorlage / "BotGegnerVergleichTest.kt", src / "BotGegnerVergleichTest.kt")
print("Referenz geprueft und bereitgestellt:", len(manifest), "Kotlin-Dateien")
