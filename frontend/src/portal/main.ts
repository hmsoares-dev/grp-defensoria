import { createApp } from 'vue'
import { Quasar } from 'quasar'

import '@quasar/extras/material-symbols-rounded/material-symbols-rounded.css'
import 'quasar/dist/quasar.css'
import '../tema/tema.css'

import { opcoesQuasar } from '../quasar'
import { iniciarLetra } from '../tema/letras'
import { iniciarTema } from '../tema/temas'
import PortalApp from './PortalApp.vue'
import { criarRotas } from './rotas'

/**
 * Portal do fornecedor: página separada do GRP (/portal/). Quem é de fora baixa só estas telas, nunca as internas, e
 * só este endereço e /api/v1/portal precisam ficar abertos na internet.
 */
const app = createApp(PortalApp)
app.use(Quasar, opcoesQuasar)
app.use(criarRotas())
iniciarTema()
iniciarLetra()
app.mount('#app')
