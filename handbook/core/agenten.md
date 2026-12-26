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

## REST-API in Peel Web

Sende bei jedem Aufruf `Authorization: Bearer <Token>`. Das [persönliche API-Token](../web/integrationen) gilt für ein Projekt. Die folgenden Pfade sind relativ zur Basis-URL deiner Peel-Web-Instanz.

| Aufgabe | Endpunkt | Tokenrecht |
| --- | --- | --- |
| Projekt-ID ermitteln | `GET /api/projects/list` | Gültiges Token |
| Projektdateien auflisten und lesen | `GET /api/projects/{projectId}/files` und `GET /api/projects/{projectId}/files/{fileId}` | Lesen für den Dateityp |
| Projektdateien anlegen und aktualisieren | `POST /api/projects/{projectId}/files` und `PUT /api/projects/{projectId}/files/{fileId}` | Schreiben für den Dateityp |
| Skript statisch analysieren | `POST /api/scripts/analyze` | Skripte → Lesen |
| Skript ad hoc ausführen | `PUT /api/scripts/run` | Skripte → Ausführen |
| Benannte Blöcke eines gespeicherten Skripts lesen | `GET /api/projects/{projectId}/files/{fileId}/blocks` | Skripte → Lesen |
| PDF-Vorschau rendern | `POST /api/documents/preview` oder `POST /api/documents/preview-stored/{id}` für eine gespeicherte Vorlage | Dokumente → Vorschau rendern |
| Standard-Render-Konfiguration lesen | `GET /api/render-config/default` | Render-Konfigurationen → Lesen |
| Druckaufträge auflisten | `GET /api/projects/{projectId}/print-jobs` | Druckaufträge → Lesen |

Beim Aktualisieren einer Datei übergib die gelesene `version` als `expectedVersion`. Prüfe bei `409` den aktuellen Stand, bevor du Änderungen zusammenführst.

### Skript ad hoc testen

Sende den Quelltext als JSON-String an `PUT /api/scripts/run`. Der Aufruf braucht weder eine gespeicherte Skriptdatei noch Schreibrechte.

```json
{
  "projectId": { "id": "<Projekt-ID>" },
  "script": "1 + 2;",
  "expectedBindings": [],
  "bindings": {}
}
```

Der erwartete numerische Wert ist **3**. Vergleiche `result` und den [Trace](./trace) mit deiner Erwartung. Bei einem Skript mit Eingaben enthält `expectedBindings` deren Namen und Beschreibungen. Gib in `bindings` für jeden deklarierten Namen einen konkreten Testwert an.

Für die statische Prüfung sende `projectId`, `script` und `expectedBindings` an `POST /api/scripts/analyze`. Die Diagnosebereiche verwenden UTF-16-Offsets ab 0 mit exklusivem Ende.
