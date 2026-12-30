# Architektur der TrueGames-App

Stand: 23.12.2026 · Status: abgenommen für Version 0.7.1 · Gliederung nach arc42, Schreibregeln: [schreibregeln.md](schreibregeln.md)

## 1. Einführung und Ziele

### 1.1 Aufgabe

TrueGames ist eine Android-App. Sie zeigt einen kuratierten Katalog von Spielen ohne Werbung, ohne In-App-Käufe und ohne Demo-Version. Sie startet diese Spiele und führt eine eigene Bibliothek. In die Bibliothek legt die Person auch eigene Links und installierte Android-Apps.

Die verbindliche Anforderung ist das Anforderungskonzept v3.2 (`anforderungen_v3_2.md`, Konzept-Ordner des Inhabers, nicht im Repo). Kapitel- und FR-Nummern in dieser Datei beziehen sich darauf.

### 1.2 Qualitätsziele

| Nr. | Ziel | Bedeutung |
| --- | --- | --- |
| Q1 | Vertrauen | Die App zeigt nur Kataloge mit gültiger Signatur. Ein Spiel erreicht nur seine eigenen Hosts. |
| Q2 | Datensparsamkeit | Kein Konto in der App, keine Werbung, kein Tracking. Daten verlassen das Gerät nur auf Knopfdruck. |
| Q3 | Robustheit | Ein abstürzendes Spiel reißt die App nicht mit. Der Katalog funktioniert auch offline. |
| Q4 | Bedienbarkeit | Deutsch und Englisch, 200 % Schrift, TalkBack, Zurück-Geste wie in anderen Apps. |
| Q5 | Nachvollziehbarkeit | Ein Diagnoseprotokoll erklärt Fehler auf dem Gerät der Person. |

### 1.3 Beteiligte

| Wer | Rolle |
| --- | --- |
| Inhaber (GitHub `byoernn`) | Entscheidet, gibt Commits, Releases und Store-Uploads frei, hält alle Schlüssel. |
| Spielende | Nutzen die App. Privates, nicht kommerzielles Angebot. |
| Spiel-Sessions | Bauen die Spiele. Sie nutzen die Schnittstelle `window.TrueGames` (Kapitel 8.4). |
| Core-Session | Baut `truegames-core`, `truegames-id` und `truegames-diag`. |

## 2. Randbedingungen

| Vorgabe | Wert |
| --- | --- |
| Plattform | Android, `minSdk` 26, `targetSdk` 36, `compileSdk` 37 |
| Sprache, Werkzeuge | Kotlin, Jetpack Compose, Gradle 9 mit Android Gradle Plugin 9, JDK 21 |
| Bibliotheken | Hilt, Room, OkHttp, AndroidX WebKit, AndroidX Browser, WorkManager, Tink |
| Lizenz | GPL-3.0. Jede Bibliothek muss dazu passen. |
| Betriebsmodus | Modus A: privat und werbefrei. Der Release-Build darf kein Werbe-SDK und keine AdMob-ID enthalten. |
| Geheimnisse | Signaturschlüssel und persönliche Angaben des Inhabers liegen nur in GitHub-Secrets, nie im Repo. |
| Sprache der Doku | Deutsch nach [schreibregeln.md](schreibregeln.md). Bezeichner im Code auf Englisch. |

## 3. Kontextabgrenzung

```
                    ┌──────────────────────────┐
  GitHub Pages ────▶│  Katalog + Config (Ed25519)│
  truegames-catalog │                          │
                    │        TrueGames-App      │◀──── Person
  api.github.com ──▶│  Update-Prüfung (github)  │
                    │                          │
  Spiel-Hosts ◀────▶│  Player (WebView)         │──── window.TrueGames ──── Spiel
  *.workers.dev     │                          │
  truegames-id ◀───▶│  Anmeldung (Custom Tab,   │
                    │  App-Link)               │
  truegames-diag ◀──│  Diagnose senden          │
                    └──────────────────────────┘
```

| Nachbar | Schnittstelle | Richtung |
| --- | --- | --- |
| `truegames-catalog` (GitHub Pages) | `catalog.v1.json` + `.sig`, `config.v1.json` + `.sig`, Bilder | App liest |
| Spiel-Hosts | HTTPS in der WebView, nur `allowedHosts` des Eintrags | beide |
| Spiel | `window.TrueGames` (WebMessageListener), `localStorage['truegames.progress']` | beide |
| `truegames-id` | Custom Tab, App-Link `/app/callback`, Passkeys | beide |
| `truegames-diag` | `POST /v1/logs`, OTLP/HTTP JSON | App sendet |
| `api.github.com` | `releases/latest`, nur Variante `github` | App liest |
| `github.com` | APK des Releases, nur Variante `github`, nur auf Knopfdruck | App liest |
| Android | Launcher-Intents, Shortcuts, Teilen-Intent, Datei-Dialoge | beide |

Nicht Teil der App: Spielserver, Konten, Spielstände der Spiele. Konten verwaltet `truegames-id`. Spielstände liegen im Speicher des jeweiligen Spiels.

## 4. Lösungsstrategie

- **Signierter Katalog statt Server:** Ein statischer Katalog auf GitHub Pages, mit Ed25519 signiert. Die App braucht kein eigenes Backend.
- **Eigener Prozess für Spiele:** Der Player läuft im Prozess `:player`. Ein Absturz der WebView beendet nur diesen Prozess.
- **Ein Speicherprofil je Spiel:** Jedes Spiel bekommt ein eigenes WebView-Profil. Cookies und `localStorage` trennen sich so zwischen Spielen.
- **Härtung durch Erlaubnislisten:** Nur `allowedHosts` laden in der WebView. Fremde Adressen öffnen im Custom Tab. Downloads, Kamera, Ort und Dateien sind gesperrt, außer über die Wege in Kapitel 8.4.
- **Reine Logik in eigenen Modulen:** Regeln stehen in `:core:model` und in Objekten wie `AuthLink`, `GameFiles`, `PlayerStateMachine`. Unit-Tests prüfen sie ohne Gerät.
- **Zwei Varianten:** `play` für den Play Store, `github` für GitHub-Releases mit eigener Update-Prüfung.

## 5. Bausteinsicht

### 5.1 Module

| Modul | Aufgabe |
| --- | --- |
| `:app` | Navigation, Bildschirme, Hilt, Manifest, Varianten, `LaunchActivity`, `AuthCallbackActivity`-Eintrag, Update-Prüfung, Diagnose-Einstellungen |
| `:core:model` | Katalogmodell, Kuratierungs- und Entdecken-Regeln, `DiagOtlp`. Reines Kotlin ohne Android. |
| `:core:data` | Katalog und Config laden und prüfen (Tink), Room-Datenbanken, Bibliothek, Erfolge |
| `:core:ads` | Betriebsmodus und Werbe-ID-Regel. In Modus A nur die Prüfung, dass kein Werbe-SDK im Build ist. |
| `:feature:player` | `PlayerActivity`, `AuthCallbackActivity`, `DiagLog`, `UrlPolicy`, `RequestGuard`, `AuthLink`, `GameFiles` |
| `:baselineprofile` | Erzeugt das Baseline Profile. Braucht ein Gerät oder einen Emulator. |
| `buildSrc` | Gradle-Logik: Version aus `version.txt`, Prüfung der Werbe-Konfiguration |

### 5.2 Wichtige Klassen

| Klasse | Modul | Aufgabe |
| --- | --- | --- |
| `CatalogRepository` | `:core:data` | Lädt Katalog und Config mit ETag, prüft Signatur und Version, hält den Cache |
| `LibraryRepository` | `:core:data` | Einträge, Sitzungen, Fortschritt, Erfolge in `library.db` |
| `CatalogViewModel` | `:app` | Entdecken und Suche, lädt den Katalog bei jedem App-Start |
| `GamesLayout` | `:app` | Gewählte Ansicht (Kacheln oder Liste), getrennt für Entdecken und Bibliothek |
| `DiscoverSizes` | `:app` | Kartenbreite in Entdecken. Die nächste Karte einer Reihe ist immer angeschnitten. |
| `ParentalPolicy` | `:core:model` | Entscheidet im Elternmodus, ob ein Eintrag sichtbar ist und starten darf |
| `ParentalStore` | `:core:data` | Einstellungen, Eltern-PIN und Wiederherstellungscode des Elternmodus |
| `ParentalViewModel`, `ParentalScreen` | `:app` | Einrichten, Entsperren und Elternbereich |
| `ExternalOpener` | `:app` | Einziger Weg aus den Bildschirmen in den Browser oder eine andere App |
| `UpdateChecker` | `:app` | Fragt GitHub nach einer neuen Version, nur Variante `github` |
| `UpdateInstaller` | `:app` | Lädt die APK in den Cache, prüft Größe und SHA-256, öffnet den Installationsdialog von Android, nur Variante `github` |
| `DiagSettings` | `:app` | Diagnose ein und aus, Lauf-ID, Export, Senden an `truegames-diag` |
| `LaunchActivity` | `:app` | Startet ein Spiel aus Katalog, Bibliothek, Shortcut oder Deep Link |
| `PlayerActivity` | `:feature:player` | WebView, Menü, Zeitmessung, Fortschritt, `window.TrueGames` |
| `PlayerStateMachine` | `:feature:player` | Phasen `LOADING`, `PLAYING`, `MENU`, `LOAD_ERROR`, `CRASHED`, `ENDED` |
| `AuthCallbackActivity` | `:feature:player` | Nimmt den App-Link von `truegames-id` an und gibt ihn an den Player |
| `DiagLog` | `:feature:player` | Schreibt das Diagnoseprotokoll, höchstens 400 KB |

## 6. Laufzeitsicht

### 6.1 App-Start

1. `MainActivity` zeigt `TrueGamesRoot`.
2. `CatalogViewModel` ruft `refresh(force = true)` auf. Der Server antwortet meist mit 304.
3. Wenn ein neuer Katalog mit gültiger Signatur kommt, zeigt die App kurz „Katalog aktualisiert“.
4. In der Variante `github` fragt `UpdateChecker` bei `api.github.com` nach, höchstens alle 15 min.
5. Wenn es eine neue Version gibt, zeigt die App ein Band und einen roten Punkt am Reiter „Einstellungen“.
6. Tippt die Person „Herunterladen“, lädt `UpdateInstaller` die APK und prüft sie gegen die SHA-256 aus der Antwort von GitHub. Danach öffnet die App den Installationsdialog von Android. Liegt eine geprüfte APK schon bereit, zeigt die App gleich „Installieren“.
7. Schlägt der Download fehl, bietet die App einen neuen Versuch an, in den Einstellungen auch den Weg über den Browser.

Ein Hintergrundauftrag von WorkManager lädt den Katalog zusätzlich einmal am Tag.

### 6.2 Spiel starten und beenden

1. Die Person tippt „Spielen“. `LaunchActivity` baut einen `PlayerRequest` aus dem Eintrag.
2. `PlayerActivity` startet im Prozess `:player`, mit eigenem WebView-Profil.
3. Die WebView lädt `web.url`, sobald das Layout eine Größe hat, spätestens nach 2 s.
4. `ActiveTimer` misst die aktive Spielzeit.
5. Beim Beenden liest der Player `localStorage['truegames.progress']` und gibt Zeit, Grund und Fortschritt an die App zurück.

### 6.3 Zurück-Geste

1. Ist ein Spiel im Vollbild, verlässt die Geste den Vollbildmodus.
2. Wenn das Spiel läuft und die Seite einen Verlauf hat, geht die WebView eine Seite zurück.
3. Sonst öffnet sich das Menü „Weiterspielen oder beenden“.
4. Im Menü beendet eine zweite Geste das Spiel.

Nach „Startseite“ im Menü und nach dem Rücksprung von der Anmeldung leert der Player den Verlauf.

### 6.4 Anmeldung bei truegames-id

1. Das Spiel navigiert zu `https://truegames-id.byoernn.workers.dev/…`.
2. Der Player öffnet die Seite im Custom Tab, bevorzugt in Chrome, sonst im Standardbrowser. `AuthGate` merkt sich den Start.
3. `truegames-id` leitet nach der Anmeldung auf `/app/callback?client=<katalog-id>&code=…&state=…`.
4. Android öffnet dafür `AuthCallbackActivity`, weil der App-Link verifiziert ist.
5. `AuthGate` nimmt den Code nur für das laufende Spiel an, nur einmal und nur innerhalb von 10 min.
6. Der Player lädt `<web.url>#/anmeldung?code=…&state=…`. Das Spiel tauscht den Code selbst ein.

### 6.5 Diagnose senden

1. Die Person schaltet unter Einstellungen → Diagnose die Diagnose ein. Die App erzeugt eine Lauf-ID.
2. Der Player schreibt Einträge nach `filesDir/diagnose/protokoll.txt`.
3. Spiele hängen über `window.TrueGames` eigene Einträge an.
4. „An Diagnose senden“ zeigt eine Vorschau. Erst nach Bestätigung sendet `DiagSettings` an `truegames-diag`.
5. Nach 24 h schaltet sich die Diagnose selbst aus.

## 7. Verteilungssicht

| Ort | Was |
| --- | --- |
| Gerät | App mit den Prozessen der App und `:player` |
| GitHub Releases | `TrueGames-x.y.z.apk` und `.sha256`, Variante `github`, Paket `io.github.byoernn.truegames.github` |
| Play Store | Variante `play`, Paket `io.github.byoernn.truegames`. Noch nicht hochgeladen. |
| GitHub Actions | `android.yml` prüft jeden Push, `release.yml` baut und veröffentlicht bei neuer `version.txt` auf `main` |

Ablauf eines Releases:

1. Setze `version.txt` und füge in `CHANGELOG.md` einen Abschnitt mit derselben Nummer ein.
2. Pushe nach `main`.
3. `release.yml` testet, baut, signiert mit dem Schlüssel aus den Secrets und legt Tag und Release an.
4. Achtung: Ein anderer Schlüssel als in `.github/release-cert.sha256` lässt den Lauf scheitern. Das schützt vor einer falsch signierten APK.

`versionCode` = Major × 10000 + Minor × 100 + Patch. Build-Typen: `debug` (`.debug`), `beta` (`.beta`) und `release`.

## 8. Querschnittliche Konzepte

### 8.1 Katalog und Signatur

Die App muss sich wie die Referenz in `truegames-catalog/docs/client.md` verhalten. Kurz:

- Die App prüft die Signatur über die rohen Bytes, erst mit dem aktiven, dann mit dem Reserve-Schlüssel.
- Sie übernimmt nur eine höhere `catalogVersion`. Bei Ablehnung bleibt der Cache.
- Mitgeliefert ist ein Katalog mit Version 0 in `app/src/main/assets/catalog/`.
- Die Testvektoren aus `truegames-catalog/test/vectors` liegen in `core/data/src/test/resources/vectors`.

### 8.2 Härtung des Players

- Die WebView lädt nur `https` und nur `allowedHosts` des Eintrags. `UrlPolicy` entscheidet, andere Adressen öffnen im Custom Tab.
- `RequestGuard` prüft jede Anfrage ein zweites Mal, auch die eines Service Workers. Grund: Die WebView fragt bei POST-Formularen und iframes nicht nach. Ein Katalogspiel erreicht so nur seine `allowedHosts`.
- Bei eigenen Links darf die Seite fremde Bilder und Skripte laden, weil viele Webseiten sie brauchen. Die Seite selbst muss auf ihrem Host bleiben.
- Lädt trotzdem eine fremde Seite, geht der Player zur Startseite des Spiels zurück und zeigt einen Hinweis.
- Dateizugriff, Ort, Kamera und Mikrofon sind aus. Downloads zeigen nur einen Hinweis.
- Bei einem SSL-Fehler bricht die WebView ab.
- Wenn der Render-Prozess abstürzt, zeigt der Player einen Fehler und beendet die Sitzung mit `CRASH`.

### 8.3 Datenschutz

- Die App hat kein Konto und keine Werbung.
- `device.db` mit den hinzugefügten Apps ist vom Auto-Backup ausgenommen.
- Das Diagnoseprotokoll speichert Adressen ohne Parameter. Vor dem Senden und beim Export schwärzt `DiagOtlp.redact()` Tokens, Codes und Textproben.
- Die Rechtstexte liegen in `app/src/main/assets/legal/` (Deutsch und Englisch). Platzhalter wie `{{CATALOG_HOST}}` füllt die App beim Anzeigen.

### 8.4 Schnittstelle zu Spielen: window.TrueGames

Vertrag: `truegames-core/docs/architektur.md`, Kapitel 8.9, und `truegames-core/docs/diagnose.md`, Kapitel 7.

| Punkt | Regel |
| --- | --- |
| Bereitstellung | `WebViewCompat.addWebMessageListener` mit dem Namen `TrueGames`, nur für `https://<allowedHosts>`, nur im Hauptframe |
| Version | `window.TrueGames.apiVersion = 2` |
| Grenzen | höchstens 10 Nachrichten pro Sekunde, höchstens 8 MiB je Nachricht |
| `diag` | Einträge für das Diagnoseprotokoll. Nur bei eingeschalteter Diagnose, höchstens 64 KB und 200 Records. |
| `saveFile` | Öffnet „Speichern unter“ (`ACTION_CREATE_DOCUMENT`). Nur `application/json`, `text/plain`, `application/octet-stream`, höchstens 5.000.000 Bytes. |
| Antwort auf `saveFile` | `{type:'saveFileResult', id, ok:true}` oder `{…, ok:false, error}` |
| Datei laden | `<input type=file>` öffnet den Android-Dateidialog (`ACTION_OPEN_DOCUMENT`), eine Datei |
| Gleichzeitigkeit | Höchstens ein Datei-Dialog. Ein zweiter Auftrag bekommt `busy`. |

Fortschritt liest der Player beim Beenden aus `localStorage['truegames.progress']`. Format: `truegames-catalog/docs/progress.md`.

### 8.5 Anmeldung

- Der App-Link `https://truegames-id.byoernn.workers.dev/app/callback` ist mit `autoVerify` eingetragen. `truegames-id` liefert dazu `assetlinks.json`.
- Der Player hängt an den User-Agent ` TrueGames/<version>` an. So erkennt ein Spiel die App.
- Passkeys in der WebView sind nur an, wenn `allowedHosts` den Host von `truegames-id` enthält.

### 8.6 Sprachen und Barrierefreiheit

- Texte stehen in `values/strings.xml` (Deutsch) und `values-en/strings.xml`. Fehlt ein englischer Katalogtext, zeigt die App den deutschen.
- Ab Android 13 wählt die Person die Sprache pro App.
- Compose-Elemente haben Beschreibungen für TalkBack. Screenshot-Tests prüfen 200 % Schrift.

### 8.7 Fehler und Diagnose

- `DiagLog` schreibt Zeilen im Format `yyyy-MM-dd HH:mm:ss.SSS [tag] text`.
- Abschnittszeilen wie „Spielstart …“ tragen den Tag `----`. Beim Senden heißen sie `app.section`.
- `DiagOtlp` wandelt das Protokoll in OTLP-LogRecords um. Die Severity folgt aus dem Tag.

### 8.8 Elternmodus

Nur in der Variante `github` (`BuildConfig.PARENTAL_MODE`). Einrichten unter Einstellungen → Elternmodus.

- **Altersstufen:** 0, 6, 12 und 16. Ein Katalogspiel ist erlaubt, wenn `ageRating.usk` höchstens so hoch ist wie die gewählte Stufe. Fehlt die Angabe, ist das Spiel gesperrt.
- **Einzelne Einträge:** Eltern können Einträge einzeln erlauben oder sperren. Sperren geht vor. Eigene Links und Apps sind nur einzeln erlaubt. Links, die im Browser öffnen, sind immer gesperrt.
- **Unsichtbar:** `CatalogState.forChild` und `LibraryViewModel` filtern an der Quelle. Entdecken, Suche, Detail und Bibliothek kennen gesperrte Spiele nicht. Die App zeigt keinen Hinweis und keine Anzahl.
- **Wege nach außen:** `ExternalOpener` öffnet ohne Freischaltung nichts. `LocalRestricted` blendet die passenden Knöpfe aus: Hinzufügen, Bearbeiten, Teilen, Import, Export, Diagnose, Play Store, Update-Download und Sprache.
- **Player:** `PlayerRequest.locked` sperrt Custom Tab, andere Apps, „Im Browser öffnen“, „Melden“ und die Websuche im Textmenü. Das gilt auch, wenn Eltern das Spiel starten. Nur mit „Anmeldung in Spielen erlauben“ öffnet `truegames-id` im Custom Tab.
- **Laufende Spiele:** `files/parental/epoch` ändert sich mit jeder Regel. Der Prozess `:player` vergleicht den Wert, sobald das Spiel wieder sichtbar wird, und beendet es bei einer Änderung.
- **Startprüfung:** `LaunchActivity` prüft jeden Start, auch Verknüpfungen und `truegames://play/…`. Die Meldung ist dieselbe wie bei jedem nicht verfügbaren Spiel.
- **Eltern-PIN:** 6 Ziffern, einfache Folgen sind verboten. Gespeichert ist nur ein PBKDF2-Hash.
- **PIN-Eingabe:** Die letzte Ziffer schickt die PIN ab, ohne Knopf. Eine neue PIN braucht zwei Schritte: wählen, dann wiederholen. Einrichten, Ändern und Wiederherstellen nutzen dieselben Schritte (`PinEntry`, `NewPin`).
- **Fehlversuche:** Ab dem 5. Fehler gilt eine Wartezeit von 30 s, dann 1, 5, 15 und 60 min. Sie zählt ab Systemstart, nicht nach der Uhr. Nach einem Neustart beginnt sie von vorn.
- **Freischaltung:** 5 min, nur im Arbeitsspeicher. Sie endet, sobald die Person den Elternbereich verlässt (`LockOnLeave`) oder die App in den Hintergrund geht. Nur mit „Höchstens 5 Minuten offen lassen“ gilt sie in der ganzen App weiter, zum Beispiel für neue Links oder ein Update. Jede Änderung braucht sie.
- **Wiederherstellungscode:** 12 Zeichen, einmal angezeigt, einmal nutzbar.
- **Speicher:** `files/parental/parental.json`, nicht im Auto-Backup. Ist die Datei beschädigt, bleibt alles gesperrt.
- **Grenze:** Wer die App-Daten löscht, schaltet den Elternmodus aus. Eine App kann das nicht verhindern.

## 9. Architekturentscheidungen

| Nr. | Datum | Entscheidung | Begründung | Verworfen |
| --- | --- | --- | --- | --- |
| A1 | 21.12.2026 | Player im eigenen Prozess `:player` | Ein WebView-Absturz beendet nicht die App. | WebView im Prozess der App |
| A2 | 21.12.2026 | Modus A: keine Werbung im Release | Privates Angebot ohne Einnahmen | AdMob mit Fairness-Charta |
| A3 | 21.12.2026 | Variante `github` mit eigener Update-Prüfung | Verteilung ohne Play Store, auch über Obtainium | Nur Play Store |
| A4 | 22.12.2026 | Anmeldung über Custom Tab und App-Link, nicht in der WebView | Anbieter wie Google sperren WebViews. Passkeys brauchen den Browser. | Anmeldung in der WebView |
| A5 | 22.12.2026 | Anmeldung bevorzugt in Chrome | Ecosia meldet im Custom Tab keine Passkeys. | Nur Standardbrowser; Passkeys über Credential Manager |
| A6 | 22.12.2026 | Gemeinsame Diagnose nach OpenTelemetry, Senden nur auf Knopfdruck | Einheitlich für App und Spiele, auswertbar über die Lauf-ID | Automatisches Senden |
| A7 | 23.12.2026 | Katalog bei jedem Start laden, Update-Prüfung höchstens alle 15 min | Neue Spiele und Versionen sofort sichtbar. ETag hält die Last klein. | Einmal am Tag |
| A8 | 23.12.2026 | Dateien für Spiele nur über System-Dialoge | Die Person wählt jede Datei selbst. Keine Speicherrechte nötig. | Blob-Downloads freigeben |
| A9 | 23.12.2026 | Zurück-Geste geht zuerst im Spiel zurück | Erwartung der Person, wie im Browser | Geste öffnet immer das Menü |
| A10 | 23.12.2026 | Zweite Sperre für jede Anfrage (`RequestGuard`), streng für Katalogspiele | POST-Formulare und iframes umgehen `shouldOverrideUrlLoading`. Grundlage für den Elternmodus. | Nur `UrlPolicy` |
| A11 | 24.12.2026 | Eigener Elternmodus mit eigener PIN, nur in der Variante `github` | Android bietet Apps keine Schnittstelle zur Elternsperre des Geräts. Passkey, Fingerabdruck und Geräte-PIN gibt auch das Kind frei. | Passkey; Play Age Signals |
| A12 | 24.12.2026 | PIN-Hash ohne Android Keystore | Wer die Datei lesen kann, kann sie auch löschen. Ein Fehler im Keystore würde Eltern aussperren. | Hash an einen Keystore-Schlüssel binden |
| A13 | 24.12.2026 | Gesperrte Spiele ganz ausblenden, ohne Hinweis | Darin liegt der Schutz des Kindes (Inhaber). | Schloss-Symbol; Anzahl gesperrter Spiele |
| A14 | 24.12.2026 | Anmeldung in Spielen im Elternmodus standardmäßig gesperrt | Der Custom Tab ist ein voller Browser. | Anmeldung immer erlauben |
| A15 | 26.12.2026 | Die App lädt ihr Update selbst (Variante `github`, Recht `REQUEST_INSTALL_PACKAGES`) | In Ecosia blieb der Download bei 100 % stehen. Android lässt die App den Download-Ordner des Browsers nicht lesen. | Download im Browser; Zugriff auf alle Dateien |

## 10. Qualitätsanforderungen

| Szenario | Prüfung |
| --- | --- |
| Ein Katalog mit falscher Signatur kommt an. Die App behält den alten Katalog. | `CatalogRepositoryTest` mit den Testvektoren |
| Ein Spiel will eine fremde Adresse laden. Sie öffnet im Custom Tab. | `UrlPolicyTest` |
| Ein Spiel bettet eine fremde Seite ein oder schickt ein Formular dorthin. Der Player sperrt die Anfrage. | `RequestGuardTest` |
| Ein Kind öffnet ein gesperrtes Spiel oder rät die PIN, auch nach einem Neustart. Es bleibt gesperrt. | `ParentalPolicyTest`, `ParentalStoreTest` |
| Im Elternmodus will ein Spiel eine fremde Adresse oder eine andere App öffnen. Der Player sperrt es. | `PlayerLogicTest` |
| Ein neuer Knopf öffnet den Browser an `ExternalOpener` vorbei. Der Test schlägt fehl. | `ExternalLinksTest` |
| Ein gesperrtes Spiel fehlt im Katalog der Bildschirme. | `ParentalFilterTest`, `ParentalScreenTest` |
| Ein Rücksprung von `truegames-id` gehört zu einem anderen Spiel. Der Player lehnt ihn ab. | `AuthLinkTest` |
| Der Download des Updates ist unvollständig oder verändert. Die App bietet ihn nicht zur Installation an. | `UpdateInstallerTest` |
| Ein Spiel will eine APK speichern. Die App lehnt ab. | `GameFilesTest` |
| Die WebView misst ihre Größe nach dem Inhalt. Das Spiel bleibt trotzdem sichtbar. | `PlayerLayoutTest` |
| Ecosia ist Standardbrowser, Chrome installiert. Die Anmeldung öffnet Chrome. | `PasskeyBrowserTest` |
| Der Release-Build enthält ein Werbe-SDK. Der Build bricht ab. | `verify<Variante>AdConfig`, `AdRules`-Tests |
| Eine Reihe in Entdecken geht nach rechts weiter. Auf jeder Bildschirmbreite ist die nächste Karte angeschnitten. | `DiscoverSizesTest` |
| Die Oberfläche bei 200 % Schrift | Roborazzi-Screenshots, `./gradlew :app:recordRoborazziPlayDebug` |

Vor jedem Release müssen diese Befehle fehlerfrei laufen:

```bash
./gradlew assembleGithubRelease assemblePlayRelease testGithubDebugUnitTest testPlayDebugUnitTest \
  :feature:player:testDebugUnitTest :core:model:test :core:data:testDebugUnitTest lintGithubRelease lintPlayDebug
```

## 11. Risiken und technische Schulden

| Risiko | Gegenmaßnahme |
| --- | --- |
| Die Play-Version hat noch keinen Fingerprint in `assetlinks.json`. Der Login-Rücksprung geht dort nicht. | Nach Play App Signing den Fingerprint bei `truegames-id` eintragen. |
| Stirbt der Prozess `:player` während der Anmeldung, geht der Rücksprung verloren. | Vorschlag: Spiel nach dem Rücksprung neu starten. Offen beim Inhaber. |
| Es gibt keinen Gerätetest für `window.TrueGames` und die Datei-Dialoge. | Unit-Tests für die Regeln. Ein Lauf auf dem Gerät des Inhabers mit Käsekästchen bestätigt `saveFile` (23.12.2026). |
| `RequestGuard` sieht keine WebSockets und keine Weiterleitungen in iframes. | Die Kuratierung prüft die Spiele. Eine fremde Hauptseite verlässt der Player. |
| Der Elternmodus ist nicht auf einem echten Gerät geprüft. | Prüfliste in `docs/README.md`, vor der Veröffentlichung durch den Inhaber |
| Der Custom Tab der Anmeldung ist ein voller Browser. | Eltern schalten die Anmeldung nur kurz ein. |
| Kein TalkBack-Durchlauf auf einem echten Gerät | Vor dem Play-Upload durch den Inhaber |
| `applicationId` ist nach dem ersten Play-Upload fest. | Vor dem Upload entscheiden. |

## 12. Glossar

| Begriff | Bedeutung |
| --- | --- |
| Aktive Spielzeit | Zeit mit sichtbarem Spiel ohne offenes Menü |
| `allowedHosts` | Hosts eines Katalog-Eintrags, die der Player laden darf |
| Altersstufe | Höchstes Alter, bis zu dem der Elternmodus Spiele zeigt: 0, 6, 12 oder 16 |
| App-Link | Verifizierte `https`-Adresse, die Android direkt in der App öffnet |
| Bibliothek | Liste der Spiele, Links und Apps der Person auf dem Gerät |
| Custom Tab | Browser-Fenster über der App, aus AndroidX Browser |
| Diagnose | Protokoll auf dem Gerät zur Fehlersuche, standardmäßig aus |
| Eltern-PIN | 6 Ziffern, mit denen Eltern den Elternmodus ändern |
| Elternmodus | Sperre in der App, die nur erlaubte Spiele zeigt und startet |
| Elternbereich | Bildschirm für die Einstellungen des Elternmodus, nur mit Eltern-PIN |
| Eintrag | Ein Spiel im Katalog (`entries/<id>.json`) oder in der Bibliothek |
| ETag | Kennung einer Datei-Version. Der Server antwortet mit 304, wenn sich nichts geändert hat. |
| Katalog | Signierte Liste der kuratierten Spiele (`catalog.v1.json`) |
| Lauf-ID | 10 Zeichen, kennzeichnen einen Diagnose-Lauf |
| OTLP | OpenTelemetry Protocol. Format der gesendeten Diagnose. |
| Player | `PlayerActivity` mit der WebView, in der ein Web-Spiel läuft |
| Speicherprofil | Eigenes WebView-Profil je Spiel mit getrennten Cookies und `localStorage` |
| Variante | Flavor `play` oder `github` |
| WebView | Android-Baustein, der Webseiten in der App zeigt |
| `window.TrueGames` | JavaScript-Objekt, über das ein Spiel mit der App spricht |
