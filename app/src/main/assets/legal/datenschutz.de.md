# Datenschutz

Kurz gesagt: TrueGames hat kein Konto, kein Analytics, kein Crash-SDK und keine Werbung. Deine Bibliothek bleibt auf deinem Gerät.

## Was auf deinem Gerät bleibt
- Deine Bibliothek, Spielzeiten und die Erfolge der Spiele speichert die App nur lokal.
- Die Liste der Apps, die du hinzufügst, verlässt dein Gerät nie. Sie ist auch von der Android-Datensicherung ausgeschlossen.
- Spielstände speichern die Spiele selbst. TrueGames liest nur die optionale Fortschrittsdatei eines geprüften Spiels (Schlüssel `truegames.progress`), um Erfolge anzuzeigen.
- **Elternmodus (nur die Version von GitHub):** Die App speichert Altersstufe, deine Auswahl der Spiele und Prüfwerte der Eltern-PIN und des Wiederherstellungscodes, nicht die PIN selbst. Diese Daten verlassen dein Gerät nie und sind auch von der Android-Datensicherung ausgeschlossen.
- **Diagnosemodus:** Nur wenn du ihn einschaltest, schreibt die App ein technisches Protokoll (Fehlermeldungen, Adressen der geladenen Seiten ohne Parameter, Geräte- und WebView-Version) auf dein Gerät. Nach 24 Stunden schaltet er sich selbst aus. Spiele können in dieser Zeit eigene technische Einträge anhängen. Das Protokoll verlässt das Gerät nur, wenn du es selbst speicherst, teilst oder sendest.

## Verbindungen, die die App aufbaut
- **Katalog:** Die App lädt den signierten Katalog und seine Bilder von {{CATALOG_HOST}}. Der Anbieter des Hosts sieht dabei deine IP-Adresse, wie bei jedem Webseitenaufruf.
- **Spielen:** Beim Start eines Spiels verbindet sich die App mit dem Server dieses Spiels.
- **Link hinzufügen:** Beim Prüfen eines Links ruft die App die Seite direkt von deinem Gerät ab, um Name und Bild zu lesen.
- **Update-Prüfung (nur die Version von GitHub):** Beim Start, höchstens alle 15 Minuten, fragt die App bei api.github.com nach, ob es eine neue Version gibt. Tippst du auf „Herunterladen“, lädt die App die neue Version von GitHub und legt sie bis zur Installation in ihrem Zwischenspeicher ab. GitHub sieht dabei jeweils deine IP-Adresse. Die Version aus dem Play Store macht das nicht.
- **Dateien in Spielen:** Will ein Spiel eine Sicherung speichern oder laden, öffnet die App den Datei-Dialog von Android. Das Spiel bekommt nur die Datei, die du dort auswählst, und speichert nur dort, wo du es festlegst. Die App selbst behält keine Kopie.
- **Anmeldung in Spielen:** TrueGames selbst hat kein Konto. Startet ein Spiel die Anmeldung beim Dienst truegames-id, öffnet die App sie im Browser-Tab, bevorzugt in Chrome (wegen Passkeys), sonst im Standardbrowser. Danach gibt die App einen Einmal-Code nur an dieses Spiel weiter und speichert ihn nicht. Android prüft bei der Installation über truegames-id.byoernn.workers.dev, dass dieser Rücksprung zur App gehört.
- **Diagnose senden (nur auf Knopfdruck):** Tippst du auf „An Diagnose senden“, überträgt die App das Protokoll an den Diagnosedienst von TrueGames bei Cloudflare (truegames-diag.byoernn.workers.dev). Gesendet werden eine zufällige Lauf-ID, App-, Android- und WebView-Version, Gerätemodell, Sprache und die technischen Einträge. Keine IP-Adresse, keine Namen, keine Textproben der Spielseiten, keine Parameter in Adressen. Cloudflare löscht die Einträge nach höchstens 7 Tagen.
- **Safe Browsing:** Der Spiel-Player nutzt Google Safe Browsing, um gefährliche Seiten zu erkennen. Dafür übermittelt Android verkürzte Prüfsummen von Adressen an Google.
- **Google Play Spiele (falls aktiv):** Freigeschaltete TrueGames-Erfolge werden an Google Play Spiele übertragen, wenn du dort angemeldet bist.

## Meldungen per E-Mail
Wenn du ein Spiel meldest, öffnet sich deine E-Mail-App. Wir sehen deine E-Mail-Adresse und den Text, den du schreibst, und löschen Meldungen nach 6 Monaten.

## Datensicherung und Export
Android kann die Bibliothek (ohne App-Liste) in deine Geräte-Sicherung aufnehmen. Den Export unter Einstellungen → Daten speicherst du selbst; er enthält keine Spielstände und Apps nur, wenn du es auswählst.

## Deine Rechte
Du kannst alle Daten löschen, indem du die App-Daten in den Android-Einstellungen löschst oder die App deinstallierst. Fragen: {{CONTACT}}
