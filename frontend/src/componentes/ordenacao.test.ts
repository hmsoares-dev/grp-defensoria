import { render, screen } from '@testing-library/vue'
import userEvent from '@testing-library/user-event'
import { Quasar } from 'quasar'
import { describe, expect, it } from 'vitest'
import { defineComponent, h, ref } from 'vue'
import ThOrdenavel from './ThOrdenavel.vue'
import {
  chaveNumeroAno,
  colunasOrdenaveis,
  compararNumeroAno,
  compararValores,
  useOrdenacao,
} from './ordenacao'

describe('compararValores', () => {
  it('ordena texto em português ignorando acentos e maiúsculas', () => {
    const nomes = ['Óleo', 'abacaxi', 'Zebra', 'éter', 'banana']
    expect([...nomes].sort(compararValores)).toEqual(['abacaxi', 'banana', 'éter', 'Óleo', 'Zebra'])
  })
  it('ordena números e números dentro do texto pelo valor', () => {
    expect([10, 2, 33].sort(compararValores)).toEqual([2, 10, 33])
    expect(['item 10', 'item 2'].sort(compararValores)).toEqual(['item 2', 'item 10'])
  })
  it('deixa vazios no fim', () => {
    expect([null, 'b', '', 'a', undefined].sort(compararValores)).toEqual(['a', 'b', null, '', undefined])
  })
})

describe('número/ano', () => {
  it('ordena pelo ano e depois pelo número', () => {
    expect(['3/2026', '15/2025', '1/2026'].sort(compararNumeroAno)).toEqual(['15/2025', '1/2026', '3/2026'])
    expect(chaveNumeroAno('007/2026')).toBe(2026_000_007)
  })
})

describe('colunasOrdenaveis', () => {
  it('liga a ordenação em todas as colunas, menos ações e colunas sem título', () => {
    const cols = colunasOrdenaveis([
      { name: 'nome', label: 'Nome', field: 'nome' },
      { name: 'abrir', label: '', field: 'id' },
      { name: 'acoes', label: 'Ações', field: 'id' },
      { name: 'fixa', label: 'Fixa', field: 'x', sortable: false },
    ])
    expect(cols.map((c) => c.sortable)).toEqual([true, false, false, false])
    expect(cols[0].sort).toBe(compararValores)
  })
})

describe('useOrdenacao + ThOrdenavel', () => {
  it('clique alterna crescente, decrescente e ordem original', async () => {
    const Tabela = defineComponent({
      setup() {
        const dados = ref([{ n: 'Beta', v: 2 }, { n: 'alfa', v: 3 }, { n: 'Gama', v: 1 }])
        const { linhas, ordenacao } = useOrdenacao(dados, { nome: (l) => l.n, valor: (l) => l.v })
        return () =>
          h('table', [
            h('thead', h('tr', [h(ThOrdenavel, { ordenacao, chave: 'nome' }, () => 'Nome')])),
            h('tbody', linhas.value.map((l) => h('tr', { key: l.n }, h('td', l.n)))),
          ])
      },
    })
    render(Tabela, { global: { plugins: [Quasar] } })
    const ordem = () => screen.getAllByRole('cell').map((c) => c.textContent)
    const titulo = screen.getByRole('columnheader', { name: /Nome/ })
    expect(ordem()).toEqual(['Beta', 'alfa', 'Gama'])
    expect(titulo).toHaveAttribute('aria-sort', 'none')

    await userEvent.click(titulo)
    expect(ordem()).toEqual(['alfa', 'Beta', 'Gama'])
    expect(titulo).toHaveAttribute('aria-sort', 'ascending')

    await userEvent.click(titulo)
    expect(ordem()).toEqual(['Gama', 'Beta', 'alfa'])
    expect(titulo).toHaveAttribute('aria-sort', 'descending')

    await userEvent.click(titulo)
    expect(ordem()).toEqual(['Beta', 'alfa', 'Gama'])

    titulo.focus()
    await userEvent.keyboard('{Enter}')
    expect(ordem()).toEqual(['alfa', 'Beta', 'Gama'])
  })
})
