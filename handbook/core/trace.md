# Berechnungs-Trace lesen

Das Ergebnis beantwortet „Was kam heraus?“. Der Trace, in PEEL Web **Ausführungsspur** genannt, hält den Rechenweg fest. Öffne nach dem [Test](../web/skripte) die Ausführungsspur. Suche nach dem Namen des relevanten Blocks und vergleiche seine Vorkommen in der Reihenfolge der Ausführung.

## Werte am Blockende {#blockende}

```text
var summe = 0;
for (wert in [2, 3]) schritt: {
    summe = summe + wert;
}
summe;
```

Das Ergebnis ist **5**. Der Block `schritt` steht einmal im Text und wird zweimal ausgeführt.

| Vorkommen | Schleifenwert beim Eintritt | Sichtbare Summe beim Verlassen |
| --- | --- | --- |
| 1 | 2 | 2 |
| 2 | 3 | 5 |

Unter `variablesAtExit` findest du die beim Verlassen sichtbaren Werte. Der zweite Durchlauf verändert den ersten aufgezeichneten Stand nicht. Das Ergebnis eines Blocks ist ein eigener Wert. Es kann sich von einer bestimmten Variablen unterscheiden.

## Fehlende und wiederholte Schritte

- Ein übersprungener Zweig und eine Schleife über eine leere Liste erzeugen keine Ausführung des Rumpfs. Das unterscheidet sie von einem ausgeführten leeren Block.
- Die letzte falsche Prüfung von `while` hat keinen ausgeführten Schleifenrumpf.
- Funktionsargumente beim Eintritt und lokale Werte beim Verlassen können sich unterscheiden. Bei `return` wird der sichtbare Stand vor dem Abbau des Gültigkeitsbereichs erfasst.
- Ist ein Name mehrfach sichtbar, gilt die [innerste Deklaration](./variablen). Variablen eines bereits verlassenen Unterblocks fehlen im äußeren Stand.

Willst du die beiden Zwischenstände nebeneinander prüfen, erstelle aus dem Beispiel eine [Tabelle mit zwei Spalten](../web/vorlagen#wiederholung).
