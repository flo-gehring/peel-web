# PEEL Web veröffentlichen und auf einem VPS betreiben

GitHub Actions baut und veröffentlicht die Software. Die Installation auf dem Server startet der Betreiber mit `deploy.sh`. Das Skript installiert die Anwendung zusammen mit Prometheus und Grafana. Auf dem VPS ist kein Git-Checkout erforderlich.

| Ausgangslage | Einstieg |
| --- | --- |
| Du möchtest aus einem Commit ein Release erstellen. | [Commit prüfen](#1-commit-in-github-prüfen) |
| Du möchtest ein veröffentlichtes Release auf einem neuen Server installieren. | [Erstinstallation](#erstinstallation) |
| Auf dem Server läuft bereits eine mit `deploy.sh` installierte Version. | [Update](#update) |
| Ein Start ist fehlgeschlagen oder du möchtest den laufenden Stand prüfen. | [Status und Diagnose](#status-und-diagnose) |
| Du möchtest eine frühere Version wieder einsetzen. | [Rollback](#5-zur-vorherigen-version-zurückkehren) |

Für den separaten Betrieb mit eigenen Compose-Dateien ohne Monitoring gilt die [manuelle Installation](../deploy/README.md#vps). Prüfe vor einem Wechsel auf `deploy.sh`, ob Projektname, Volumes und Zugangsdaten zu dieser Installation passen. Das Skript verwendet den festen Compose-Projektnamen `peel-web`. Unter einem anderen Projektnamen angelegte Volumes übernimmt es nicht automatisch.

## 1. Commit in GitHub prüfen

Für die Veröffentlichung brauchst du Schreibzugriff auf das Repository und Zugriff auf das veröffentlichte Maven-Paket von PEEL Core. Konfiguriere in GitHub Actions die Variable `PEEL_CORE_VERSION` und bei Bedarf `PEEL_CORE_REPOSITORY_URL`. Falls das Workflow-Token das Paket nicht lesen kann, verwende die Variable `PEEL_CORE_READ_USERNAME` und das Secret `PEEL_CORE_READ_TOKEN`. Die [Backend-Anleitung](../peelserver/README.md#production) beschreibt die Paketquelle und den Zugriff.

Prüfe **vor dem Taggen** im Release-Commit die Datei `deploy/release-migration`. Der Wert `none` kennzeichnet ein Release ohne manuelle Migration. Bei `manual` müssen die Release Notes die Schritte, den Zeitpunkt, die betroffenen Daten und die Bedingungen für einen Rollback erklären.

Öffne unter **Actions → Release checks** den Lauf für genau den Commit, den du veröffentlichen willst. Nach einem Merge zählt der neue Commit auf `main`. Der [Prüfworkflow](../.github/workflows/release-checks.yml) lässt sich auch über **Run workflow** starten.

- `deployment` prüft das Deployment-Skript und die Adressvergabe im Monitoring-Netz.
- `frontend` prüft die API-Typen, baut das Handbuch und führt Tests und Build der Webanwendung aus.
- `backend` testet den Server und baut das JAR. Bei fehlender `PEEL_CORE_VERSION` wird der Job übersprungen. Ergänze die Variable und starte die Prüfung erneut, bevor du veröffentlichst.

## 2. GitHub Release veröffentlichen

1. Wähle **Releases → Draft a new release** und erstelle einen neuen, als Docker-Tag gültigen Tag am geprüften Commit. Verwende dieselbe Core-Version wie im Prüflauf.
2. Veröffentliche das Release oder Prerelease mit den Hinweisen zu Konfiguration und Migration. Unter **Actions → Publish release images** siehst du den [Veröffentlichungsworkflow](../.github/workflows/release-images.yml).
3. Prüfe, dass die Images `peel-web-caddy` und `peel-web-backend` in GHCR und das Archiv `peel-web-deploy-<Tag>.tar.gz` unter den Release-Assets vorliegen. Erst dann ist das Release installierbar. Der Worker verwendet das Backend-Image.

Bei `403 Forbidden` während des Image-Pushs prüfe für **beide** Pakete in GitHub unter **Package settings → Manage Actions access**, ob das veröffentlichende Repository Schreibzugriff hat. [GitHub-Paketberechtigungen](https://docs.github.com/en/packages/learn-github-packages/configuring-a-packages-access-control-and-visibility)

Veröffentliche Korrekturen unter einem neuen Tag. Das Skript verwendet ein vorhandenes Verzeichnis `releases/<Tag>/` bei weiteren Aufrufen wieder.

## 3. VPS vorbereiten und aktualisieren

Die folgenden Beispiele verwenden Bash auf einem Linux-Server, `/opt/peel-web` als Installationsverzeichnis und `flo-gehring/peel-web` als GitHub-Repository. Passe diese Werte bei einer abweichenden Installation an. Gib als Tag den exakten Namen des veröffentlichten Releases ein, einschließlich eines etwaigen `v`.

### Erstinstallation

Für einen neuen Server brauchst du folgende Voraussetzungen.

- Linux für `amd64` mit Bash, GNU tar, `flock`, GitHub CLI (`gh`), Docker Engine und Compose ab 2.24.4. Für die Prüfungen werden `curl` und für die Passworterzeugung `openssl` verwendet.
- Einen Benutzer, der das Installationsverzeichnis verwalten und Docker direkt oder über `sudo` ausführen kann. Die Beispiele mit `sudo docker` setzen den zweiten Fall voraus. Verwende bei direktem Zugriff jeweils `docker`.
- Einen DNS-Namen, der auf den Server zeigt, sowie eingehende TCP-Verbindungen auf 80 und 443 für Caddy. Die Standardkonfiguration bindet IPv4. Veröffentliche einen AAAA-Eintrag erst bei eingerichtetem IPv6-Zugang.
- Ein erreichbares SMTP-Relay mit STARTTLS, freigegebenem Absender und einer Empfängeradresse für Alarme.

Lege das Verzeichnis als vorgesehener Deployment-Benutzer an. Die Anmeldung der GitHub CLI gewährt Zugriff auf die Release-Assets. Docker benötigt für private Images einen separaten GHCR-Login im selben Benutzerkontext, in dem Docker später läuft. Gib dort einen Classic PAT mit `read:packages` und Zugriff auf beide Pakete ein.

```bash
sudo install -d -m 750 -o "$(id -un)" -g "$(id -gn)" /opt/peel-web
cd /opt/peel-web
gh auth login
sudo docker login ghcr.io
```

Lade das Skript und die Konfigurationsvorlage aus dem gewählten Release. Der folgende Block bricht bei Fehlern ab und schützt eine vorhandene Konfiguration vor dem Überschreiben.

```bash
cd /opt/peel-web
repo=flo-gehring/peel-web
read -r -p 'Release-Tag: ' tag
(
  set -eu
  bootstrap=$(mktemp -d)
  trap 'rm -rf -- "$bootstrap"' EXIT
  asset="peel-web-deploy-$tag.tar.gz"
  gh release download "$tag" --repo "$repo" --pattern "$asset" --dir "$bootstrap"
  tar -xzf "$bootstrap/$asset" -C "$bootstrap"
  install -m 750 "$bootstrap/deploy.sh" ./deploy.sh
  if [ ! -e .env.prod ]; then
    install -m 600 "$bootstrap/deploy/env.example" .env.prod
  fi
)
```

Öffne `/opt/peel-web/.env.prod` in einem Editor. Die [Variablenübersicht](../deploy/MONITORING_CONFIGURATION.md#werte-in-envprod) beschreibt alle Werte.

- Setze `PEEL_HOST` ohne `https://`. Wähle `PEEL_GATE_USER` und erzeuge den bcrypt-Hash für den [Caddy-Zugang](../deploy/README.md#browser-access) mit `sudo docker run --rm -it caddy:2.11-alpine caddy hash-password`. Setze den Hash in `PEEL_GATE_PASSWORD_HASH` in einfache Anführungszeichen.
- Erzeuge für `PEEL_MONGO_ADMIN_PASSWORD`, `PEEL_MONGO_APP_PASSWORD` und `PEEL_OBJECT_PASSWORD` jeweils einen eigenen Wert mit `openssl rand -hex 32`. Das MongoDB-Anwendungspasswort wird unverändert an die Initialisierung und an den Backend-Treiber übergeben. Bei Sonderzeichen setze den ursprünglichen Wert in der Compose-Env-Datei in einfache Anführungszeichen (keine URI-Kodierung). Behalte bei Updates das Passwort des vorhandenen Datenbankbenutzers bei.
- Trage `PEEL_MAIL_FROM` und die `SPRING_MAIL_*`-Werte des Relays ein. Setze auch `PEEL_ALERT_EMAIL` und ein eigenes `PEEL_GRAFANA_ADMIN_PASSWORD`.
- Lass `PEEL_CADDY_IMAGE` und `PEEL_BACKEND_IMAGE` leer. Die festen Image-Referenzen stehen in `release.env` im Archiv. Schütze `.env.prod` mit `chmod 600 .env.prod` und halte Zugangsdaten aus dem Repository heraus.

Fahre mit [Release installieren](#release-installieren) fort.

### Update

1. Lies die Release Notes bis zur Zielversion einschließlich übersprungener Releases. Prüfe, ob neue Pflichtwerte in `.env.prod` oder ein neues `deploy.sh` erforderlich sind. Das Skript im Installationsverzeichnis aktualisiert sich nicht selbst. Bei Bedarf kannst du es mit dem Download-Block der Erstinstallation ersetzen.
2. Ermittle im Installationsverzeichnis mit `readlink current` das letzte erfolgreiche Release. Halte den Stand und die zugehörige Konfiguration für einen Rückwechsel fest. Sichere `.env.prod` geschützt und getrennt vom Server. Behalte die Zugangsdaten der vorhandenen Datenbanken und Speicher bei.
3. Plane ein Wartungsfenster. Lass Druckaufträge auslaufen und prüfe den gemeinsamen [Sicherungsstand von MongoDB und SeaweedFS](../deploy/README.md#backups-and-restore). Ein Backend-Neustart kann laufende Sitzungen beenden.
4. Falls das Release die Adressvergabe eines bestehenden Docker-Netzes ändert, beachte die Hinweise unter [Netzwerkkonflikte](#netzwerkkonflikte).

### Release installieren

Dieser Befehl gilt für Erstinstallation und Update. Verwende bei der Erstinstallation den Tag, aus dem du das Skript geladen hast.

```bash
cd /opt/peel-web
repo=flo-gehring/peel-web
read -r -p 'Release-Tag: ' tag
./deploy.sh "$repo" "$tag"
```

Das Skript prüft die Release-Metadaten und die Compose-Konfiguration, lädt die Images und startet die Dienste. Erst nach erfolgreichem `compose up --wait` setzt es den Link `current` auf `releases/<Tag>/`. Prüfe danach die [neue Version](#4-neue-version-prüfen).

Wenn das Skript eine manuelle Migration verlangt, folge den Release Notes. Erst nach erfolgreicher Migration bestätigst du sie mit `./deploy.sh "$repo" "$tag" --migration-completed` im selben Verzeichnis mit denselben Variablen. Das Flag führt selbst keine Migration aus.

### Status und Diagnose

Öffne eine Bash-Sitzung auf dem VPS. Nach einem Startfehler kann `current` fehlen oder auf die vorherige Version zeigen, obwohl bereits einzelne Dienste aktualisiert wurden. Gib dann den **versuchten Tag** ein. Für den letzten erfolgreichen Stand drücke Enter.

```bash
cd /opt/peel-web
root=$PWD
read -r -p 'Release-Tag (Enter für current): ' tag
if [[ -n $tag ]]; then
  release_dir="$root/releases/$tag"
else
  release_dir=$(readlink -f "$root/current")
fi
peel_compose() {
  sudo docker compose --project-name peel-web --project-directory "$release_dir" \
    --env-file "$root/.env.prod" --env-file "$release_dir/release.env" \
    -f "$release_dir/compose.prod.yaml" -f "$release_dir/compose.monitoring.yaml" "$@"
}
peel_compose ps -a
peel_compose logs --tail=100 caddy backend worker mongodb objects prometheus grafana
```

Die Funktion `peel_compose` gilt für diese Sitzung und den gewählten Stand. Fehlt das Release-Verzeichnis, prüfe zuerst Tag, Zugriff auf das Release-Archiv und die vom Skript gemeldete Fehlerstelle. Bei Anwendungsfehlern kannst du zusammengehörige Backend- und Worker-Logs über die Request-ID oder Job-ID finden.

### Netzwerkkonflikte

Bei `Address already in use` während des Backend-Starts prüfe die Belegung des Monitoring-Netzes.

```bash
sudo docker network inspect peel-web_monitoring \
  --format '{{json .IPAM.Config}} {{range .Containers}}{{println .Name .IPv4Address}}{{end}}'
```

Im Netz `172.30.76.0/28` verwendet das Backend `172.30.76.2` für seine Management-Schnittstelle. Der dynamische Bereich `172.30.76.8/29` hält diese Adresse für das Backend frei. Wenn Docker das Netz noch mit dem alten Bereich betreibt und die Zielversion die korrigierte Konfiguration enthält, erstelle das Netz im Wartungsfenster neu.

1. Wähle unter [Status und Diagnose](#status-und-diagnose) den aktuell laufenden oder teilweise gestarteten Stand und prüfe die Dienste.
2. Stoppe in derselben Sitzung mit `peel_compose down` den gesamten Stack einschließlich Monitoring. Das unterbricht den Dienst. Lass die benannten Volumes bestehen. **Verwende kein `-v`.**
3. Führe [Release installieren](#release-installieren) mit dem korrigierten Tag aus. Prüfe die Adressvergabe und den Anwendungsstart erneut.

## 4. Neue Version prüfen

Öffne die öffentliche HTTPS-Seite und `/hilfe` in einem frischen Browserprofil. Caddy muss vor der Anwendung nach Zugangsdaten fragen. Prüfe die API mit dem konfigurierten Hostnamen und Caddy-Benutzernamen. Der zweite Aufruf fragt das Passwort interaktiv ab.

```bash
read -r -p 'Hostname ohne https://: ' host
read -r -p 'Caddy-Benutzername: ' gate_user
curl -sS -D - -o /dev/null "https://$host/api/auth/csrf"
curl -fsS -u "$gate_user" -o /dev/null -w '%{http_code}\n' "https://$host/api/auth/csrf"
```

- Ohne Zugangsdaten muss die API `401` mit einer Basic-Challenge und ohne `Set-Cookie` liefern. Mit gültigen Daten muss ein 2xx-Status folgen.
- Melde dich über einen neuen E-Mail-Link an. Führe in einem Testprojekt ein Skript aus, erzeuge eine PDF-Vorschau und lade die Ergebnisse eines kleinen CSV-Druckauftrags herunter.
- Prüfe mit einem [API-Token](../peelserver/docs/API_TOKENS.md) die Projektliste und mit Ausführungsrecht einen Skriptlauf. Wiederhole die Projektabfrage mit einem ungültigen Bearer-Token und erwarte `401`.
- Öffne [Grafana per SSH-Tunnel](../deploy/MONITORING_CONFIGURATION.md#start-und-prüfung). Prüfe aktuelle Metriken und Testaufrufe. Teste bei der Erstinstallation oder nach SMTP-Änderungen auch den E-Mail-Kontaktpunkt.
- Dokumentiere Commit und Image-Digests aus `current/release.info` und `current/release.env` im Installationsverzeichnis sowie die Prüfergebnisse. Für den ersten öffentlichen Start gilt die [Release-Checkliste](RELEASE_TASKS.md#checks-before-public-launch).

## 5. Zur vorherigen Version zurückkehren

Prüfe vor dem Rollback die Release Notes und die [Schemarevision](../peelserver/README.md#production). Der Rückwechsel tauscht die Anwendungsversion aus und behält die Datenvolumes. Ist die frühere Version mit den aktuellen Daten inkompatibel, plane eine Korrektur oder einen gemeinsamen Restore von MongoDB und SeaweedFS. Dabei können neuere Änderungen verloren gehen.

Wähle bei kompatiblen Daten einen bekannten funktionsfähigen Tag und stelle gegebenenfalls die zugehörige Serverkonfiguration wieder her. Prüfe auch das Monitoring-Netz, falls die ältere Version einen anderen Adressbereich verwendet.

```bash
cd /opt/peel-web
read -r -p 'Zuvor geprüfter Release-Tag: ' previous_tag
./deploy.sh flo-gehring/peel-web "$previous_tag"
```

Wiederhole die [Abnahme](#4-neue-version-prüfen). Für einen geplanten Neustarttest definiere [`peel_compose`](#status-und-diagnose) für `current`, führe `peel_compose restart backend` im Wartungsfenster aus und prüfe Anmeldung, Skriptlauf und Druckauftrag erneut. Halte Neustart, Rollback und Wiederherstellung erst nach erfolgreichem Test in der [Release-Checkliste](RELEASE_TASKS.md#checks-before-public-launch) fest.
