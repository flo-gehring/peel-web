# PEEL für KI-Agenten

Lies zuerst das vorhandene Skript und seine erwarteten Eingaben. Verwende die Namen, Einheiten und Rückgabewerte aus dem Projekt. Analysiere deinen Entwurf und führe ihn mit konkreten Testdaten aus. Vergleiche das Ergebnis mit dem fachlich erwarteten Wert und nutze den Trace, um Abweichungen zu erklären.

## Spickzettel

- Deklariere Variablen mit `var name = ausdruck;`. Namen unterscheiden Groß- und Kleinschreibung und verwenden ASCII-Buchstaben, Ziffern und Unterstriche. Eine Ziffer darf nur nach dem ersten Zeichen stehen.
- Schließe Deklarationen, Zuweisungen, Ausdrucksanweisungen und `return` mit einem Semikolon ab. Bei einem eigenständigen Block endet die Anweisung mit `}`. Zeilenkommentare beginnen mit `//`.
- Schreibe Wahrheitswerte als `True` und `False`, Texte mit doppelten Anführungszeichen und Dezimalzahlen mit Punkt. Listen beginnen bei Index 0. Ein JSON-`null` in den Eingaben ergibt `None` zur Laufzeit.
- Weise mit `=` zu und vergleiche mit `==` oder `!=`. Größenvergleiche wie `<` und `>=` gehören derzeit nicht zur Syntax.
- Definiere Funktionen mit `fun name(parameter) { return ausdruck; }`. Prüfe für Laufzeitfunktionen die vom Projekt angebotenen Symbole und ihre Argumentzahl. Die Einbettung kann eigene Funktionen und Rundungsregeln bereitstellen.
- Benenne relevante Rechenschritte mit `name: { ... }`, wenn eine Dokumentvorlage den Block im Trace referenzieren soll. Blocknamen müssen im ganzen Skript eindeutig sein. Innerhalb des Blocks deklarierte Variablen bleiben lokal.

Details stehen unter [Syntax](./syntax), [Werte](./werte), [Operatoren](./operatoren), [Funktionen](./funktionen) und [benannte Blöcke](./bloecke).

## Beispiel mit erwarteten Eingaben

Deklariere `nettobetrag` und `steuersatz` als erwartete Eingaben. Beschreibe den Nettobetrag in Euro und den Steuersatz als Anteil, etwa `0.19` für 19 Prozent.

```text
var steuer = nettobetrag * steuersatz;
nettobetrag + steuer;
```

```json
{"nettobetrag": 100, "steuersatz": 0.19}
```

Der erwartete numerische Wert ist **119**. Prüfe zusätzlich den Satz `0` mit Ergebnis **100** und den Nettobetrag `0` mit Ergebnis **0**.

## Beispiel mit Funktion und Verzweigung

```text
fun endpreis(preis, rabattAktiv) {
    if (rabattAktiv) {
        return preis * 0.90;
    }
    return preis;
}
endpreis(100, True);
```

Der erwartete numerische Wert ist **90**. Ersetze `True` durch `False`, um den zweiten Zweig mit dem erwarteten Wert **100** zu testen.

## Analyse und Test in Peel Web

1. Übernimm die erwarteten Eingaben aus der Datei. `expectedBindings` enthält Namen und Beschreibungen. `bindings` enthält die konkreten Werte als JSON-Objekt. Jeder deklarierte Name braucht beim Ausführen einen Eintrag.
2. Rufe in einer authentifizierten Integration `POST /api/scripts/analyze` mit `projectId: { id }`, `script` und `expectedBindings` auf. Lies die Diagnosecodes und Quellbereiche. Die Bereiche verwenden UTF-16-Offsets ab 0 mit exklusivem Ende. Die Analyse führt das Skript nicht aus.
3. Rufe für den Test `PUT /api/scripts/run` mit demselben Projekt, Skript und Eingabevertrag sowie den konkreten `bindings` auf. Alternativ nutze im Editor die [Skriptausführung](../web/skripte). Vergleiche Ergebnis und [Trace](./trace) mit den Erwartungswerten.
4. Wenn der Auftrag das Speichern umfasst, verwende beim Aktualisieren die Version des gelesenen Dateistands als `expectedVersion`. Bei `409` lies den Konflikt und prüfe den aktuellen Stand, bevor du Änderungen erneut zusammenführst.
