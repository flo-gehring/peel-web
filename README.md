# PEEL WEB

Mit PEEL WEB lassen sich Berechnungen als Skripte schreiben, nachvollziehen und in PDF-Dokumenten ausgeben. Vorlagen können dieselbe Berechnung mit unterschiedlichen Eingabedaten ausführen, auch als Druckauftrag mit einer CSV-Datei.

| Aufgabe | Einstieg |
| --- | --- |
| PEEL bedienen und Skripte schreiben | [Handbuch](handbook/index.md), in der Anwendung unter `/hilfe/` |
| Lokal entwickeln | [Backend und lokale Anmeldung](peelserver/README.md), [Frontend](frontend/README.md), [Handbuch pflegen](docs/HANDBUCH.md) |
| Architektur verstehen | [C4-Systemkontext und Container](docs/ARCHITEKTUR.md) |
| Datenmodell und API nachschlagen | [Berechtigungen](peelserver/docs/AUTHORIZATION.md), [Projekte](peelserver/docs/PROJECT_MANAGEMENT.md), [Dateien](peelserver/docs/FILE_MANAGEMENT.md), [Sprachunterstützung](peelserver/docs/LANGUAGE_SUPPORT.md), [Dokumente](peelserver/docs/STRUCTURED_DOCUMENTS.md), [Druckaufträge](peelserver/docs/PRINT_JOBS.md) |
| VPS einrichten und betreiben | [Deployment](deploy/README.md), [VPS-Konfiguration und Monitoring](deploy/MONITORING_CONFIGURATION.md) |
| Eine Version ausrollen | [Release-Ablauf und Rollback](docs/RELEASE_ABLAUF.md), [Abnahme der ersten öffentlichen Beta](docs/RELEASE_TASKS.md) |

Das Handbuch beschreibt die Bedienung und die Skriptsprache. Technische Verträge stehen in `peelserver/docs/`. Betriebsanleitungen gehören zu `deploy/`, projektweite Architektur und Release-Ablauf zu `docs/`. Sobald eine Planung umgesetzt ist, gehören ihre weiterhin relevanten Verträge in die jeweilige Referenz. Offene Abnahmen bleiben als konkrete Prüfpunkte erhalten.
