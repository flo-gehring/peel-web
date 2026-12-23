# Zweites Dokument – Den Rechenweg im PDF zeigen

Wie entstehen 50 Euro Zinsen aus 1.000 Euro zu 5 Prozent? Du schreibst ein Skript für ein volles Jahr ohne Zinseszins und bindest es als Berechnung in eine Dokumentvorlage ein. Im PDF zeigst du die Formel, die eingesetzten Werte und das Ergebnis. Mit einer zweiten Vorschau prüfst du, wie sich ein anderer Zinssatz auswirkt. Anschließend kannst du mehrere Zinsabrechnungen per CSV erzeugen.

Du brauchst ein [aktives Projekt](./web/projekte). Wenn du PEEL gerade kennenlernst, kannst du mit dem [ersten Dokument](./positionen) beginnen.

## Eingaben und Skript {#eingaben}

Lege im Projekt ein Skript „Jahreszins“ an. Ergänze die [erwarteten Eingaben](./web/skripte#eingaben) `kapital` in Euro und `zinssatz` in Prozentpunkten. Schreibe ins Skript:

```text
kapital * zinssatz / 100;
```

Gib unter **Bindings** diese Werte ein.

```json
{"kapital": 1000, "zinssatz": 5}
```

Führe den Test aus und speichere das Skript, sobald das Ergebnis **50** ist.

## Berechnung einsetzen {#berechnung}

Lege eine Vorlage „Zinsabrechnung“ an. Schreibe als Überschrift „Ihre Zinsen für ein Jahr“. Füge über das Bananensymbol eine [Berechnung](./web/vorlagen#berechnung) ein. Wähle **Jahreszins**, **Gesamtes Skript** und **Formel, eingesetzte Werte und Ergebnis**.

## Die Vorschau prüfen {#vorschau}

Rendere die Vorschau. Ändere danach ausschließlich den Wert von `zinssatz` in den Bindings auf `3`. Rendere die [Vorschau](./web/vorlagen#vorschau) erneut.

| Was prüfst du? | Erster Lauf | Zweiter Lauf |
| --- | --- | --- |
| Eingesetzte Werte | 1000 × 5 ÷ 100 | 1000 × 3 ÷ 100 |
| Zinsen in Euro | 50 | 30 |

Bleibt der Betrag gleich, prüfe, ob du eine Zahl als festen Text eingetragen hast. Nur der Baustein übernimmt das neue Ergebnis.

## Optional mit CSV drucken {#csv}

Speichere die Vorlage. Verwende [jahreszins.csv](/jahreszins.csv) für einen [Druckauftrag](./web/druck). Bei den drei Wertepaaren 1000 und 5, 1000 und 3 sowie 2000 und 4 erhältst du **50**, **30** und **80** Euro.
