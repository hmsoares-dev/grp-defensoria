<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import {
  type DadosItemTabela,
  type ItemTabela,
  TIPOS_TABELA,
  type TipoTabela,
  useItensTabela,
  usePodeAlterarTabelas,
  useSalvarItemTabela,
} from './tabelas'

/** Tabela simples do módulo Tabelas (código opcional + descrição). Status também tem o módulo. */
const props = defineProps<{ tipo: TipoTabela }>()
const $q = useQuasar()

const config = computed(() => TIPOS_TABELA[props.tipo])
const comModulo = computed(() => props.tipo === 'STATUS')
const lista = useItensTabela(() => props.tipo)
const modulos = useItensTabela('MODULO')
const salvar = useSalvarItemTabela()
const podeEditar = usePodeAlterarTabelas()

const nomeModulo = (id: number | null) => modulos.data.value?.find((m) => m.id === id)?.descricao ?? ''
const opcoesModulo = computed(() =>
  (modulos.data.value ?? [])
    .filter((m) => m.ativo || m.id === form.moduloId)
    .map((m) => ({ value: m.id, label: m.descricao })),
)

const filtro = ref('')
const itens = computed(() => {
  const t = filtro.value.trim().toLowerCase()
  const todos = [...(lista.data.value ?? [])]
  if (comModulo.value) todos.sort((a, b) => nomeModulo(a.moduloId).localeCompare(nomeModulo(b.moduloId)))
  return todos.filter(
    (i) => !t || i.descricao.toLowerCase().includes(t) || (i.codigo ?? '').toLowerCase().includes(t) ||
      nomeModulo(i.moduloId).toLowerCase().includes(t),
  )
})

const aberto = ref(false)
const editando = ref<ItemTabela | null>(null)
const form = reactive<DadosItemTabela>({ codigo: '', descricao: '', moduloId: null, ativo: true })
const erro = ref<string | null>(null)

function abrir(item: ItemTabela | null) {
  editando.value = item
  Object.assign(form, {
    codigo: item?.codigo ?? '',
    descricao: item?.descricao ?? '',
    moduloId: item?.moduloId ?? null,
    ativo: item?.ativo ?? true,
  })
  erro.value = null
  aberto.value = true
}

async function enviar() {
  if (!form.descricao.trim()) {
    erro.value = 'Informe a descrição.'
    return
  }
  if (comModulo.value && form.moduloId == null) {
    erro.value = 'Informe o módulo.'
    return
  }
  try {
    await salvar.mutateAsync({
      id: editando.value?.id ?? null,
      versao: editando.value?.versao ?? null,
      tipo: props.tipo,
      dados: { ...form, codigo: form.codigo.trim(), descricao: form.descricao.trim() },
    })
    aberto.value = false
    $q.notify({ message: 'Salvo.', color: 'primary', icon: 'sym_r_check_circle', timeout: 2000 })
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

const colunas = computed(() => colunasOrdenaveis([
  ...(comModulo.value ? [{ name: 'modulo', label: 'Módulo', field: (i: ItemTabela) => nomeModulo(i.moduloId), align: 'left' as const }] : []),
  { name: 'codigo', label: 'Código', field: 'codigo', align: 'left' as const, style: 'width: 140px' },
  { name: 'descricao', label: 'Descrição', field: 'descricao', align: 'left' as const },
  { name: 'situacao', label: 'Situação', field: 'ativo', align: 'left' as const, style: 'width: 120px' },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
]))
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between cabecalho-pagina">
      <div>
        <p class="sobretitulo">Tabelas</p>
        <h1 class="titulo-pagina">{{ config.titulo }}</h1>
      </div>
      <div class="row items-center q-gutter-sm">
        <q-input
          v-model="filtro"
          aria-label="Pesquisar"
          placeholder="Pesquisar"
          outlined
          dense
          clearable
          clear-icon="sym_r_close"
          class="campo-pesquisa"
        >
          <template #prepend><q-icon name="sym_r_search" class="icone-interface" /></template>
        </q-input>
        <q-btn v-if="podeEditar" unelevated color="primary" icon="sym_r_add" label="Adicionar" @click="abrir(null)" />
      </div>
    </header>
    <p v-if="config.explicacao" class="texto-secundario q-mb-none">{{ config.explicacao }}</p>
    <p class="texto-secundario q-mb-none">
      Itens inativos não aparecem para escolher em novos registros, mas continuam nos registros antigos.
    </p>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.isError.value" role="alert" class="aviso aviso--alerta">
      <q-icon name="sym_r_error" />Não foi possível carregar a tabela.
    </p>
    <template v-else-if="lista.data.value">
      <q-table
        class="tabela-grp"
        flat
        bordered
        dense
        :rows="itens"
        :columns="colunas"
        row-key="id"
        hide-bottom
        :pagination="{ rowsPerPage: 0 }"
        :no-data-label="`Nenhum registro. Use “Adicionar” para cadastrar ${config.titulo.toLowerCase()}.`"
      >
        <template #body="{ row: i }: { row: ItemTabela }">
          <q-tr :class="{ 'linha-estornada': !i.ativo }">
            <q-td v-if="comModulo">{{ nomeModulo(i.moduloId) }}</q-td>
            <q-td class="codigo">{{ i.codigo }}</q-td>
            <q-td>{{ i.descricao }}</q-td>
            <q-td>{{ i.ativo ? 'Ativo' : 'Inativo' }}</q-td>
            <q-td class="text-right">
              <q-btn
                v-if="podeEditar"
                flat
                dense
                no-caps
                color="primary"
                icon="sym_r_edit"
                label="Alterar"
                :aria-label="`Alterar ${i.descricao}`"
                @click="abrir(i)"
              />
            </q-td>
          </q-tr>
        </template>
      </q-table>
      <p class="texto-secundario text-caption">{{ itens.length }} de {{ lista.data.value.length }} registros</p>
    </template>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-item">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 id="titulo-item" class="titulo-dialogo">{{ editando ? 'Alterar' : 'Adicionar' }} {{ config.singular }}</h2>
          </q-card-section>
          <q-card-section class="q-gutter-y-md">
            <q-select
              v-if="comModulo"
              v-model="form.moduloId"
              :options="opcoesModulo"
              label="Módulo *"
              emit-value
              map-options
              outlined
              dense
            />
            <q-input v-model="form.codigo" label="Código" outlined dense maxlength="30" hint="Opcional" />
            <q-input v-model="form.descricao" label="Descrição *" outlined dense maxlength="300" :autofocus="!comModulo" />
            <q-checkbox v-if="editando" v-model="form.ativo" label="Ativo" />
            <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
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
.dialogo { width: 100%; max-width: 520px; }
.campo-pesquisa { width: 280px; }
.cabecalho-pagina { gap: 8px; }
</style>
