# Persönliche API-Tokens

Öffne nach der Anmeldung **API & Integrationen** in Peel Web. Wähle ein Projekt, gib dem Token einen Namen und setze die benötigten Rechte. Die Laufzeit beträgt standardmäßig 30 Tage und ist auf 90 Tage begrenzt. Kopiere das einmalig angezeigte Token in die Geheimnisverwaltung des Clients. Unter **Persönliche API-Tokens** kannst du den Ablauf sehen und ein Token widerrufen.

| Bereich | Rechte |
| --- | --- |
| Skripte | Lesen umfasst Quelltext, statische Analyse und benannte Blöcke. Schreiben umfasst Anlegen und versioniertes Bearbeiten. Ausführen erlaubt Aufrufe der Skript-API. |
| Dokumente | Lesen, Anlegen und versioniert bearbeiten sowie Vorschau rendern. |
| Render-Konfigurationen | Lesen sowie Anlegen und versioniert bearbeiten. |
| Druckaufträge | Lesen umfasst Auftragsdaten und CSV- sowie PDF-Downloads. Anlegen und ausführen umfasst die Erstellung, den CSV-Upload und den Start. |

Schreibrechte für Dateien schließen das Lesen desselben Dateityps ein. Löschoperationen und die Verwaltung von Projekten, Mitgliedern und Tokens sind Browser-Sitzungen vorbehalten. Vorschau und Druck verwenden im Auftrag verknüpfte Skripte und Render-Konfigurationen des Projekts. Ihre Ausgabe kann berechnete Werte enthalten. Der Zugriff auf Quelltext, Konfigurationsdateien und freie Skriptausführung wird separat geprüft.

## Verwendung

Setze `PEEL_BASE_URL` und `PEEL_API_TOKEN` in der Umgebung des Clients. Das Beispiel liest die Projekt- und Dateiliste in PowerShell.

```powershell
$peelHeaders = @{ Authorization = "Bearer $env:PEEL_API_TOKEN" }
$projects = Invoke-RestMethod "$env:PEEL_BASE_URL/api/projects/list" -Headers $peelHeaders
$projectId = $projects[0].projectIdApi.id
Invoke-RestMethod "$env:PEEL_BASE_URL/api/projects/$projectId/files" -Headers $peelHeaders
```

Für einen lokalen Test kannst du die `content.source` eines gelesenen Skripts als `.peel`-Datei speichern und mit `peel analyze` oder `peel run` prüfen. Verwende beim anschließenden Aktualisieren die gelesene `version` als `expectedVersion`. Bei einem Konflikt liefert die API `409`.

Die Bearer-API prüft auf jedem Zugriff, ob das Token gültig ist und der Nutzer weiterhin Zugriff auf das Projekt hat. Abgelaufene oder widerrufene Tokens sowie Tokens ohne Projektzugriff liefern `401`. Das gilt ab Beginn der Projektlöschung auch für projektunabhängige Bearer-Endpunkte. In der Tokenübersicht bleiben die Einträge mit dem Grund der Sperre sichtbar. Fehlende Rechte für eine Aktion liefern `403`. Fremde Projekt-IDs und nicht lesbare Dateien liefern `404`. Die Dateiliste enthält ausschließlich lesbare Typen.

Archivierte Projekte lassen sich mit einem gültigen Token und den passenden Rechten lesen. Statische Skriptanalyse und Downloads bleiben möglich. Dateiänderungen, Ausführungen, Vorschauen sowie neue Druckaufträge, Uploads und Starts liefern `409`. Nach dem Wiederherstellen des Projekts gelten die ursprünglichen Tokenrechte wieder, solange das Token gültig ist.

## Verwaltung und Speicherung

Die Verwaltung über `GET /api/me/tokens`, `POST /api/me/tokens` und `DELETE /api/me/tokens/{tokenId}` benötigt eine Browser-Sitzung. Schreibende Aufrufe verwenden den vorhandenen CSRF-Schutz. Bearer-Anfragen sind zustandslos. Ein abgelehntes Bearer-Token schaltet auch bei gleichzeitig vorhandener Sitzung nicht auf Sitzungsrechte um.

MongoDB speichert einen Prüfwert des zufälligen Tokengeheimnisses. Nur die Erstellungsantwort enthält den vollständigen Wert und wird mit `Cache-Control: no-store` gesendet. Erfolgreiche tokenbasierte Schreib- und Ausführungsanfragen werden mit Nutzer-, Projekt- und Token-ID sowie HTTP-Status protokolliert.
