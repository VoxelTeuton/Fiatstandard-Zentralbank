# Eurasien und Westeros – Prüfstand 19.09.2026

## Ergebnis

Europa / Eurasien und Westeros erscheinen als Vorlagenordner mit je fünf
Auflösungen und Spielerempfehlungen. Spielauswahl (lokal und Netzwerk) sowie
Lebensraumverwaltung benutzen dieselbe Auswahlkomponente. Eigene Karten bleiben
einzelne Einträge. Auch die Testpartie verwendet die gemeinsame Eurasienquelle.

## Ausgeführt

```sh
./gradlew :core:domain:test :tools:simulation:test \
  :apps:android:testDebugUnitTest :apps:android:assembleDebug \
  :apps:android:assembleDebugAndroidTest architekturPruefen
python tools/karten/generiere_vorlagen.py
```

- 176 Domain-, 24 Simulations- und 148 Android-Modultests bestanden.
- Android-App und Instrumentierungstest-APK erfolgreich gebaut.
- Architekturprüfung und `git diff --check` bestanden.
- Alle zehn Raster als Abbildungen in Androids Koordinatenkonvention visuell
  geprüft: Norden oben, Osten rechts, kein Abschneiden am Hexagonrand.
- Regionen geprüft: Iberien, Balkan/Peloponnes, Anatolien, Kaukasus, Levante,
  Nordafrika, Moskau, Sibirien, Wladiwostok, Kamtschatka und Tschukotka.
- Durchgehende Landverbindungen zu diesen Festlandregionen in jeder Größe.
- Irland, Großbritannien und Festland in jeder Größe getrennt.
- Westeros: Verbindung Norden–Dorne und getrennte Bäreninsel in jeder Größe.
- Alle Vorlagen enthalten nach dem gemeinsamen Laden jede Rohstoffvorkommensart.
- Simulationskatalog startet alle Vorlagen mit drei und sieben Spielern.
- Ordnerbildung, Größensortierung und Trennung eigener Karten getestet.
- Erneute Offline-Erzeugung: sämtliche Kartendateien bytegleich (SHA-256-Vergleich).

## Grenzen dieser Prüfung

Der Compose-Dialogtest wurde kompiliert, aber nicht auf einem Android-Gerät
ausgeführt. Ein temporärer Emulator stürzte mit Softwaregrafik ab; mit Hostgrafik
startete er, die ADB-Anmeldung blieb jedoch `unauthorized`. Er wurde danach
beendet. Deshalb liegen keine Laufzeit-Screenshots des Dialogs auf Telefon oder
Tablet vor. Die Kartenabbildungen prüfen die Rastergeometrie, nicht die komplette
Filament-Darstellung oder deren Leistung auf Geräten.

Kleine Auflösungen vereinfachen die Geografie. Inselanker können geringfügig
verschoben und kleine Inselgruppen zusammengefasst sein. Gelände ist spielerisch
angenähert. Die Westeros-Geometrie ist eine nichtkommerzielle Fan-Kartenadaption;
Quellen, Änderungen und Lizenz stehen in
[Kartenquellen](../tools/karten/quellen/README.md).
