# Der Fiatstandard – Regelwerk mk2

Das verbindliche Regelwerk des Regelprofils `fiatstandard-mk2` ist die
[Verfassung des gemeinsamen Lebensraums](handbuch.tex).

Die mit der Android-Anwendung ausgelieferte PDF-Fassung wird aus dieser
LaTeX-Quelle und den eingebundenen TikZ-Grafiken in
[`regelwerk-grafiken.tex`](regelwerk-grafiken.tex) erzeugt. Dieses Dokument
enthält bewusst keine zweite Abschrift der Regeln, damit Wortlaut, Abbildungen
und Anwendung nicht auseinanderfallen.

Der vollständige Artikeltext steht in [verfassung-artikel.tex](verfassung-artikel.tex).
Die [fertige PDF-Fassung](../output/pdf/fiatstandard-verfassung-des-lebensraums.pdf)
umfasst Normtext, Erläuterungen, Rechenbeispiele und geometrische Abbildungen.
Bekannte Abweichungen der Fachlogik werden im [Abgleich](REGELWERK_ABGLEICH.md)
ausdrücklich festgehalten; die redaktionelle Überarbeitung behebt sie nicht.

## Herstellung und Prüfung

Voraussetzungen: Python mit `pypdf`, eine vollständige LaTeX-Installation mit
`pdflatex`, KOMA-Script, TikZ, `tcolorbox` und den in `handbuch.tex` genannten Paketen.

```sh
python3 tools/regelwerk_erzeugen.py
python3 tools/regelwerk_erzeugen.py --pruefen
```

Der erste Aufruf setzt das Dokument bis zum stabilen Querverweisstand, weist
fehlende Sprungziele und übervolle Satzzeilen zurück und erzeugt gemeinsam:

- `apps/android/src/main/res/raw/handbuch.pdf`
- `apps/android/src/main/res/raw/handbuch_abschnitte.json`
- `output/pdf/fiatstandard-verfassung-des-lebensraums.pdf`

Die Abschnittsseiten und berührbaren Querverweise stammen aus den tatsächlichen
PDF-Sprungzielen. Eine SHA-256-Prüfsumme verhindert die Verwendung eines
Verzeichnisses mit einer anderen PDF-Fassung. Zwischenprodukte liegen unter
`build/regelwerk/`. Änderungen an Text oder Zeichnungen erfordern einen erneuten
Herstellungslauf; die fertigen Seiten sind anschließend bildlich zu prüfen.

Die Android-Anzeige verwendet die öffentliche `PdfRenderer`-Schnittstelle und
benötigt keine Verbindung ins Internet. Die Fachansichten und Dialoge öffnen
stabile Artikelkennungen. Die Inhaltsauswahl erschließt alle Artikel. Seite,
Vergrößerung und Leseposition werden bei Wiederherstellung der Ansicht erhalten.
Der Regelwerksdialog ersetzt den darunterliegenden Spielinhalt nicht.

## Kartenherkunft

Globus, der amerikanische Doppelkontinent und der eurasisch-afrikanische
Doppelkontinent beruhen auf Natural Earth. Die historischen Westeros-Daten
unterliegen CC BY-NC-SA 3.0. Das Quellenverzeichnis beschreibt Projektionen,
Rohstoffregionen und Herstellung. [Kartenquellen](../tools/karten/quellen/README.md)
