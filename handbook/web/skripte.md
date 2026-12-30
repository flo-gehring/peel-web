# Skripte testen

## Testdaten und Bindings {#eingaben}

Lege unter **Skripte** mit **+** ein Skript an. Öffne in der Werkzeugleiste unter dem Skript-Tab **Erwartete Eingaben**. Ergänze im Seitenbereich mit **+** für jeden benötigten Wert einen eindeutigen [PEEL-Namen](../core/syntax) und möglichst eine Beschreibung mit Einheit. Speichere die Eingaben zusammen mit dem Skript. Das Zahnrad dient nur zum Bearbeiten der Dateimetadaten.

Beispiel für einen Preis in Euro je Stück mit zwei Eingaben `preis` und `menge`:

```text
preis * menge;
```

Trage im Bereich **Bindings** ein JSON-Objekt ein. Die Testdaten gelten gemeinsam für die Skripte und die Dokumentvorschau.

```json
{"preis": 4, "menge": 3}
```

**Erwartete Eingaben ergänzen** setzt fehlende Namen des offenen Skripts auf 0 und erhält vorhandene Werte. Ersetze die Platzhalter vor dem Test durch realistische Zahlen. Jeder deklarierte Name ist erforderlich. Ein Schlüssel mit `null` zählt als vorhanden, liefert aber keine Zahl. Zusätzliche Schlüssel sind erlaubt.

## Prüfen und ausführen

- **Strg+Leertaste** zeigt Vorschläge für sichtbare Namen. Fahre mit der Maus über eine Eingabe, um ihre Beschreibung zu lesen.
- Die Analyse meldet zum Beispiel unbekannte Namen und doppelte Blocknamen. Sie führt keine Rechnung aus.
- Setze den Fokus ins Skript und drücke **Strg+Enter** oder wähle die Ausführung in der Werkzeugleiste. Der Test verwendet den aktuellen Entwurf einschließlich seiner erwarteten Eingaben.

| Ansicht der letzten Ausführung | Prüffrage |
| --- | --- |
| Anfrage | Welche Quelle und Daten wurden tatsächlich gesendet? |
| Ergebnis | Ergibt der Test den Wert 12? |
| Ausführungsspur | Welche Schritte haben zum Ergebnis geführt? Siehe [Trace lesen](../core/trace). |

Bei `missing_bindings` vergleiche die Namen einschließlich Großschreibung. Achte auf doppelte Anführungszeichen um JSON-Schlüssel. Zahlen brauchen keine Anführungszeichen. Speichere das Skript, bevor du es in einer [Vorschau](./vorlagen#vorschau) prüfst.
