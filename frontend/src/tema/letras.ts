import { ref } from 'vue'

import '@fontsource-variable/atkinson-hyperlegible-next'
import '@fontsource-variable/figtree'
import '@fontsource-variable/lexend'
import '@fontsource-variable/montserrat'
import '@fontsource-variable/open-sans'
import '@fontsource-variable/roboto'
import '@fontsource/lato/400.css'
import '@fontsource/lato/700.css'

/**
 * Tipos de fonte das telas ("letra", para não confundir com a fonte de recurso). A que vale para todos é uma regra que
 * o Administrador muda em Tabelas, e chega pela API. O navegador só baixa os arquivos da que está em uso.
 */
export type NomeLetra = 'FIGTREE' | 'OPEN_SANS' | 'ARIAL' | 'ROBOTO' | 'LATO' | 'MONTSERRAT' | 'ATKINSON' | 'LEXEND'

export const FAMILIAS: Record<NomeLetra, string> = {
  FIGTREE: "'Figtree Variable', Figtree, system-ui, sans-serif",
  OPEN_SANS: "'Open Sans Variable', 'Open Sans', system-ui, sans-serif",
  ARIAL: 'Arial, Helvetica, sans-serif',
  ROBOTO: "'Roboto Variable', Roboto, system-ui, sans-serif",
  LATO: 'Lato, system-ui, sans-serif',
  MONTSERRAT: "'Montserrat Variable', Montserrat, system-ui, sans-serif",
  ATKINSON: "'Atkinson Hyperlegible Next Variable', 'Atkinson Hyperlegible', system-ui, sans-serif",
  LEXEND: "'Lexend Variable', Lexend, system-ui, sans-serif",
}

/** Letra dos gráficos. Só muda depois de o arquivo chegar, porque o desenho pronto não se refaz sozinho. */
export const letraDosGraficos = ref(FAMILIAS.FIGTREE)

const CHAVE = 'grp.letra'
let emUso: NomeLetra = 'FIGTREE'

/** Aplica a letra e a guarda neste navegador, para a próxima abertura já começar nela. */
export function aplicarLetra(letra: NomeLetra = 'FIGTREE') {
  emUso = letra
  document.documentElement.style.setProperty('--grp-letra', FAMILIAS[letra])
  const pronta = () => {
    // pode ter mudado de novo enquanto o arquivo chegava
    if (emUso === letra) letraDosGraficos.value = FAMILIAS[letra]
  }
  const carga = document.fonts?.load(`1rem ${FAMILIAS[letra]}`) ?? Promise.resolve()
  carga.then(pronta, pronta)
  try {
    localStorage.setItem(CHAVE, letra)
  } catch {
    // navegador sem armazenamento: só perde o início já na letra certa
  }
}

/** Na abertura do sistema: a última letra usada neste navegador, até a API responder. */
export function iniciarLetra() {
  let guardada: string | null = null
  try {
    guardada = localStorage.getItem(CHAVE)
  } catch {
    // navegador sem armazenamento
  }
  aplicarLetra(guardada && Object.hasOwn(FAMILIAS, guardada) ? (guardada as NomeLetra) : 'FIGTREE')
}
