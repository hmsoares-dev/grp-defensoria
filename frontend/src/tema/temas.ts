import { Dark, setCssVar } from 'quasar'

/**
 * Paleta de um tema da Defensoria. Regras de uso (padrão visual da Defensoria):
 * - primario: botão primário (texto branco), contorno de foco e títulos.
 * - interface: SÓ ícones, bordas e destaques. Nunca em texto ou rótulo de botão (contraste insuficiente).
 * - texto: texto corrido.
 * - textoVerde: texto e links em verde.
 * - alerta: erros, estorno e avisos.
 * - fundo / fundoCreme: fundos lisos, sem gradiente.
 */
export interface Tema {
  nome: string
  escuro: boolean
  primario: string
  textoSobrePrimario: string
  interface: string
  texto: string
  textoSecundario: string
  textoVerde: string
  alerta: string
  fundo: string
  fundoCreme: string
  borda: string
}

export type NomeTema = 'claro'
// Próximos: 'escuro' e 'alto-contraste' (proposta da CTI, aguardando validação da Comunicação).
// Para incluir, basta acrescentar o nome acima e a paleta em `temas`.

export const temas: Record<NomeTema, Tema> = {
  claro: {
    nome: 'Claro',
    escuro: false,
    primario: '#12493C',
    textoSobrePrimario: '#FFFFFF',
    interface: '#5E9A33',
    texto: '#1F2A24',
    textoSecundario: '#4A5650',
    textoVerde: '#3E6B1F',
    alerta: '#A1260D',
    fundo: '#FFFFFF',
    fundoCreme: '#FAFFE6',
    borda: '#C9D6C0',
  },
}

/** Variáveis CSS usadas pelo app (src/tema/tema.css), definidas a partir da paleta. */
const variaveis: Record<keyof Omit<Tema, 'nome' | 'escuro'>, string> = {
  primario: '--grp-primario',
  textoSobrePrimario: '--grp-texto-sobre-primario',
  interface: '--grp-interface',
  texto: '--grp-texto',
  textoSecundario: '--grp-texto-secundario',
  textoVerde: '--grp-texto-verde',
  alerta: '--grp-alerta',
  fundo: '--grp-fundo',
  fundoCreme: '--grp-fundo-creme',
  borda: '--grp-borda',
}

/** Aplica o tema: cores de marca do Quasar + variáveis CSS do GRP. */
export function aplicarTema(nome: NomeTema = 'claro') {
  const t = temas[nome]
  const raiz = document.documentElement
  raiz.dataset.tema = nome
  for (const [chave, variavel] of Object.entries(variaveis)) {
    raiz.style.setProperty(variavel, t[chave as keyof typeof variaveis])
  }
  // Cores de marca do Quasar ("color" das componentes)
  setCssVar('primary', t.primario)
  setCssVar('secondary', t.interface) // só para ícones e bordas
  setCssVar('accent', t.textoVerde)
  setCssVar('positive', t.textoVerde)
  setCssVar('negative', t.alerta)
  setCssVar('info', t.primario)
  setCssVar('warning', t.alerta)
  setCssVar('dark', t.texto)
  Dark.set(t.escuro)
}
