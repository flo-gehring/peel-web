import { defineConfig } from 'vitepress'
import { versions } from './versions.mjs'

const pages = (section: string, entries: Record<string, string>) =>
  Object.entries(entries).map(([id, text]) => ({ text, link: '/' + section + '/' + id }))

export default defineConfig({
  lang: 'de-DE',
  title: 'PEEL Handbuch',
  description: 'Berechnungen schreiben, prüfen und als PDF ausgeben.',
  base: '/hilfe/',
  outDir: '../frontend/public/hilfe',
  appearance: 'force-dark',
  themeConfig: {
    siteTitle: 'Dokumentation',
    nav: [
      { text: 'PEEL Web', link: '/web/projekte', activeMatch: '^/web/' },
      { text: 'Peel Sprache', link: '/core/syntax', activeMatch: '^/core/' },
      { text: 'Fehlerhilfe', link: '/fehler' },
      { text: 'Versionen', items: [
        { text: 'Web · ' + versions.web, link: '/stand' },
        { text: 'Core · ' + versions.core, link: '/stand' }
      ] }
    ],
    sidebar: [
      { text: 'Einstieg', items: [
        { text: 'Erstes Dokument', link: '/positionen' },
        { text: 'Zweites Dokument', link: '/jahreszins' },
        { text: 'Fehler beheben', link: '/fehler' }
      ] },
      { text: 'PEEL Web', collapsed: false, items: pages('web', {
        projekte: 'Projekte und Team', dateien: 'Dateien und Entwürfe',
        skripte: 'Skripte testen', vorlagen: 'Vorlagen und PDF', druck: 'Druckaufträge und CSV',
        integrationen: 'Agenten und Integration'
      }) },
      { text: 'PEEL Core', collapsed: false, items: pages('core', {
        syntax: 'Syntax', werte: 'Datentypen', operatoren: 'Operatoren',
        variablen: 'Variablen', kontrollfluss: 'Kontrollfluss', funktionen: 'Funktionen',
        bloecke: 'Benannte Blöcke', trace: 'Berechnungs-Trace', agenten: 'PEEL für KI-Agenten'
      }) }
    ],
    outline: { label: 'Auf dieser Seite', level: [2, 3] },
    docFooter: { prev: 'Zurück', next: 'Weiter' },
    sidebarMenuLabel: 'Kapitel', returnToTopLabel: 'Nach oben',
    darkModeSwitchLabel: 'Farbschema', lightModeSwitchTitle: 'Hell', darkModeSwitchTitle: 'Dunkel',
    search: { provider: 'local', options: { translations: {
      button: { buttonText: 'Suchen', buttonAriaLabel: 'Handbuch durchsuchen' },
      modal: { noResultsText: 'Keine Treffer für', resetButtonTitle: 'Suche löschen',
        displayDetails: 'Details anzeigen', backButtonTitle: 'Zurück',
        footer: { selectText: 'öffnen', navigateText: 'navigieren', closeText: 'schließen' } }
    } } }
  }
})
