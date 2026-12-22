# M6 – Store-Eintrag, Reviewer-Hinweis, Play-Console-Antworten

Alles, was für den Play-Store-Eintrag gebraucht wird. Texte und Bilder liegen im
fastlane-Format unter `fastlane/metadata/android/{de-DE,en-US}/` und lassen sich später mit
`fastlane supply` hochladen oder von Hand in die Play Console kopieren.
Die Längen prüft `StoreMetadataTest` bei jedem Testlauf.

| Datei | Play-Feld | Limit |
|---|---|---|
| `title.txt` | App-Name | 30 Zeichen |
| `short_description.txt` | Kurzbeschreibung | 80 |
| `full_description.txt` | Vollständige Beschreibung | 4000 |
| `changelogs/1.txt` | Versionshinweise für versionCode 1 | 500 |
| `images/icon.png` | App-Symbol 512 × 512 | – |
| `images/featureGraphic.png` | Feature-Grafik 1024 × 500 | – |
| `images/phoneScreenshots/*.png` | Smartphone-Screenshots 1080 × 1920 (5 Stück) | 2–8 |

Screenshots neu erzeugen: `./gradlew :app:recordRoborazziPlayDebug --tests '*StoreScreenshot*'`.

> **Icon:** Das App-Symbol (grünes Play-Dreieck mit Haken) ist ein Platzhalter. Vor dem
> Release ein echtes Symbol gestalten und `ic_launcher_foreground.xml` sowie `images/icon.png`
> ersetzen.

## Store-Einstellungen

| Feld | Wert |
|---|---|
| App oder Spiel | **App** (TrueGames ist ein Launcher, kein Spiel) |
| Kategorie | **Unterhaltung** |
| Tags | Spiele, Launcher, Puzzle (in der Console aus der Liste wählen) |
| Enthält Werbung | **Nein** (Modus A, kein Werbe-SDK im Release) |
| In-App-Käufe | **Nein** |
| Kostenlos/kostenpflichtig | Kostenlos (lässt sich später nicht mehr auf kostenpflichtig ändern) |
| Länder (MVP) | EWR, Schweiz, Vereinigtes Königreich |
| Kontakt-E-Mail | `support@<domain>` (Pflichtfeld, wird öffentlich angezeigt) |
| Website | `https://<domain>/` |
| Datenschutzerklärung | `https://<domain>/datenschutz` – Text wie `app/src/main/assets/legal/datenschutz.de.md` |
| Händlerstatus | **Nicht-Händler** (privat, ohne Einnahmen) – Adresse wird dann nicht öffentlich angezeigt |

## Zielgruppe und Inhalte

- **Zielgruppe:** **13–15, 16–17, 18+** (Owner-Entscheidung „ab 13“). Nie unter 13 auswählen,
  sonst gilt die Familien-Richtlinie mit eigenen Pflichten für WebViews und fremde Inhalte.
- **Alters-Hinweise der Spiele:** Spiele ab USK 6 zeigen selbst einen Hinweis zu ihren Inhalten
  (Kuratierungsregel im Katalog-Repo). Querschläger (USK 6) und Stack & Siege (USK 12) brauchen diesen Hinweis noch.
- **Spricht die App Kinder an?** Nein.
- **Altersfreigabe (IARC-Fragebogen):**
  - App-Typ: *Alle anderen App-Typen* (nicht „Spiel“).
  - Gewalt, Sexualität, Sprache, Drogen, Glücksspiel in der App selbst: **Nein**.
  - Nutzer interagieren oder tauschen Inhalte aus: **Nein**.
  - Teilt den Standort: **Nein**.
  - Digitale Käufe: **Nein**.
  - **Uneingeschränkter Internetzugang: Ja** – eigene Links öffnen beliebige Webseiten.
    Ehrlich beantworten; erwartet wird **USK 12 / PEGI 12**.
- **News-App:** Nein. **COVID-/Gesundheits-App:** Nein. **Behörden-App:** Nein.
- **Finanzfunktionen:** Keine.

## Datensicherheit (Data Safety), Modus A

| Frage | Antwort | Begründung |
|---|---|---|
| Erhebt oder teilt die App Nutzerdaten? | **Nein** | Kein Konto, kein Analytics-, Crash- oder Werbe-SDK. Bibliothek, Spielzeiten und Fortschritt bleiben auf dem Gerät. |
| Verschlüsselung bei der Übertragung | **Ja** | Katalog und Spiele nur über HTTPS; `http://`-Links öffnen ausschließlich im Browser-Fenster. |
| Löschung anfordern | entfällt | Kein Konto; App-Daten löschen oder deinstallieren entfernt alles. |

Hinweise:
- **Liste installierter Apps:** Die App liest startbare Apps über `<queries>` (MAIN/LAUNCHER,
  kein `QUERY_ALL_PACKAGES`), nur auf ausdrücklichen Wunsch und nur lokal. Sie wird nicht
  übertragen und ist von der Sicherung ausgeschlossen. Nach Googles Definition ist das keine
  „Erhebung“ (verlässt das Gerät nicht).
- **Bildauswahl für Spiele:** Ein Spiel kann über `<input type="file" accept="image/*">` ein Bild anfordern. Die App öffnet die Android-Fotoauswahl (Photo Picker) oder über `ACTION_IMAGE_CAPTURE` die Kamera-App und gibt nur dieses eine Bild an das Spiel. Keine Berechtigung (`READ_MEDIA_IMAGES` oder `CAMERA`) nötig. Das Bild verlässt das Gerät nicht durch die App; das ist keine „Erhebung“.
- **Meldungen** öffnen die E-Mail-App des Nutzers. Das ist keine Datenerhebung durch die App.
- **Google Play Spiele:** Sobald `truegames.playGamesAppId` gesetzt ist, die Angaben laut Googles
  Hinweisen für Play Games Services ergänzen und die Datenschutzerklärung prüfen (der Abschnitt
  ist schon enthalten).
- **Modus B (Werbung)** würde diese Antworten komplett ändern (AdMob: Geräte-IDs, ungefährer
  Standort, Interaktionen, Diagnose).

## Berechtigungen im Release-Manifest

| Berechtigung | Herkunft | Zweck |
|---|---|---|
| `INTERNET` | App | Katalog laden, Spiele spielen |
| `ACCESS_NETWORK_STATE` | App | Offline-Anzeige, Katalog nur online aktualisieren |
| `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED` | WorkManager | tägliche Katalog-Aktualisierung im Hintergrund |

Keine sensiblen Berechtigungen und keine Foreground-Services: Die von WorkManager mitgebrachte
Berechtigung `FOREGROUND_SERVICE` und der Dienst sind entfernt. In der Play Console ist deshalb
keine Foreground-Service-Erklärung nötig.

## App-Zugriff

**Alle Funktionen ohne Einschränkungen zugänglich** – kein Login, keine Zugangsdaten.

## Hinweis für das Review (auf Englisch einfügen)

Feld *App-Zugriff → Anweisungen* oder *Hinweise für Prüfer*:

```text
TrueGames is a curated catalog and launcher. No account or login is needed.

What the app does natively (beyond showing web content):
- Signed catalog (Ed25519) of hand-checked games without ads, in-app purchases or demo versions.
- Library: add your own web games by link (also via Android "Share" from a browser) and add
  installed apps; filters, sorting, favourites, export/import as a JSON file.
- Home-screen shortcuts for any library entry.
- Local achievements and per-game progress display.
- Offline mode: the bundled catalog and offline-capable games work without network.

Suggested test path:
1. Open the app, tap "Let's go".
2. Discover tab -> open "Polimetris" -> Play. Press Back once: a menu appears
   (continue / quit). Quit.
3. Library tab: Polimetris is now listed under "Continue playing".
4. Library -> "+" -> "Add app" -> select any installed app -> Add.
5. On that card tap the three-dot menu -> "Add to home screen" -> confirm the shortcut.
6. Turn on airplane mode: Discover shows offline-capable games; Polimetris still starts.

Games run in a separate, hardened WebView process with per-game storage. The app reads the list of
launchable apps only via a <queries> MAIN/LAUNCHER declaration (no QUERY_ALL_PACKAGES), only when
the user opens "Add app", and keeps it on the device.
```

## Vor dem ersten Upload (Owner)

- [ ] **applicationId** `io.github.byoernn.truegames` bestätigen. Sie ist nach dem ersten Upload endgültig.
- [ ] Upload-Schlüssel erzeugen, Play App Signing aktivieren, Schlüssel als CI-Secrets hinterlegen.
- [ ] Domain: Website mit Datenschutz, Impressum/Kontakt, Nutzungsbedingungen; Postfächer
      `support@`, `melden@`, `legal@`.
- [ ] Gradle-Properties setzen: `truegames.catalogBaseUrl`, `truegames.catalogKeys`,
      `truegames.configKeys`, `truegames.legalName`, `truegames.contactEmail`, `truegames.reportEmail`.
- [ ] Eigene Subdomain pro Spiel (Release-Blocker, Katalog-Validierung warnt noch).
- [ ] Launch-Gate laut Konzept Kap. 10 (Zielgröße Startkatalog). Aktuell 3 Titel.
- [ ] Echtes App-Symbol.
- [ ] Markenrecherche „TrueGames“ (DPMA/EUIPO).
- [ ] Play-Konto: Identitätsprüfung, Nicht-Händler-Erklärung.
- [ ] Play Games nur nach Klärung der Kategorie-Frage (Konzept 19.2) einschalten.
- [ ] `versionCode`/`versionName` für den Release setzen (aktuell 1 / 0.1.0).

## Geschlossener Test (Pflicht für neue private Konten)

- Mindestens **12 Tester**, die **14 Tage am Stück** dabei bleiben. Tester mindestens 4 Wochen vorher anwerben.
- Track „Geschlossener Test“ mit dem Build-Typ `beta` (eigene ID `…truegames.beta`, läuft parallel zur Release-App).
- Tester per Google-Gruppe oder E-Mail-Liste hinzufügen; Opt-in-Link verschicken.
- Feedback-Kanal: `support@<domain>` oder ein GitHub-Issue-Template.
- Prüfen während des Tests: Absturzfreiheit ≥ 99,5 % (Android Vitals), TalkBack-Durchlauf,
  200 % Schrift, Geräte mit API 26, 30, 34 und 36, ein Gerät ohne Google-Dienste.

Einladungstext für Tester:

```text
Hallo! Ich teste meine App TrueGames – einen Katalog für Spiele ohne Werbung, ohne Käufe und ohne
Demo-Versionen. Google verlangt, dass mindestens 12 Personen die App 14 Tage lang installiert
haben. Wenn du mithilfst:
1. Tritt der Testgruppe bei: <Link zur Google-Gruppe>
2. Öffne den Test-Link und installiere die App: <Opt-in-Link>
3. Lass die App 14 Tage installiert und spiel gern ab und zu etwas.
Feedback gern an <support@domain>. Danke!
```
