import { cores } from './temas'

/** Partes comuns dos gráficos (ECharts) nas cores do tema em uso. Chamar dentro do computed que monta as opções. */
export const textoGrafico = () => ({ fontFamily: 'Figtree Variable, Figtree, sans-serif', color: cores.texto })

/** Quadro que aparece ao passar o mouse. */
export const dicaGrafico = () => ({
  backgroundColor: cores.fundo,
  borderColor: cores.borda,
  textStyle: { color: cores.texto },
})
