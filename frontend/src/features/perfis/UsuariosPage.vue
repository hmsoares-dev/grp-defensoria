<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso, useAdministradorGeral } from '../inicio/usuario'
import { type Usuario, useExcluirUsuario, usePerfis, useSalvarUsuario, useUsuarios } from './perfis'

/** Usuários do GRP (login da rede) e os perfis de cada um. */
const $q = useQuasar()
const lista = useUsuarios()
const perfis = usePerfis()
const salvar = useSalvarUsuario()
const excluir = useExcluirUsuario()
const { editar: podeEditar, completo: podeExcluir } = useAcesso('perfis')
const geral = useAdministradorGeral()

const filtro = ref('')
const opcoesPerfis = computed(() =>
  (perfis.data.value ?? []).map((p) => ({
    value: p.id,
    label: p.nome,
    disable: !!p.administradorGeral && !geral.value,
  })),
)
/** Quem é Administrador Geral só pode ser alterado por outro Administrador Geral. */
const idsGeral = computed(() => new Set((perfis.data.value ?? []).filter((p) => p.administradorGeral).map((p) => p.id)))
const protegido = (u: Usuario) => !geral.value && u.perfis.some((p) => idsGeral.value.has(p.id))

const colunas = colunasOrdenaveis([
  { name: 'nome', label: 'Nome', field: 'nome', align: 'left' as const, sortable: true },
  { name: 'login', label: 'Login', field: 'login', align: 'left' as const, sortable: true },
  { name: 'perfis', label: 'Perfis', field: 'perfis', align: 'left' as const },
  { name: 'situacao', label: 'Situação', field: 'ativo', align: 'left' as const },
  { name: 'acoes', label: '', field: 'id', align: 'right' as const },
])

const aberto = ref(false)
const editando = ref<Usuario | null>(null)
const form = reactive({ login: '', nome: '', ativo: true, perfis: [] as number[] })
const erros = reactive<{ login?: string; nome?: string; perfis?: string }>({})
const erro = ref<string | null>(null)

function abrir(u: Usuario | null) {
  editando.value = u
  Object.assign(form, { login: u?.login ?? '', nome: u?.nome ?? '', ativo: u?.ativo ?? true, perfis: u?.perfis.map((p) => p.id) ?? [] })
  Object.assign(erros, { login: undefined, nome: undefined, perfis: undefined })
  erro.value = null
  aberto.value = true
}

async function enviar() {
  erro.value = null
  erros.login = !editando.value && !/^[A-Za-z0-9._@-]{2,100}$/.test(form.login.trim()) ? 'Informe o login da rede, sem espaços' : undefined
  erros.nome = form.nome.trim() ? undefined : 'Informe o nome'
  erros.perfis = form.perfis.length ? undefined : 'Escolha pelo menos um perfil'
  if (erros.login || erros.nome || erros.perfis) return
  try {
    await salvar.mutateAsync({
      id: editando.value?.id ?? null,
      versao: editando.value?.versao ?? null,
      dados: { login: form.login.trim(), nome: form.nome.trim(), ativo: form.ativo, perfis: form.perfis },
    })
    aberto.value = false
    $q.notify({ type: 'positive', message: `Usuário ${form.nome.trim()} salvo.` })
  } catch (e) {
    erro.value = e instanceof ErroApi ? (Object.values(e.campos)[0] ?? e.message) : 'Não foi possível salvar.'
  }
}

function confirmarExclusao(u: Usuario) {
  $q.dialog({
    title: `Excluir o usuário ${u.nome}?`,
    message: 'Ele perde os perfis dados aqui. Para só bloquear o acesso, prefira marcar como inativo.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync(u.id)
      $q.notify({ type: 'positive', message: `Usuário ${u.nome} excluído.` })
    } catch (e) {
      $q.notify({ type: 'negative', message: e instanceof ErroApi ? e.message : 'Não foi possível excluir.' })
    }
  })
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Perfis de acesso</p>
        <h1 class="titulo-pagina">Usuários</h1>
      </div>
      <q-btn v-if="podeEditar" unelevated color="primary" icon="sym_r_person_add" label="Novo usuário" @click="abrir(null)" />
    </header>
    <p class="texto-secundario q-mb-none">
      Quem pode usar o GRP e com quais perfis. O login é o mesmo usado para entrar na rede da Defensoria.
      Usuário inativo não acessa nada.
    </p>

    <q-input v-model="filtro" outlined dense clearable label="Procurar por nome, login ou perfil" class="filtro">
      <template #prepend><q-icon name="sym_r_search" /></template>
    </q-input>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.isError.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar.</p>
    <q-table
      v-else-if="lista.data.value"
      class="tabela-grp"
      flat
      bordered
      dense
      :rows="lista.data.value"
      :columns="colunas"
      row-key="id"
      :filter="filtro"
      :filter-method="(linhas: readonly Usuario[], termo: string) => linhas.filter((u) => `${u.nome} ${u.login} ${u.perfis.map((p) => p.nome).join(' ')}`.toLowerCase().includes(termo.toLowerCase()))"
      hide-bottom
      :pagination="{ rowsPerPage: 0 }"
      no-data-label="Nenhum usuário cadastrado. Use “Novo usuário” para dar acesso a alguém."
      no-results-label="Nenhum usuário encontrado."
    >
      <template #body="{ row: u }: { row: Usuario }">
        <q-tr :class="{ 'linha-estornada': !u.ativo }">
          <q-td>{{ u.nome }}</q-td>
          <q-td class="codigo">{{ u.login }}</q-td>
          <q-td>{{ u.perfis.map((p) => p.nome).join(', ') || 'Nenhum' }}</q-td>
          <q-td>{{ u.ativo ? 'Ativo' : 'Inativo' }}</q-td>
          <q-td class="text-right">
            <q-btn v-if="podeEditar && !protegido(u)" flat dense no-caps color="primary" icon="sym_r_edit" label="Alterar" :aria-label="`Alterar usuário ${u.nome}`" @click="abrir(u)" />
            <q-btn v-if="podeExcluir && !protegido(u)" flat dense round color="negative" icon="sym_r_delete" :aria-label="`Excluir usuário ${u.nome}`" @click="confirmarExclusao(u)" />
          </q-td>
        </q-tr>
      </template>
    </q-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-usuario">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 id="titulo-usuario" class="titulo-dialogo">{{ editando ? 'Alterar usuário' : 'Novo usuário' }}</h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md q-pt-none">
            <q-input
              v-model="form.login"
              class="col-12 col-sm-5"
              label="Login da rede *"
              outlined
              dense
              maxlength="100"
              :readonly="!!editando"
              :hint="editando ? 'O login não muda' : 'Ex.: maria.silva'"
              :error="!!erros.login"
              :error-message="erros.login"
            />
            <q-input v-model="form.nome" class="col-12 col-sm-7" label="Nome *" outlined dense maxlength="150" :error="!!erros.nome" :error-message="erros.nome" />
            <q-select
              v-model="form.perfis"
              class="col-12"
              :options="opcoesPerfis"
              label="Perfis *"
              multiple
              use-chips
              emit-value
              map-options
              outlined
              dense
              hint="Com mais de um perfil, vale o maior nível em cada módulo"
              :error="!!erros.perfis"
              :error-message="erros.perfis"
            />
            <q-toggle v-model="form.ativo" class="col-12" color="primary" label="Ativo (pode usar o GRP)" />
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
.dialogo { width: 100%; max-width: 640px; }
.filtro { max-width: 420px; }
</style>
