import DefaultTheme from 'vitepress/theme'
import { h } from 'vue'
import peelLogo from '../../../frontend/src/assets/peel-logo.png'
import './peel.css'

export default {
  extends: DefaultTheme,
  Layout: () =>
    h(DefaultTheme.Layout, null, {
      'nav-bar-title-before': () =>
        h('img', { class: 'peel-nav-logo', src: peelLogo, alt: '', width: 38, height: 32 }),
      'nav-bar-content-before': () =>
        h('a', { class: 'peel-projects-link', href: '/', target: '_self' }, 'Projekte'),
    }),
}
