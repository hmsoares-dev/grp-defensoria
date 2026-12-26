import { createApp } from 'vue'
import { Quasar } from 'quasar'
import { VueQueryPlugin } from '@tanstack/vue-query'

import '@fontsource-variable/figtree'
import '@quasar/extras/material-symbols-rounded/material-symbols-rounded.css'
import 'quasar/dist/quasar.css'
import './tema/tema.css'

import App from './App.vue'
import { opcoesQuasar } from './quasar'
import { router } from './router'
import { aplicarTema } from './tema/temas'

const app = createApp(App)
app.use(Quasar, opcoesQuasar)
app.use(VueQueryPlugin)
app.use(router)
aplicarTema('claro')
app.mount('#app')
