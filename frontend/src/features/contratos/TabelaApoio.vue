<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useUsuarioAtual } from '../inicio/usuario'
import { type ItemApoio, TIPOS_APOIO, type TipoItemApoio, useAlterarItemApoio, useIncluirItemApoio, useItensApoio } from './contratos'

/** Lista de apoio do contrato (centros de custo, modalidades...). Incluir e alterar: Gestor/Administrador. */
const props = defineProps<{ tipo: TipoItemApoio }>()
const $q = useQuasar()

const config = computed(() => TIPOS_APOIO[props.tipo])
const lista = useItensApoio(() => props.tipo)
const incluir = useIncluirItemApoio()
const alterar = useAlterarItemApoio()
const usuario = useUsuarioAtual()
const podeEditar = computed(() =>
  (usuario.data.value?.perfis ?? []).some((p) => p === 'GESTOR' || p === 'ADMINISTRADOR'),
)

const aberto = ref(false)
const editando = ref<ItemApoio | null>(null)
const descricao = ref('')
const ativo = ref(true)
const erro = ref<string | null>(null)

function abrir(item: ItemApoio | null) {
  editando.value = item
  descricao.value = item?.descricao ?? ''
  ativo.value = item?.ativo ?? true
  erro.value = null
  aberto.value = true
}

async function salvar() {
  if (!descricao.value.trim()) {
    erro.value = 'Informe a descrição.'
    return
  }
  try {
    if (editando.value) {
      await alterar.mutateAsync({ id: editando.value.id, descricao: descricao.value.trim(), ativo: ativo.value })
    } else {
      await incluir.mutateAsync({ tipo: props.tipo, descricao: descricao.value.trim() })
    }
    aberto.value = false
    $q.notify({ message: 'Salvo.', color: 'primary', icon: 'sym_r_check_circle', timeout: 2000 })
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

const colunas = [
  { name: 'descricao', label: 'Descrição', field: 'descricao', align: 'left' as const },
  { name: 'situacao', label: 'Situação', field: 'ativo', align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
]
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Contratos › Cadastros</p>
        <h1 class="titulo-pagina">{{ config.titulo }}</h1>
      </div>
      <q-btn v-if="podeEditar" unelevated color="primary" icon="sym_r_add" label="Adicionar" @click="abrir(null)" />
    </header>
    <p class="texto-secundario q-mb-none">
      Itens inativos não aparecem para escolher em novos contratos, mas continuam nos contratos antigos.
    </p>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.data.value?.length === 0" class="texto-secundario">Nenhum item cadastrado.</p>
    <q-table
      v-else-if="lista.data.value"
      class="tabela-grp"
      flat
      bordered
      dense
      :rows="lista.data.value"
      :columns="colunas"
      row-key="id"
      hide-bottom
      :pagination="{ rowsPerPage: 0 }"
    >
      <template #body="{ row: i }: { row: ItemApoio }">
        <q-tr :class="{ 'linha-estornada': !i.ativo }">
          <q-td>{{ i.descricao }}</q-td>
          <q-td>{{ i.ativo ? 'Ativo' : 'Inativo' }}</q-td>
          <q-td class="text-right">
            <q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_edit" label="Alterar" @click="abrir(i)" />
          </q-td>
        </q-tr>
      </template>
    </q-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-apoio">
        <q-form novalidate @submit.prevent="salvar">
          <q-card-section>
            <h2 id="titulo-apoio" class="titulo-dialogo">{{ editando ? 'Alterar' : 'Adicionar' }} {{ config.singular }}</h2>
          </q-card-section>
          <q-card-section class="q-gutter-y-md">
            <q-input v-model="descricao" label="Descrição *" outlined dense maxlength="300" autofocus />
            <q-checkbox v-if="editando" v-model="ativo" label="Ativo" />
            <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
          </q-card-section>
          <q-card-actions align="right" class="q-pa-md">
            <q-btn v-close-popup outline color="primary" label="Cancelar" />
            <q-btn type="submit" unelevated color="primary" label="Salvar" :loading="incluir.isPending.value || alterar.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 520px; }
</style>
