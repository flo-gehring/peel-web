# Datentypen und Werte

Ein Wert hat einen Typ. Bei der Deklaration einer Variablen schreibst du keinen Typ dazu.

| Wert | Beispiel | Besonderheit |
| --- | --- | --- |
| Ganzzahl | `42` | Ohne Dezimalpunkt |
| Dezimalzahl | `4.50` | Ziffern auf beiden Seiten des Punkts |
| Text | `"Berlin"` | Doppelte Anführungszeichen |
| Wahrheitswert | `True`, `False` | Erster Buchstabe groß |
| Liste | `[2, 3]` | Geordnete Werte |
| Map | `{"preis": 4}` | Zuordnung von Schlüsseln zu Werten |
| Funktion | `fun (x) { return x * 2; }` | Aufrufbarer Wert |

In Texten stehen `\n`, `\r` und `\t` für Zeilenumbruch, Wagenrücklauf und Tabulator. Ein eingebettetes Anführungszeichen schreibst du als `\"`, einen Backslash als `\\`.

## Selektoren

```text
var artikel = {"preise": [4, 7]};
artikel["preise"][0];
```

Das Ergebnis ist **4**. Die erste Auswahl liest den Map-Eintrag, die zweite das erste Listenelement. Der erste Index ist 0. Für ein Feld im Dokument siehe [Trace-Wert](../web/vorlagen).

## Fehlender Wert

Die Laufzeit kann `None` liefern, etwa für ein übergebenes JSON-`null`. Dafür gibt es kein eigenes Literal im Quelltext. Unterscheide einen vorhandenen leeren Wert von einem unbekannten Namen. Für Zahlenoperationen solltest du eine Zahl liefern.
