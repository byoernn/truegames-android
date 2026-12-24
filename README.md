# TrueGames – Android

**Spiele ohne Werbung, ohne In-App-Käufe und ohne Demo-Version.**

Katalog und Launcher für kuratierte Web-, PWA- und Android-Spiele mit eigener Bibliothek.
Spezifikation: `anforderungen_v3_2.md` im Konzept-Ordner. Katalogdaten: Repo `truegames-catalog`.

Status: Version siehe [version.txt](version.txt), Änderungen in [CHANGELOG.md](CHANGELOG.md).
Dokumentation: [docs/README.md](docs/README.md), Architektur nach arc42 in [docs/architektur.md](docs/architektur.md).

## Installieren

- **Direkt:** Unter [Releases](../../releases/latest) die Datei `TrueGames-x.y.z.apk` herunterladen, öffnen und
  „Aus dieser Quelle installieren“ erlauben. Die App meldet neue Versionen selbst (bei jedem Start, nur ein Hinweis
  mit Download-Link; sie installiert nichts allein).
- **Obtainium:** In [Obtainium](https://github.com/ImranR98/Obtainium) „App hinzufügen“ und die Adresse dieses
  Repos eintragen. Obtainium installiert neue Releases dann automatisch.
- Die GitHub-Version heißt intern `io.github.byoernn.truegames.github` und läuft neben einer späteren
  Play-Store-Version. Das Signatur-Zertifikat steht in jedem Release (SHA-256).

## Release (GitHub)

1. `CHANGELOG.md` um einen Abschnitt `## 1.2.3` ergänzen und `version.txt` auf `1.2.3` setzen.
2. Nach `main` pushen. Der Workflow `release.yml` testet, baut, signiert und veröffentlicht Release und Tag `v1.2.3`.
   Gibt es den Tag schon, passiert nichts.
3. Secrets: `TG_KEYSTORE_B64` (PKCS#12, Alias `truegames`, Base64) und `TG_KEYSTORE_PASSWORD`. Optional
   `TG_LEGAL_NAME`, `TG_CONTACT_EMAIL`, `TG_REPORT_EMAIL`. Der Schlüssel liegt nie im Repo.
4. `.github/release-cert.sha256` legt das erwartete Zertifikat fest; ein anderer Schlüssel lässt den Lauf scheitern.

## Stand

| Meilenstein | Inhalt | Status |
|---|---|---|
| M0 | Gradle-Projekt, Module, Varianten, Werbe-ID-Prüfung, Prozessweiche, Baseline-Profile-Gerüst, CI | ✓ |
| M1 | Katalog laden und prüfen (Signatur, Version, Ablauf), Entdecken, Spieldetail, Suche | ✓ |
| M2 | Player (WebView in `:player`, gehärtet, Profil je Spiel), `LaunchActivity`, Deep Link `truegames://play/{id}` | ✓ |
| M3 | Bibliothek (Room), Link und App hinzufügen, Teilen-Intent, Suche über Bibliothek und Katalog, Shortcuts, Export/Import | ✓ |
| M3b | TrueGames-Erfolge (12 Auslöser, Warteschlange, Play Games per Feature-Flag), Spiel-Fortschritt im Detail | ✓ |
| M4 | Werbung | entfällt in Modus A (kein Ads-SDK im Release) |
| M5 | Onboarding, Rechtstexte DE/EN, Sprache pro App (Android 13+), 200 % Schrift | ✓ (TalkBack-Durchlauf auf Gerät offen) |
| 0.8 | Elternmodus in der Variante `github`: Altersstufen, Eltern-PIN, keine Wege in den Browser | ✓ (Gerätetest offen) |
| M6 | Store-Eintrag, Data Safety, IARC, Closed Test | vorbereitet: Texte, Grafiken, Reviewer-Hinweis in `docs/store/` – Upload und Test durch Owner |

<p>
<img src="docs/screenshots/discover.webp" width="200" alt="Entdecken">
<img src="docs/screenshots/detail-querschlaeger.webp" width="200" alt="Spieldetail">
<img src="docs/screenshots/discover-offline.webp" width="200" alt="Entdecken offline">
<img src="docs/screenshots/library.webp" width="200" alt="Bibliothek">
<img src="docs/screenshots/search-results.webp" width="200" alt="Suche">
<img src="docs/screenshots/add-link.webp" width="200" alt="Link hinzufügen">
<img src="docs/screenshots/detail-progress.webp" width="200" alt="Fortschritt im Detail">
<img src="docs/screenshots/settings-full.webp" width="200" alt="Einstellungen">
<img src="docs/screenshots/onboarding.webp" width="200" alt="Onboarding">
</p>

Screenshots entstehen ohne Emulator per Robolectric/Roborazzi: `./gradlew :app:recordRoborazziPlayDebug`.

## Katalog

- Mitgeliefert: `app/src/main/assets/catalog/` (Version 0), aktualisieren mit `scripts/sync-catalog.sh ../truegames-catalog`.
  Das Skript kopiert auch die signierten Testvektoren nach `core/data/src/test/resources/vectors`.
- Online: Gradle-Properties `truegames.catalogBaseUrl`, `truegames.catalogKeys` (aktiv,reserve) und
  `truegames.configKeys`. Ohne sie zeigt die App nur den mitgelieferten Katalog.
- Abruf bei jedem App-Start (dank ETag meist nur „304 unverändert“), täglich per WorkManager und über „Jetzt aktualisieren“.
  Ein Katalog wird nur mit gültiger Signatur und höherer Version übernommen. Der Cache wird bei jedem Start neu geprüft.

## Aufbau

| Modul | Inhalt |
|---|---|
| `:app` | Navigation, DI (Hilt), Screens, Manifest, Varianten |
| `:core:model` | Katalogmodell, Kuratierungs- und Entdecken-Regeln (reines Kotlin) |
| `:core:data` | Katalog/Config laden, Ed25519 (Tink), Annahme- und Klemmregeln, später Room/DataStore |
| `:core:ads` | `AdsGateway`, Betriebsmodus, Werbe-ID-Regel (auch von `buildSrc` genutzt) |
| `:feature:player` | `PlayerActivity` (eigener Prozess `:player`) |
| `:baselineprofile` | Generator für das Baseline Profile (braucht Gerät oder Emulator) |

## Varianten

- Flavor `play`: Play-Store-Build ohne `REQUEST_INSTALL_PACKAGES` und ohne eigene Update-Prüfung.
- Flavor `github` (`.github`): Release-APK für GitHub/Obtainium, signiert aus Secrets, mit Update-Hinweis beim Start.
- Version aus `version.txt`; `versionCode` = Major·10000 + Minor·100 + Patch.
- `debug` (`.debug`), `beta` (`.beta`, minifiziert, mit Debug-Schlüssel signiert, für den Closed Test) und `release`.
- **Modus A** (privat, werbefrei): `release` enthält keine AdMob-ID und kein Ads-SDK. Die Aufgabe
  `verify<Variante>AdConfig` läuft vor jedem Build und bricht sonst ab. `debug` und `beta` dürfen nur
  Googles Test-IDs nutzen. Die Regel steht in `core/ads/src/shared/.../AdRules.kt` und ist getestet.

## Bauen

```bash
./gradlew assemblePlayDebug assemblePlayBeta assemblePlayRelease
./gradlew testPlayDebugUnitTest :core:model:test :core:ads:test :core:data:testDebugUnitTest
./gradlew lintPlayDebug
./gradlew :app:generatePlayReleaseBaselineProfile   # mit verbundenem Gerät/Emulator
```

Voraussetzungen: JDK 21, Android SDK mit `platforms;android-37.2` und `build-tools;37.0.0`.
`compileSdk` ist 37.2 (von AndroidX verlangt), `targetSdk` 36, `minSdk` 26.

## Entscheidungen vor dem ersten Play-Upload

- **`applicationId` = `io.github.byoernn.truegames`** ist nach der Veröffentlichung nicht mehr änderbar.
  Bei einer eigenen Domain wäre z. B. `de.<domain>.truegames` möglich. Das muss vor dem ersten Upload entschieden sein.
- Öffentliche Katalog- und Config-Schlüssel einbetten (`CATALOG_PUBLIC_KEYS`, siehe `app/build.gradle.kts`).
  Ohne Schlüssel nimmt die App nur den gebündelten Katalog an.
- Upload-Schlüssel erzeugen und **nie** ins Repo legen (`.gitignore` schließt `*.jks` und `keystore.properties` aus).

## Daten auf dem Gerät

| Datei | Inhalt | Auto-Backup |
|---|---|---|
| `library.db` | Katalog- und Link-Einträge, Sitzungen, letzte gültige Fortschrittsdatei | ja |
| `device.db` | Apps, die der Nutzer hinzugefügt hat | **nein** (die App-Liste verlässt das Gerät nicht) |
| `files/catalog/` | geprüfter Katalog-Cache | nein |
| `files/parental/` | Einstellungen und PIN-Prüfwerte des Elternmodus | nein |

Das Room-Schema liegt unter `core/data/schemas/`. Der Export (Einstellungen → Daten) enthält keine Spielstände und Apps nur auf Wunsch.

## Owner-Einstellungen (Gradle-Properties, nie im Repo)

Katalog-URL und öffentlicher Katalog-Schlüssel stehen in `gradle.properties` im Repo (öffentlich, GitHub Pages unter `https://byoernn.github.io/truegames-catalog/`). Alles andere in `~/.gradle/gradle.properties` oder als CI-Secret:

| Property | Wofür |
|---|---|
| `truegames.catalogBaseUrl` | Basis-URL des Katalogs, z. B. `https://katalog.<domain>/` |
| `truegames.catalogKeys`, `truegames.configKeys` | öffentliche Ed25519-Schlüssel (Base64, kommagetrennt) |
| `truegames.legalName`, `truegames.contactEmail` | Impressum und Kontakt in den Rechtstexten |
| `truegames.reportEmail` | Adresse für „Melden“ im Player |
| `truegames.playGamesAppId` | schaltet Google Play Spiele ein (leer = aus) |
| `truegames.playGamesAchievements` | `tg_first_play=CgkI…,tg_games_5=CgkI…,…` aus der Play Console |

## Lizenz

TrueGames ist freie Software unter der [GNU General Public License 3.0](LICENSE). Die Spiele im Katalog
haben ihre eigenen Lizenzen; die verwendeten Bibliotheken stehen in der App unter Einstellungen → Open-Source-Lizenzen.
