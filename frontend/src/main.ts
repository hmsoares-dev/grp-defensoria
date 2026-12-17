import { createApp } from 'vue'
import { Dialog, Quasar } from 'quasar'
import { VueQueryPlugin } from '@tanstack/vue-query'
import quasarLang from 'quasar/lang/pt-BR'
import quasarIconSet from 'quasar/icon-set/material-symbols-rounded'

import '@fontsource-variable/figtree'
import '@quasar/extras/material-symbols-rounded/material-symbols-rounded.css'
import 'quasar/dist/quasar.css'
import './tema/tema.css'

import App from './App.vue'
import { router } from './router'
import { aplicarTema } from './tema/temas'

const app = createApp(App)
app.use(Quasar, { lang: quasarLang, iconSet: quasarIconSet, plugins: { Dialog } })
app.use(VueQueryPlugin)
app.use(router)
aplicarTema('claro')
app.mount('#app')
