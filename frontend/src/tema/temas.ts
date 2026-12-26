import { Dark, setCssVar } from 'quasar'
import { reactive, ref } from 'vue'

/**
 * Cores de um tema da Defensoria. Regras de uso (padrão visual da Defensoria):
 * - primario: botão primário, contorno de foco e títulos.
 * - textoSobrePrimario: texto sobre o primário e sobre o alerta.
 * - interface: SÓ ícones, bordas e destaques. Nunca em texto ou rótulo de botão (contraste insuficiente).
 * - texto: texto corrido.
 * - textoVerde: texto e links em verde.
 * - alerta: erros, estorno e avisos.
 * - fundo / fundoCreme: fundos lisos, sem gradiente.
 */
export interface CoresTema {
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

export type NomeTema = 'CLARO' | 'ESCURO' | 'ALTO_CONTRASTE'

/**
 * Padrão oficial, usado só até a API responder na primeira abertura. As cores em vigor de todos os temas vêm da API:
 * são regras que o Administrador muda em Tabelas.
 */
const CLARO: CoresTema = {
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
}

/** Cores de apoio, que não fazem parte do padrão: atenção, linhas finas, preenchimentos e séries dos gráficos. */
interface Apoio {
  atencao: string
  divisoria: string
  preenchimento: string
  azul: string
  ocre: string
  roxo: string
  vinho: string
  laranja: string
  turquesa: string
  outros: string
  /** Para itens sem cor própria (validada para daltonismo no tema claro); ordem fixa. Não começa pelas de POS/PLOA/LOA. */
  categoricas: string[]
}

const APOIO: Record<NomeTema, Omit<Apoio, 'divisoria' | 'preenchimento'>> = {
  CLARO: {
    atencao: '#B26B00',
    azul: '#257DE0',
    ocre: '#C27C0E',
    roxo: '#7A5AA6',
    vinho: '#B5475A',
    laranja: '#F47230',
    turquesa: '#00B894',
    outros: '#9AA39E',
    categoricas: ['#6A4CE2', '#F2A600', '#008A17', '#EE7FAC', '#257DE0', '#EC4647', '#00B894', '#F47230'],
  },
  ESCURO: {
    atencao: '#F2B84B',
    azul: '#6FB1FF',
    ocre: '#E0A13C',
    roxo: '#B79AE6',
    vinho: '#F08CA0',
    laranja: '#FF9457',
    turquesa: '#2FD3B0',
    outros: '#9AA8A1',
    categoricas: ['#A18CFF', '#F2B33D', '#4CC35A', '#F29BC0', '#6FB1FF', '#FF7B7B', '#2FD3B0', '#FF9457'],
  },
  ALTO_CONTRASTE: {
    atencao: '#FFC233',
    azul: '#5CB8FF',
    ocre: '#FF9F40',
    roxo: '#D0A6FF',
    vinho: '#FF9EB5',
    laranja: '#FF9F40',
    turquesa: '#33FFD1',
    outros: '#C8C8C8',
    categoricas: ['#D0A6FF', '#FFE600', '#7CFF4D', '#FF9EB5', '#5CB8FF', '#FF8080', '#33FFD1', '#FF9F40'],
  },
}

function completar(nome: NomeTema, base: CoresTema): CoresTema & Apoio {
  const claro = nome === 'CLARO'
  return {
    ...base,
    ...APOIO[nome],
    divisoria: claro ? '#E3E8E4' : base.borda,
    preenchimento: claro ? '#EEF1EC' : base.fundoCreme,
  }
}

/** Cores em uso. Reativo: gráficos e telas que leem daqui se redesenham quando o tema muda. */
export const cores = reactive(completar('CLARO', CLARO))
export const temaAtual = ref<NomeTema>('CLARO')

/** Variáveis CSS usadas pelo app (src/tema/tema.css), definidas a partir das cores. */
const VARIAVEIS = {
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
  atencao: '--grp-atencao',
  divisoria: '--grp-divisoria',
  preenchimento: '--grp-preenchimento',
} as const

const ATRIBUTO: Record<NomeTema, string> = { CLARO: 'claro', ESCURO: 'escuro', ALTO_CONTRASTE: 'alto-contraste' }

function pintar(nome: NomeTema, base: CoresTema) {
  const c = completar(nome, base)
  const claro = nome === 'CLARO'
  const raiz = document.documentElement
  raiz.dataset.tema = ATRIBUTO[nome]
  // calendários, barras de rolagem e outros controles do próprio navegador
  raiz.style.colorScheme = claro ? 'light' : 'dark'
  for (const [chave, variavel] of Object.entries(VARIAVEIS)) {
    raiz.style.setProperty(variavel, c[chave as keyof typeof VARIAVEIS])
  }
  // Cores de marca do Quasar ("color" das componentes)
  setCssVar('primary', c.primario)
  setCssVar('secondary', c.interface) // só para ícones e bordas
  setCssVar('accent', c.textoVerde)
  setCssVar('positive', c.textoVerde)
  setCssVar('negative', c.alerta)
  setCssVar('info', c.primario)
  setCssVar('warning', c.alerta)
  // no tema escuro, é o fundo de cartões, menus e tabelas do Quasar
  setCssVar('dark', claro ? c.texto : c.fundo)
  setCssVar('dark-page', c.fundo)
  Dark.set(!claro)
  Object.assign(cores, c)
  temaAtual.value = nome
}

const CHAVE = 'grp.tema'
/** Tema em uso e as cores em vigor do claro, que valem na impressão qualquer que seja o tema. */
let escolhido: { nome: NomeTema; base: CoresTema; claro: CoresTema } = { nome: 'CLARO', base: CLARO, claro: CLARO }

/**
 * Aplica o tema e o guarda neste navegador, para a próxima abertura já começar nele, sem piscar no claro.
 * Quem manda é a escolha guardada na API, que chega logo depois.
 */
export function aplicarTema(nome: NomeTema = 'CLARO', coresDoTema?: Partial<CoresTema>, coresDoClaro?: Partial<CoresTema>) {
  const base = { ...CLARO, ...coresDoTema }
  escolhido = { nome, base, claro: nome === 'CLARO' ? base : { ...CLARO, ...coresDoClaro } }
  pintar(escolhido.nome, escolhido.base)
  try {
    localStorage.setItem(CHAVE, JSON.stringify(escolhido))
  } catch {
    // navegador sem armazenamento: só perde o início sem piscar
  }
}

/** Na abertura do sistema: o último tema usado neste navegador. No papel, sempre o claro. */
export function iniciarTema() {
  let guardado: typeof escolhido | null = null
  try {
    guardado = JSON.parse(localStorage.getItem(CHAVE) ?? 'null')
  } catch {
    // valor estragado: começa no claro
  }
  if (guardado && guardado.nome in ATRIBUTO) aplicarTema(guardado.nome, guardado.base, guardado.claro)
  else aplicarTema()
  window.addEventListener('beforeprint', () => pintar('CLARO', escolhido.claro))
  window.addEventListener('afterprint', () => pintar(escolhido.nome, escolhido.base))
}

/** Contraste das WCAG entre duas cores #RRGGBB, de 1 (iguais) a 21 (preto e branco). A API confere com a mesma conta. */
export function contraste(a: string, b: string): number {
  const luminancia = (cor: string) => {
    const [r, g, azul] = [1, 3, 5].map((i) => {
      const c = Number.parseInt(cor.slice(i, i + 2), 16) / 255
      return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4
    })
    return 0.2126 * r + 0.7152 * g + 0.0722 * azul
  }
  const [la, lb] = [luminancia(a), luminancia(b)]
  return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05)
}
