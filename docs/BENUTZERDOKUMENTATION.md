# Benutzerdokumentation für PEEL

Konzept und Redaktionsplan · 22. Dezember 2026 · Vorproduktion

**Empfehlung** — Ein gemeinsames, durchsuchbares Hilfeportal mit zwei eigenständig gepflegten Bereichen. PEEL Web beantwortet „Wie erledige ich diese Aufgabe?“, PEEL Core „Wie verhält sich die Sprache?“. Der erste veröffentlichbare Ausschnitt führt von zwei Eingabewerten bis zu zwei PDFs. Damit prüft das Team früh, ob Beispiele, Querverweise und Fehlersuche zusammen funktionieren.

[Bestand](#bestand) · [Konzepte](#konzepte) · [Gliederung](#gliederung) · [Beispiele](#beispiele) · [Integration](#integration) · [Umsetzung](#umsetzung)

## Bestand

Untersucht wurden der lokale Web-Arbeitsbaum auf Basis von `1e164c9` und das benachbarte Core-Repository `peel` auf Basis von `5718063`. Grundlage sind Quellcode, Testfälle und vorhandene Texte. Die Beispiele wurden zusätzlich mit dem lokalen Artefakt `peel-0.1.0-beta.1.jar` ausgeführt. Das belegt keine bestimmte produktive Version. Die Webabläufe wurden anhand des Codes geprüft, ohne Browser- oder Drucklauf.

### Welche Texte lassen sich weiterverwenden?

| Fundstelle | Redaktionelle Verwendung |
| --- | --- |
| [Projektverwaltung](../peelserver/docs/PROJECT_MANAGEMENT.md), [Berechtigungen](../peelserver/docs/AUTHORIZATION.md), [Dateiverwaltung](../peelserver/docs/FILE_MANAGEMENT.md) | Rollenmatrix, Folgen von Aktionen und Konfliktfälle übernehmen. Datenmodell und API-Details bleiben in der technischen Dokumentation. |
| [Sprachunterstützung](../peelserver/docs/LANGUAGE_SUPPORT.md), [strukturierte Dokumente](../peelserver/docs/STRUCTURED_DOCUMENTS.md), [Druckaufträge](../peelserver/docs/PRINT_JOBS.md) | Gute Grundlage für Eingaben, Auswahl von Blöcken und Auftragsablauf. Anleitungen nach Nutzerziel aufteilen. Grenzen und CSV-Konvertierung im Code ergänzend prüfen. |
| [Frontend-README](../frontend/README.md), [Übersetzungshinweise](../frontend/src/i18n/README.md), [deutsche Oberfläche](../frontend/src/i18n/de.json) | Das README beschreibt die Entwicklung. Beschriftungen aus dem Sprachkatalog verwenden. Deutsch und Englisch bei der Seitenstruktur vorsehen. |
| [Offene Punkte](OPEN_POINTS.md), [Tabellenplan](REPEAT_TABLE_PLAN.md), [Variablenplan](VARIABLE_CAPTURE_PLAN.md), [Release-Aufgaben](RELEASE_TASKS.md) | Historie und Abnahmekriterien. Tabellen und Variablenstände sind bereits umgesetzt. Jeden Plan gegen Code und Tests abgleichen. |
| Core-Repository mit `README.md`, `docs/language-tooling.md` und `docs/architecture/operator-resolution.md` | Überblick, Analyse und technische Hintergründe. Die Roadmap ist keine verlässliche Funktionsliste. Für die Referenz `src/main/antlr/Peel.g4`, Standardlaufzeit und Tests unter `src/test/java/de/flogehring/peel/` zusammen auswerten. |

Es fehlt ein zusammenhängendes Benutzerhandbuch. Im [Router](../frontend/src/router/index.ts) gibt es keine Hilferoute. Bestehende Tooltips, Diagnosemeldungen und die Vervollständigung liefern bereits Hilfe am Arbeitsort.

### PEEL Web heute

| Bereich | Implementiert | Grenze oder häufiges Missverständnis |
| --- | --- | --- |
| Projekte | Anmeldung per E-Mail-Link, Projekte anlegen und bearbeiten, Einladungen annehmen oder ablehnen, Rollen ändern, Eigentum mit Zustimmung übertragen, archivieren, wiederherstellen und löschen | Im aktiven Projekt können alle drei Rollen Inhalte bearbeiten. Admins und Eigentümer dürfen einladen. Mitglieder entfernen, Adminrechte vergeben und den Projektlebenszyklus verwalten darf der Eigentümer. Archivierte Projekte erlauben weiterhin Lesezugriff und Downloads. |
| Zusammenarbeit | Projektdateien für Skripte, Renderkonfigurationen und Vorlagen, lokale Entwürfe, Versionsprüfung beim Speichern, explizites Neuladen und Löschschutz bei Verweisen | Keine gemeinsame Live-Bearbeitung oder automatische Zusammenführung. Bei Konflikten zuerst eigene Änderungen sichern. Neuladen verwirft den Entwurf nach Bestätigung. |
| Skripte | Syntaxfarben, Diagnosen, Hover, Strg+Leertaste, erwartete Eingaben mit Beschreibung, gemeinsame JSON-Bindings, Test des Entwurfs mit Strg+Enter, letzte Anfrage, Ergebnis und Ausführungsspur | Analyse führt nichts aus. Alle deklarierten Eingaben sind Pflicht. Keine Typdeklarationen, optionalen Felder oder Standardwerte. „Erwartete Eingaben ergänzen“ setzt fehlende Testwerte auf 0. |
| Vorlagen und PDF | Text, Wert, Berechnung, Wiederholung, Tabelle mit Spalten, Skript- und Blockauswahl, aktuelle Wiederholung, optionale JSON-Renderkonfiguration, PDF-Vorschau | Vorschau verwendet den Vorlagenentwurf mit gespeicherten Skripten und Testdaten. Ein referenziertes Skript läuft je Dokument einmal. Einzelwerte und einzelne Berechnungen brauchen genau ein Vorkommen. Für mehrere Vorkommen Wiederholung oder Tabelle wählen. |
| Darstellung | Ausführlich, kompakt, eingesetzte Werte mit Ergebnis oder nur Ergebnis. Dezimalstellen für die Darstellung, Standarddarstellung ohne eigene Konfiguration | Rundung für die Ausgabe ändert die Rechnung nicht. Ein in der Blockliste sichtbarer Block kann im konkreten Lauf fehlen. |
| Druckaufträge | Projektweise nach Vorlage gruppiert, Anlegen in Übersicht oder Editor, CSV hochladen, gesondert starten, Status aktualisieren, Eingabedatei und einzelne PDFs herunterladen | Der Editor speichert nötige Vorlagenänderungen vor dem Anlegen. Erst beim Start werden Vorlage und Abhängigkeiten aufgelöst. Kein eingefrorener Inhalt beim Anlegen. Gelöschte Vorlagen verhindern neue Starts, vorhandene Ergebnisse bleiben erreichbar. |
| CSV | UTF-8, Komma, eindeutige benannte Spalten, höchstens 100 Spalten und 500 Datenzeilen, gleiche Feldanzahl je Zeile. Pflichtspalten aller beteiligten Skripte exakt einschließlich Großschreibung. Zusätzliche Spalten und leere Zellen sind zulässig. | Keine Spaltenzuordnung. Eine leere Zelle ersetzt keine fehlende Spalte und garantiert keinen passenden Datentyp. Ziffernfolgen werden als Ganzzahlen gelesen, Ziffern mit Dezimalpunkt als Zahl, true/false unabhängig von Großschreibung als Wahrheitswert. Negative Zahlen bleiben derzeit Text, führende Nullen können verloren gehen. |

**Wichtige Korrekturen für die Redaktion**

- [Bindings-Store](../frontend/src/stores/runBindings.ts) und [BindingsMapper](../peelserver/src/main/java/de/flogehring/peelserver/impl/run/BindingsMapper.java) erlauben entgegen dem älteren Hinweis in AGENTS.md Zahlen und weitere JSON-Werte innerhalb des obersten Objekts. Ein vorhandener Schlüssel mit `null` zählt als geliefert. Das garantiert keine erfolgreiche Rechnung.
- [CSV-Prüfung](../peelserver/src/main/java/de/flogehring/peelserver/impl/printjobs/CsvInput.java) und [Verarbeitung](../peelserver/src/main/java/de/flogehring/peelserver/impl/printjobs/PrintJobRunner.java) getrennt beschreiben. Fehlende Spalten lassen den Auftrag in `CREATED`. Nur dort lässt sich die Datei austauschen. Bei belegtem Worker später erneut starten. Nach `FAILED` einen neuen Auftrag anlegen. Der Worker setzt bei Erfolg `COMPLETED`. Keine sichtbare Zwischenphase `PRINTING` versprechen, obwohl der Status definiert ist.

### PEEL Core heute

| Gegenstand | Belegtes Verhalten | Grundlage im Core-Repository |
| --- | --- | --- |
| Syntax und Werte | Anweisungen mit Semikolon, Blöcke, `//`, Bezeichner, Ganz- und Dezimalzahlen, Text, `True` und `False`, Listen, Maps und Zugriff über `[]`. `None` ist ein Laufzeitwert ohne eigenes Literal. | `Peel.g4`, `ListLiteralTest`, `MapLiteralTest` |
| Operatoren | `+ - * / % **`, `== !=`, `! && ^ ||` und `? :`. Typkombination und Laufzeit bestimmen die Operation. Keine Vergleichssyntax mit `<`, `>`, `<=` oder `>=`. | `ArithmeticTest`, `ArithmeticConfigurationTest`, `OperatorResolverTest`, `StandardRuntimeModule` |
| Variablen und Ablauf | `var`, Zuweisung, lexikalische Sichtbarkeit, `if` als Anweisung und Ausdruck, `else if`, `else`, `while`, `for (x in liste)`, `return`. Keine Grammatikregeln für `break` und `continue`. | `ScopingTest`, `IfExpressionTest`, `WhileLoopTest`, `ForEachLoopTest` |
| Funktionen | Benannte und anonyme Funktionen mit `fun`, Parameter, Rückgabe und Closures. Die von Web verwendete Standardlaufzeit stellt u. a. `count` für Teilzeichenketten bereit. Zusätzliche Funktionen hängen von der Einbettung ab. | `FunctionTest`, `RuntimeBuilderTest`, [Web-Worker](../peelserver/src/main/java/de/flogehring/peelserver/impl/run/PeelScriptWorker.java) |
| Blöcke und Trace | Ein Name vor einem geschweiften Block ändert dessen Gültigkeitsbereich nicht. Die Analyse prüft skriptweite Eindeutigkeit auch in inaktiven Zweigen. Parsen allein genügt dafür nicht. Der Trace enthält tatsächlich ausgeführte Vorkommen, Aufrufe, Ergebnisse und sichtbare Variablen beim Blockende (`variablesAtExit`). | `NamedBlockTest`, `BlockCatalogTest`, `VariableCaptureTest`, `FunctionCallTraceMetadataTest`, `TraceProgramE2ETest` |

## Konzepte

Alle folgenden Varianten sind Vorschläge. Hilfeportal, Versionenauswahl und kontextbezogene Handbuchlinks sind noch nicht umgesetzt.

| Variante | Aufbau und Navigation | Auslieferung, Versionen und Integration | Abwägung |
| --- | --- | --- | --- |
| A · Handbuch in Vue | Aufgabenbaum im Arbeitsbereich, Core als eigener Reiter, lokale Suche | Markdown beim Frontend-Build einlesen, passende Core-Texte als feste Abhängigkeit. Hilfeseiten und Seitenpanel mit jeder Web-Version ausliefern. | Kurze Wege im Editor. Eigenständige Nutzung von Core und Korrekturen ohne App-Release sind aufwendiger. |
| B · Gemeinsames statisches Portal | Zwei Einstiege, gemeinsame Suche mit Bereichsfilter, eigene Kapitelbäume, direkte Links zwischen Aufgaben und Referenz | Markdown in beiden Repositories. Ein statischer Build kombiniert passende Stände unter derselben Domain. Web öffnet gezielte Seiten in einem neuen Tab. | Eigenständig lesbar, wenig Eingriff in die App, eindeutige Quellen. Benötigt einen abgestimmten Build und Linktests über beide Bereiche. |
| C · Zwei unabhängige Handbücher | Web-Hilfe nach Arbeitsabläufen, Core-Website als Sprachlexikon, getrennte Suche | Getrennte Builds und Releasefolgen. Web verlinkt über eine Zuordnungstabelle zur passenden Core-Version. | Sinnvoll bei mehreren unabhängigen Core-Produkten. Mehr Pflege für Navigation, Suche, Übersetzung und Versionswechsel. |

**B passt zum aktuellen Stand.** Die Anwendung hat eigene Releases und bindet Core separat ein. Gleichzeitig wechseln Nutzer bei der Fehlersuche häufig zwischen Eingabe, Trace und Dokument. Ein Portal hält diesen Weg kurz. Mit zwei Quellverzeichnissen bleibt die Core-Referenz separat nutzbar. Bei einem späteren zweiten Produkt kann sie unabhängig veröffentlicht werden.

## Gliederung

Die Startseite bietet eine Suche und vier Aufgaben als direkte Einstiege. Wer einen Auftrag ausführt, braucht dafür keinen Sprachkurs.

| Zielgruppe | Einstieg | Nächster sinnvoller Schritt |
| --- | --- | --- |
| Projektverantwortliche | „Team einladen und Rechte festlegen“ | Rollen prüfen, Übergabe oder Archivierung vorbereiten |
| Fachanwender und Skriptautoren | „Eine Berechnung testen“ | Ergebnis nachvollziehen, bei Bedarf Core-Beispiele öffnen |
| Vorlagenautoren | „Einen Wert ins PDF einsetzen“ | Bei mehreren Treffern zur Tabelle wechseln |
| Personen im Druckbetrieb | „Eine CSV verarbeiten“ | Fehlende Spalten beheben, PDFs prüfen und herunterladen |

### PEEL Web · Aufgabenhandbuch

1. **Zugang und Projekte** — Anmelden, Einladung annehmen, Projekt erstellen oder öffnen, Projekt wechseln.
2. **Zusammenarbeit** — Rollen und Rechte, Personen einladen und entfernen, Einladungen widerrufen, Eigentum übertragen, archivieren, wiederherstellen und endgültig löschen. Folgen für Dateien und Aufträge vor der Aktion erklären.
3. **Arbeitsbereich und Dateien** — Dateitypen, Tabs, Metadaten, Speichern, Entwürfe, Versionskonflikt, Neuladen und blockierte Löschung.
4. **Skripte testen** — Eingaben deklarieren, Bindings bearbeiten, Vorschläge und Warnungen nutzen, Entwurf ausführen, Anfrage, Ergebnis und Ausführungsspur vergleichen.
5. **Dokumentvorlagen und PDFs** — Skript auswählen, Wert oder Berechnung einfügen, Blockergebnis oder Variable auswählen, Map-Pfad, Wiederholung, Tabelle, Darstellung, Renderkonfiguration, Vorschau und Warnungen.
6. **Druckaufträge und CSV** — Vorlage vorbereiten, Auftrag anlegen, CSV-Format und Konvertierung nachschlagen, hochladen, starten, Status prüfen und Ergebnisse herunterladen.
7. **Fehler beheben** — Einstieg über Symptom und Meldung. Zum jeweiligen Lösungsabschnitt der Aufgabe springen. Beispiele sind „Vorschau zeigt alte Werte“, „Mehrere Blockvorkommen“ und „Spalte fehlt“.

### PEEL Core · Sprachreferenz

1. **Syntax** — Programm, Ausdrücke, Anweisungen, Namen, Schlüsselwörter, Kommentare und Klammern.
2. **Werte und Datentypen** — Literale, Zahlen, Text und Escape-Sequenzen, Wahrheitswerte, Listen, Maps, Selektoren und fehlende Werte.
3. **Operatoren** — Rangfolge und Assoziativität aus der Grammatik, zulässige Operandentypen aus Laufzeittests, Rechenregeln und Rundung.
4. **Variablen** — Deklarieren, zuweisen, äußere Werte lesen, gleichnamige Variablen in inneren Blöcken und externe Eingaben.
5. **Kontrollfluss** — Verzweigungen, bedingte Ausdrücke, Schleifen und Rückgabe.
6. **Funktionen** — Deklaration, Aufruf, Parameter, anonyme Funktionen, Closures und Funktionen der Standardlaufzeit.
7. **Benannte Blöcke** — Schreibweise, Eindeutigkeit, Sichtbarkeit, möglicher Block und tatsächliches Vorkommen.
8. **Berechnungs-Trace** — Ergebnis und Rechenweg, Zweige, Schleifendurchläufe, Aufrufe, Eintrittswerte, Variablen beim Verlassen und vorzeitige Rückgabe.

### Eine verbindliche Stelle je Thema

| Frage | Verbindliche Seite | Querverweis |
| --- | --- | --- |
| Was ist eine externe Eingabe im Programm? | Core → Variablen | Web → Eingaben deklarieren und JSON testen |
| Warum hat ein Block mehrere Endstände? | Core → Berechnungs-Trace | Web → Wiederholung oder Tabelle wählen |
| Wie erreiche ich ein Map-Feld? | Core → Selektoren für `kunde["name"]` | Web → Wert für den Vorlagenpfad `kunde.name` |
| Warum unterscheiden sich Test und PDF? | Web → Vorschau mit gespeicherten Abhängigkeiten | Core → Rechenregeln nur bei Fragen zur Berechnung |
| Wie wird eine CSV-Zelle interpretiert? | Web → CSV-Format | Core → Werte und Datentypen |

Eine Web-Seite enthält Ziel, Voraussetzungen, Schritte mit exakten UI-Begriffen, sichtbares Ergebnis und Abhilfe. Eine Core-Seite enthält Syntax, Bedeutung, minimales Beispiel, erwartetes Ergebnis und Grenzfall. Beispieldateien einmal beim zuständigen Kapitel ablegen und beim Build einbetten. Die Fehlersuche verlinkt auf die Abhilfe. Interne Architektur, Endpunkte und Bereitstellungsdetails bleiben außerhalb der Nutzernavigation.

## Beispiele

### Web-Musterseite · Aus zwei Positionen zwei PDFs erzeugen

Du brauchst ein aktives Projekt mit Bearbeitungsrechten. Verwende für den Test fiktive Daten.

1. Lege ein Skript „Positionsbetrag“ an. Trage unter „Erwartete Eingaben“ die Namen `menge` und `preis` ein.
2. Füge das Skript ein.

   ```peel
   position: {
       var betrag = menge * preis;
       betrag;
   }
   ```

3. Öffne „Bindings“ und gib `{"menge": 3, "preis": 4}` ein. Starte den Test mit Strg+Enter. Prüfe unter „Ergebnis“ den Wert **12**. Unter „Anfrage“ kannst du die tatsächlich gesendeten Daten kontrollieren.
4. Speichere das Skript. Lege eine Dokumentvorlage an und schreibe „Positionsbetrag “. Füge dahinter einen Wert ein. Wähle das Skript „Positionsbetrag“, den Block `position` und die Variable `betrag`. Rendere die Vorschau. Der Betrag sollte **12** sein.
5. Lege aus der Vorlage einen Druckauftrag an. Speichere spätestens vor dem Start auch alle benötigten Skripte und Renderkonfigurationen. Lade diese UTF-8-Datei hoch.

   ```csv
   menge,preis
   3,4
   5,4
   ```

6. Starte den Auftrag und aktualisiere den Status. Lade nach Abschluss beide PDFs herunter. Prüfe die Beträge **12** und **20**.

**Falls „preis“ fehlt** — Steht in der Kopfzeile `Preis`, ändere es in `preis`. Lade die korrigierte Datei in denselben noch nicht gestarteten Auftrag und starte erneut. Eine Änderung der JSON-Bindings korrigiert die CSV nicht.

### Core-Musterseite · Warum hat ein Block zwei Endstände?

```peel
var summe = 0;
for (wert in [2, 3]) schritt: {
    summe = summe + wert;
}
summe;
```

Das Programm liefert **5**. Der Block `schritt` steht einmal im Quelltext und läuft zweimal. Die Ausführungsspur hält für jedes Vorkommen fest, welche Werte beim Verlassen sichtbar waren.

| Vorkommen | Wert von `wert` | `summe` beim Verlassen |
| --- | ---: | ---: |
| 1 | 2 | 2 |
| 2 | 3 | 5 |

Die zweite Zuweisung überschreibt den ersten aufgezeichneten Stand nicht. Mit einer leeren Liste bliebe die Summe 0 und es gäbe kein Vorkommen von `schritt`. Wer beide Zwischenstände ausgeben möchte, folgt dem Link zu **PEEL Web → Tabelle aus Blockvorkommen**.

## Integration

### Navigation und kontextsensitive Hilfe

Vorgeschlagen sind ein sichtbarer Hilfeeintrag in der Projektnavigation, Brotkrumen im Portal, bereichsbezogene Inhaltsverzeichnisse und eine Suche über beide Bereiche. Treffer zeigen Bereich, Titel und Kurztext. Suchbegriffe wie „Trace“ und „Ausführungsspur“ oder „Bindings“ und „Testdaten“ führen zum selben Ziel. Code und Fehlerschlüssel müssen auffindbar bleiben.

| Ort in Web | Linktext | Stabile Themen-ID |
| --- | --- | --- |
| Projekteinstellungen | Wer darf einladen? | `web.projects.roles` |
| Speicherkonflikt | Wie sichere ich meinen Entwurf? | `web.files.conflict` |
| Bindings oder `missing_bindings` | Welche Testdaten fehlen? | `web.scripts.inputs` |
| Ausgabe → Ausführungsspur | Wie lese ich den Rechenweg? | `core.trace.read` |
| Blockauswahl | Wie benenne ich einen Block? | `core.blocks.names` |
| Vorschau mit mehreren Treffern | Wie zeige ich alle Vorkommen? | `web.templates.repeat` |
| CSV-Upload oder `missing_csv_columns` | Welche Spalten braucht die Datei? | `web.jobs.csv` |

Die Anwendung löst eine Themen-ID mit Version und UI-Sprache zu einer URL auf. Explizite Anker bleiben auch bei geänderten Überschriften stabil. Links sind per Tastatur erreichbar und kündigen den neuen Tab an. Der Editor bleibt geöffnet. Keine Projekt-IDs, Einladungslinks, Skripte, Bindings oder CSV-Inhalte an die Hilfe übertragen. Fehlt eine Übersetzung, dieselbe Seite mit sichtbarem Sprachhinweis öffnen. Fehlt das Ziel ganz, die passende Bereichsübersicht anzeigen.

**Anschluss an die separat geplante Einführung** — Jeder Einführungsschritt kann dieselbe Themen-ID für „Mehr erfahren“ verwenden. Das Handbuch bleibt ohne Einführung vollständig nutzbar. Es beschreibt dauerhafte Aufgaben und Fachbegriffe. Reihenfolge, Fortschritt und Interaktionen der Einführung bleiben in deren eigenem Konzept.

Im [Konzept zum Jahreszins](tutorial/README.md) sind vier Anker vorgesehen. Die Hilfekarten für Eingaben und CSV können `web.scripts.inputs` und `web.jobs.csv` verwenden. Für den Berechnungsbaustein und die Vorschau kommen `web.templates.calculation` und `web.templates.preview` hinzu. Den Abschnitt „Durchlauf zum Ausprobieren“ aus einer gemeinsamen Quelle mit der [Jahreszins-CSV](tutorial/jahreszins.csv) veröffentlichen. Der dort vorgeschlagene Rücklink `?tutorial=jahreszins` bleibt bis zur Umsetzung inaktiv. Das Positionsbeispiel oben dient unabhängig davon zur Prüfung des Seriendrucks.

### Bereitstellung und Versionen

1. Markdown für Web in `peel-web/docs/user/web/de/`, für Core in `peel/docs/user/core/de/` führen. Englische Seiten erhalten dieselben IDs unter `en/`. Deutsch als erste vollständige Fassung ist ein Vorschlag. Nur freigegebene Benutzertexte ins Portal übernehmen.
2. Als kleinen technischen Versuch VitePress mit npm in einem eigenen Dokumentationsverzeichnis aufsetzen. Empfangene Core-Texte für den Build mit den Web-Seiten zusammenführen. Lokalen Suchindex je Sprache erzeugen. HTML, Bilder und Index unter `/hilfe/` ausliefern. Diesen Pfad vor dem Vue-Router behandeln und direkte Seitenaufrufe testen. Die Zugriffsregel der Installation vor Veröffentlichung festlegen.
3. Lokal wie im [Gradle-Verbund](../peelserver/settings.gradle.kts) das Nachbarrepository verwenden. Für Releases die Core-Dokumentation als Artefakt derselben Version wie `PEEL_CORE_VERSION` aus den [Release-Checks](../.github/workflows/release-checks.yml) beziehen. Bis zur ersten Paketierung den exakt zugeordneten Core-Commit verwenden. Bei fehlender Zuordnung die Veröffentlichung stoppen.
4. Pro Web-Release ein Manifest mit Web-Version, Core-Version, Quellrevisionen, Sprache und Themenzielen erzeugen. Beispielpfad `/hilfe/<web-release>/de/core/trace/#blockende`. Im Portal beide Versionen anzeigen. Die App öffnet den zugehörigen Stand. Ein Versionswechsel behält nach Möglichkeit das Thema bei. Den Entwicklungsstand separat als Vorschau kennzeichnen.
5. Während der Vorproduktion genügt eine Vorschau plus der jeweils ausgelieferte Stand. Später nur unterstützte Stände pflegen. Textkorrekturen mit neuer Dokumentationsrevision für denselben Produktstand veröffentlichen. Verhaltensänderungen mit dem entsprechenden Produktrelease ausliefern.

## Umsetzung

| Schritt | Ergebnis | Abnahme |
| --- | --- | --- |
| 1 · Inventar festlegen | Themen-IDs, Seitenvorlagen, Zuständigkeiten und geprüfte Versionspaarung. Web-Team verantwortet Bedienung, Core-Team Sprachverhalten. | Jede Seite hat ein Nutzerziel und eine fachlich verantwortliche Stelle. Kein Thema besitzt zwei maßgebliche Erklärungen. |
| 2 · Durchgängiges Beispiel erproben | Beide Musterseiten, CSV-Datei und minimale Artikel zu Eingaben, Speichern, Vorschau und Druck. | Eine Person ohne Projektkenntnis erzeugt zwei PDFs, findet 12 und 20 und korrigiert eine absichtlich falsch geschriebene Spalte ohne neuen Auftrag. |
| 3 · Portal und erste Hilfeziele bauen | Statischer Build, Suche, Versionsmanifest, Links aus Bindings, Ausführungsspur und CSV-Fehler. | Direkteinstieg und Neuladen funktionieren. Die Suche findet „Trace“ und „Ausführungsspur“. Ein ungespeicherter Entwurf bleibt erhalten. |
| 4 · Kapitel vervollständigen | Projekte, Rollen, Konflikte, gesamte Core-Referenz, Tabellen, Renderkonfigurationen und Fehlerfälle. | Rollen gegen Berechtigungstests prüfen. Beispiele für null, ein und mehrere Vorkommen sowie gelöschte Vorlagen und archivierte Projekte nachvollziehen. |
| 5 · Veröffentlichung absichern | Sprachabgleich, geprüfte Übersetzungen, Release-Vorschau und Übergabe der Themen-IDs an die Einführung. | CI prüft eindeutige IDs, Links und Anker, Versionspaarung, JSON und CSV sowie ausführbare Core-Beispiele. Die Web-Abnahme prüft PDF-Inhalte und Fehlermeldungen mit dem ausgelieferten Build. |

**Laufende Pflege** — Bei jeder Änderung an sichtbarem Verhalten im selben Pull Request betroffene Themen und Beispiele aktualisieren oder kurz begründen, warum kein Text betroffen ist. Für Web insbesondere `runBindings.spec.ts`, `DocumentPanel.spec.ts`, `ProjectSettingsView.spec.ts`, `CsvInputTest` und `PrintJobPreflightTest` heranziehen. Bei Änderungen am Trace prüft Core die Semantik und Web die Darstellung. Screenshots sparsam einsetzen und bei geänderten Bedienelementen erneut prüfen.
