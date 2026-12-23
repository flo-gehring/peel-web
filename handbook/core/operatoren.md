# Operatoren

Die Tabelle zeigt die Reihenfolge der binären Operatoren von stärker zu schwächer bindend. Runde Klammern machen die gewünschte Reihenfolge deutlich.

| Gruppe | Zeichen | Beispiel und Ergebnis |
| --- | --- | --- |
| Potenz | `**` | `2 ** 3` ergibt 8 |
| Produkt, Division, Rest | `*`, `/`, `%` | `7 % 3` ergibt 1 |
| Summe, Differenz | `+`, `-` | `2 + 3 * 4` ergibt 14 |
| Gleichheit, Ungleichheit | `==`, `!=` | `3 != 4` ergibt `True` |
| Und | `&&` | `True && False` ergibt `False` |
| Exklusives Oder | `^` | `True ^ True` ergibt `False` |
| Oder | `||` | `True || False` ergibt `True` |

Potenzen gruppieren nach rechts. `2 ** 3 ** 2` entspricht `2 ** (3 ** 2)`. Setze bei negativen Basen Klammern wie in `(-2) ** 2`. Das vorangestellte `!` kehrt einen Wahrheitswert um. `=` weist zu, `==` prüft Gleichheit.

Der [bedingte Ausdruck](./kontrollfluss) mit `? :` bindet schwächer als die Tabellenoperatoren. Vergleiche mit `<`, `>`, `<=` oder `>=` gehören derzeit nicht zur Syntax.

## Welche Werte lassen sich verbinden?

```text
var preise = [4, 7] + [9];
preise[2] + 1;
```

Das Ergebnis ist **10**. In der Standardlaufzeit verbindet `+` zwei Listen oder zwei Texte und addiert Zahlen. `"4" + "1"` ergibt den Text `"41"`. Verwende für Rechnungen Zahlen. Eine Liste und eine Map lassen sich nicht mit `+` verbinden.

Bei Divisionen kann die Einbettung Genauigkeit und Rundung vorgeben. Prüfe bei fachlich relevanten Nachkommastellen die berechneten Werte im [Trace](./trace), bevor du die PDF-Darstellung rundest.
