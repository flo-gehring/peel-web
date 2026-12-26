# PEEL WEB auf einem eingerichteten VPS aktualisieren

Der Ablauf beginnt mit einem geprüften Git-Commit. Wenn du dazu ein GitHub Release veröffentlichst, baut GitHub Actions zwei Docker-Images und lädt sie in die GitHub Container Registry (GHCR). Auf dem VPS aktualisierst du anschließend den Git-Checkout und die Image-Referenzen in `.env.prod` und startest die neue Version mit Docker Compose.

## 1. Commit in GitHub prüfen

Öffne im Peel-Web-Repository **Actions → Release checks** und kontrolliere den Lauf für den Commit, den du ausrollen willst. Der Workflow läuft bei Pull Requests und bei Pushes auf `main`. Du kannst ihn auch über **Run workflow** für den gewünschten Branch starten. Prüfe den Commit im Workflow-Lauf, besonders nach dem Merge eines Pull Requests. [Workflow im Repository](../.github/workflows/release-checks.yml) · [GitHub Actions – auslösende Ereignisse](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows)

- `frontend` prüft die übereinstimmenden API-Typen und baut das Handbuch. Außerdem führt der Job die Frontend-Tests aus und baut die Vue-Anwendung inklusive Type-Check.
- `backend` führt die Tests aus und baut das Spring-Boot-JAR. Wenn die Actions-Variable `PEEL_CORE_VERSION` leer ist, wird der Job übersprungen. Für einen Release muss er erfolgreich durchgelaufen sein. Die Einstellungen für das Maven-Paket stehen in der [Backend-Dokumentation](../peelserver/README.md#production).

Bei einer neuen Peel-Core-Version muss das entsprechende Maven-Paket vorher verfügbar sein. Im separaten Core-Repository stößt dessen Versions-Tag die Veröffentlichung an. Für einen reinen Web-Release verwendest du die bereits veröffentlichte Core-Version aus dem geprüften Lauf. [Core-Veröffentlichung und Paket-Zugang](../peelserver/README.md#production)

## 2. Release-Images veröffentlichen

1. Verwende in den Repository-Einstellungen dieselben Actions-Variablen für `PEEL_CORE_VERSION` und `PEEL_CORE_REPOSITORY_URL` wie im erfolgreichen Prüflauf. Für das bestehende Core-Paket lautet die URL `https://maven.pkg.github.com/flo-gehring/peel`. Falls der Zugriff auf Maven mit dem Workflow-Token scheitert, verwende wie bei **Release checks** die Variable `PEEL_CORE_READ_USERNAME` und das Secret `PEEL_CORE_READ_TOKEN`. [Core-Paket-Zugang](../peelserver/README.md#production)
2. Veröffentliche unter **Releases → Draft a new release** ein Release oder Prerelease mit einem neuen Tag am geprüften Commit, zum Beispiel `0.1.0-beta.1`. Der Tag dient als Web-Version und Image-Tag.
3. Öffne den Lauf **Actions → Publish release images**. Der Workflow baut das Handbuch, prüft und baut Frontend und Backend und veröffentlicht die beiden Images `peel-web-caddy` und `peel-web-backend` für `linux/amd64`. Er meldet sich mit dem bereitgestellten `GITHUB_TOKEN` bei GHCR an. Falls ein bereits vorhandenes Paket den Push ablehnt, gib dem Repository in den Paketeinstellungen unter **Manage Actions access** Schreibzugriff. [Workflow](../.github/workflows/release-images.yml) · [GitHub-Paketberechtigungen](https://docs.github.com/en/packages/learn-github-packages/configuring-a-packages-access-control-and-visibility)
4. Übernimm aus der Zusammenfassung des erfolgreichen Laufs den Commit und die beiden Einträge für `PEEL_CADDY_IMAGE` und `PEEL_BACKEND_IMAGE`. Die Einträge enthalten die unveränderlichen Digests für `.env.prod`. Der Worker verwendet dasselbe Image wie das Backend.

### Images manuell bauen und veröffentlichen

Verwende einen frischen Checkout des geprüften Commits und einen Build-Rechner mit Node.js 24, JDK 25 und Docker. Der Rechner sollte für dieselbe CPU-Architektur wie der VPS bauen. Bei unterschiedlichen Architekturen setze die Zielplattform bei beiden Docker-Builds entsprechend, etwa `--platform linux/amd64` für einen x86-64-VPS. Führe die folgenden Befehle im Repository-Stammverzeichnis in Bash aus. Ersetze die Beispielversion und verwende dieselben Core-Einstellungen wie im erfolgreichen CI-Lauf.

```bash
git fetch origin
git switch --detach '<geprüfter Git-Commit>'
git rev-parse HEAD

release=0.1.0-beta.1
export PEEL_WEB_VERSION="$release"
export PEEL_CORE_VERSION=0.1.0-beta
core_repository=https://maven.pkg.github.com/flo-gehring/peel
```

Für das Core-Paket auf GitHub Packages braucht Gradle einen GitHub-Benutzernamen und einen Classic PAT mit `read:packages` und Zugriff auf das Paket. Gib den Token verdeckt ein. [GitHub Packages – Apache Maven](https://docs.github.com/en/packages/working-with-a-github-packages-registry/working-with-the-apache-maven-registry)

```bash
read -rp 'GitHub-Benutzername für Maven: ' ORG_GRADLE_PROJECT_peelCoreUsername
read -rsp 'GitHub-Token für Maven: ' ORG_GRADLE_PROJECT_peelCorePassword
printf '\n'
export ORG_GRADLE_PROJECT_peelCoreUsername ORG_GRADLE_PROJECT_peelCorePassword

(cd handbook && npm ci && npm run build) &&
(cd frontend && npm ci && npm run build) &&
(cd peelserver && bash ./gradlew --no-daemon clean bootJar \
  "-PpeelVersion=$PEEL_CORE_VERSION" "-PpeelRepositoryUrl=$core_repository" \
  "-PreleaseVersion=$release")
unset ORG_GRADLE_PROJECT_peelCoreUsername ORG_GRADLE_PROJECT_peelCorePassword
```

Fahre erst fort, wenn alle drei Builds erfolgreich waren. Das Handbuch muss zuerst gebaut werden, damit es unter `/hilfe` in den Frontend-Build eingeht. Verwende pro Veröffentlichung eine neue Version. Das Beispiel nutzt die GitHub Container Registry (GHCR). Ersetze `<namespace>` durch den GitHub-Benutzer oder die Organisation, unter der du die Images ablegst. Bei `docker login` gibst du einen Classic PAT mit `write:packages` als Passwort ein. [GitHub Container Registry](https://docs.github.com/en/packages/working-with-a-github-packages-registry/working-with-the-container-registry)

```bash
registry='ghcr.io/<namespace>'
docker login ghcr.io -u '<GitHub-Benutzername>'

caddy_image="$registry/peel-web-caddy:$release"
backend_image="$registry/peel-web-backend:$release"

docker build -f deploy/Caddy.Dockerfile -t "$caddy_image" frontend/dist &&
docker build -f deploy/Backend.Dockerfile -t "$backend_image" peelserver/build/libs &&
docker push "$caddy_image" &&
docker push "$backend_image"
```

Notiere den Git-Commit, die Web- und Core-Version und die beiden `sha256:…`-Digests aus der Ausgabe von `docker push`. Verwende auf dem VPS Referenzen wie `ghcr.io/<namespace>/peel-web-backend@sha256:…`. So bleibt die Zuordnung selbst dann eindeutig, wenn sich später ein Image-Tag ändert. Der Worker verwendet dasselbe Image wie das Backend.

## 3. VPS vorbereiten und aktualisieren

Öffne eine SSH-Sitzung und wechsle in das bestehende Deployment-Verzeichnis. Das Beispiel geht davon aus, dass es ein Git-Checkout mit `.env.prod` ist. Falls du die Dateien bisher kopierst, übertrage die Compose- und `deploy/`-Dateien aus demselben geprüften Commit und behalte eine Kopie der bisherigen Dateien für den Rollback. Verwende den bisherigen Compose-Projektnamen. Bei einer Standardinstallation lautet er `peel-web`. Wenn du bereits `-p` setzt, ergänze denselben Wert in der Funktion unten, damit Compose die bestehenden Container und Volumes verwendet.

```bash
cd /pfad/zum/peel-web

peel_compose() {
  docker compose --env-file .env.prod -f compose.prod.yaml "$@"
}
```

Wenn Monitoring auf dem VPS aktiv ist, verwende stattdessen diese Funktionsdefinition.

```bash
peel_compose() {
  docker compose --env-file .env.prod -f compose.prod.yaml \
    -f compose.monitoring.yaml "$@"
}
```

1. Prüfe den aktuellen Stand. Der Git-Checkout sollte keine lokalen Änderungen an verwalteten Dateien enthalten. Prüfe, dass ein aktuelles, außerhalb des VPS gespeichertes Backup von MongoDB und SeaweedFS verfügbar ist. Notiere den bisherigen Commit und sichere `.env.prod` in einer nur für dich lesbaren Kopie. Die Kopie enthält Zugangsdaten und die bisherigen Images. Falls darin veränderliche Image-Tags stehen, halte zusätzlich die Digests der laufenden Version fest.

   ```bash
   peel_compose ps
   git status --short
   git rev-parse HEAD
   rollback_env="$HOME/peel-env-before-$(date +%Y%m%d-%H%M%S)"
   install -m 600 .env.prod "$rollback_env"
   printf 'Konfigurationskopie: %s\n' "$rollback_env"
   ```

   Wenn du die Digests der laufenden Version nachschlagen musst, geht das über die Container und ihre tatsächlich verwendeten Images.

   ```bash
   for service in caddy backend; do
     container_id=$(peel_compose ps -q "$service")
     image_id=$(docker inspect --format '{{.Image}}' "$container_id")
     printf '%s\n' "$service"
     docker image inspect --format '{{range .RepoDigests}}{{println .}}{{end}}' "$image_id"
   done
   ```

2. Hole den geprüften Commit und bearbeite `.env.prod`. Setze `PEEL_CADDY_IMAGE` und `PEEL_BACKEND_IMAGE` auf die beiden neuen Digest-Referenzen. Ergänze bei Bedarf neue Variablen aus `deploy/env.example`. Bash-Exporte derselben Variablen haben bei Compose Vorrang vor `.env.prod`. [Server-Konfiguration](../deploy/MONITORING_CONFIGURATION.md)

   ```bash
   git fetch origin
   git switch --detach '<geprüfter Git-Commit>'
   nano .env.prod
   peel_compose config --quiet
   ```

3. Lade die Images vor dem eigentlichen Neustart. Bei privaten GHCR-Images melde dich auf dem VPS als der Benutzer an, der auch Docker Compose ausführt. Gib beim Login einen leseberechtigten Classic PAT mit `read:packages` ein. Hat sich die Image-Referenz eines weiteren Dienstes geändert, ziehe dessen Image ebenfalls vor dem Neustart.

   ```bash
   # Nur nötig, wenn die Registry eine Anmeldung verlangt.
   docker login ghcr.io -u '<GitHub-Benutzername>'

   peel_compose pull caddy backend worker
   ```

4. Warte, bis laufende Druckaufträge abgeschlossen sind, und starte das Update in einem kurzen Wartungsfenster. Bestehende Sitzungen können durch den Backend-Neustart enden. Compose ersetzt die geänderten Dienste im bestehenden Stack. Bei einem Fehler von `pull`, `config` oder `up` prüfe zuerst die Ausgabe, bevor du mit dem nächsten Schritt fortfährst. Wenn sich nur eine eingebundene Konfigurationsdatei geändert hat und Compose den Dienst deshalb nicht ersetzt, erstelle den betroffenen Dienst mit `up -d --wait --force-recreate <dienst>` neu. [Docker Compose – `up`](https://docs.docker.com/reference/cli/docker/compose/up/)

   ```bash
   peel_compose up -d --wait --wait-timeout 180
   peel_compose ps
   ```

## 4. Neue Version prüfen

1. Öffne die öffentliche HTTPS-Seite und `/hilfe` im Browser. Prüfe zusätzlich, ob die API über Caddy antwortet. Ersetze den Beispielhost durch den Wert von `PEEL_HOST`.

   ```bash
   curl --fail --silent --show-error --output /dev/null \
     https://peel.example.org/api/auth/csrf
   ```

2. Melde dich über einen frisch angeforderten E-Mail-Link an. Öffne ein Testprojekt, führe ein Skript aus, erzeuge eine PDF-Vorschau und lade die Ergebnisse eines kleinen CSV-Druckauftrags herunter. Damit prüfst du Anmeldung, Worker und Dateispeicher über ihre normalen Benutzerwege.
3. Bei aktiviertem Monitoring öffne Grafana per SSH-Tunnel und kontrolliere, ob frische Metriken und die Testaufrufe ankommen. Bei erstmaliger Einrichtung oder geänderten SMTP-Einstellungen prüfe die Testmail über den Grafana-Kontaktpunkt. [Monitoring prüfen](../deploy/MONITORING_CONFIGURATION.md)
4. Halte den ausgerollten Commit, die beiden Digests und das Prüfergebnis fest. Für den ersten öffentlichen Start gilt zusätzlich die [Release-Checkliste](RELEASE_TASKS.md#checks-before-public-launch).

Bei Problemen helfen `peel_compose ps` und die letzten Logzeilen der beteiligten Dienste. Backend und Worker enthalten bei zusammenhängenden Aufrufen dieselbe Request-ID oder Job-ID.

```bash
peel_compose logs --tail=100 caddy backend worker mongodb objects
```

## 5. Zur vorherigen Version zurückkehren

Setze sowohl die Deployment-Dateien als auch beide Image-Referenzen auf den vorherigen Stand zurück. Prüfe zuerst, ob die alte Version zur aktuellen MongoDB-Schemarevision und zu den seit dem Update geschriebenen Daten passt. Bei Inkompatibilität brauchst du eine korrigierte Version oder eine geplante Wiederherstellung von MongoDB und Objektspeicher. Ein Restore kann Änderungen seit dem Backup verlieren. [Schemarevision beim Backend-Start](../peelserver/README.md#production)

Verwende beim Rollback die gleiche Compose-Auswahl wie vor dem Update. Falls du das Monitoring erst mit dem fehlerhaften Release aktiviert hast, stoppe `grafana` und `prometheus` mit der aktuellen Overlay-Konfiguration vor dem Zurückwechseln. Nutze anschließend die Compose-Funktion ohne Overlay. Wenn die gesicherte `.env.prod` veränderliche Image-Tags enthält, ersetze sie nach dem Wiederherstellen der Datei durch die zuvor notierten Digests, bevor du die Images ziehst.

```bash
git switch --detach '<vorheriger Git-Commit>'
install -m 600 "$HOME/peel-env-before-<Zeitstempel>" .env.prod
peel_compose config --quiet &&
peel_compose pull caddy backend worker &&
peel_compose up -d --wait --wait-timeout 180
peel_compose ps
```

Wenn die Registry gerade nicht erreichbar ist, kannst du bei lokal vorhandenen alten Images nach erfolgreicher Konfigurationsprüfung `peel_compose up -d --pull never --wait --wait-timeout 180` verwenden. Wenn sich eingebundene Konfigurationsdateien geändert haben, prüfe wie in Schritt 3, ob die betroffenen Dienste neu erstellt werden müssen. Führe danach die Prüfungen aus Schritt 4 erneut durch. Die benannten Datenvolumes bleiben beim normalen `up` erhalten. `down -v` würde diese Volumes löschen und gehört daher nicht zum Rollback.
