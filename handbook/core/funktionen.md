# Funktionen

## Deklaration und Aufruf

```text
fun betrag(menge, preis) {
    return menge * preis;
}
betrag(3, 4);
```

Beim Aufruf erhalten die Parameter die Werte 3 und 4. `return` beendet den Aufruf und liefert **12**. Reihenfolge und Anzahl der Argumente müssen zur Funktion passen.

## Anonyme Funktionen und Closures

```text
fun multipliziereMit(faktor) {
    return fun (wert) { return wert * faktor; };
}
var doppelt = multipliziereMit(2);
doppelt(6);
```

Die zurückgegebene Funktion kann weiterhin auf `faktor` aus ihrer Definitionsumgebung zugreifen. Das nennt man Closure. Der letzte Aufruf ergibt **12**.

## Standardlaufzeit

```text
count("Banane", "an");
```

Das Ergebnis ist **2**. Verwende zwei Texte und einen nicht leeren, einfachen Suchtext. Vermeide Sonderzeichen mit besonderer Bedeutung in regulären Ausdrücken. Andere Einbettungen können eigene Funktionen bereitstellen.

Im [Trace](./trace) kannst du mehrere Aufrufe derselben Funktion einzeln untersuchen.
