<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useMostrarAviso } from '../../componentes/mostrarAviso'
import { criarOrdenacao, ordenarLista } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useFontes, useNaturezas } from '../receita/arrecadacao'
import { type FiltroReceita, useExcluirFiltro, useFiltrosReceita, usePodeAlterarTabelas, usePodeExcluirTabelas, useSalvarFiltro } from './tabelas'

/** Filtros de receita: agrupamentos nomeados de pares fonte de recurso + natureza (ex.: Arrecadação FAJ). */
const $q = useQuasar()
const lista = useFiltrosReceita()
const fontes = useFontes()
const naturezas = useNaturezas()
const salvar = useSalvarFiltro()
const excluir = useExcluirFiltro()
const podeEditar = usePodeAlterarTabelas()
const podeExcluir = usePodeExcluirTabelas()
const aviso = ref<string | null>(null)
const erroExclusao = ref<string | null>(null)

useMostrarAviso(aviso, erroExclusao)

interface Par {
  fonteId: number
  naturezaId: number
}

const aberto = ref(false)
const editando = ref<FiltroReceita | null>(null)
const nome = ref('')
const ativo = ref(true)
const pares = ref<Par[]>([])
const novaFonte = ref<number | null>(null)
const novaNatureza = ref<number | null>(null)
const erro = ref<string | null>(null)

const opcoesFonte = computed(() => (fontes.data.value ?? []).map((f) => ({ value: f.id, label: `${f.codigo} - ${f.descricao}` })))
const opcoesNatureza = computed(() =>
  (naturezas.data.value ?? []).map((n) => ({ value: n.id, label: `${n.codigo} - ${n.descricao}` })),
)
const fonte = (id: number) => fontes.data.value?.find((f) => f.id === id)
const natureza = (id: number) => naturezas.data.value?.find((n) => n.id === id)

function limparAvisos() {
  aviso.value = null
  erroExclusao.value = null
}

function confirmarExclusao(f: FiltroReceita) {
  limparAvisos()
  $q.dialog({
    title: `Excluir o filtro “${f.nome}”?`,
    message: 'Só o agrupamento é excluído. As fontes, as naturezas e os lançamentos de receita continuam como estão.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync(f.id)
      aviso.value = `Filtro ${f.nome} excluído.`
    } catch (e) {
      erroExclusao.value = e instanceof ErroApi ? e.message : 'Não foi possível excluir. Tente novamente.'
    }
  })
}

function abrir(f: FiltroReceita | null) {
  limparAvisos()
  editando.value = f
  nome.value = f?.nome ?? ''
  ativo.value = f?.ativo ?? true
  pares.value = (f?.pares ?? []).map((p) => ({ fonteId: p.fonteId, naturezaId: p.naturezaId }))
  novaFonte.value = null
  novaNatureza.value = null
  erro.value = null
  aberto.value = true
}

function incluirPar() {
  if (novaFonte.value == null || novaNatureza.value == null) {
    erro.value = 'Escolha a fonte e a natureza para incluir.'
    return
  }
  if (!pares.value.some((p) => p.fonteId === novaFonte.value && p.naturezaId === novaNatureza.value)) {
    pares.value.push({ fonteId: novaFonte.value, naturezaId: novaNatureza.value })
  }
  novaNatureza.value = null
  erro.value = null
}

async function enviar() {
  if (!nome.value.trim()) {
    erro.value = 'Informe o nome.'
    return
  }
  if (!pares.value.length) {
    erro.value = 'Inclua ao menos um par de fonte e natureza.'
    return
  }
  try {
    await salvar.mutateAsync({ id: editando.value?.id ?? null, versao: editando.value?.versao ?? null, dados: { nome: nome.value.trim(), ativo: ativo.value, pares: pares.value } })
    aberto.value = false
    $q.notify({ message: 'Filtro salvo.', color: 'primary', icon: 'sym_r_check_circle', timeout: 2000 })
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

// Ordenação pelo cabeçalho dos pares fonte × natureza (vale para todos os filtros)
const ordenacao = criarOrdenacao()
const paresOrdenados = (pares: FiltroReceita['pares']) =>
  ordenarLista(pares, ordenacao, {
    fonte: (p) => p.fonteCodigo,
    natureza: (p) => p.naturezaCodigo,
  })
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Tabelas</p>
        <h1 class="titulo-pagina">Filtros de receita</h1>
      </div>
      <q-btn v-if="podeEditar" unelevated color="primary" icon="sym_r_add" label="Adicionar" @click="abrir(null)" />
    </header>
    <p class="texto-secundario q-mb-none">
      Cada filtro junta pares de fonte de recurso e natureza de receita, para pesquisar e somar a receita de um grupo
      (por exemplo, Arrecadação FAJ).
    </p>

    <div v-if="aviso || erroExclusao" ref="areaAvisos">
      <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" class="icone-interface" />{{ aviso }}</p>
      <p v-if="erroExclusao" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroExclusao }}</p>
    </div>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.isError.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar os filtros.</p>
    <p v-else-if="lista.data.value?.length === 0" class="texto-secundario">Nenhum filtro cadastrado.</p>
    <div v-else class="q-gutter-y-md">
      <q-card v-for="f in lista.data.value" :key="f.id" flat bordered :class="{ 'linha-estornada': !f.ativo }">
        <q-card-section class="row items-center justify-between q-pb-none">
          <h2 class="titulo-dialogo q-my-none">{{ f.nome }} <span v-if="!f.ativo" class="texto-secundario text-caption">(inativo)</span></h2>
          <div>
            <q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_edit" label="Alterar" :aria-label="`Alterar filtro ${f.nome}`" @click="abrir(f)" />
            <q-btn v-if="podeExcluir" flat dense no-caps color="negative" icon="sym_r_delete" label="Excluir" :aria-label="`Excluir filtro ${f.nome}`" @click="confirmarExclusao(f)" />
          </div>
        </q-card-section>
        <q-card-section>
          <p v-if="!f.pares.length" class="texto-secundario q-mb-none">Nenhum par de fonte e natureza incluído ainda.</p>
          <q-markup-table v-else flat dense class="tabela-grp" separator="horizontal">
            <thead>
              <tr>
                <ThOrdenavel :ordenacao="ordenacao" chave="fonte">Fonte de recurso</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacao" chave="natureza">Natureza de receita</ThOrdenavel>
              </tr>
            </thead>
            <tbody>
              <tr v-for="p in paresOrdenados(f.pares)" :key="`${p.fonteId}-${p.naturezaId}`">
                <td><span class="codigo">{{ p.fonteCodigo }}</span> {{ p.fonteDescricao }}</td>
                <td><span class="codigo">{{ p.naturezaCodigo }}</span> {{ p.naturezaDescricao }}</td>
              </tr>
            </tbody>
          </q-markup-table>
        </q-card-section>
      </q-card>
    </div>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-filtro">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 id="titulo-filtro" class="titulo-dialogo">{{ editando ? 'Alterar' : 'Adicionar' }} filtro de receita</h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <q-input v-model="nome" class="col-12" label="Nome *" outlined dense maxlength="100" />
            <SelectPesquisavel v-model="novaFonte" class="col-12 col-md-5" :opcoes="opcoesFonte" rotulo="Fonte de recurso" />
            <SelectPesquisavel v-model="novaNatureza" class="col-12 col-md-5" :opcoes="opcoesNatureza" rotulo="Natureza de receita" />
            <div class="col-12 col-md-2">
              <q-btn outline color="primary" icon="sym_r_add" label="Incluir" class="full-width" @click="incluirPar" />
            </div>
            <div class="col-12">
              <p v-if="!pares.length" class="texto-secundario">Nenhum par incluído.</p>
              <q-list v-else bordered separator dense>
                <q-item v-for="(p, i) in pares" :key="`${p.fonteId}-${p.naturezaId}`">
                  <q-item-section>
                    <q-item-label><span class="codigo">{{ fonte(p.fonteId)?.codigo }}</span> {{ fonte(p.fonteId)?.descricao }}</q-item-label>
                    <q-item-label caption><span class="codigo">{{ natureza(p.naturezaId)?.codigo }}</span> {{ natureza(p.naturezaId)?.descricao }}</q-item-label>
                  </q-item-section>
                  <q-item-section side>
                    <q-btn flat dense round color="primary" icon="sym_r_delete" aria-label="Tirar este par" @click="pares.splice(i, 1)" />
                  </q-item-section>
                </q-item>
              </q-list>
            </div>
            <div v-if="editando" class="col-12"><q-checkbox v-model="ativo" label="Ativo" /></div>
            <p v-if="erro" role="alert" class="col-12 aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
          </q-card-section>
          <q-card-actions align="right" class="q-pa-md">
            <q-btn v-close-popup outline color="primary" label="Cancelar" />
            <q-btn type="submit" unelevated color="primary" label="Salvar" :loading="salvar.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 860px; }
</style>
