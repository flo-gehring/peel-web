# Dokumentvorlagen und PDF

Lege eine Dokumentvorlage an. Schreibe zunächst den festen Text und setze den Cursor an die Stelle für eine Berechnung. Öffne über das **Bananensymbol** die Bausteinauswahl. Wähle im Baustein ein gespeichertes Skript und dann **Gesamtes Skript** oder einen [benannten Block](../core/bloecke).

## Einen Wert im Text anzeigen

Füge einen **Trace-Wert** ein. Ein leeres Variablenfeld zeigt das Ergebnis des ausgewählten Blocks. Für den Endstand einer sichtbaren Variablen gib ihren Namen ein. Ein Map-Feld erreichst du hier mit `kunde.name`. Im Skript gilt die [Selektorschreibweise](../core/werte).

## Eine Berechnung erklären {#berechnung}

Füge eine **Berechnung** ein. Für einen Preis von 4 und eine Menge von 3 kannst du die Darstellung nach dem Lesebedarf wählen.

| Darstellung | Was im Beispiel sichtbar wird |
| --- | --- |
| Formel, eingesetzte Werte und Ergebnis | preis × menge, 4 × 3 und 12 |
| Formel und Ergebnis | preis × menge und 12 |
| Eingesetzte Werte und Ergebnis | 4 × 3 und 12 |
| Nur Ergebnis | 12 |

Die Zahl der Dezimalstellen von 0 bis 12 verändert nur die Anzeige. Eine nachfolgende Rechnung verwendet weiter den berechneten Wert.

## Wiederholung und Tabelle {#wiederholung}

Ein einzelner Wert oder eine einzelne Berechnung verlangt genau ein ausgeführtes Vorkommen. Für mehrere Treffer kannst du einen ganzen Abschnitt wiederholen oder eine Tabellenzeile je Vorkommen erzeugen.

1. Speichere das [Schleifenbeispiel aus dem Trace](../core/trace#blockende) als Skript.
2. Füge **Tabelle aus Wiederholung** ein. Wähle das Skript und den Block `schritt`.
3. Lege zwei Spalten „Wert“ und „Zwischensumme“ an. Wähle in den Zellen für die Trace-Werte **Aktuelle Wiederholung** und **Aktueller Block**. Verwende die Variablen `wert` und `summe`.
4. Prüfe die Vorschau. Die erste Zeile sollte 2 und 2 zeigen, die zweite 3 und 5.

Du bearbeitest nur die Musterzeile. Die Reihenfolge folgt der Ausführung. In einer Wiederholung bezieht sich eine relative Auswahl auf das jeweilige Vorkommen. Gibt es keinen Treffer, bleibt der wiederholte Inhalt leer. Prüfe dann die Vorschauhinweise und die Eingaben.

## Renderkonfiguration wählen

Ohne Auswahl gilt die Standarddarstellung. Für eine projektspezifische Darstellung lege eine Renderkonfiguration als JSON an. Der Editor erwartet die beiden Objekte `renderConfigurations` für Ausdrucksarten und `namedOverrides` für benannte Überschreibungen. Nutze eine im Projekt geprüfte Konfiguration und speichere sie. Öffne in der Vorlage die **Palette**, wähle die Datei und prüfe die Wirkung in der Vorschau.

## Vorschau neu erzeugen {#vorschau}

Speichere zuerst die verknüpften Skripte und Konfigurationen. Fülle die [Bindings](./skripte#eingaben) für alle verwendeten Skripte aus. Wähle **Vorschau rendern**. Die Vorlage darf dabei noch ein Entwurf sein.

**Bearbeiten** und **Vorschau** wechseln die Ansicht. Rendere nach Änderungen erneut. Jedes verknüpfte Skript läuft pro Dokument einmal, auch wenn mehrere Bausteine daraus lesen. Prüfe vor einem [Druckauftrag](./druck) die gespeicherten Dateien.
