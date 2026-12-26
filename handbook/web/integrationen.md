# Agenten und Integration

KI-Agenten und andere Clients greifen über die REST-API auf ein Peel-Web-Projekt zu. Je nach Berechtigung können sie Skripte und Vorlagen bearbeiten, Berechnungen ausführen und PDF-Vorschauen erzeugen.

1. Öffne <a href="/integrations" target="_blank" rel="noopener">API &amp; Integrationen</a>, wähle ein Projekt und erstelle ein persönliches API-Token mit den benötigten Rechten.
2. Kopiere das einmalig angezeigte Token in die Geheimnisverwaltung des Clients. Hinterlege dort auch die Basis-URL deiner Peel-Web-Instanz.
3. Teste den Zugriff mit `GET /api/projects/list` und dem Header `Authorization: Bearer <Token>`. Unter **API & Integrationen** kannst du das Token widerrufen.

Für lokale Skripttests gibt es die [Peel CLI](https://github.com/flo-gehring/peel/releases/tag/v0.2.0-beta) mit `peel analyze` und `peel run`. Beispiele findest du unter [PEEL für KI-Agenten](../core/agenten).
