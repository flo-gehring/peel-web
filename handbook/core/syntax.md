# Syntax

PEEL führt Anweisungen in der Reihenfolge des Programms aus. Ein Ausdruck beschreibt eine Berechnung. Ein Semikolon schließt eine Ausdrucksanweisung, Zuweisung, Variablendeklaration oder Rückgabe ab.

```text
// Drei Stück zu je vier Euro
var anzahl = 3;
var preis = 4;
anzahl * preis;
```

Der letzte Ausdruck liefert **12**. Leerzeichen und Zeilenumbrüche trennen die Bestandteile. Ein Kommentar mit `//` reicht bis zum Zeilenende.

## Namen

Ein Name beginnt mit einem Buchstaben von A bis Z, a bis z oder einem Unterstrich. Danach sind auch Ziffern erlaubt. `preis_2` ist gültig. `2preis` und `stück` sind es nicht. Groß- und Kleinschreibung unterscheiden `preis` und `Preis`.

Reserviert sind `var`, `fun`, `if`, `else`, `while`, `for`, `in`, `return`, `True` und `False`.

## Blöcke und Ausdrücke

Geschweifte Klammern fassen Anweisungen zusammen. Nach einem eigenständigen Block steht kein zusätzliches Semikolon. Wenn ein Block Teil eines Ausdrucks ist, schließt das Semikolon die umgebende Anweisung ab. Siehe [Kontrollfluss](./kontrollfluss).

Verwende runde Klammern zur Gruppierung und für [Funktionsaufrufe](./funktionen). Eckige Klammern kennzeichnen Listen und Zugriffe auf [Werte](./werte).
