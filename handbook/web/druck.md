# Druckaufträge und CSV

Ein Druckauftrag erzeugt pro Datenzeile ein PDF mit derselben Vorlage. Für mehrere Zeilen in einem PDF verwende eine [Tabelle](./vorlagen#wiederholung).

## Auftrag anlegen

Öffne **Druckaufträge** im Projekt und wähle bei der passenden Vorlage **Neuer Druckauftrag**. Alternativ nutze das Druckersymbol im Dokumenteditor. Vergib einen Auftragsnamen. Wenn **Speichern und Auftrag anlegen** fehlschlägt, behebe zuerst das Speicherproblem.

::: warning Welcher Stand wird gedruckt?
Die Zuordnung zur Vorlage steht beim Anlegen fest. Erst beim Start übernimmt PEEL die gespeicherten Inhalte der Vorlage, der Skripte und der Renderkonfiguration. Prüfe diese gemeinsam mit deinem Team vor dem Start.
:::

## CSV vorbereiten {#csv}

Lade [positionen.csv](/positionen.csv) als Beispiel herunter. Die erste Zeile enthält die Namen, die folgenden Zeilen die Daten.

- Speichere als UTF-8 mit Komma als Trennzeichen. Verwende eindeutige Spaltennamen ohne leere Überschriften.
- Übernimm alle erwarteten Eingaben aller verknüpften Skripte exakt. `Preis` und `preis` sind unterschiedliche Namen. Weitere Spalten sind erlaubt.
- Verwende höchstens 100 Spalten und 500 Datenzeilen. Jede Zeile braucht so viele Felder wie die Kopfzeile. Eine leere Zelle ist zulässig und ergibt leeren Text.
- Setze Text mit Komma in doppelte Anführungszeichen, etwa `"Berlin, Mitte"`.

| Zellinhalt | Verarbeitung |
| --- | --- |
| `0042` | Ganzzahl 42, führende Nullen gehen verloren |
| `4.50` | Dezimalzahl mit Punkt |
| `true`, `FALSE` | Wahrheitswerte unabhängig von Großschreibung |
| `-4`, `"4,50"`, `A42` | Text. Prüfe diese Werte vor einer numerischen Berechnung. |

## Hochladen und starten

Wähle die Datei und lade sie hoch. Prüfe den Dateinamen und starte den Auftrag ausdrücklich. Aktualisiere den Status in der Übersicht oder der Detailansicht.

| Situation | Was du tun kannst |
| --- | --- |
| Erstellt (`CREATED`) | CSV hochladen oder ersetzen. Bei `missing_csv_columns` die gemeldeten Spalten ergänzen, erneut hochladen und starten. |
| Verarbeitung belegt | Warte, bis der laufende Auftrag fertig ist. Starte danach mit derselben CSV erneut. |
| In Bearbeitung | Status aktualisieren. Während des Laufs ist kein Austausch der CSV möglich. |
| Abgeschlossen | Eingabedatei und einzelne PDFs herunterladen. Vergleiche die Ergebnisanzahl mit deinen Datenzeilen. |
| Fehlgeschlagen (`FAILED`) | Prüfe Daten und Vorlage in der Vorschau. Lege für den nächsten Versuch einen neuen Auftrag an. |

Nach dem Löschen einer Vorlage findest du vorhandene Ergebnisse unter **Gelöschte Dokumentvorlagen**. Ein offener Auftrag ohne Vorlage kann nicht mehr starten. In einem archivierten Projekt bleiben Downloads verfügbar.
