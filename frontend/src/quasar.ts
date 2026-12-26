import { Dialog, Notify } from 'quasar'
import quasarIconSet from 'quasar/icon-set/material-symbols-rounded'
import quasarLang from 'quasar/lang/pt-BR'

/** Configuração do Quasar no sistema e nos testes: plugin que falta aqui falha também no teste. */
export const opcoesQuasar = { lang: quasarLang, iconSet: quasarIconSet, plugins: { Dialog, Notify } }
