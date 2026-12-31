# Changelog

Eine neue Version entsteht, wenn `version.txt` eine neue Nummer bekommt. Der Abschnitt
mit derselben Nummer wird zu den Release-Notizen auf GitHub.

## 0.10.1

- Spiele können jetzt auch in der App vibrieren, zum Beispiel Orbitalschrott. Bisher ging das nur im Browser. Android fragt dich dafür nichts. Ausschalten kannst du die Vibration in den Optionen des Spiels.

## 0.10.0

- Bibliothek: Der Knopf neben der Sortierung wechselt jetzt auch hier zwischen Kacheln und Liste. In der Liste siehst du mehr Spiele auf einmal, mit Spielzeit, Erfolgen und Menü.
- Entdecken und Bibliothek merken sich die Ansicht getrennt.

## 0.9.0

- Entdecken: Am rechten Rand ist jetzt immer ein Stück der nächsten Kachel zu sehen, wenn eine Reihe weitergeht. Bisher endete die zweite Kachel auf manchen Handys genau am Rand.
- Jede Reihe zeigt „Alle“ mit der Anzahl der Spiele. Ein Tipp auf die Überschrift öffnet die ganze Kategorie untereinander. Die Zurück-Geste führt zur Übersicht zurück.
- Die Kategorien bleiben beim Scrollen oben stehen. „Neu“ und „Kurz & offline“ sind jetzt auch dabei.
- Neue Listenansicht: Der Knopf rechts neben den Kategorien wechselt zwischen Kacheln und Liste. Die App merkt sich die Wahl.

## 0.8.4

- „Gestern“ stimmt jetzt: In der Bibliothek richtet sich „heute“ und „gestern“ nach dem Datum. Bisher stand bei einem Start gestern Abend am nächsten Morgen noch „heute“.

## 0.8.3

- Der Elternbereich sperrt sich jetzt von selbst, sobald du ihn verlässt. Extra „Sperren“ zu tippen ist nicht mehr nötig.
- Willst du danach Links hinzufügen, Daten importieren oder ein Update laden, tippe im Elternbereich auf „Höchstens 5 Minuten offen lassen“.

## 0.8.2

- Eltern-PIN: Die 6. Ziffer entsperrt sofort. Der Knopf „Entsperren“ entfällt, die Tastatur öffnet sich von selbst.
- Der Elternmodus wird jetzt Schritt für Schritt eingerichtet: Alter wählen, PIN wählen, PIN wiederholen. Sind beide PINs gleich, ist er sofort eingeschaltet. Sind sie verschieden, sagt die App das gleich.
- „PIN ändern“ und „PIN vergessen“ laufen genauso.

## 0.8.1

- Updates (nur in dieser Version von GitHub): Die App lädt die neue Version jetzt selbst herunter, prüft sie und öffnet danach die Installation. Der Umweg über den Browser entfällt.
- Ist die neue Version schon geladen, zeigt die App gleich „Installieren“. Beim ersten Mal fragt Android, ob TrueGames Apps installieren darf.

## 0.8.0

- Elternmodus (nur in dieser Version von GitHub): Unter Einstellungen → Elternmodus wählst du eine Altersstufe (USK 0, 6, 12 oder 16) und eine Eltern-PIN mit 6 Ziffern. Die App zeigt deinem Kind danach nur erlaubte Spiele. Gesperrte Spiele sind unsichtbar und starten auch nicht über Verknüpfungen.
- Du kannst einzelne Spiele abweichend vom Alter erlauben oder sperren. Eigene Links und Apps sind gesperrt, bis du sie erlaubst. Links, die den Browser öffnen, bleiben immer gesperrt.
- Ohne PIN führt kein Weg aus der App in den Browser: Links nach außen, Teilen, Import und Export, Hinzufügen und der Update-Download brauchen die PIN. In Spielen sind Links nach außen gesperrt. Die Anmeldung in Spielen erlaubst du bei Bedarf eigens.
- PIN vergessen: Der Wiederherstellungscode vom Einrichten setzt eine neue PIN. Nach 5 falschen Eingaben gibt es eine Wartezeit.
- Grenze: Wer die App-Daten löscht oder die App neu installiert, schaltet den Elternmodus aus. Andere Browser und Apps auf dem Gerät sperrt TrueGames nicht. Dafür ist die Kindersicherung des Geräts da, zum Beispiel Google Family Link.
- Player: Eine zweite Sperre prüft jede Anfrage eines Spiels. Katalogspiele erreichen nur ihre eigenen Adressen, auch bei Formularen und eingebetteten Seiten.

## 0.7.2

- Oberer Rand: Die Statusleiste von Android überdeckt den Titel „TrueGames“ in Entdecken nicht mehr. Seit 0.5.0 fehlte dort der Abstand.

## 0.7.1

- Zurück-Geste im Spiel: Hat das Spiel eine vorige Seite, zum Beispiel von „Info“ zur Startseite, geht die Geste dorthin. Erst auf der Startseite des Spiels kommt „Weiterspielen oder beenden“. Nach „Startseite“ im Menü und nach dem Rücksprung von der Anmeldung beginnt der Verlauf neu.

## 0.7.0

- Dateien für Spiele: Spiele können Sicherungen und Spielstände speichern und laden, zum Beispiel Seelenriss und Gewächshaus 7. Beim Speichern öffnet die App den Android-Dialog „Speichern unter“, beim Laden den Android-Dateidialog. Du wählst jedes Mal selbst, welche Datei und wohin. Erlaubt sind nur Text- und Spielstand-Dateien bis 5 MB und nur von der eigenen Adresse des Spiels. Andere Downloads bleiben gesperrt.
- window.TrueGames gibt es für Spiele jetzt immer (apiVersion 2, Vertrag in truegames-core docs/architektur.md 8.9). Diagnose-Einträge nimmt die App weiter nur bei eingeschalteter Diagnose an.

## 0.6.0

- Prüfung beim App-Start: Die App lädt bei jedem Start den Katalog neu. Ist er unverändert, kostet das nur eine kurze Anfrage (ETag). Gibt es einen neuen Katalog, erscheint kurz „Katalog aktualisiert“.
- Neue App-Version (nur GitHub-Version): Die App fragt bei jedem Start nach, höchstens alle 15 Minuten (vorher einmal am Tag). Gibt es eine neue Version, erscheint oben das Band mit „Herunterladen“, und der Reiter „Einstellungen“ bekommt einen roten Punkt. „Später“ blendet das Band bis zur nächsten Version aus. Der rote Punkt und der Download-Knopf in den Einstellungen bleiben, bis die neue Version installiert ist.

## 0.5.1

- Anmeldung bei truegames-id öffnet im Custom Tab bevorzugt Chrome, wenn installiert, sonst den Standardbrowser. Grund: Manche Browser, zum Beispiel Ecosia, bieten im Custom Tab keine Passkeys an. Andere Links aus den Spielen öffnen weiter im Standardbrowser. Das Diagnoseprotokoll nennt den genutzten Browser.
- Diagnose: Abschnittszeilen (Spielstart, Diagnose ein/aus) haben jetzt event.name „app.section“ statt „app.----“.

## 0.5.0
- Gemeinsame TrueGames-Diagnose: „An Diagnose senden“ überträgt das Protokoll nach einer Vorschau an den Diagnosedienst (Format OpenTelemetry). Danach nennst du nur noch die Lauf-ID.
- Lauf-ID pro Einschalten, Hinweisband „Diagnose aktiv“ mit „Beenden“, automatisches Ausschalten nach 24 Stunden.
- Gesendete und gespeicherte Protokolle sind geschwärzt: ohne Textproben der Spielseiten, ohne Parameter in Adressen, ohne Tokens und Partie-Codes.
- Spiele können bei eingeschalteter Diagnose eigene Einträge über `window.TrueGames` anhängen, nur von ihren eigenen Adressen.

## 0.4.2
- Anmeldung repariert: Die App hat den Rücksprung von truegames-id verworfen, weil sie die Bibliotheks-ID (`cat-…`) statt der Katalog-ID verglichen hat. Abgelehnte Rücksprünge stehen jetzt auch im Diagnoseprotokoll.

## 0.4.1
- Der Spiel-Player gibt sich gegenüber Spielen als „TrueGames/<Version>“ zu erkennen (Zusatz im User-Agent). Spiele starten die Anmeldung dann zuverlässig mit Rücksprung in die App, statt im Browser-Tab weiterzulaufen.

## 0.4.0
- Anmeldung in Spielen über truegames-id: Startet ein Spiel die Anmeldung, öffnet sie sich im Browser-Tab. Danach springt die App zurück ins Spiel und gibt einen Einmal-Code nur an dieses Spiel weiter. So funktionieren auch Google und Microsoft, die eine Anmeldung direkt im Spiel sperren.
- Passkeys im Spiel, wenn ein Spiel die Anmeldeseiten von truegames-id selbst im Player lädt und die WebView das unterstützt.
- Das Diagnoseprotokoll schreibt Adressen ohne Parameter, damit keine Einmal-Codes oder Spielerdaten darin landen.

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
