# PEEL WEB auf einem eingerichteten VPS aktualisieren

Der Ablauf beginnt mit einem geprüften Git-Commit. Wenn du dazu ein GitHub Release veröffentlichst, baut GitHub Actions zwei Docker-Images und lädt sie in die GitHub Container Registry (GHCR). Der Workflow veröffentlicht zusätzlich ein Deployment-Archiv mit den unveränderlichen Image-Digests und den passenden Konfigurationsdateien. Auf dem VPS installiert `deploy.sh` die gewünschte Version zusammen mit Monitoring. Ein Git-Checkout auf dem VPS ist nicht erforderlich.

## 1. Commit in GitHub prüfen

Öffne im Peel-Web-Repository **Actions → Release checks** und kontrolliere den Lauf für den Commit, den du ausrollen willst. Der Workflow läuft bei Pull Requests und bei Pushes auf `main`. Du kannst ihn auch über **Run workflow** für den gewünschten Branch starten. Prüfe den Commit im Workflow-Lauf, besonders nach dem Merge eines Pull Requests. [Workflow im Repository](../.github/workflows/release-checks.yml) · [GitHub Actions – auslösende Ereignisse](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows)

- `frontend` prüft die übereinstimmenden API-Typen und baut das Handbuch. Außerdem führt der Job die Frontend-Tests aus und baut die Vue-Anwendung inklusive Type-Check.
- `backend` führt die Tests aus und baut das Spring-Boot-JAR. Wenn die Actions-Variable `PEEL_CORE_VERSION` leer ist, wird der Job übersprungen. Für einen Release muss er erfolgreich durchgelaufen sein. Die Einstellungen für das Maven-Paket stehen in der [Backend-Dokumentation](../peelserver/README.md#production).

Bei einer neuen Peel-Core-Version muss das entsprechende Maven-Paket vorher verfügbar sein. Im separaten Core-Repository stößt dessen Versions-Tag die Veröffentlichung an. Für einen reinen Web-Release verwendest du die bereits veröffentlichte Core-Version aus dem geprüften Lauf. [Core-Veröffentlichung und Paket-Zugang](../peelserver/README.md#production)

## 2. GitHub Release veröffentlichen

1. Verwende in den Repository-Einstellungen dieselben Actions-Variablen für `PEEL_CORE_VERSION` und `PEEL_CORE_REPOSITORY_URL` wie im erfolgreichen Prüflauf. Für das bestehende Core-Paket lautet die URL `https://maven.pkg.github.com/flo-gehring/peel`. Falls der Zugriff auf Maven mit dem Workflow-Token scheitert, verwende wie bei **Release checks** die Variable `PEEL_CORE_READ_USERNAME` und das Secret `PEEL_CORE_READ_TOKEN`. [Core-Paket-Zugang](../peelserver/README.md#production)
2. Veröffentliche unter **Releases → Draft a new release** ein Release oder Prerelease mit einem neuen Tag am geprüften Commit, zum Beispiel `0.1.0-beta.1`. Der Tag wird als Web-Version und Image-Tag verwendet.
3. Öffne den Lauf **Actions → Publish release images**. Der Workflow baut das Handbuch, prüft und baut Frontend und Backend und veröffentlicht die beiden Images `peel-web-caddy` und `peel-web-backend` für `linux/amd64`. Er meldet sich mit dem automatisch bereitgestellten `GITHUB_TOKEN` bei GHCR an. Falls eines der Pakete bereits manuell angelegt wurde und der Push abgelehnt wird, gib dem Repository in den Paketeinstellungen unter **Manage Actions access** Schreibzugriff. [Workflow](../.github/workflows/release-images.yml) · [GitHub-Paketberechtigungen](https://docs.github.com/en/packages/learn-github-packages/configuring-a-packages-access-control-and-visibility)
4. Warte auf den erfolgreichen Upload von `peel-web-deploy-<Tag>.tar.gz` unter den Release-Assets. Das Archiv enthält Compose, alle Konfigurationsdateien, `release.env` mit beiden unveränderlichen Digests, `release.info` mit Repository, Tag und Commit sowie das Deployment-Skript. Der Worker verwendet dasselbe Image wie das Backend. Veröffentliche bei Korrekturen einen neuen Tag.
5. Falls eine manuelle Datenmigration vor der Installation erforderlich ist, setze im Release-Commit `deploy/release-migration` auf `manual` und beschreibe den Ablauf und die Rollback-Kompatibilität in den Release Notes. Im Normalfall enthält die Datei `none`. Prüfe auch die Release Notes übersprungener Versionen.

## 3. VPS vorbereiten und aktualisieren

### Einmalige Einrichtung

Auf dem VPS werden Bash, GNU tar, flock, GitHub CLI (`gh`), Docker und Docker Compose 2.24.4 oder neuer benötigt. Verwende den Deployment-Benutzer und denselben Compose-Projektnamen `peel-web` wie bisher. `deploy.sh` verwendet Docker direkt, wenn es dem Benutzer zugänglich ist, und sonst `sudo docker`. Richte zuerst den Zugriff auf das Release und die Container Registry ein.

```bash
cd /opt/peel-web
gh auth login
# Bei Docker-Zugriff über sudo auch hier sudo verwenden.
sudo docker login ghcr.io -u '<GitHub-Benutzername>'
```

Für private Releases benötigt der GitHub-CLI-Benutzer Lesezugriff auf das Repository. Für private GHCR-Images verwende bei Docker Login einen leseberechtigten Classic PAT mit `read:packages` und Zugriff auf die Pakete. Die Anmeldungen sind getrennt.

Lade das Skript aus dem ersten erfolgreichen automatisierten Release und installiere es einmalig. Passe das Beispiel-Tag an das veröffentlichte Release an.

```bash
repo=flo-gehring/peel-web
tag=v0.1.1-beta
bootstrap=$(mktemp -d)
gh release download "$tag" --repo "$repo" \
  --pattern "peel-web-deploy-$tag.tar.gz" --dir "$bootstrap"
tar -xzf "$bootstrap/peel-web-deploy-$tag.tar.gz" -C "$bootstrap"
install -m 750 "$bootstrap/deploy.sh" ./deploy.sh
# Nur bei einer Neuinstallation oder wenn die Datei fehlt.
if [ ! -f .env.prod ]; then
  install -m 600 "$bootstrap/deploy/env.example" .env.prod
fi
```

Fülle die bestehende `.env.prod` gemäß [VPS-Konfiguration](../deploy/MONITORING_CONFIGURATION.md) aus, einschließlich `PEEL_ALERT_EMAIL`, `PEEL_GRAFANA_ADMIN_PASSWORD` und der Caddy-Zugangsdaten. Ändere bei einem bereits laufenden Deployment die Datenbank- und Storage-Passwörter dabei nicht. Die beiden Image-Digests werden bei jeder Installation aus `release.env` übernommen. Ältere entsprechende Einträge in `.env.prod` werden übersteuert. Vermeide gleichnamige Shell-Variablen für die VPS-Einstellungen. Schütze die Datei mit `chmod 600 .env.prod`.

### Vor dem ersten automatisierten Update

Behalte die bisher manuell installierten Compose- und `deploy/`-Dateien. Sichere die bisherige `.env.prod` mit `install -m 600 .env.prod "$HOME/peel-env-before-$(date +%Y%m%d-%H%M%S)"` und halte die bisher verwendeten Image-Digests fest. Falls du die Digests nachschlagen musst, geht das über die laufenden Container.

```bash
for service in caddy backend; do
  container_id=$(sudo docker compose --env-file .env.prod -f compose.prod.yaml ps -q "$service")
  image_id=$(sudo docker inspect --format '{{.Image}}' "$container_id")
  sudo docker image inspect --format '{{range .RepoDigests}}{{println .}}{{end}}' "$image_id"
done
```

### Release installieren

Prüfe, dass ein aktuelles verschlüsseltes Off-Host-Backup von MongoDB und SeaweedFS vorliegt (siehe [Backups und Restore](../deploy/README.md#backups-and-restore)). Plane ein kurzes Wartungsfenster, in dem alle Druckaufträge abgeschlossen sind. Bestehende Sitzungen können durch einen Backend-Neustart enden. Prüfe vor jedem Update die Release Notes, besonders bei übersprungenen Releases.

```bash
cd /opt/peel-web
./deploy.sh flo-gehring/peel-web v0.1.1-beta
```

Das Skript prüft das Archiv, lädt die festgelegten Images und startet die Anwendung sowie Grafana und Prometheus. Der Compose-Projektname und alle benannten Volumes bleiben erhalten. Es führt weder `down -v` noch eine Datenmigration aus. Die Release-Dateien liegen unter `releases/<Tag>/`. Nach erfolgreichen Healthchecks verweist `current` auf das letzte erfolgreich installierte Release. Bei einem Fehler kann der Stack teilweise aktualisiert sein, auch wenn `current` noch auf das alte Release zeigt. Prüfe `ps` und Logs und installiere bei Bedarf erneut eine kompatible Version.

Nur wenn die Release Notes eine bereits ausgeführte manuelle Migration dokumentieren, kann die Sperre mit `./deploy.sh OWNER/REPO TAG --migration-completed` aufgehoben werden. Führt der Betreiber ein manuelles Downgrade durch, muss er die Kompatibilität der Daten selbst prüfen.

Zum Prüfen, Neustarten oder Auslesen der Logs aus dem installierten Release definiere auf dem VPS diese Funktion. Ersetze bei einem fehlgeschlagenen Update `current` durch das tatsächlich versuchte Verzeichnis.

```bash
cd /opt/peel-web
release_dir=$(readlink -f current)
peel_compose() {
  sudo docker compose --project-name peel-web --project-directory "$release_dir" \
    --env-file "$PWD/.env.prod" --env-file "$release_dir/release.env" \
    -f "$release_dir/compose.prod.yaml" -f "$release_dir/compose.monitoring.yaml" "$@"
}
peel_compose ps
```

## 4. Neue Version prüfen

1. Öffne die HTTPS-Seite und `/hilfe` in einem frischen Browserprofil. Caddy zeigt zuerst den Passwortdialog. Ersetze den Beispielhost durch den Wert von `PEEL_HOST`. Der erste API-Aufruf muss `401` mit einer Basic-Challenge und ohne `Set-Cookie` liefern. Der zweite fragt das Caddy-Passwort ab und muss erfolgreich sein.

   ```bash
   curl --silent --show-error --dump-header - --output /dev/null \
     https://peel.example.org/api/auth/csrf
   curl --user '<Caddy-Benutzername>' --fail --silent --show-error --output /dev/null \
     https://peel.example.org/api/auth/csrf
   ```

2. Melde dich über einen frisch angeforderten E-Mail-Link an. Öffne ein Testprojekt, führe ein Skript aus, erzeuge eine PDF-Vorschau und lade die Ergebnisse eines kleinen CSV-Druckauftrags herunter. Prüfe aus einem separaten API-Client mit einem gültigen Bearer-Token die Projektliste und mit einem Token mit Ausführungsrecht einen Skriptlauf. Wiederhole die Projektabfrage mit einem ungültigen Token und erwarte `401`. [API-Tokens](../peelserver/docs/API_TOKENS.md)
3. Bei aktiviertem Monitoring öffne Grafana per SSH-Tunnel und kontrolliere, ob frische Metriken und die Testaufrufe ankommen. Bei erstmaliger Einrichtung oder geänderten SMTP-Einstellungen prüfe die Testmail über den Grafana-Kontaktpunkt. [Monitoring prüfen](../deploy/MONITORING_CONFIGURATION.md)
4. Halte den ausgerollten Commit, die beiden Digests und das Prüfergebnis fest. Für den ersten öffentlichen Start gilt zusätzlich die [Release-Checkliste](RELEASE_TASKS.md#checks-before-public-launch).

Bei Problemen helfen `peel_compose ps` und die letzten Logzeilen der beteiligten Dienste. Backend und Worker enthalten bei zusammenhängenden Aufrufen dieselbe Request-ID oder Job-ID.

```bash
peel_compose logs --tail=100 caddy backend worker mongodb objects
```

## 5. Zur vorherigen Version zurückkehren

Prüfe zuerst, ob die alte Version zur aktuellen MongoDB-Schemarevision und zu den seit dem Update geschriebenen Daten passt. Bei Inkompatibilität brauchst du eine korrigierte Version oder eine geplante Wiederherstellung von MongoDB und Objektspeicher. Ein Restore kann Änderungen seit dem Backup verlieren. [Schemarevision beim Backend-Start](../peelserver/README.md#production)

Bei bereits installiertem Release verwende denselben Befehl mit dem älteren Tag. Das Skript verwendet das lokal aufbewahrte Archivverzeichnis und dessen Image-Digests. Der normale Rückwechsel behält die Datenvolumes. Es gibt keinen automatischen Datenrollback.

```bash
./deploy.sh flo-gehring/peel-web '<vorheriger Tag>'
```

Für den Rückwechsel zum ursprünglichen manuell installierten Beta-Stack benötigst du die gesicherten alten Compose-Dateien, die entsprechenden Digests und die ursprünglichen Einstellungen aus `.env.prod`. Falls damals Monitoring noch nicht aktiviert war, stoppe Grafana und Prometheus mit der aktuellen Overlay-Konfiguration. Starte den alten Stack mit dem gleichen Projektnamen ohne Overlay und behalte alle Volumes.

```bash
peel_compose stop grafana prometheus
# Zuvor die alten Einstellungen/Digests aus der gesicherten .env.prod wiederherstellen.
sudo docker compose --project-name peel-web --env-file .env.prod -f compose.prod.yaml up -d --wait
# Nachdem die manuelle Version erfolgreich geprüft wurde:
if [ -L current ]; then unlink current; fi
```

Die manuell installierte Version hat kein `current`-Verzeichnis. Das Verzeichnis des letzten automatisiert installierten Versionsstands bleibt zur Diagnose erhalten. Verwende bei einem manuellen Rückwechsel die ursprünglichen Compose-Dateien für weitere Operationen. Führe nach jedem Rückwechsel die Prüfungen aus Schritt 4 aus.

Der Neustarttest erfolgt während eines Wartungsfensters mit `peel_compose restart backend` und einer erneuten Prüfung von Anmeldung, Skriptlauf und Druckauftrag. Dokumentiere den Rollback- und Wiederherstellungstest aus der [Release-Checkliste](RELEASE_TASKS.md#checks-before-public-launch) erst nach erfolgreicher Durchführung auf dem Zielsystem. `down -v` gehört weder zum Update noch zum Rollback.
