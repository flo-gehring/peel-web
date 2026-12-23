# Kontrollfluss

## Eine Alternative wählen

```text
var rabatt = True;
var preis = if (rabatt) { 8; } else { 10; };
preis;
```

Das Ergebnis ist **8**. Die erste zutreffende Bedingung bestimmt den ausgeführten Zweig. Weitere Fälle kannst du mit `else if` vor dem abschließenden `else` ergänzen. Verwende für eine Wertauswahl einen passenden Rückfallzweig.

Für zwei kurze Alternativen ergibt `rabatt ? 8 : 10` denselben Wert. Als eigenständige Anweisung kannst du mit `if` auch eine Zuweisung nur unter einer Bedingung ausführen.

## Über eine Liste laufen

```text
var summe = 0;
for (preis in [4, 7]) {
    summe = summe + preis;
}
summe;
```

Die Schleife verarbeitet erst 4, dann 7. Das Ergebnis ist **11**. Bei einer leeren Liste entfällt der Rumpf vollständig.

## Solange eine Bedingung gilt

```text
var i = 0;
while (i != 3) {
    i = i + 1;
}
i;
```

Das Ergebnis ist **3**. Die Bedingung wird vor jedem Durchlauf geprüft. Stelle sicher, dass sie irgendwann falsch wird. Die Laufzeit kann zu lange Berechnungen abbrechen. Für `break` und `continue` gibt es keine eigene Anweisung. Mit `return` beendest du eine [Funktion](./funktionen).
