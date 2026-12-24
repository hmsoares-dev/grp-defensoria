<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { usePodeAlterarTabelas } from '../tabelas/tabelas'
import {
  type DadosItemApoio,
  type ItemApoio,
  type Ocupacao,
  OCUPACOES,
  TIPOS_APOIO,
  TIPOS_RESPOSTA,
  type TipoApoio,
  useApoioImoveis,
  useExcluirApoio,
  useSalvarApoio,
} from './imoveis'

/** Tabelas › Imóveis: regionais, tipos de imóvel, características, categorias de gasto, tipos de documento, conta e contrato. */
const props = defineProps<{ tipo: TipoApoio }>()
const $q = useQuasar()
const config = computed(() => TIPOS_APOIO[props.tipo])
const lista = useApoioImoveis(() => props.tipo)
const salvar = useSalvarApoio()
const excluir = useExcluirApoio()
const podeEditar = usePodeAlterarTabelas()
const comResposta = computed(() => props.tipo === 'CARACTERISTICA')
const comUnidade = computed(() => props.tipo === 'CARACTERISTICA' || props.tipo === 'TIPO_SERVICO')
const comNatureza = computed(() => props.tipo === 'TIPO_IMOVEL')
const opcoesNatureza = (Object.keys(OCUPACOES) as Ocupacao[]).map((o) => ({
  value: o,
  label: `Como ${OCUPACOES[o].rotulo.toLowerCase()}`,
  caption: OCUPACOES[o].explicacao,
}))

const filtro = ref('')
const itens = computed(() => {
  const t = filtro.value.trim().toLowerCase()
  return (lista.data.value ?? []).filter((i) => !t || i.descricao.toLowerCase().includes(t))
})

const aberto = ref(false)
const editando = ref<ItemApoio | null>(null)
const form = reactive<DadosItemApoio>({ descricao: '', tipoResposta: null, unidadeMedida: null, natureza: null, ativo: true })
const erro = ref<string | null>(null)

function abrir(i: ItemApoio | null) {
  editando.value = i
  Object.assign(form, {
    descricao: i?.descricao ?? '',
    tipoResposta: i?.tipoResposta ?? (comResposta.value ? 'SIM_NAO' : null),
    unidadeMedida: i?.unidadeMedida ?? null,
    natureza: i?.natureza ?? null,
    ativo: i?.ativo ?? true,
  })
  erro.value = null
  aberto.value = true
}

async function gravar() {
  erro.value = null
  try {
    await salvar.mutateAsync({ tipo: props.tipo, id: editando.value?.id ?? null, versao: editando.value?.versao ?? null, dados: { ...form } })
    aberto.value = false
    $q.notify({ message: 'Salvo.', color: 'primary', icon: 'sym_r_check_circle', timeout: 2000 })
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

function confirmarExclusao(i: ItemApoio) {
  $q.dialog({
    title: `Excluir “${i.descricao}”?`,
    message: 'Só é possível excluir item que não está em uso. Para tirar das listas um item já usado, desative-o.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync({ tipo: props.tipo, id: i.id })
      $q.notify({ message: 'Excluído.', color: 'primary', icon: 'sym_r_check_circle', timeout: 2000 })
    } catch (e) {
      $q.notify({ message: e instanceof ErroApi ? e.message : 'Não foi possível excluir.', color: 'negative', icon: 'sym_r_error' })
    }
  })
}

const respostaRotulo = (t: string | null) => TIPOS_RESPOSTA.find((r) => r.value === t)?.label ?? ''

const { linhas: itensOrdenados, ordenacao } = useOrdenacao(() => itens.value, {
  descricao: (i) => i.descricao,
  resposta: (i) => respostaRotulo(i.tipoResposta),
  unidade: (i) => i.unidadeMedida,
  natureza: (i) => (i.natureza ? OCUPACOES[i.natureza].rotulo : null),
  situacao: (i) => (i.ativo ? 'Ativo' : 'Inativo'),
})
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Tabelas · Imóveis</p>
        <h1 class="titulo-pagina">{{ config.titulo }}</h1>
        <p class="texto-secundario q-my-none">{{ config.ajuda }}</p>
      </div>
      <div class="row items-center q-gutter-sm">
        <q-input v-model="filtro" aria-label="Pesquisar" placeholder="Pesquisar" outlined dense clearable clear-icon="sym_r_close">
          <template #prepend><q-icon name="sym_r_search" /></template>
        </q-input>
        <q-btn v-if="podeEditar" unelevated color="primary" no-caps icon="sym_r_add" label="Adicionar" @click="abrir(null)" />
      </div>
    </header>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="!itens.length" class="texto-secundario">Nenhum registro. Use “Adicionar” para cadastrar.</p>
    <q-markup-table v-else flat bordered dense class="tabela-grp">
      <thead>
        <tr>
          <ThOrdenavel :ordenacao="ordenacao" chave="descricao">Descrição</ThOrdenavel>
          <ThOrdenavel v-if="comResposta" :ordenacao="ordenacao" chave="resposta">Resposta</ThOrdenavel>
          <ThOrdenavel v-if="comUnidade" :ordenacao="ordenacao" chave="unidade">Unidade</ThOrdenavel>
          <ThOrdenavel v-if="comNatureza" :ordenacao="ordenacao" chave="natureza">Funciona como</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="situacao">Situação</ThOrdenavel>
          <th></th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="i in itensOrdenados" :key="i.id" :class="{ 'linha-estornada': !i.ativo }">
          <td>
            {{ i.descricao }}
            <q-badge v-if="i.codigo" outline color="primary" class="q-ml-xs" label="usado pelo sistema" />
          </td>
          <td v-if="comResposta">{{ respostaRotulo(i.tipoResposta) }}</td>
          <td v-if="comUnidade">{{ i.unidadeMedida ?? '—' }}</td>
          <td v-if="comNatureza">
            <template v-if="i.natureza"><q-icon :name="OCUPACOES[i.natureza].icone" color="primary" class="q-mr-xs" />{{ OCUPACOES[i.natureza].rotulo }}</template>
          </td>
          <td>{{ i.ativo ? 'Ativo' : 'Inativo' }}</td>
          <td class="text-right">
            <template v-if="podeEditar">
              <q-btn flat dense no-caps color="primary" icon="sym_r_edit" label="Alterar" @click="abrir(i)" />
              <q-btn v-if="!i.codigo" flat dense no-caps color="negative" icon="sym_r_delete" label="Excluir" @click="confirmarExclusao(i)" />
            </template>
          </td>
        </tr>
      </tbody>
    </q-markup-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo">
        <q-card-section>
          <h2 class="titulo-dialogo">{{ editando ? `Alterar ${config.singular}` : `Adicionar ${config.singular}` }}</h2>
        </q-card-section>
        <q-card-section class="q-pt-none q-gutter-y-md">
          <q-input v-model="form.descricao" label="Descrição *" maxlength="150" outlined dense autofocus />
          <q-select
            v-if="comResposta"
            v-model="form.tipoResposta"
            :options="TIPOS_RESPOSTA"
            emit-value
            map-options
            label="Como se responde *"
            outlined
            dense
          />
          <q-select
            v-if="comNatureza"
            v-model="form.natureza"
            :options="opcoesNatureza"
            emit-value
            map-options
            label="Funciona como *"
            hint="Decide os campos do cadastro e os avisos"
            :disable="!!editando?.codigo"
            outlined
            dense
          >
            <template #option="scope">
              <q-item v-bind="scope.itemProps">
                <q-item-section>
                  <q-item-label>{{ scope.opt.label }}</q-item-label>
                  <q-item-label caption>{{ scope.opt.caption }}</q-item-label>
                </q-item-section>
              </q-item>
            </template>
          </q-select>
          <q-input
            v-if="comUnidade"
            v-model="form.unidadeMedida"
            :label="tipo === 'TIPO_SERVICO' ? 'Unidade de consumo (ex.: kWh, m³)' : 'Unidade (ex.: m², salas)'"
            maxlength="20"
            outlined
            dense
          />
          <q-toggle v-model="form.ativo" color="primary" label="Ativo (aparece para escolher)" :disable="!!editando?.codigo" />
          <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn outline color="primary" no-caps label="Cancelar" @click="aberto = false" />
          <q-btn unelevated color="primary" no-caps label="Salvar" :loading="salvar.isPending.value" @click="gravar" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.dialogo { width: 520px; max-width: 95vw; }
</style>
