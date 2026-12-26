import { createApp } from 'vue'
import { Quasar } from 'quasar'
import { VueQueryPlugin } from '@tanstack/vue-query'

import '@quasar/extras/material-symbols-rounded/material-symbols-rounded.css'
import 'quasar/dist/quasar.css'
import './tema/tema.css'

import App from './App.vue'
import { opcoesQuasar } from './quasar'
import { router } from './router'
import { iniciarLetra } from './tema/letras'
import { iniciarTema } from './tema/temas'

const app = createApp(App)
app.use(Quasar, opcoesQuasar)
app.use(VueQueryPlugin)
app.use(router)
iniciarTema()
iniciarLetra()
app.mount('#app')
