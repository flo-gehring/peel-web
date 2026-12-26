# PEEL WEB Frontend

Das Frontend verwendet Vue 3, TypeScript und Vite. Der [Backend-Entwicklungsstart](../peelserver/README.md#local-development-email-sign-in) beschreibt Anmeldung und Test-E-Mails mit Mailpit. Vite leitet `/api` an `http://host.docker.internal:8080` weiter.

Aus `frontend/` mit Node.js 24 und npm ausführen.

```sh
npm ci
npm run dev
```

Für die integrierte Hilfe vorab das [Handbuch bauen](../docs/HANDBUCH.md#lokal-starten). Vite übernimmt die erzeugten Dateien aus `public/hilfe/`.

```sh
npm test
npm run build
npm run lint
```

`npm run build` enthält die Vue-Typprüfung und den Vite-Produktionsbuild. Für die Typprüfung allein verwende `npm run type-check`. [Übersetzungen pflegen](src/i18n/README.md) · [VPS-Release](../docs/RELEASE_ABLAUF.md)
