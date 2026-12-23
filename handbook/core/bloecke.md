# Benannte Blöcke

## Einen Namen vergeben {#namen}

```text
rechnung: {
    var stueck = 3;
    stueck * 4;
}
```

Schreibe einen [gültigen Namen](./syntax), einen Doppelpunkt und einen geschweiften Block. Die Rechnung ergibt **12**. Der Name kennzeichnet die Stelle in der Ausführungsspur und verändert weder das Ergebnis noch die Sichtbarkeit. Er ist keine Variable.

Jeder Blockname muss im gesamten Skript eindeutig sein. Das gilt auch für Zweige, die beim Test nicht laufen, und für Funktionskörper. Die Blockanalyse erkennt doppelte Namen. Ein erfolgreicher einzelner Testlauf garantiert noch keine eindeutige Benennung.

## Ein Name, mehrere Vorkommen

Der Rumpf einer Schleife kann denselben benannten Block bei jedem Durchlauf ausführen. Ein Funktionskörper kann bei mehreren Aufrufen vorkommen. Ein übersprungener Zweig erzeugt kein Vorkommen. Der [Trace](./trace#blockende) zeigt, was wirklich gelaufen ist.

Um mehrere Vorkommen in einer Vorlage auszugeben, verwende [Wiederholungen oder Tabellen](../web/vorlagen#wiederholung).
