# Variablen und Sichtbarkeit

Mit `var` deklarierst du einen Namen. Eine spätere Zuweisung ohne `var` ändert die bereits sichtbare Variable. Weise vor dem ersten Lesen einen Wert zu.

```text
var summe = 2;
{
    var zuschlag = 3;
    summe = summe + zuschlag;
}
summe;
```

Das Ergebnis ist **5**. Die Änderung an `summe` bleibt erhalten. Der Name `zuschlag` ist nur im inneren Block sichtbar.

## Gleichnamige Variablen

```text
var preis = 4;
{
    var preis = 7;
    preis;
}
preis;
```

Die innere Deklaration verdeckt die äußere. Nach dem Block ist wieder der äußere Wert **4** sichtbar. Willst du den inneren Preis später im [Trace](./trace#blockende) nachlesen, wähle den inneren Block.

## Externe Eingaben

Eine einbettende Anwendung kann dem Programm Werte unter Namen bereitstellen. Behandle sie als schreibgeschützte Eingaben. Für eine geänderte Fassung lege eine eigene lokale Variable an. Wie du Testwerte bereitstellst, erklärt [PEEL Web](../web/skripte#eingaben).
