# Handbuch pflegen und ausliefern

Das deutschsprachige Portal wird zusammen mit der Webanwendung veröffentlicht. Die Quelltexte liegen in [handbook](../handbook/index.md). Nur dieses Verzeichnis geht in die Hilfe ein. Die technischen Dokumente in `docs` und `peelserver/docs` bleiben intern.

## Lokal starten

Verwende Node 24 ab 24.15 und npm. Im Repository-Stamm einmal die beiden Abhängigkeitslisten installieren.

```sh
npm --prefix handbook ci
npm --prefix frontend ci
```

Zum Schreiben genügt `npm --prefix handbook run dev`. Öffne den ausgegebenen Link unter `/hilfe/`. Für die integrierte Ansicht zuerst das Handbuch bauen, dann den Webserver starten.

```sh
npm --prefix handbook run build
npm --prefix frontend run dev
```

Nach Textänderungen den Handbuch-Build wiederholen. Er erzeugt ausschließlich unter `frontend/public/hilfe/` statische Ausgabedateien. Dort keine eigenen Dateien ablegen. Die Anwendung öffnet das Handbuch im neuen Tab, ohne die URL des Projekts zu übermitteln.

## Release

1. Im Build die Variablen `PEEL_WEB_VERSION` und `PEEL_CORE_VERSION` auf die ausgelieferten Stände setzen. Ohne Angaben zeigt das Portal den lokalen Entwicklungsstand. Die [Release-Prüfung](../.github/workflows/release-checks.yml) verwendet den Git-Commit und die Core-Version des Backend-Jobs.
2. Nach der Installation zuerst `npm --prefix handbook run build`, danach `npm --prefix frontend run build` ausführen. Beide Befehle müssen erfolgreich sein. Nur ein Frontend-Build ohne zuvor erzeugtes Handbuch enthält in einem frischen Checkout keine Hilfe.
3. Das vollständige `frontend/dist` bereitstellen. Statische Dateien und das Verzeichnis `/hilfe/` vor dem Fallback auf die Vue-App ausliefern. Direkte Aufrufe von `/hilfe/index.html`, `/hilfe/web/druck.html#csv` und `/hilfe/manifest.json` prüfen. Die Hilfe enthält keine Projektdaten und ist wie die übrigen statischen Dateien ohne Anmeldung lesbar.
4. App und Handbuch gemeinsam archivieren oder zurückrollen. Die Versionsanzeige beschreibt die Build-Angaben. Sie fragt keinen laufenden Server ab. Aktuell gibt es einen Stand je Installation.

## Redaktion und Abnahme

- Bedienung, Dateistände und Eingabeformate in `handbook/web` pflegen. Sprachverhalten und Laufzeitbeispiele in `handbook/core` bei Änderungen im Core-Repository gegen die passende Grammatik und Laufzeit prüfen. Die Sprachseiten werden vorerst hier gepflegt. Es gibt noch keinen Import eines separat versionierten Core-Dokumentationspakets.
- Neue Kapitel in [der Navigation](../handbook/.vitepress/config.mts) eintragen. Im Text relative Links und für dauerhaft verlinkte Abschnitte explizite Anker verwenden.
- Für einen neuen Hilfelink eine ID in [helpTopics.json](../frontend/src/helpTopics.json) und in beiden UI-Sprachkatalogen ergänzen. `HelpLink` bekommt nur diese ID. Die englische UI kündigt den deutschen Inhalt an.
- Die geplante Einführung kann für die vier Schritte des [Jahreszins-Beispiels](../handbook/jahreszins.md) die IDs `web.scripts.inputs`, `web.templates.calculation`, `web.templates.preview` und `web.jobs.csv` verwenden. Die Beispieldatei liegt unter `/hilfe/jahreszins.csv`. Die Anleitung selbst legt kein Projekt an.
- Der Handbuch-Build prüft Links und Anker, Hilfeziele, JSON und die Sollwerte der beiden CSV-Dateien. Die Frontend-Tests prüfen die Hilfelinks und Sprache. Vor Freigabe mit einem aktiven Testprojekt den [Seriendruck](../handbook/positionen.md) ausführen, beide PDF-Beträge vergleichen und die Korrektur von `Preis` zu `preis` im noch nicht gestarteten Auftrag testen.
