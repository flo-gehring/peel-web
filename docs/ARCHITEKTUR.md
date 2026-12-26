# PEEL WEB – Architektur nach C4

Die Diagramme zeigen den aktuellen Aufbau von PEEL WEB. Die Systemkontextsicht (C1) zeigt, wer das System nutzt und von welchen externen Diensten es abhängt. Die Containersicht (C2) zeigt die Anwendungen und Datenspeicher mit ihren jeweiligen Aufgaben. [C4-Modell auf Wikipedia](https://de.wikipedia.org/wiki/C4_model) · [Offizielle C4-Dokumentation](https://c4model.com/diagrams)

## C1 – Systemkontext

```mermaid
flowchart LR
    Nutzer(["Nutzende<br/>Personen"])
    Betrieb(["Betreiber<br/>Person"])
    Peel["PEEL WEB<br/>Softwaresystem"]
    Mail["Externer SMTP-Dienst<br/>Softwaresystem"]

    Nutzer -->|Melden sich per E-Mail-Link an, bearbeiten Projekte und erzeugen PDFs| Peel
    Betrieb -->|Prüft den Zustand und untersucht Störungen| Peel
    Peel -->|Übergibt Anmeldelinks, Projekteinladungen und optionale Betriebsalarme| Mail

    classDef system fill:#145a8d,color:#fff,stroke:#124568
    classDef extern fill:#4b5563,color:#fff,stroke:#374151
    class Peel system
    class Mail extern
```

Die Betreiberrolle beschreibt den technischen Betrieb des VPS. Der Zugriff auf Grafana erfolgt bei aktiviertem Monitoring über SSH und ein eigenes Grafana-Konto.

## C2 – Container

```mermaid
flowchart LR
    Nutzer(["Nutzende<br/>Personen"])
    Betrieb(["Betreiber<br/>Person"])
    Mail["Externer SMTP-Dienst<br/>Softwaresystem"]

    subgraph Peel["PEEL WEB · Systemgrenze"]
        UI["Weboberfläche<br/>Vue 3, TypeScript · läuft im Browser"]
        Caddy["Webserver und Reverse Proxy<br/>Caddy · liefert Oberfläche und Handbuch aus"]
        API["Anwendungsserver<br/>Spring Boot, Java 25 · Anmeldung, Projekte, Druckaufträge"]
        Worker["Ausführungs-Worker<br/>Java 25, Peel Core · Skriptausführung, Analyse und PDF-Erzeugung"]
        DB[("Anwendungsdatenbank<br/>MongoDB · Konten, Projekte, Dateien und Auftragsstatus")]
        Objekte[("Objektspeicher<br/>SeaweedFS · CSV-Eingaben und PDF-Ausgaben der Druckaufträge")]

        subgraph Monitoring["Optionales Monitoring"]
            Prom["Metrikspeicher<br/>Prometheus · sammelt und speichert Messwerte"]
            Grafana["Betriebsoberfläche<br/>Grafana · zeigt Messwerte und wertet Alarmregeln aus"]
        end
    end

    Nutzer -->|Bedienen die Anwendung| UI
    UI -->|Lädt Oberfläche und ruft API auf · HTTPS| Caddy
    Caddy -->|Leitet /api weiter · HTTP| API
    API -->|Beauftragt Skriptausführung, Analyse und Rendering · Unix-Socket| Worker
    API -->|Liest und schreibt Anwendungsdaten · MongoDB-Protokoll| DB
    API -->|Liest und schreibt CSV und PDF · S3-API| Objekte
    API -->|Sendet Anmeldelinks und Projekteinladungen · SMTP mit STARTTLS| Mail
    Prom -->|Ruft interne Metriken ab · HTTP| API
    Grafana -->|Fragt Messwerte ab · HTTP| Prom
    Grafana -->|Sendet Betriebsalarme · SMTP mit STARTTLS| Mail
    Betrieb -->|Öffnet das Dashboard · HTTP über SSH-Tunnel| Grafana

    classDef container fill:#145a8d,color:#fff,stroke:#124568
    classDef extern fill:#4b5563,color:#fff,stroke:#374151
    class UI,Caddy,API,Worker,DB,Objekte,Prom,Grafana container
    class Mail extern
```

Kästen stehen für Anwendungen oder Dienste, Zylinder für Datenspeicher und abgerundete Knoten für Personen. Die Pfeile zeigen, wer die jeweilige Interaktion auslöst.

In Produktion laufen die serverseitigen Teile gemeinsam auf einem VPS. Caddy stellt den öffentlichen HTTPS-Zugang bereit. Der Worker verwendet dasselbe Image wie der Anwendungsserver und läuft als eigener Dienst ohne IP-Netzwerk. Peel Core ist als Java-Bibliothek eingebunden. Die Weboberfläche läuft im Browser und wird über das Caddy-Image ausgeliefert. Prometheus und Grafana kommen bei Bedarf über die Monitoring-Ergänzung hinzu. [Produktions-Compose](../compose.prod.yaml) · [Monitoring-Compose](../compose.monitoring.yaml)

Für Releases siehe die [Release-Anleitung](RELEASE_ABLAUF.md). Die [VPS-Konfigurationsübersicht](../deploy/MONITORING_CONFIGURATION.md) beschreibt den Zugriff auf das Monitoring.
