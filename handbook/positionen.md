# Erstes Dokument – Einfache Rechnung ausgeben

Du berechnest den Betrag für eine Bestellposition aus Stückzahl und Einzelpreis. Dabei legst du ein Skript an, testest es mit Beispieldaten und bindest das Ergebnis in eine Dokumentvorlage ein. Anschließend startest du mit einer CSV-Datei deinen ersten Seriendruck. Aus zwei Bestellpositionen entstehen zwei PDFs.

Du brauchst ein [aktives Projekt](./web/projekte), in dem du Dateien bearbeiten kannst.

## 1. Skript anlegen und testen

Lege über **+** bei den Skripten die Datei **Positionsbetrag** an. Trage in den Dateieinstellungen unter **Erwartete Eingaben** die beiden Namen `menge` und `preis` einzeln ein.

```text
position: {
    var betrag = menge * preis;
    betrag;
}
```

Öffne **Bindings** und ersetze in diesem Beispielprojekt den Inhalt durch diese Testdaten.

```json
{"menge": 3, "preis": 4}
```

Starte im Skripteditor mit **Strg+Enter**. Unter **Ergebnis** sollte der Wert **12** stehen. Kontrolliere unter **Anfrage** die Eingabedaten. Speichere das Skript mit **Strg+S**.

## 2. Das Ergebnis in der Dokumentvorlage anzeigen

1. Erstelle eine Dokumentvorlage „Position“ und schreibe „Positionsbetrag in Euro “.
2. Öffne über das Bananensymbol die Bausteine und füge einen **Trace-Wert** ein.
3. Wähle **Positionsbetrag**, den Block `position` und als Variable `betrag`.
4. Rendere die Vorschau. Prüfe, dass der Betrag **12** erscheint. Speichere die Vorlage.

Fehlt der Block in der Auswahl? Prüfe den gespeicherten Skriptstand und aktualisiere die Blockliste.

## 3. Einen Seriendruck starten

Öffne über das Druckersymbol **Druckauftrag anlegen**. Gib dem Auftrag einen Namen. Lade die [Beispieldatei positionen.csv](/positionen.csv) herunter und im Auftrag wieder hoch.

```csv
menge,preis
3,4
5,4
```

Starte den Auftrag und aktualisiere den Status. Öffne die beiden fertigen PDFs einzeln. Für die erste Datenzeile erwartest du **12**, für die zweite **20**. Die beiden Datensätze ergeben zwei Dateien. Für mehrere Zeilen innerhalb einer Datei brauchst du eine [Tabelle](./web/vorlagen#wiederholung).

Wenn der Start scheitert, prüfe zuerst die [Spaltennamen](./web/druck#csv).

Im [zweiten Beispiel](./jahreszins) zeigst du neben dem Ergebnis auch die Formel und die eingesetzten Werte im PDF.
