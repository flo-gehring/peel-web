import { readFileSync, writeFileSync, readdirSync } from 'node:fs'
import { join, resolve } from 'node:path'
import { versions } from './.vitepress/versions.mjs'

const topics = JSON.parse(readFileSync('../frontend/src/helpTopics.json', 'utf8'))
const root = resolve('../frontend/public/hilfe')
function check(path) {
  const [page, anchor] = path.split('#')
  const file = resolve(root, page || 'index.html')
  const html = readFileSync(file, 'utf8')
  if (anchor && !html.includes('id="' + anchor + '"')) throw Error('Fehlender Anker ' + path)
}
for (const path of Object.values(topics)) check(path)
for (const file of readdirSync(root, { recursive: true }).filter(x => x.endsWith('.html'))) {
  const html = readFileSync(join(root, file), 'utf8')
  for (const [, href] of html.matchAll(/<a\b[^>]*?href="([^"]+)"/g)) {
    const url = new URL(href, 'https://peel.invalid/hilfe/' + file.replaceAll('\\', '/'))
    if (url.origin !== 'https://peel.invalid') continue
    // These links open the Web app outside the handbook.
    if (href === '/' || href === '/integrations') continue
    if (!url.pathname.startsWith('/hilfe/')) throw Error('Ungültiger Hilfepfad ' + href)
    check(decodeURI(url.pathname.slice('/hilfe/'.length) + url.hash))
  }
  for (const [, json] of html.matchAll(/class="language-json[^"]*"[\s\S]*?<code>([\s\S]*?)<\/code>/g)) {
    JSON.parse(json.replace(/<[^>]+>/g, '').replaceAll('&quot;', '"'))
  }
}
for (const [file, header, results, calculate] of [
  ['positionen.csv', 'menge,preis', [12, 20], (a, b) => a * b],
  ['jahreszins.csv', 'kapital,zinssatz', [50, 30, 80], (a, b) => a * b / 100],
]) {
  const [first, ...rows] = readFileSync(join(root, file), 'utf8').trim().split(/\r?\n/)
  if (first !== header || rows.length !== results.length) throw Error(file)
  rows.forEach((row, i) => {
    const values = row.split(',').map(Number)
    if (values.length !== 2 || calculate(...values) !== results[i]) throw Error(file + ' ' + row)
  })
}
writeFileSync(join(root, 'manifest.json'), JSON.stringify({ ...versions, language: 'de', topics }, null, 2))
console.log(Object.keys(topics).length + ' Hilfeziele geprüft')
