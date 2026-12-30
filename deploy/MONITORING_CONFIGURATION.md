# VPS-Konfiguration für Peel und Monitoring

Die `.env.prod` im Stammverzeichnis des Deployments ist die zentrale Datei für Werte dieses VPS. Dort stehen auch die Alarm-E-Mail-Adresse und die Zugangsdaten. Die Compose-Dateien, Dashboard-Definitionen und Alarmregeln kommen aus dem versionierten Release-Archiv. Für eine andere Empfängeradresse ist keine eigene Grafana-YAML unter `/etc` nötig. Mit `deploy.sh` ist Monitoring standardmäßig aktiv.

## Dateien und Daten auf dem VPS

| Pfad | Herkunft | Inhalt |
| --- | --- | --- |
| `.env.prod` | Nur auf dem VPS, Vorlage `deploy/env.example` | Hostname, Datenbank-, Storage- und SMTP-Zugangsdaten, Alarmempfänger und initiales Grafana-Passwort. Zugriff auf den Deployment-Benutzer beschränken (`chmod 600 .env.prod`). |
| `releases/<Tag>/release.env` | Release-Archiv | Unveränderliche Image-Referenzen für Caddy, Backend und Worker. |
| `compose.prod.yaml` | Repository | Peel-Produktionsstack mit Caddy, Backend, Worker, MongoDB und SeaweedFS. |
| `compose.monitoring.yaml` | Repository | Optionale Ergänzung für Prometheus und Grafana. Aktiviert den Metrikexport im Backend. |
| `deploy/Caddyfile`, `deploy/mongo-init.js` | Repository | Konfiguration des öffentlichen Zugangs und Initialisierung von MongoDB. |
| `deploy/monitoring/prometheus.yaml` | Repository | Angaben zum Abruf der Backend-Metriken durch Prometheus. |
| `deploy/monitoring/grafana/provisioning/{datasources,dashboards,alerting}/` | Repository | Provisioning für Prometheus als Datenquelle, das Dashboard, die Alarmregeln und den E-Mail-Kontakt. |
| `deploy/monitoring/grafana/dashboards/peel.json` | Repository | Definition des Peel-Dashboards. |

Compose verwaltet die Daten in benannten Docker-Volumes. Dazu gehören die Anwendungsdaten, Prometheus-Messwerte und der Grafana-Zustand einschließlich des Betreiberkontos.

## Werte in `.env.prod`

| Variable | Verwendung |
| --- | --- |
| `PEEL_HOST` | Öffentlicher DNS-Hostname ohne `https://`. |
| `PEEL_GATE_USER`, `PEEL_GATE_PASSWORD_HASH` | Caddy-Benutzername und bcrypt-Hash für den Browserzugang. [Browserzugang einrichten](README.md#browser-access) |
| `PEEL_CADDY_IMAGE`, `PEEL_BACKEND_IMAGE` | Beim manuellen Deployment Referenzen für die ausgelieferten Images. `deploy.sh` übernimmt diese Werte aus `release.env`. Backend und Worker nutzen dasselbe Image. |
| `PEEL_MONGO_ADMIN_PASSWORD`, `PEEL_MONGO_APP_PASSWORD`, `PEEL_OBJECT_PASSWORD` | Drei getrennte, zufällige Hex-Passwörter für MongoDB und den Objektspeicher. |
| `PEEL_MAIL_FROM` | Vom Relay zugelassene Absenderadresse für Peel und Grafana. |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | SMTP-Relay und Zugangsdaten für Peel und Grafana. |
| `SPRING_MAIL_PORT` | SMTP-Port für STARTTLS. Standard ist `587`. Falls dieser Port gesperrt ist, unterstützt Brevo alternativ `2525`. |
| `PEEL_ALERT_EMAIL` | Empfängeradresse für Grafana-Alarme. Bei aktiviertem Monitoring erforderlich. |
| `PEEL_GRAFANA_ADMIN_PASSWORD` | Eigenes zufälliges Initialpasswort für das Grafana-Konto `admin`. Bei aktiviertem Monitoring erforderlich. Bei einem vorhandenen Grafana-Datenvolume wird das Passwort im bestehenden Grafana-Konto geändert. [Grafana-Konfiguration](https://grafana.com/docs/grafana/latest/setup-grafana/configure-grafana/#admin_password) |
| `PEEL_BIND_ADDRESS`, `PEEL_WORKER_CPUS`, `PEEL_WORKER_RAM` | Optional für Peel. Standardwerte sind `0.0.0.0`, `1.5` und `1g`. |

Bei einem manuellen Deployment aktiviert der Betreiber das Monitoring durch Auswahl der zweiten Compose-Datei. Die Ergänzung setzt `MANAGEMENT_SERVER_PORT=8081` im Backend und gibt den Prometheus-Endpunkt von Actuator für das interne Monitoring-Netz frei. Der Grafana-Port am VPS ist `127.0.0.1:3000`. Verwende die ignorierte `.env.prod` für die Werte und belasse gleichnamige Shell-Variablen ungesetzt, damit sie die Dateieinträge nicht überschreiben. [Docker-Compose-Variablen](https://docs.docker.com/compose/how-tos/environment-variables/variable-interpolation/)

## Start und Prüfung

Verwende bei einem per `deploy.sh` installierten Release die Funktion `peel_compose` aus dem [Release-Ablauf](../docs/RELEASE_ABLAUF.md#3-vps-vorbereiten-und-aktualisieren). Bei einem manuellen Deployment kannst du diese Funktion im Stammverzeichnis wie folgt definieren.

```sh
chmod 600 .env.prod
peel_compose() {
  sudo docker compose --env-file .env.prod -f compose.prod.yaml -f compose.monitoring.yaml "$@"
}
peel_compose config --quiet
peel_compose pull
peel_compose up -d --wait
peel_compose ps
```

Auf dem eigenen Rechner einen SSH-Tunnel öffnen und anschließend `http://127.0.0.1:3000` im Browser aufrufen. `<ssh-ziel>` durch denselben Zielnamen wie bei der Anmeldung am VPS ersetzen.

```sh
ssh -N -L 127.0.0.1:3000:127.0.0.1:3000 <ssh-ziel>
```

1. Als `admin` anmelden und im Grafana-Dashboard prüfen, dass das Backend erreichbar ist und Readiness-Daten vorliegen.
2. Im E-Mail-Kontaktpunkt eine Testbenachrichtigung auslösen und im Posteingang prüfen. Beim Staging-Test zusätzlich einen echten Alarm und die Entwarnung prüfen. Die Regeln heißen `Peel backend unavailable`, `Peel MongoDB unavailable` und `Peel repeated infrastructure errors`.
3. Einen Skriptlauf, eine PDF-Vorschau und einen Print Job ausführen. Nach dem nächsten Messintervall die Ergebnisse kontrollieren. Ein Batch mit mehreren PDFs soll als ein Job-Abschluss erscheinen. Die gerenderten Batch-Zeilen zählen nicht als interaktive Vorschauen. Für Details zu einer Request-, Incident- oder Job-ID die Logs von Backend und Worker ansehen.

```sh
peel_compose logs --since 30m backend worker
```

Grafana sendet über denselben externen SMTP-Relay wie Peel. Bei einem Ausfall dieses Relays kann eine Alarmmail über den gemeinsamen Versandweg ausbleiben. Bei einem vollständigen VPS-Ausfall kann das lokale Grafana ebenfalls keine Mail versenden.

## Dashboard und Alarme einordnen

| Ansicht | Was sie beantwortet |
| --- | --- |
| Backend und MongoDB | Kann Prometheus das Backend erreichen, und meldet der Readiness-Check eine erreichbare Datenbank? Worker, S3 und SMTP werden getrennt beobachtet. |
| Skriptläufe und PDF-Vorschauen | Wie viele interaktive Vorgänge laufen, wie lange dauern sie und mit welchem Ergebnis enden sie? |
| Druckaufträge | Werden Starts angenommen oder wegen belegter Kapazität abgewiesen? Ist der Ausführungsslot belegt, und welche Jobs waren erfolgreich, fehlgeschlagen oder beim Neustart unterbrochen? |
| Ursachen und Abhängigkeiten | Häufen sich Fehler beim Worker, Rendern, S3-Zugriff oder SMTP-Versand? Bei SMTP zeigt die Messung, ob der Relay die Nachricht angenommen hat. Den Posteingang separat prüfen. |

Prometheus erfasst die Metriken alle 30 Sekunden, mit bis zu 14 Tagen Aufbewahrung und einem Speicherlimit von 512 MB für persistierte Metrikblöcke. Grafana alarmiert nach fünf Minuten Backend- oder MongoDB-Ausfall sowie bei mindestens drei erfassten Infrastrukturfehlern derselben Ursache innerhalb von zehn Minuten. Wenig oder kein Verkehr begrenzt die Aussagekraft der Rate. Für den Status eines einzelnen Druckauftrags ist die Anwendung maßgeblich; die Logs liefern technische Details. Request- und Job-IDs gehören in die Logs, während Metriken nach Vorgang, Ergebnis und stabilen Fehlercodes gruppiert sind. [Alarmregeln](monitoring/grafana/provisioning/alerting/rules.yaml) · [Compose-Einstellungen](../compose.monitoring.yaml)

## Empfänger ändern

`PEEL_ALERT_EMAIL` in `.env.prod` ändern, die Konfiguration erneut validieren und Grafana mit der geänderten Umgebung neu erstellen. Anschließend den Testversand wiederholen. Bei einer Änderung der gemeinsamen SMTP-Daten die vollständige Compose-Kombination erneut mit `up -d --wait` anwenden, damit Backend und Grafana die neuen Werte erhalten.

```sh
peel_compose config --quiet
peel_compose up -d --no-deps --force-recreate grafana
```

## Backup-Überwachung

Das Monitoring enthält einen privaten Textfile-Exporter für den Backup-Dienst. Nach der Einrichtung werden fehlgeschlagene Sicherungen, Integritätsprüfungen und ein mehr als 26 Stunden alter Sicherungsstand gemeldet. Die Überwachung benötigt keinen zusätzlichen öffentlichen Port. Vor der ersten Sicherung sind keine Backup-Ergebnismetriken vorhanden. Einrichtung und Test: [Backup-Anleitung](BACKUP_CONFIGURATION.md).
