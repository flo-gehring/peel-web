# Health und Error Reporting für die erste Beta

## Empfehlung

Ein privates Grafana-Dashboard für den Betrieb. Peel liefert die Anwendungsmetriken, Prometheus sammelt sie intern und Grafana zeigt sie an. Fehlerdetails stehen in den Container-Logs und lassen sich über die Incident- oder Job-ID finden. Das Grafana-Dashboard erfüllt den privaten Dashboard-Teil der Release-Aufgabe. CPU, RAM und Disk-I/O können später in derselben Ansicht ergänzt werden.

**Festlegung für den Hobby-VPS.** Zwei zusätzliche Container im Compose-Setup, Prometheus und Grafana OSS. Grafana wertet die Alarmregeln selbst aus und versendet die Benachrichtigungen per SMTP. Für den Start reichen die vorhandenen Container-Logs und Docker-Healthchecks. Ein separater Alertmanager, ein Log-Stack, Host-Exporter, ein Blackbox Exporter und ein Dashboard in Peel gehören nicht zum ersten Ausbau. [Grafana-E-Mail-Integration](https://grafana.com/docs/grafana/latest/alerting/configure-notifications/manage-contact-points/integrations/configure-email/)

**E-Mail-Konfiguration.** Der Betreiber hinterlegt seine Empfängeradresse unter `PEEL_ALERT_EMAIL` in der bestehenden `.env.prod` auf dem VPS. Die versionierte Grafana-Provisioning-Datei liest diese Variable aus der Container-Umgebung. Grafana verwendet die SMTP-Daten aus derselben `.env.prod`. So funktioniert die Zustellung bei einem Peel-Ausfall, solange Grafana und der Relay erreichbar sind. Einen Ausfall dieses Relays kann Grafana über denselben Relay nicht melden. Bei Bedarf lässt sich später ein separater Versandweg konfigurieren. [VPS-Konfigurationsübersicht](../deploy/MONITORING_CONFIGURATION.md) · [Provisioning per Datei](https://grafana.com/docs/grafana/latest/alerting/set-up/provision-alerting-resources/file-provisioning/)

| Option | Konsequenz für die Beta |
| --- | --- |
| Privates Grafana | Zeitverläufe und eine Betriebsansicht, die auch bei einem Ausfall des Peel-Backends oder der Peel-Anmeldung erreichbar bleibt, solange der Monitoring-Stack läuft. Prometheus und Grafana brauchen eigenen Betrieb auf dem VPS. |
| Dashboard in Peel | Zugang über die bestehende Peel-Anmeldung. Erfordert eine globale Berechtigung und eigene Dashboard-Ansichten. Ein Ausfall des Backends kann auch die Diagnoseansicht blockieren. |
| Beide | Erst sinnvoll, wenn eine konkrete Peel-spezifische Aufgabe dazukommt, etwa die gezielte Suche nach einem Job im Support. Beide Oberflächen sollten auf denselben Anwendungsmetriken aufbauen. |

## Was im Betrieb sichtbar sein soll

- **Readiness.** Den bestehenden privaten `/health/ready`-Check für Backend und MongoDB beibehalten. Worker und Objektspeicher separat beobachten. SMTP-Fehler aus tatsächlichen Versandversuchen erfassen und den Versand mit einem echten Login-Link auf dem Zielsystem prüfen. Ein vorübergehender Worker- oder SMTP-Ausfall soll den MongoDB-Readiness-Check nicht rot machen.
- **Anwendungsmetriken.** Für Skriptläufe, PDF-Vorschauen und Print Jobs jeweils Anzahl, Dauer und Ergebnis erfassen. Asynchrone Print Jobs bei ihrem terminalen Zustand zählen, einschließlich beim Neustart als fehlgeschlagen markierter Jobs. Abgewiesene Startversuche getrennt zählen. Im Dashboard pro Vorgang Volumen, Fehlerquote und Dauer im gewählten Zeitraum anzeigen.
- **Fehlerursachen.** Begrenzte Fehlercodes für Kapazitätsgrenze, Worker-Ausfall oder Timeout, Storage-Ausfall, SMTP-Fehler und fehlgeschlagenes Rendering erfassen. Eingabefehler separat zählen. Ein HTTP-Status allein kann diese Ursachen nicht unterscheiden.
- **Fehlerlogs.** Zeit, Vorgang, Komponente, sicheren Fehlercode sowie Incident-, Request- oder Job-ID protokollieren. IDs bleiben in Logs und fließen nicht in Metriklabels ein. Skripte, Bindings, CSV-Inhalte, Dokumente, E-Mail-Adressen, Login-Links und Zugangsdaten gehören nicht ins Betriebsreporting.

Prometheus greift über das interne Compose-Netz auf den Metrik-Endpunkt zu. Für die Beta kann der Betreiber Grafana über einen SSH-Tunnel und ein eigenes Grafana-Konto öffnen. Wer Berichte nur liest, bekommt dort Leserechte. Peel-Projektrollen sind für diesen Zugang irrelevant.

## Wer wäre in Peel Site-Admin?

Peel kennt derzeit globale angemeldete Benutzer (`ROLE_USER`) und projektbezogene Rollen (`OWNER`, `ADMIN`, `MEMBER`). Ein globaler Site-Admin ist bisher nicht modelliert.

Falls später ein Dashboard in Peel benötigt wird, genügt für eine kleine Betreibergruppe eine serverseitige Allowlist stabiler Peel-User-IDs, etwa `PEEL_SITE_ADMIN_USER_IDS`. Die Liste ist standardmäßig leer. Ein Betreiber meldet sich normal an, ermittelt die User-ID seines Kontos über `/api/whoami` und trägt sie in der Deployment-Konfiguration ein. Vergabe und Entzug erfolgen über die Konfiguration. Die Prüfung verwendet bei jedem Admin-API-Aufruf die User-ID aus der authentifizierten Sitzung und die aktive Konfiguration. Nach dem Entfernen der ID und dem Laden der neuen Konfiguration verliert auch eine bestehende Sitzung den Zugriff.

Spring Security schützt `/api/admin/**` vor der allgemeinen `/api/**`-Regel. `/api/whoami` kann dem Frontend zusätzlich `siteAdmin` für die Navigation liefern. Die Entscheidung über einen API-Aufruf trifft der Server. Öffentliche Registrierung und Projekt-Einladungen vergeben keine Site-Admin-Rechte. Eine neue MongoDB-Collection ist dafür nicht erforderlich.

## Abnahme auf Staging

1. Je einen Skriptlauf, eine PDF-Vorschau und einen Print Job ausführen. Anzahl, Dauer und Ergebnis im Dashboard prüfen.
2. Einen weiteren Start bei belegter Kapazität, einen gestoppten Worker, einen Storage-Ausfall und einen Renderfehler auslösen. Die vier Fälle müssen anhand des Fehlercodes unterscheidbar sein. Request- oder Job-ID mit dem passenden Logeintrag abgleichen.
3. Einen echten SMTP-Versand und einen kontrollierten Versandfehler prüfen. Von außen prüfen, dass Readiness, Metriken und Grafana über den öffentlichen Caddy-Zugang unerreichbar sind.
4. Falls ein Peel-Dashboard gebaut wird, den direkten API-Aufruf ohne Sitzung, als normaler Benutzer, als Projekt-Admin und als Site-Admin testen. Nach dem Rechteentzug dieselbe Sitzung erneut prüfen.

## Annahmen für die Umsetzung

- Die erste Beta läuft mit einem Backend, einem isolierten Worker, MongoDB und SeaweedFS auf einem VPS. Der SMTP-Relay ist extern. Es gibt keinen vorhandenen Monitoring-Stack. Grafana und Prometheus laufen auf demselben VPS.
- Ein Betreiber erhält E-Mails und öffnet Grafana bei Bedarf per SSH-Tunnel mit einem eigenen Konto. Für die Beta ist das private Grafana-Dashboard die Betriebsansicht aus der Release-Aufgabe. Es ist keine Support-Ansicht in Peel nötig.
- Metriken dienen der Betriebsdiagnose. Geschäftsstatistiken mit lückenloser Historie, Abrechnung und Auswertungen pro Kunde liegen außerhalb dieses Vorhabens. Ein Vorgang zwischen zwei Scrapes kann bei einem Prozessabsturz in Prometheus fehlen. MongoDB bleibt die Quelle für den Status einzelner Print Jobs.
- In der Beta ist wenig Verkehr zu erwarten. Das Dashboard zeigt neben Prozentwerten immer absolute Zahlen. Bei fehlenden Daten zeigt es an, ob das Ziel nicht erreichbar ist oder im Zeitraum keine Vorgänge beobachtet wurden.

## Priorisierte Metriken und Betriebsfragen

Die folgenden Namen bezeichnen vorgeschlagene Metriken in der Anwendung. Zeitmessungen werden als Histogramm exportiert, soweit sie für Latenzverteilungen gebraucht werden. Labels stammen aus festen Listen.

| Priorität | Messung | Welche Frage beantwortet sie? |
| --- | --- | --- |
| P0 | Erreichbarkeit von Prometheus-Scrapes und Ergebnis des MongoDB-Checks. Der private HTTP-Readiness-Check bleibt für Docker und die manuelle Diagnose verfügbar. | Antwortet der Backend-Prozess, und ist er laut MongoDB-Check bereit? |
| P0 | `peel.operation.duration` nach `operation` (`script_run`, `pdf_preview`) und `outcome`. Zeitpunkt vom Eintritt in den autorisierten Anwendungsaufruf bis zum Ergebnis. Anzahl aus der Zeitmessung, p50 und p95 mit Stichprobengröße. | Können Nutzer Skripte und Vorschauen ausführen? Steigt die Latenz oder scheitern die Aufrufe? |
| P0 | `peel.print.start` nach `outcome`, `peel.print.finished` nach `outcome`, `peel.print.duration` für beobachtete Ausführungen und `peel.print.active` aus dem Executor. | Kommen Jobs durch? Verliert der Nutzer einen Job durch einen Neustart? Wie häufig ist der einzige Print-Slot belegt und werden weitere Starts abgewiesen? |
| P0 | `peel.operation.failure` nach Vorgang und sicherem Ursachencode, etwa `worker_busy`, `worker_unavailable`, `worker_timeout`, `render_failed`, `storage_read_failed`, `storage_write_failed` oder `internal_error`. Worker-Transportfehler für Analyse und Block-Erkennung am gemeinsamen Transportpfad zusätzlich sichtbar machen. | Hilft Warten, ist eine Abhängigkeit ausgefallen oder hat die Verarbeitung selbst einen Fehler? |
| P0 | `peel.dependency.requests` für tatsächliche SMTP- und Storage-Operationen mit `operation` und `outcome`. SMTP-Anmeldung und Einladung jeweils erkennbar. | Kann Peel Login-Mails an den Relay übergeben und CSV/PDF-Objekte lesen oder schreiben? SMTP-Annahme und tatsächlicher Posteingang werden getrennt geprüft. |
| P1 | Anzahl veröffentlichter PDFs je erfolgreichem Batch als Verteilung, optional später CPU, RAM, freie Platte, I/O und Neustarts. | Ist ein langer Batch durch seine Größe erklärbar? Treten Störungen gleichzeitig mit Ressourcenengpässen auf? |

**Auswertung.** Technische Fehler, Kapazitätsablehnungen und ungültige Eingaben bekommen getrennte Zähler bzw. Ergebnisse. Die technische Fehlerquote bezieht sich auf erfolgreiche und technisch fehlgeschlagene Vorgänge. Kapazitätsablehnungen erscheinen mit ihrer eigenen Quote und Anzahl. Ein Print Job zählt einmal je gespeichertem terminalem Übergang. Wiederhergestellte Jobs erscheinen als `interrupted`, ohne eine geschätzte Ausführungsdauer. Ein 503 ohne Ursachencode reicht für die Diagnose nicht aus.

## Umsetzung in Reihenfolge

1. **Metrikexport und Tests aufsetzen.** Spring Boot Actuator und die Prometheus-Registry für Micrometer im Backend ergänzen. Im Produktionsprofil genau den benötigten Export freigeben. Prometheus liest ihn über ein dediziertes internes Compose-Netz am Management-Port. Der Port erhält keine Host-Freigabe. Die Worker-Topologie bleibt ohne IP-Netz. Caddy blockiert weiterhin die Management-Pfade am öffentlichen Zugang. In Tests zuerst Zähler, Zeitmessungen und Ausgabeformat mit einer Test-Registry bzw. über den Export prüfen.
2. **Fehler am Entstehungsort klassifizieren.** In `WorkerClient` zwischen fehlendem Slot, abgelaufener Frist und Transportfehler unterscheiden. Sichere Fehlercodes aus dem Worker-Protokoll bis zum Backend erhalten. `StorageService` unterscheidet Fehler des Objekttransfers von Fehlern im Code, der den CSV-Stream verarbeitet. Die beiden SMTP-Aufrufstellen für Login-Link und Einladung erfassen Versandfehler. Bestehende HTTP-Status und Nutzermeldungen bleiben für diese Instrumentierung bestehen. Fehlercodes basieren auf dem Fehlerpfad oder einem typisierten Ergebnis.
3. **Skriptläufe und Vorschauen messen.** Den öffentlichen Skriptlauf und die beiden öffentlichen Vorschaupfade instrumentieren. Die Vorschau-Messung umfasst die Erstellung der Antwortdaten im Backend. Der Print Runner ruft dieselbe Renderlogik je CSV-Zeile auf. Ein solcher Aufruf fließt in die Print-Job-Dauer ein und erzeugt keinen weiteren interaktiven Vorschau-Datenpunkt. Technische Fehler erhalten einen Ereignislog mit Request- oder Incident-ID und sicherem Ursachencode.
4. **Print-Lebenszyklus instrumentieren.** `PrintJobService` erfasst angenommene und abgewiesene Startversuche. Der Executor hat derzeit einen Slot und keine Queue. `PrintJobRunner` erfasst die Dauer vom Ausführungsbeginn bis zum erfolgreich gespeicherten Endstatus, inklusive Rendering und Storage. Ein Fehler beim Speichern des Endstatus erhält ein eigenes Signal. `PrintJobConfiguration` zählt beim Start die tatsächlich auf `FAILED` gesetzten Jobs als `interrupted` und protokolliert die Anzahl. Korrelation über die Job-ID, mit je einem Start- und Abschlussereignis pro angenommenem Job im Normalbetrieb.
5. **Betriebslogs vereinheitlichen.** Pro relevantem Ereignis einen strukturierten Eintrag mit Zeit, Komponente, Operation, Ergebnis und gegebenenfalls Ursache, Dauer, Request-/Incident-ID oder Job-ID. Vorhandene Incident-IDs weiterverwenden. Bei erwarteter Kapazitätsablehnung einzelne Logs niedrig priorisieren und das Dashboard auf die Häufigkeit stützen. Sichere Felder explizit auswählen und anhand synthetischer Testwerte nachweisen, dass Inhalte, Zugangsdaten und identifizierende Eingaben nicht in Logs oder Metriklabels geraten.
6. **Prometheus und Grafana provisionieren.** Versionierte Compose-Ergänzung und Konfiguration einchecken. Prometheus liest den Backend-Endpunkt alle 30 Sekunden und hält Metriken 14 Tage, bis zum zusätzlich konfigurierten Block-Speicherlimit. Den Zusatzbedarf auf dem VPS messen. Den MongoDB-Status aus den bestehenden Compose-Readiness-Checks erfassen und veraltete Messwerte gesondert erkennen. Persistente Volumes für Metriken und Grafana nutzen. Grafana an Loopback binden und per SSH-Tunnel öffnen. Ein Dashboard aus dem Repo provisionieren. Oben stehen Erreichbarkeit und MongoDB, darunter Nutzervolumen und Latenz, Print-Slot und Job-Ergebnisse sowie Ursachen und Abhängigkeiten. Worker-, SMTP- und Storage-Fehler aus realen Vorgängen anzeigen. Ohne solche Vorgänge bleibt ihr Zustand unbeobachtet. Den bestehenden Worker-Healthcheck, Logbefehle und die Suche nach Job-/Incident-ID in der Betreiberübersicht dokumentieren. [Prometheus-Speicher](https://prometheus.io/docs/prometheus/latest/storage/)
7. **Abnahme und Alarmierung.** Die Staging-Fälle oben durchspielen und zusätzlich einen Backend-Neustart während eines Print Jobs, einen fehlgeschlagenen Endstatus-Write und eine Phase ohne Verkehr prüfen. Testen, dass ein Batch mit mehreren PDFs genau einen Job-Abschluss und keine interaktiven Vorschauen erzeugt. Den öffentlichen Zugang zu Management-Endpunkten prüfen. Als Startwerte einen E-Mail-Alarm nach fünf Minuten fehlendem Backend-Scrape oder fehlgeschlagenem MongoDB-Check sowie einen Alarm ab drei Infrastrukturfehlern derselben Ursache innerhalb von zehn Minuten vorsehen. Einzelne fehlerhafte Eingaben, Renderfehler und belegte Slots bleiben im Dashboard und in den Logs. SMTP-Ausfälle erscheinen im Dashboard, auch wenn der gemeinsame Relay die Alarmmail nicht zustellen kann. Die lokale Empfängerdatei einbinden und einen echten Testalarm samt Entwarnung prüfen. Den Release-Punkt nach der Abnahme abhaken.

## Offene Entscheidungen

| Frage | Vorschlag für die Beta |
| --- | --- |
| Soll der vollständige VPS-Ausfall schon zur Beta einen Alarm auslösen? | Für den kleinsten lokalen Aufbau zurückstellen. Wenn eine Mail auch bei VPS-Ausfall erforderlich ist, einen externen HTTPS-Check mit eigener E-Mail-Zustellung ergänzen. |
| Müssen E-Mail-Alarme auch bei Ausfall des vorhandenen SMTP-Relays ankommen? | Den vorhandenen Relay als Startannahme dokumentieren. Für Alarmierung bei dessen Ausfall braucht Grafana einen unabhängigen Versandweg. |
