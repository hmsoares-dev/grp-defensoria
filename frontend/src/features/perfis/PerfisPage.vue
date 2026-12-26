<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi, simularPerfil } from '../../api/cliente'
import { type Nivel, useAcesso, useUsuarioAtual } from '../inicio/usuario'
import { type Area, type DadosPerfil, NIVEIS, NOME_NIVEL, type Perfil, useCatalogoAcesso, useExcluirPerfil, usePerfis, useSalvarPerfil } from './perfis'

/** Perfis de acesso: para cada módulo ou tarefa, sem acesso ou um dos três níveis. */
const $q = useQuasar()
const lista = usePerfis()
const catalogo = useCatalogoAcesso()
const salvar = useSalvarPerfil()
const excluir = useExcluirPerfil()
const usuario = useUsuarioAtual()
const { editar: podeEditar, completo: podeExcluir } = useAcesso('perfis')

/** Módulos com as suas tarefas logo abaixo, na ordem do catálogo. */
const linhas = computed(() => {
  const areas = catalogo.data.value?.areas ?? []
  return areas.filter((a) => !a.modulo).flatMap((m) => [m, ...areas.filter((t) => t.modulo === m.chave)])
})
const nomeArea = computed(() => new Map((catalogo.data.value?.areas ?? []).map((a) => [a.chave, a.nome])))

const SEM = 'SEM'
type Escolha = Nivel | typeof SEM
const OPCOES: { valor: Escolha; nome: string }[] = [{ valor: SEM, nome: 'Sem acesso' }, ...NIVEIS.map((n) => ({ valor: n.codigo, nome: n.nome }))]

const aberto = ref(false)
const editando = ref<Perfil | null>(null)
const somenteLeitura = computed(() => !podeEditar.value || !!editando.value?.acessoTotal)
const form = reactive({ nome: '', descricao: '', codigo: '' })
const escolhas = ref<Record<string, Escolha>>({})
const erro = ref<string | null>(null)
const erroNome = ref<string | null>(null)

function abrir(p: Perfil | null, copia = false) {
  editando.value = copia ? null : p
  form.nome = copia && p ? `${p.nome} (cópia)` : (p?.nome ?? '')
  form.descricao = p?.descricao ?? ''
  form.codigo = copia ? '' : (p?.codigo ?? '')
  escolhas.value = Object.fromEntries(linhas.value.map((a) => [a.chave, p?.acessos[a.chave] ?? SEM]))
  erro.value = null
  erroNome.value = null
  aberto.value = true
}

/** Marca o mesmo nível em todos os módulos (as tarefas ficam como estão). */
function marcarTodos(valor: Escolha) {
  for (const a of linhas.value) if (!a.modulo) escolhas.value[a.chave] = valor
}

async function enviar() {
  erro.value = null
  erroNome.value = form.nome.trim() ? null : 'Informe o nome do perfil'
  const acessos = Object.fromEntries(
    Object.entries(escolhas.value).filter(([, v]) => v !== SEM),
  ) as Record<string, Nivel>
  if (!erroNome.value && Object.keys(acessos).length === 0) erro.value = 'Dê acesso a pelo menos um módulo ou tarefa.'
  if (erroNome.value || erro.value) return
  const dados: DadosPerfil = { nome: form.nome.trim(), descricao: form.descricao.trim(), codigo: form.codigo.trim(), acessos }
  try {
    await salvar.mutateAsync({ id: editando.value?.id ?? null, versao: editando.value?.versao ?? null, dados })
    aberto.value = false
    $q.notify({ type: 'positive', message: `Perfil ${dados.nome} salvo.` })
  } catch (e) {
    erro.value = e instanceof ErroApi ? (Object.values(e.campos)[0] ?? e.message) : 'Não foi possível salvar.'
  }
}

function confirmarExclusao(p: Perfil) {
  $q.dialog({
    title: `Excluir o perfil ${p.nome}?`,
    message: 'O perfil deixa de existir. Esta ação não pode ser desfeita.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync(p.id)
      $q.notify({ type: 'positive', message: `Perfil ${p.nome} excluído.` })
    } catch (e) {
      $q.notify({ type: 'negative', message: e instanceof ErroApi ? e.message : 'Não foi possível excluir.' })
    }
  })
}

/** Só no computador local: ver o GRP como este perfil, para conferir o que ele enxerga. */
function verComo(p: Perfil) {
  simularPerfil(p.id)
  window.location.assign('/')
}

function resumo(p: Perfil): { area: string; nivel: string; tarefa: boolean }[] {
  return linhas.value
    .filter((a: Area) => p.acessos[a.chave])
    .map((a) => ({ area: nomeArea.value.get(a.chave) ?? a.chave, nivel: NOME_NIVEL[p.acessos[a.chave]], tarefa: !!a.modulo }))
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Perfis de acesso</p>
        <h1 class="titulo-pagina">Perfis</h1>
      </div>
      <q-btn v-if="podeEditar" unelevated color="primary" icon="sym_r_add" label="Novo perfil" @click="abrir(null)" />
    </header>
    <p class="texto-secundario q-mb-none">
      Cada perfil diz o que pode ser feito em cada módulo e em cada tarefa do GRP. Há três níveis:
      <strong>apenas consulta</strong>; <strong>consulta, inclusão e alteração</strong>; e <strong>acesso completo</strong>
      (também exclui, aprova e desfaz). Um usuário pode ter mais de um perfil: vale o maior nível.
    </p>

    <p v-if="lista.isPending.value || catalogo.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.isError.value || catalogo.isError.value" role="alert" class="aviso aviso--alerta">
      <q-icon name="sym_r_error" />Não foi possível carregar os perfis.
    </p>
    <div v-else class="perfis">
      <q-card v-for="p in lista.data.value" :key="p.id" flat bordered class="perfil">
        <q-card-section>
          <div class="row items-start justify-between no-wrap q-gutter-x-sm">
            <div>
              <h2 class="perfil__nome">
                <q-icon :name="p.administradorGeral ? 'sym_r_key' : p.acessoTotal ? 'sym_r_shield_person' : 'sym_r_badge'" class="icone-interface q-mr-xs" />{{ p.nome }}
              </h2>
              <p v-if="p.descricao" class="texto-secundario q-mb-xs">{{ p.descricao }}</p>
              <p class="texto-secundario q-mb-none">
                {{ p.usuarios === 1 ? '1 usuário' : `${p.usuarios} usuários` }}<template v-if="p.codigo"> · grupo no login: <span class="codigo">{{ p.codigo }}</span></template>
              </p>
            </div>
          </div>
          <p v-if="p.acessoTotal" class="q-mt-sm q-mb-none"><strong>Acesso completo a tudo</strong>, inclusive aos módulos que forem criados depois.
            <template v-if="p.administradorGeral">
              Também libera, com justificativa, o que as regras impedem para os outros perfis: pagar sem ateste, excluir ou
              mudar empenho, mês fechado e outras. Só um Administrador Geral dá ou tira este perfil.
            </template>
          </p>
          <ul v-else class="perfil__acessos">
            <li v-for="r in resumo(p)" :key="r.area" :class="{ 'perfil__tarefa': r.tarefa }">
              <span>{{ r.area }}</span><span class="perfil__nivel">{{ r.nivel }}</span>
            </li>
          </ul>
        </q-card-section>
        <q-card-actions class="q-px-md q-pb-md">
          <q-btn
            flat
            dense
            no-caps
            color="primary"
            :icon="podeEditar && !p.acessoTotal ? 'sym_r_edit' : 'sym_r_visibility'"
            :label="podeEditar && !p.acessoTotal ? 'Alterar' : 'Ver'"
            :aria-label="`${podeEditar && !p.acessoTotal ? 'Alterar' : 'Ver'} perfil ${p.nome}`"
            @click="abrir(p)"
          />
          <q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_content_copy" label="Copiar" :aria-label="`Copiar perfil ${p.nome}`" @click="abrir(p, true)" />
          <q-btn
            v-if="usuario.data.value?.simulacaoDisponivel && (!p.acessoTotal || p.administradorGeral)"
            flat
            dense
            no-caps
            color="primary"
            icon="sym_r_preview"
            label="Ver o GRP como este perfil"
            @click="verComo(p)"
          />
          <q-space />
          <q-btn
            v-if="podeExcluir && !p.acessoTotal"
            flat
            dense
            round
            color="negative"
            icon="sym_r_delete"
            :aria-label="`Excluir perfil ${p.nome}`"
            @click="confirmarExclusao(p)"
          >
            <q-tooltip>Excluir</q-tooltip>
          </q-btn>
        </q-card-actions>
      </q-card>
    </div>

    <q-dialog v-model="aberto" maximized-on-mobile>
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-perfil">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 id="titulo-perfil" class="titulo-dialogo">
              {{ somenteLeitura ? 'Perfil' : editando ? 'Alterar perfil' : 'Novo perfil' }}{{ somenteLeitura ? ` ${form.nome}` : '' }}
            </h2>
            <p v-if="editando?.acessoTotal" class="aviso q-mb-none">
              <q-icon name="sym_r_info" />O perfil {{ editando.nome }} tem acesso completo a tudo e não pode ser alterado nem excluído.
            </p>
          </q-card-section>
          <q-card-section v-if="!somenteLeitura" class="row q-col-gutter-md q-pt-none">
            <q-input v-model="form.nome" class="col-12 col-sm-6" label="Nome do perfil *" outlined dense maxlength="80" :error="!!erroNome" :error-message="erroNome ?? undefined" />
            <q-input
              v-model="form.codigo"
              class="col-12 col-sm-6"
              label="Grupo no login (opcional)"
              outlined
              dense
              maxlength="40"
              hint="Nome do grupo da rede (AD) que dá este perfil automaticamente"
            />
            <q-input v-model="form.descricao" class="col-12" label="Descrição" outlined dense maxlength="300" />
          </q-card-section>

          <q-card-section class="q-pt-none">
            <div v-if="!somenteLeitura" class="row items-center q-gutter-sm q-mb-sm">
              <span class="texto-secundario">Marcar em todos os módulos:</span>
              <q-btn v-for="o in OPCOES" :key="o.valor" outline dense no-caps color="primary" size="sm" :label="o.nome" @click="marcarTodos(o.valor)" />
            </div>
            <div class="matriz-rolagem">
              <table class="matriz">
                <caption class="sr-only">Nível de acesso em cada módulo e tarefa</caption>
                <thead>
                  <tr>
                    <th scope="col" class="matriz__area">Módulo ou tarefa</th>
                    <th v-for="o in OPCOES" :key="o.valor" scope="col">{{ o.nome }}</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="a in linhas" :key="a.chave" :class="{ 'matriz__tarefa': a.modulo }">
                    <th scope="row" class="matriz__area">
                      <span class="matriz__nome">{{ a.modulo ? `Tarefa: ${a.nome}` : a.nome }}</span>
                      <span class="matriz__descricao">{{ a.descricao }}</span>
                    </th>
                    <td v-for="o in OPCOES" :key="o.valor">
                      <q-radio
                        v-model="escolhas[a.chave]"
                        :val="o.valor"
                        :disable="somenteLeitura"
                        dense
                        color="primary"
                        :aria-label="`${a.nome}: ${o.nome}`"
                      />
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
            <p v-if="erro" role="alert" class="aviso aviso--alerta q-mt-md"><q-icon name="sym_r_error" />{{ erro }}</p>
          </q-card-section>
          <q-card-actions align="right" class="q-pa-md">
            <q-btn v-close-popup outline color="primary" :label="somenteLeitura ? 'Fechar' : 'Cancelar'" />
            <q-btn v-if="!somenteLeitura" type="submit" unelevated color="primary" label="Salvar" :loading="salvar.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.perfis {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: 16px;
}
.perfil { display: flex; flex-direction: column; justify-content: space-between; }
.perfil__nome { font-size: 1.15rem; font-weight: 600; margin: 0 0 4px; display: flex; align-items: center; }
.perfil__acessos { list-style: none; padding: 0; margin: 12px 0 0; }
.perfil__acessos li { display: flex; justify-content: space-between; gap: 12px; padding: 3px 0; border-bottom: 1px solid var(--grp-divisoria); }
.perfil__tarefa { padding-left: 16px !important; font-size: 0.92em; }
.perfil__nivel { font-weight: 600; text-align: right; }
.dialogo { width: 100%; max-width: 1000px; }
.matriz-rolagem { overflow-x: auto; }
.matriz { width: 100%; border-collapse: collapse; }
.matriz th, .matriz td { padding: 6px 8px; border-bottom: 1px solid var(--grp-divisoria); text-align: center; }
.matriz thead th { font-weight: 600; font-size: 0.9em; vertical-align: bottom; }
.matriz__area { text-align: left !important; min-width: 260px; }
.matriz__nome { display: block; font-weight: 600; }
.matriz__descricao { display: block; font-weight: 400; font-size: 0.85em; color: var(--grp-texto-secundario); }
.matriz__tarefa .matriz__area { padding-left: 28px; }
.matriz__tarefa .matriz__nome { font-weight: 500; }
.sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
</style>
