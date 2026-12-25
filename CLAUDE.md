# Hinweise für Claude

- Offene Punkte: `docs/README.md`.
- Architektur: `docs/architektur.md`. Anforderungen: `anforderungen_v3_2.md` im Konzept-Ordner des Inhabers.
- Committen, pushen und Releases nur auf ausdrückliche Anweisung des Inhabers. Ein Push nach `main` mit neuer `version.txt` veröffentlicht sofort ein Release.
- Geheimnisse nie ins Repo: keine Keystores, keine Passwörter, keine persönlichen Angaben des Inhabers (`TG_LEGAL_NAME`, `TG_CONTACT_EMAIL`, `TG_REPORT_EMAIL` nur als Secret).
- Vor jedem Commit müssen Build, Tests und Lint fehlerfrei laufen (Befehl in `docs/architektur.md`, Kapitel 10).
- Neue Version: `version.txt` und `CHANGELOG.md` anheben. Die Action legt Tag und Release an. Keine Tags von Hand.
