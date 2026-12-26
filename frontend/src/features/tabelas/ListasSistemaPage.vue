<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, reactive, ref, watch } from 'vue'
import { ErroApi } from '../../api/cliente'
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { formatarData, hojeIso } from '../receita/formato'
import { type AcaoItem, type ItemLista, type PeriodoItem, useListasSistema, useMudarLista, valeEm } from './listas'

/** Listas para escolher nas telas, com início e fim em cada item. Com "lista", mostra só essa. */
const props = defineProps<{ lista?: string }>()
const $q = useQuasar()
const consulta = useListasSistema()
const mudar = useMudarLista()
const hoje = hojeIso()

const podeAlterar = computed(() => consulta.data.value?.podeAlterar === true)
const escolhida = ref<string | null>(props.lista ?? null)
watch(() => props.lista, (l) => (escolhida.value = l ?? null))
const opcoesLista = computed(() => (consulta.data.value?.listas ?? []).map((l) => ({ value: l.codigo, label: l.nome })))
const lista = computed(() => {
  const listas = consulta.data.value?.listas ?? []
  return listas.find((l) => l.codigo === escolhida.value) ?? (props.lista ? null : listas[0]) ?? null
})

interface Linha {
  codigo: string
  item: ItemLista
  nome: string
  atual: PeriodoItem | undefined
  /** Período que ainda vai começar. */
  marcado: PeriodoItem | undefined
  /** Último dia de uso, quando a saída está marcada. */
  sai: string | null
}
const linhas = computed<Linha[]>(() =>
  (lista.value?.itens ?? []).map((item) => {
    const atual = item.periodos.find((p) => valeEm(p, hoje))
    const marcado = item.periodos.find((p) => p.inicio > hoje)
    return { codigo: item.codigo, item, nome: (atual ?? item.periodos[0]).descricao, atual, marcado, sai: atual?.fim && !marcado ? atual.fim : null }
  }),
)
function situacao(l: Linha): string {
  if (l.marcado) return l.atual ? `Em uso. Muda para “${l.marcado.descricao}” em ${formatarData(l.marcado.inicio)}` : `Entra em ${formatarData(l.marcado.inicio)}`
  if (l.sai) return `Em uso até ${formatarData(l.sai)}`
  return l.atual ? `Em uso desde ${formatarData(l.atual.inicio)}` : `Fora de uso. Usado até ${formatarData(l.item.periodos[0].fim ?? '')}`
}

const colunas = computed(() => [
  ...colunasOrdenaveis([
    ...(lista.value?.numerica ? [{ name: 'codigo', label: 'Código', field: (l: Linha) => Number(l.codigo), align: 'left' as const }] : []),
    { name: 'nome', label: 'Nome', field: 'nome', align: 'left' as const },
    { name: 'situacao', label: 'Situação', field: situacao, align: 'left' as const },
  ]),
  { name: 'acoes', label: 'Ações', field: 'codigo', align: 'right' as const },
])

// ---------- Mudanças ----------
type Modo = 'incluir' | 'nome' | 'retomar' | 'encerrar'
const modo = ref<Modo>('incluir')
const editando = ref<Linha | null>(null)
const aberto = ref(false)
const form = reactive({ codigo: '', descricao: '', inicio: hoje, motivo: '' })
const erro = ref<string | null>(null)
const TITULOS: Record<Modo, string> = { incluir: 'Incluir item', nome: 'Mudar nome', retomar: 'Voltar a usar', encerrar: 'Encerrar' }

function abrir(m: Modo, l: Linha | null = null) {
  modo.value = m
  editando.value = l
  Object.assign(form, { codigo: '', descricao: l?.nome ?? '', inicio: hoje, motivo: '' })
  erro.value = null
  aberto.value = true
}

async function executar(acao: AcaoItem): Promise<string | null> {
  try {
    await mudar.mutateAsync({ lista: lista.value!.codigo, acao })
    $q.notify({ message: acao.tipo === 'cancelar' ? 'Mudança cancelada.' : 'Salvo.', color: 'primary', icon: 'sym_r_check_circle', timeout: 2000 })
    return null
  } catch (e) {
    return e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

async function salvar() {
  const descricao = form.descricao.trim()
  const motivo = form.motivo.trim()
  if (modo.value === 'incluir' && lista.value?.numerica && !form.codigo.trim()) return void (erro.value = 'Informe o código do TCE-SP.')
  if (modo.value !== 'encerrar' && !descricao) return void (erro.value = 'Informe o nome.')
  if (!form.inicio || !motivo) return void (erro.value = 'Informe a data e o motivo.')
  const codigo = editando.value?.codigo ?? ''
  erro.value = await executar(
    modo.value === 'incluir'
      ? { tipo: 'incluir', dados: { codigo: form.codigo.trim() || null, descricao, inicio: form.inicio, motivo } }
      : modo.value === 'encerrar'
        ? { tipo: 'encerrar', codigo, dados: { aPartirDe: form.inicio, motivo } }
        : { tipo: 'mudar', codigo, dados: { descricao, inicio: form.inicio, motivo } },
  )
  if (!erro.value) aberto.value = false
}

async function cancelar(l: Linha) {
  const falha = await executar({ tipo: 'cancelar', codigo: l.codigo })
  if (falha) $q.notify({ message: falha, color: 'negative' })
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between q-gutter-sm">
      <div>
        <p class="sobretitulo">Tabelas</p>
        <h1 class="titulo-pagina">{{ props.lista && lista ? lista.nome : 'Listas do sistema' }}</h1>
      </div>
      <q-btn v-if="podeAlterar && lista" unelevated color="primary" icon="sym_r_add" label="Incluir item" @click="abrir('incluir')" />
    </header>
    <p class="texto-secundario q-mb-none">
      Opções para escolher nas telas, com início e fim em cada uma. O item encerrado deixa de aparecer, e o que já foi
      registrado com ele não muda.
      <template v-if="consulta.data.value && !podeAlterar">Só o Administrador e o Administrador Geral podem mudar.</template>
    </p>
    <p v-if="consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="consulta.isError.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar as listas.</p>

    <template v-if="lista">
      <q-select v-if="!props.lista" :model-value="lista.codigo" :options="opcoesLista" label="Lista" emit-value map-options outlined dense style="max-width: 480px" @update:model-value="escolhida = $event" />
      <p class="texto-secundario q-mb-none">Módulo {{ lista.modulo }}. {{ lista.descricao }}</p>
      <q-table class="tabela-grp" flat bordered dense :rows="linhas" :columns="colunas" row-key="codigo" hide-bottom :pagination="{ rowsPerPage: 0 }">
        <template #body="p: { row: Linha; expand: boolean; cols: unknown[] }">
          <q-tr>
            <q-td v-if="lista.numerica" class="codigo">{{ p.row.codigo }}</q-td>
            <q-td class="quebra"><span :class="{ 'texto-secundario': !p.row.atual }">{{ p.row.nome }}</span></q-td>
            <q-td class="quebra">{{ situacao(p.row) }}</q-td>
            <q-td class="text-right text-no-wrap">
              <template v-if="podeAlterar">
                <q-btn v-if="p.row.marcado || p.row.sai" flat dense no-caps color="primary" label="Cancelar mudança" :aria-label="`Cancelar mudança: ${p.row.nome}`" @click="cancelar(p.row)" />
                <template v-else-if="p.row.atual">
                  <q-btn flat dense no-caps color="primary" label="Mudar nome" :aria-label="`Mudar nome: ${p.row.nome}`" @click="abrir('nome', p.row)" />
                  <q-btn flat dense no-caps color="primary" label="Encerrar" :aria-label="`Encerrar: ${p.row.nome}`" @click="abrir('encerrar', p.row)" />
                </template>
                <q-btn v-else flat dense no-caps color="primary" label="Voltar a usar" :aria-label="`Voltar a usar: ${p.row.nome}`" @click="abrir('retomar', p.row)" />
              </template>
              <q-btn flat dense round color="primary" :icon="p.expand ? 'sym_r_expand_less' : 'sym_r_history'" :aria-label="`Histórico: ${p.row.nome}`" :aria-expanded="p.expand" @click="p.expand = !p.expand" />
            </q-td>
          </q-tr>
          <q-tr v-if="p.expand">
            <q-td :colspan="p.cols.length" class="bg-creme quebra">
              <div v-for="x in p.row.item.periodos" :key="x.id" class="q-py-xs">
                <strong>{{ formatarData(x.inicio) }} {{ x.fim ? `a ${formatarData(x.fim)}` : 'em diante' }}</strong>: {{ x.descricao }}
                <div class="texto-secundario">
                  {{ x.motivo }}<template v-if="x.motivoFim"> Fim: {{ x.motivoFim }}</template>
                  Registrado por {{ x.registradoPor === 'migracao' ? 'Instalação do GRP' : x.registradoPor }}.
                </div>
              </div>
            </q-td>
          </q-tr>
        </template>
      </q-table>
    </template>

    <q-dialog v-model="aberto">
      <q-card v-if="lista" class="dialogo" role="dialog" aria-labelledby="titulo-item">
        <q-form novalidate @submit.prevent="salvar">
          <q-card-section>
            <h2 id="titulo-item" class="titulo-dialogo">{{ TITULOS[modo] }}</h2>
            <p class="texto-secundario q-mb-none">{{ editando ? `${lista.numerica ? `${editando.codigo} - ` : ''}${editando.nome}` : lista.nome }}</p>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md q-pt-none">
            <q-input v-if="modo === 'incluir' && lista.numerica" v-model="form.codigo" class="col-12 col-sm-4" label="Código do TCE-SP *" inputmode="numeric" maxlength="4" outlined dense />
            <q-input v-if="modo !== 'encerrar'" v-model="form.descricao" class="col-12" label="Nome *" maxlength="300" outlined dense />
            <q-input v-model="form.inicio" class="col-12 col-sm-6" type="date" stack-label :label="modo === 'encerrar' ? 'Deixa de ser usado em *' : 'Vale a partir de *'" :min="hoje" outlined dense />
            <q-input v-model="form.motivo" class="col-12" type="textarea" rows="2" label="Motivo ou norma *" maxlength="500" outlined dense />
            <div v-if="erro" class="col-12"><p role="alert" class="aviso aviso--alerta q-mb-none"><q-icon name="sym_r_error" />{{ erro }}</p></div>
          </q-card-section>
          <q-card-actions align="right" class="q-pa-md">
            <q-btn v-close-popup outline color="primary" label="Cancelar" />
            <q-btn type="submit" unelevated color="primary" label="Salvar" :loading="mudar.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 560px; }
.quebra { white-space: normal; overflow-wrap: anywhere; }
</style>
