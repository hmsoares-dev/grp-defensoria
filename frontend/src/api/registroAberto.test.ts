import { describe, expect, it } from 'vitest'
import { effectScope, nextTick, reactive, ref } from 'vue'
import { useRegistroAberto } from './registroAberto'

interface R { id: number; versao: string; nome: string; fase: string }

function abrir(inicial: R | null = { id: 1, versao: 'v1', nome: 'A', fase: '1' }) {
  const registro = ref<R | null>(inicial)
  const form = reactive({ nome: '' })
  const aberto = effectScope().run(() =>
    useRegistroAberto<R>({
      registro: () => registro.value,
      chave: (r) => r.id,
      versao: (r) => r.versao,
      dados: (r) => r.nome,
      preencher: (r) => (form.nome = r.nome),
      estado: () => form,
    }),
  )!
  return { registro, form, aberto }
}

describe('useRegistroAberto', () => {
  it('preenche o formulário e guarda a versão, mesmo que o registro chegue depois', async () => {
    const { registro, form, aberto } = abrir(null)
    expect(aberto.versao.value).toBeNull()
    registro.value = { id: 1, versao: 'v1', nome: 'A', fase: '1' }
    await nextTick()
    expect([form.nome, aberto.versao.value]).toEqual(['A', 'v1'])
  })

  it('mudança fora deste formulário: mantém a digitação e acompanha a versão', async () => {
    const { registro, form, aberto } = abrir()
    await nextTick()
    form.nome = 'digitado'
    registro.value = { id: 1, versao: 'v2', nome: 'A', fase: '2' }
    await nextTick()
    expect([form.nome, aberto.versao.value]).toEqual(['digitado', 'v2'])
  })

  it('outra pessoa mudou os mesmos dados: mantém a digitação e a versão antiga, para a API avisar', async () => {
    const { registro, form, aberto } = abrir()
    await nextTick()
    form.nome = 'digitado'
    registro.value = { id: 1, versao: 'v2', nome: 'da outra pessoa', fase: '1' }
    await nextTick()
    expect([form.nome, aberto.versao.value]).toEqual(['digitado', 'v1'])
    aberto.reiniciar()
    expect([form.nome, aberto.versao.value]).toEqual(['da outra pessoa', 'v2'])
  })

  it('nada digitado: mostra os dados atuais', async () => {
    const { registro, form, aberto } = abrir()
    await nextTick()
    registro.value = { id: 1, versao: 'v2', nome: 'da outra pessoa', fase: '1' }
    await nextTick()
    expect([form.nome, aberto.versao.value]).toEqual(['da outra pessoa', 'v2'])
  })

  it('depois de gravar, a releitura do próprio registro não vira conflito', async () => {
    const { registro, form, aberto } = abrir()
    await nextTick()
    form.nome = 'B'
    registro.value = { id: 1, versao: 'v2', nome: 'B', fase: '1' }
    await nextTick()
    aberto.gravado({ id: 1, versao: 'v2', nome: 'B', fase: '1' })
    expect(aberto.versao.value).toBe('v2')
    expect(aberto.alterado()).toBe(false)
  })

  it('trocou de registro: preenche de novo mesmo com algo digitado', async () => {
    const { registro, form } = abrir()
    await nextTick()
    form.nome = 'digitado'
    registro.value = { id: 2, versao: 'x1', nome: 'outro', fase: '1' }
    await nextTick()
    expect(form.nome).toBe('outro')
  })
})
