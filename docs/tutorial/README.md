# Wie kommen die 50 Euro zustande?

Konzept für ein geführtes Tutorial in PEEL Web. Zielgruppe sind Personen, die ihre erste Berechnung für andere nachvollziehbar dokumentieren wollen. Der folgende Ablauf beschreibt die geplante Führung. Die fachlichen Schritte lassen sich schon heute in der Anwendung durchführen.

## Empfehlung

Eine einklappbare Checkliste begleitet ein eigenes, normales Projekt vom Anlegen bis zur zweiten PDF-Vorschau. Der entscheidende Moment ist der Wechsel von 5 auf 3 Prozent. Die Vorlage bleibt gleich, im PDF ändern sich die eingesetzten Werte und der Zinsbetrag. Wer nur „50 Euro“ in die Vorlage geschrieben hat, erkennt jetzt den Unterschied.

| Ansatz | Vorteil | Grenze und Einsatz |
| --- | --- | --- |
| Checkliste mit Zustandsprüfung | Erlaubt eigene Reihenfolge, Tastatur und Pausen. Zeigt, was noch fehlt. | Braucht zuverlässige Zuordnung zu Dateien und Ausführungen. Grundlage des MVP. |
| Vorbereitetes Beispielprojekt | Sofort ein PDF sehen, dann rückwärts von der Formel zum Skript gehen. | Überspringt das Anlegen und Verknüpfen. Später als „Beispiel erkunden“ anbieten. Skript zuerst anlegen, dessen neue ID in die Vorlage einsetzen und bei Teilfehlern im selben Projekt fortsetzen. |
| Hinweise am Bedienelement | Helfen beim Finden der erwarteten Eingaben und des Bananen-Symbols. | Dockview-Panels können fehlen oder verschoben sein. Im MVP nur auf Wunsch „Wo finde ich das?“ mit Text und optionalem Fokus auf ein sichtbares Element. |

Die Karte zeigt Ziel, einen Arbeitsauftrag, den aktuellen Prüfgrund und „Hilfe“. Beispiel bei offenem Dokument mit geändertem Skript: „Dein Test nutzt den Entwurf. Die Vorschau liest die gespeicherte Datei. Speichere Jahreszins und erzeuge die Vorschau erneut.“ Keine blockierende Tour. Fortschritt auch als Text, Hinweise per Tastatur erreichbar, Fokus bleibt beim Bearbeiten im Editor. Texte über die vorhandene i18n-Struktur.

## Durchlauf zum Ausprobieren

**1. Projekt.** In der Projektübersicht „Tutorial starten“ wählen und über das vorhandene Formular ein Projekt anlegen. Namensvorschlag „Meine erste Zinsabrechnung“. Das Projekt ist ein normaler, gespeicherter Arbeitsbereich. Nur fiktive Daten verwenden.

**2. Skript.** Ein Skript „Jahreszins“ erstellen. In den Dateieinstellungen zwei erwartete Eingaben anlegen. `kapital` ist der Anlagebetrag in Euro, `zinssatz` der Jahreszins in Prozentpunkten. Für genau ein Jahr ohne Zinseszins genügt ein einzelner Ausdruck. Die Auswahl des ganzen Skripts bleibt damit übersichtlich.

```text
kapital * zinssatz / 100;
```

In den globalen Bindings folgende Testwerte eintragen. Erwartete Eingaben beschreiben die benötigten Namen, Bindings liefern konkrete Werte.

```json
{"kapital": 1000, "zinssatz": 5}
```

„Welchen Betrag erwartest du?“ Skript ausführen, Ergebnis 50 im Output suchen und im Trace die beiden Eingaben auffinden. Skript speichern. Speichern vor dem Test ist ebenfalls zulässig. Beispieltexte zum Kopieren anbieten. Globale Bindings werden auch von anderen Skripten genutzt, daher keine automatische Ersetzung.

**3. Vorlage.** Dokument „Zinsabrechnung“ anlegen. Überschrift „Ihre Zinsen für ein Jahr“ und Absatz „Alle Beträge in Euro. Der Zinssatz ist in Prozent angegeben.“ einfügen. Über das Bananen-Symbol eine Berechnung hinzufügen. Quelle Skript, Datei Jahreszins, Block leer für das gesamte Skript, Darstellung ausführlich. Dokument speichern. Die Berechnung wird über die Skript-ID verknüpft. Eine eigene Renderkonfiguration ist entbehrlich.

**4. Vorschau und Gegenprobe.** Vorschau erzeugen. Inhaltlich soll Folgendes zu erkennen sein, unabhängig von Schrift, Zeilenumbrüchen und Zahlenformat.

| Frage | Erste Vorschau | Zweite Vorschau |
| --- | --- | --- |
| Welche Regel gilt? | kapital × zinssatz / 100 | kapital × zinssatz / 100 |
| Welche Zahlen wurden eingesetzt? | 1000 × 5 / 100 | 1000 × 3 / 100 |
| Wie hoch sind die Zinsen in Euro? | 50 | 30 |

„Der Zinssatz sinkt auf 3 Prozent. Was wird im PDF anders?“ Nur `zinssatz` in den Bindings ändern, erneut ausführen und die Vorschau aktualisieren. Die Lernfrage „Was ist gleich geblieben?“ mit „Formel“, „eingesetzter Zinssatz“ oder „Ergebnis“ beantworten. Bei falscher Wahl die beiden Zahlenbeispiele gegenüberstellen und erneute Antwort zulassen. Abschluss nach beiden erfolgreichen Fällen und richtiger Antwort. Keine Pflicht zum Drucken.

**5. Freiwillig weiterarbeiten.** [Beispiel-CSV herunterladen](jahreszins.csv). Vom Dokument aus einen Druckauftrag „Drei Abrechnungen“ erstellen, CSV hochladen und ausdrücklich starten. Jede Zeile liefert eigene Bindings. Ergebnisse in Zeilenreihenfolge öffnen und 50, 30 und 80 Euro vergleichen. Bei fehlender Spalte die genaue Schreibweise prüfen, Datei im Status `CREATED` austauschen und wieder starten. Im MVP genügt diese Anleitung in der Hilfe. Eine spätere automatische Prüfung verlangt den zugeordneten Auftrag, `COMPLETED` und drei Ergebnisdateien.

## Was die Anwendung liefert und was fehlt

| Vorhandene Grundlage | Arbeit für das Tutorial |
| --- | --- |
| [Projektanlage](../../frontend/src/views/HomeView.vue), [Workspace](../../frontend/src/views/ProjectView.vue) und [Dateistore](../../frontend/src/stores/projectFiles.ts) | Einstieg und Fortsetzen auf der Startseite, kompakte Karte außerhalb der beweglichen Panels. Rückgabe der erfolgreichen Projektanlage übernehmen. Beim Anlegen die Datei-ID merken, bei mehreren Kandidaten explizit auswählen lassen. |
| [Eingabevertrag](../../peelserver/docs/LANGUAGE_SUPPORT.md), [Bindings](../../frontend/src/stores/runBindings.ts) und [Output](../../frontend/src/stores/runOutput.ts) | Der Parser akzeptiert Zahlen im JSON-Objekt. Der Output hält nur den letzten Lauf. Beim akzeptierten Erfolg Datei, Quelltext, Eingabevertrag und Werte dem Fall zuordnen. Das Ergebnis ist laut RunResponse eine Map. Vor der UI-Implementierung die tatsächliche numerische Repräsentation mit einem echten Run als Test festhalten. |
| [Dokumentmodell](../../peelserver/docs/STRUCTURED_DOCUMENTS.md) und [Dokumenteditor](../../frontend/src/components/DocumentPanel.vue) | Im gespeicherten Tiptap-Baum einen direkten Berechnungsbaustein prüfen. Die ältere Textvorlage unter zinstest verwendet eine andere Syntax. Auch die Spalten von testdata/test_zins.csv passen nicht zu diesem Beispiel. |
| [Vorschau](../../frontend/src/stores/documentPreview.ts) | Die Signatur enthält Dokument, Konfigurations-ID und Bindings. Für die Tutorialprüfung zusätzlich die bestätigte Skriptversion beim Start erfassen und beim Erfolg abgleichen. Nur aktuelle Antworten werten. |
| [Druckaufträge](../../peelserver/docs/PRINT_JOBS.md) und [Detailansicht](../../frontend/src/views/PrintJobDetailView.vue) | Bestehende Erstellung und Upload verwenden. Der Auftrag liest die gespeicherten Referenzen beim Start. Vor dem Wechsel offene Änderungen sichern. |

## Umsetzung und Wiederaufnahme

Ein kleiner Pinia-Store für die Zuordnung und eine reine Prüffunktion reichen für den MVP. Die Funktion liefert pro Ziel „erfüllt“, „offen“ oder einen konkreten Hinderungsgrund. Die Karte schlägt das erste offene Ziel vor. Beim Öffnen und nach Änderungen alle prüfbaren Ziele neu bewerten, auch bereits vorab angelegte Dokumente.

1. Projekt-ID aus erfolgreicher Anlage, aktives Projekt und Schreibzugriff prüfen. Bei Archivierung oder Zugriffsverlust pausieren, keine Ersatzdateien anlegen.
2. Beide erwarteten Namen vorhanden, Skript gespeichert und aktueller erfolgreicher Lauf mit 1000 und 5 ergibt numerisch 50. Ein vor dem Speichern gestarteter Lauf zählt bei identischem gespeichertem Inhalt. Keine Prüfung auf exakte Schreibweise der Formel.
3. Gespeichertes Dokument enthält auf oberster Ebene `peelCalculation` mit `scope: script`, passender `scriptId`, leerem Block und `mode: detailed`. Freitext, ein reiner Ergebnisbaustein und ein gleichnamiges fremdes Skript genügen nicht.
4. Pro Fall einen erfolgreichen Lauf und eine aktuelle PDF-Antwort für dieselben Werte und Dateien erfassen. Nur saubere gespeicherte Stände zählen. Beim Wechsel der Bindings bleibt der erste Fall als Vergleich erhalten. Bei neuen Dateiversionen beide Fälle erneut prüfen lassen. Änderungen während einer Anfrage, Fehler und überholte Antworten zählen nicht. Die lokale Versionsprüfung kann parallele Änderungen auf dem Server nicht sicher erkennen.

Eine PDF-Antwort belegt die Erzeugung. Ob die Formel fachlich stimmt und lesbar ist, beurteilt der Lernende im Vergleich. Zwei passende Zahlen allein beweisen keine korrekte Formel. Die Darstellung des Referenzbeispiels zusätzlich im Integrationstest prüfen.

**Pause** blendet die Karte aus. Navigation und Logout behalten den bestehenden Schutz für ungespeicherte Entwürfe. Nach jedem bestätigten Ziel nur Tutorialversion, Projekt- und Datei-IDs, bestätigte Versionen, erfüllte Beispielfälle und Abschluss lokal pro angemeldetem Konto speichern. Keine Quellen, Bindings, PDFs oder Entwürfe persistieren. Bei Logout die aktive Zuordnung aus dem Arbeitsspeicher entfernen.

**Fortsetzen** im selben Browser lädt die gespeicherten Dateien über den normalen Projektstart und prüft Versionen und Referenzen. Fehlende Testwerte erneut zum Kopieren anbieten. Keine alten PDF-URLs wiederherstellen. Bei gelöschten Dateien zur Neuanlage oder Auswahl führen. Bestehende offene Entwürfe nie ungefragt neu laden. Bei gesperrtem Browserspeicher auf die Sitzungsgrenze hinweisen. Gerätewechsel und gelöschter Browserspeicher sind im MVP nicht abgedeckt.

**Wiederholen** startet nach Hinweis auf den bisherigen Fortschritt einen neuen Durchlauf mit neuem Projekt. Das frühere Projekt bleibt erhalten. Den bisherigen lokalen Fortschritt erst nach erfolgreicher Neuanlage ersetzen. Ein aktiver Durchlauf je Konto und Browser genügt.

## Separate Benutzerdokumentation und Playground

Für die externe Anleitung den Abschnitt „Durchlauf zum Ausprobieren“ als eigenständig lesbares Kapitel übernehmen. Stabile Abschnittsanker für Eingaben, Berechnungsbaustein, Vorschau und CSV vereinbaren. „Hilfe“ öffnet den passenden Abschnitt in einem neuen Tab. Eine konkrete Doku-Adresse ist im untersuchten Projekt nicht festgelegt. Die Doku verlinkt auf die Projektübersicht mit einem vorgeschlagenen Parameter `?tutorial=jahreszins`. Nach Anmeldung den Einstieg anbieten. Ein Link allein erzeugt keine Daten. Beispiel und CSV gemeinsam versionieren und beim Veröffentlichen gegen dieselben Sollwerte testen.

Später kann ein öffentlicher Playground mit einer vorbereiteten Vorlage und den zwei Eingabefällen beginnen. Als erster Schritt genügen vorab mit PEEL erzeugte PDFs für beide auswählbaren Fälle, deutlich als Beispiele gekennzeichnet. Frei editierbare Skripte erfordern eine gesondert isolierte Ausführung mit Laufzeit-, Speicher- und Anfragelimits. Keine anonymen Zugriffe auf Projekt- oder Druck-APIs. „Selbst erstellen“ führt nach Anmeldung ins reguläre Tutorial. Der MVP benötigt weder Gastbetrieb noch neue Sprachkonstrukte oder einen neuen Fortschrittsendpunkt.

## Abnahme und Tests

| Ebene | Prüffall und Erwartung |
| --- | --- |
| Technischer Vorabtest | Ausdruck mit den zwei JSON-Beispielen über den echten Run-Endpunkt ausführen, Ergebnisstruktur und Trace prüfen. Mit Standardrenderer beide PDFs erzeugen und Formel, eingesetzte Zahlen und Ergebnisse prüfen. Erst danach Beispieltexte freigeben. |
| Vitest | Ziele in anderer Reihenfolge, umbenannte Dateien, falsche ID, fehlender Input, 50 als Konstante, falscher Modus, veraltete Antworten und Versionswechsel. Die Konstante scheitert an Fall zwei. |
| Komponenten | Pause, Reload nach jedem gespeicherten Ziel, Kontowechsel, fehlender Browserspeicher, gelöschte Datei, Konflikt beim Speichern, Tastaturbedienung und Wiederholung ohne Änderungen am alten Projekt. |
| Integration | CSV hochladen und starten. Drei getrennte PDFs mit 50, 30 und 80. Mit Spalte „Zinssatz“ statt „zinssatz“ bleibt der Auftrag korrigierbar. Fehlgeschlagenes Speichern verhindert die Anlage aus dem Editor. |
| Nutzertest als vorgeschlagenes Freigabeziel | Mindestens vier von fünf Erstnutzern schaffen beide Vorschauen in zehn Minuten ohne Hilfe der Moderation, setzen nach einer Pause fort und erklären an der zweiten PDF, warum sich das Ergebnis geändert hat. CSV separat beobachten. |
