# Changelog

Eine neue Version entsteht, wenn `version.txt` eine neue Nummer bekommt. Der Abschnitt
mit derselben Nummer wird zu den Release-Notizen auf GitHub.

## Unveröffentlicht
- Spiele können ein Bild anfordern, zum Beispiel für ein Puzzle aus einem eigenen Foto. Die App öffnet dafür die Fotoauswahl von Android oder die Kamera-App. Das Spiel bekommt nur das eine gewählte Bild. Die App braucht dafür keine neue Berechtigung, und andere Dateien gibt sie weiterhin nicht heraus.

## 0.3.1
- Schwarzer Bildschirm behoben: Das Spielfeld wurde ohne feste Größe eingebettet und blieb 0 Pixel groß. Spiele, die ihre Grafik an die Fenstergröße anpassen (Querschläger, Stack & Siege), hatten dadurch keine Fläche. In 0.3.0 lud deshalb gar kein Spiel mehr. Jetzt füllt das Spielfeld immer den Bildschirm, und spätestens nach 2 Sekunden lädt das Spiel auf jeden Fall.

## 0.3.0
- Diagnosemodus (Einstellungen → Diagnose): protokolliert beim Spielen Fehlermeldungen der Seite, fehlgeschlagene Ladevorgänge, WebView-Version und Bildschirmmaße. Das Protokoll lässt sich als .txt speichern oder teilen und bleibt sonst auf dem Gerät.
- Spiele laden erst, wenn der Player seine endgültige Größe hat. Das soll den schwarzen Bildschirm bei Querschläger und Stack & Siege beheben; falls nicht, hilft das Diagnoseprotokoll.
- Die GitHub-Version enthält kein Google-Play-Spiele-SDK mehr und damit keinen unfreien Code.
- TrueGames steht unter der GPL-3.0; die Lizenzseite in der App nennt das jetzt.

## 0.2.0
Erste Version auf GitHub.
- Katalog mit Querschläger, Stack & Siege und Polimetris; er lädt sich live und signiert von GitHub Pages.
- Bibliothek mit eigenen Links und installierten Apps, Suche, Verknüpfungen auf dem Startbildschirm.
- Screenshots im Vollbild: wischen, zoomen, schließen.
- 12 TrueGames-Erfolge; Spiele können optional ihren Fortschritt anzeigen.
- Export und Import der Bibliothek.
- Hinweis auf neue Versionen (nur diese GitHub-Version); die APK lädst du im Browser herunter.
- Keine Werbung, keine Käufe, kein Tracking.
