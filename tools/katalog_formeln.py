"""Erzeugt die transparenten LaTeX-Formeln im Regelbuch. Kein TeX auf dem Gerät nötig."""
from pathlib import Path
from subprocess import run
from tempfile import TemporaryDirectory

AUSGABE = Path(__file__).resolve().parents[1] / "apps/android/src/main/res/drawable-nodpi"
KORB = r"(\text{Rohstoff},\,\text{Anzahl})\in\text{Warenkorb}"
FORMELN = {
    "marktpreis": r"""\operatorname{Marktpreis}(\text{Rohstoff},\text{Runde})=
        \frac{\text{Gesamtumsatz}}{\text{gehandelte Menge}}""",
    "preisrate": r"""\operatorname{Preisinflation}(\text{Rohstoff},\text{Runde}) =
        \frac{\operatorname{Marktpreis}(\text{Rohstoff},\text{Runde})}
             {\operatorname{Marktpreis}(\text{Rohstoff},\text{Runde}-1)} - 100\,\%""",
    "inflation": r"""\operatorname{Preisinflation}(\text{Warenkorb}) =
        \frac{\displaystyle\sum_{\substack{\Korb\\
                  \text{aktuell}-5\;\leq\;\text{Runde}\;<\;\text{aktuell}}}
                  \text{Anzahl}\cdot\operatorname{Preisinflation}(\text{Rohstoff},\text{Runde})}
             {\displaystyle 5\cdot\sum_{\Korb}\text{Anzahl}}""".replace(r"\Korb", KORB),
    "leitzins": r"""\operatorname{Leitzins}(\text{neue Runde})=
        \max\!\left(0\,\%,\,\text{bisheriger Leitzins}+\text{Zinsanpassung}\right)""",
}


def main():
    AUSGABE.mkdir(exist_ok=True)
    with TemporaryDirectory() as ordner:
        for name, formel in FORMELN.items():
            tex = Path(ordner) / "formel.tex"
            tex.write_text(r"""\documentclass[12pt]{article}
\usepackage{amsmath}
\pagestyle{empty}
\begin{document}
\[""" + formel + r"""\]
\end{document}
""", encoding="utf-8")
            run(["latex", "-no-shell-escape", "-interaction=batchmode", "-halt-on-error", tex.name],
                cwd=ordner, check=True)
            run(["dvipng", "-q", "-T", "tight", "-D", "600", "-bg", "Transparent",
                 "-o", str(AUSGABE / f"formel_{name}.png"), "formel.dvi"], cwd=ordner, check=True)


if __name__ == "__main__":
    main()
