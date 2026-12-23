# Fehler beheben

| Beobachtung | Erster Prüfschritt |
| --- | --- |
| Der Test meldet `missing_bindings`. | [Erwartete Eingaben ergänzen](./web/skripte#eingaben) und Testwerte prüfen. |
| Das Skript funktioniert im Test, das PDF zeigt alte Werte. | [Abhängigkeiten speichern und Vorschau rendern](./web/vorlagen#vorschau). |
| Die Blockliste enthält einen Namen, doch es fehlt ein Treffer. | In der [Ausführungsspur](./core/trace#blockende) nachsehen, ob der Zweig ausgeführt wurde. |
| Ein Baustein findet mehrere Vorkommen. | [Wiederholung oder Tabelle](./web/vorlagen#wiederholung) einsetzen. |
| Eine Variable fehlt im Dokument. | [Sichtbarkeit am Blockende](./core/variablen) prüfen. |
| Der Auftrag meldet `missing_csv_columns` oder `invalid_csv`. | [Kopfzeile, Trennzeichen und Zeilenbreite](./web/druck#csv) kontrollieren. |
| Der Auftrag lässt sich nicht mehr starten. | [Status und Vorlage](./web/druck) und den Archivzustand prüfen. |
| Das Speichern kollidiert mit Änderungen einer anderen Person. | [Entwurf sichern](./web/dateien#konflikt), bevor du neu lädst. |
| Die Einladung funktioniert nicht. | [Adresse und neuesten Einladungslink](./web/projekte#rollen) prüfen. |
