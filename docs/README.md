# Dokumentation

Stand: 30.12.2026

| Datei | Inhalt |
| --- | --- |
| [architektur.md](architektur.md) | Architektur der App nach arc42 |
| [schreibregeln.md](schreibregeln.md) | Verweis auf die gemeinsamen Schreibregeln |
| [store/README.md](store/README.md) | Texte, Grafiken und Hinweise für den Play-Store-Eintrag |
| [../CHANGELOG.md](../CHANGELOG.md) | Änderungen je Version |
| `anforderungen_v3_2.md` | Anforderungskonzept, im Konzept-Ordner des Inhabers, nicht im Repo |

Verwandte Dokumente in anderen Repos:

| Dokument | Inhalt |
| --- | --- |
| [truegames-catalog/docs/client.md](https://github.com/byoernn/truegames-catalog/blob/main/docs/client.md) | Wie die App Katalog und Config prüft |
| [truegames-catalog/docs/progress.md](https://github.com/byoernn/truegames-catalog/blob/main/docs/progress.md) | Format `truegames.progress` |
| [truegames-core/docs/architektur.md](https://github.com/byoernn/truegames-core/blob/main/docs/architektur.md) | Kern, `truegames-id`, Vertrag `window.TrueGames` (Kapitel 8.9) |
| [truegames-core/docs/diagnose.md](https://github.com/byoernn/truegames-core/blob/main/docs/diagnose.md) | Gemeinsame Diagnose |

## Offene Punkte

- [x] Entdecken (0.9.0): angeschnittene Kachel, „Alle“, Zurück-Geste und Wechsel zur Liste, auf dem Gerät bestätigt (30.12.2026).
- [x] Bibliothek (0.10.0): Wechsel zur Liste, Menü einer Zeile und Ansicht nach Neustart, auf dem Gerät bestätigt (30.12.2026).
- [ ] Elternmodus (0.8.0) auf einem echten Gerät prüfen (Inhaber), mit dem Artefakt `apk-github-beta` aus dem Workflow „Android“:
  - Einrichten mit USK 0. Spiele ab 6 und 12 fehlen in Entdecken, Suche und Bibliothek.
  - Eine vorher angelegte Verknüpfung zu einem gesperrten Spiel startet es nicht.
  - In einem Spiel einen Link nach außen antippen. Kein Browser öffnet.
  - App verlassen und zurückkehren. Der Elternbereich ist gesperrt.
  - Ein laufendes Spiel endet, wenn der Elternmodus inzwischen eingeschaltet wurde.
  - Querschläger und Käsekästchen online spielen, auch die Anmeldung mit eingeschaltetem Schalter.
  - Ein Spiel offline starten.
- [x] Update in der App (0.8.1): laden und installieren, auf dem Gerät bestätigt (26.12.2026).
- [x] PIN-Eingabe in Schritten (0.8.2) und Sperre beim Verlassen des Elternbereichs (0.8.3), auf dem Gerät bestätigt (26.12.2026).
- [ ] Update in der App: Installation abbrechen und später „Installieren“ antippen (Inhaber).
- [ ] Play-Store-Upload: `applicationId` endgültig festlegen, Upload-Schlüssel erzeugen, Store-Eintrag und Closed Test (Inhaber).
- [ ] Nach Play App Signing den Fingerprint von `io.github.byoernn.truegames` bei `truegames-id` in `assetlinks.json` eintragen.
- [ ] TalkBack-Durchlauf auf einem echten Gerät.
- [ ] Vorschlag: Nach einem Login-Rücksprung das Spiel neu starten, wenn der Prozess `:player` beendet war. Entscheidung des Inhabers.
- [ ] Driftholm in den Katalog aufnehmen, sobald die Driftholm-Session die Fertigmeldung schickt.
- [x] Speichern und Laden von Dateien für Spiele (0.7.0), auf dem Gerät mit Käsekästchen bestätigt (23.12.2026).
- [x] Zurück-Geste geht zuerst im Spiel zurück (0.7.1), auf dem Gerät bestätigt (23.12.2026).
