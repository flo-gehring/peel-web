# Playground

Der Playground dient zum Schreiben, Untersuchen und Ausführen von PEEL-Skripten einschließlich erwarteter Bindings, Testwerten als JSON, Ergebnis und Berechnungs-Trace. Dokumente, PDF und Druckaufträge gehören weiterhin zu Projekten.

## Ohne PEEL-Konto

Öffne `/playground` oder den Link auf der Anmeldeseite. Während der geschlossenen Beta ist das vorgeschaltete Website-Passwort weiterhin erforderlich. Du brauchst kein PEEL-Konto und kein Projekt. Wähle ein Beispiel oder ein leeres Skript. Im Werkzeug **Erwartete Bindings** beschreibst du die Eingaben, im JSON-Editor hinterlegst du konkrete Testwerte. Mit **Ausführen** oder Strg+Enter führst du das Skript aus. **Zurücksetzen** lädt das gewählte Beispiel erneut.

Der Inhalt wird bereits zur automatischen Sprachanalyse an den Server gesendet und beim Ausführen erneut übertragen. Der anonyme Playground speichert Skript, Testwerte und Ergebnisse nicht dauerhaft. Beim Neuladen gehen Änderungen verloren. Verwende keine vertraulichen Daten. Wenn du ein Skript behalten möchtest, kopiere es manuell in deinen persönlichen Playground.

## Persönliche Skripte

Melde dich an und öffne **Persönlicher Playground** in der Navigation (`/me/playground`). Lege ein Skript an oder öffne eines aus deiner Liste. Gib einen eindeutigen Namen ein. **Speichern** oder Strg+S speichert Quelltext, erwartete Bindings und die JSON-Testwerte gemeinsam. Auch unvollständiges JSON lässt sich speichern; zum Ausführen muss es ein gültiges JSON-Objekt sein. Ergebnisse und Traces werden nicht gespeichert.

Beim Wechseln eines Skripts oder Verlassen des Arbeitsbereichs kannst du ungesicherte Änderungen speichern, verwerfen oder bleiben. Beim Zurücksetzen wird die letzte gespeicherte Fassung geladen. Bei einem Konflikt mit einer anderen Sitzung bleiben deine Änderungen erhalten. Lade nach Bestätigung die Serverfassung oder speichere deine aktuelle Fassung unter einem neuen Namen als Kopie. Löschen erfordert eine Bestätigung.

Persönliche Skripte gehören deinem Konto, nicht einem Projekt. Andere Benutzer und Projekt-API-Tokens haben keinen Zugriff. Die Testwerte eines Skripts ändern keine globalen Projekt-Testwerte.
