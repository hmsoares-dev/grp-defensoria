<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref, watch } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso, useUsuarioAtual } from '../inicio/usuario'
import { baixarArquivo } from '../obras/obras'
import {
  diasAtras,
  type EventoAuditoria,
  type FiltroAuditoria,
  filtroVazio,
  formatarDataHora,
  ICONES_TIPO,
  parametros,
  TIPOS_SENSIVEIS,
  useEventos,
  useFiltrosAuditoria,
} from './auditoria'

/**
 * Painel de Auditoria Unificada: tudo o que mudou no GRP (inclusões, alterações, estornos, exclusões
 * e mudanças de perfil e acesso), de todos os módulos, para o Controle Interno e a Corregedoria.
 */
const $q = useQuasar()
const usuario = useUsuarioAtual()
const podeVer = useAcesso('auditoria').consultar
const opcoes = useFiltrosAuditoria()

const filtro = reactive<FiltroAuditoria>({ ...filtroVazio(), de: diasAtras(30) })
const pagina = ref(0)
const consulta = computed(() => ({ ...filtro, modulos: [...filtro.modulos], tipos: [...filtro.tipos] }))
const eventos = useEventos(consulta, pagina)
watch(consulta, () => (pagina.value = 0))

const dados = computed(() => eventos.data.value)
const totalPaginas = computed(() => (dados.value ? Math.max(1, Math.ceil(dados.value.total / dados.value.tamanho)) : 1))
const paginaAtual = computed({ get: () => pagina.value + 1, set: (n: number) => (pagina.value = n - 1) })

const opcoesModulo = computed(() => (opcoes.data.value?.modulos ?? []).map((m) => ({ value: m.codigo, label: m.nome })))
const opcoesTipo = computed(() => (opcoes.data.value?.tipos ?? []).map((t) => ({ value: t.codigo, label: t.nome })))
const usuariosConhecidos = computed(() => opcoes.data.value?.usuarios ?? [])
const sugestoesUsuario = ref<string[]>([])

function filtrarUsuarios(texto: string, atualizar: (fn: () => void) => void) {
  atualizar(() => {
    const t = texto.toLowerCase()
    sugestoesUsuario.value = usuariosConhecidos.value.filter((u) => u.toLowerCase().includes(t))
  })
}

function escolherUsuario(valor: string | null) {
  filtro.usuario = valor ?? ''
}

const periodos = [
  { rotulo: 'Hoje', dias: 0 },
  { rotulo: '7 dias', dias: 7 },
  { rotulo: '30 dias', dias: 30 },
  { rotulo: '12 meses', dias: 365 },
]

function usarPeriodo(dias: number) {
  filtro.de = diasAtras(dias)
  filtro.ate = ''
}

function periodoAtivo(dias: number) {
  return filtro.de === diasAtras(dias) && !filtro.ate
}

function limpar() {
  Object.assign(filtro, filtroVazio())
}

const periodoInvalido = computed(() => !!filtro.de && !!filtro.ate && filtro.ate < filtro.de)

const abertos = ref(new Set<number>())
function alternar(id: number) {
  const s = new Set(abertos.value)
  if (s.has(id)) s.delete(id)
  else s.add(id)
  abertos.value = s
}

const exportando = ref(false)
async function exportar() {
  exportando.value = true
  try {
    await baixarArquivo(`/auditoria/eventos.csv?${parametros(filtro)}`, 'auditoria-grp.csv')
  } catch (e) {
    $q.notify({ type: 'negative', message: e instanceof ErroApi ? e.message : 'Não foi possível exportar.' })
  } finally {
    exportando.value = false
  }
}

function sensivel(e: EventoAuditoria) {
  return TIPOS_SENSIVEIS.includes(e.tipo)
}

const colunas = colunasOrdenaveis([
  { name: 'abrir', label: '', field: 'id', align: 'left' as const },
  { name: 'ocorridoEm', label: 'Data e hora', field: 'ocorridoEm', align: 'left' as const },
  { name: 'usuario', label: 'Usuário', field: 'usuario', align: 'left' as const },
  { name: 'modulo', label: 'Módulo', field: 'moduloNome', align: 'left' as const },
  { name: 'tipo', label: 'Tipo', field: 'tipoNome', align: 'left' as const },
  { name: 'registro', label: 'Registro', field: 'descricao', align: 'left' as const },
  { name: 'motivo', label: 'Motivo', field: 'motivo', align: 'left' as const },
])
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between q-col-gutter-md">
      <div class="col-12 col-md">
        <p class="sobretitulo">Controle Interno e Corregedoria</p>
        <h1 class="titulo-pagina">Painel de Auditoria Unificada</h1>
        <p class="texto-secundario q-mb-none">
          Tudo o que foi incluído, alterado, estornado ou excluído no GRP, em todos os módulos, e as mudanças de perfil e
          de acesso dos usuários. Cada linha mostra quem fez, quando e o valor antes e depois.
        </p>
      </div>
      <div v-if="podeVer" class="col-12 col-md-auto">
        <q-btn
          outline
          color="primary"
          icon="sym_r_download"
          label="Exportar planilha"
          :loading="exportando"
          :disable="periodoInvalido"
          @click="exportar"
        />
      </div>
    </header>

    <p v-if="usuario.data.value && !podeVer" class="texto-alerta">
      Seu perfil não tem acesso ao Painel de Auditoria. Peça ao Administrador o perfil Controle Interno e Corregedoria.
    </p>

    <template v-else>
      <q-card flat bordered class="filtros">
        <q-card-section class="q-gutter-y-sm">
          <div class="row q-col-gutter-sm">
            <q-select
              :model-value="filtro.usuario || null"
              class="col-12 col-sm-6 col-md-3"
              label="Usuário"
              :options="sugestoesUsuario"
              use-input
              hide-selected
              fill-input
              input-debounce="0"
              new-value-mode="add-unique"
              clearable
              outlined
              dense
              @filter="filtrarUsuarios"
              @update:model-value="escolherUsuario"
              @input-value="(v: string) => (filtro.usuario = v)"
            >
              <template #prepend><q-icon name="sym_r_person_search" /></template>
            </q-select>
            <q-input v-model="filtro.de" class="col-6 col-sm-3 col-md-2" type="date" stack-label label="De" outlined dense />
            <q-input
              v-model="filtro.ate"
              class="col-6 col-sm-3 col-md-2"
              type="date"
              stack-label
              label="Até"
              outlined
              dense
              :error="periodoInvalido"
              error-message="Antes da data inicial"
            />
            <q-select
              v-model="filtro.modulos"
              class="col-12 col-sm-6 col-md-3"
              label="Módulo"
              :options="opcoesModulo"
              emit-value
              map-options
              multiple
              use-chips
              clearable
              outlined
              dense
            />
            <q-select
              v-model="filtro.tipos"
              class="col-12 col-sm-6 col-md-2"
              label="Tipo"
              :options="opcoesTipo"
              emit-value
              map-options
              multiple
              clearable
              outlined
              dense
            />
          </div>
          <div class="row items-center q-col-gutter-sm">
            <q-input
              v-model="filtro.texto"
              class="col-12 col-md-5"
              label="Procurar (registro, motivo, campo ou valor)"
              debounce="400"
              clearable
              outlined
              dense
              @clear="filtro.texto = ''"
            >
              <template #prepend><q-icon name="sym_r_search" /></template>
            </q-input>
            <div class="col-12 col-md row items-center q-gutter-xs">
              <span class="texto-secundario q-mr-xs">Período:</span>
              <q-btn
                v-for="p in periodos"
                :key="p.rotulo"
                :label="p.rotulo"
                size="sm"
                no-caps
                :outline="!periodoAtivo(p.dias)"
                :unelevated="periodoAtivo(p.dias)"
                color="primary"
                @click="usarPeriodo(p.dias)"
              />
              <q-space />
              <q-btn flat no-caps color="primary" icon="sym_r_filter_alt_off" label="Limpar filtros" @click="limpar" />
            </div>
          </div>
        </q-card-section>
      </q-card>

      <p v-if="eventos.isPending.value" class="texto-secundario">Carregando…</p>
      <p v-else-if="eventos.error.value" class="texto-alerta">Não foi possível carregar: {{ eventos.error.value.message }}</p>

      <template v-if="dados">
        <p class="texto-secundario q-mb-none">{{ dados.total.toLocaleString('pt-BR') }} evento(s) encontrado(s)</p>
        <p v-if="dados.itens.length === 0" class="vazio">Nenhum evento com estes filtros.</p>

        <q-table
          v-else
          class="tabela-grp"
          flat
          bordered
          dense
          :rows="dados.itens"
          :columns="colunas"
          row-key="id"
          :pagination="{ rowsPerPage: 0 }"
          hide-bottom
        >
          <template #body="{ row: e }: { row: EventoAuditoria }">
            <q-tr :class="{ sensivel: sensivel(e) }">
              <q-td auto-width>
                <q-btn
                  v-if="e.alteracoes.length"
                  flat
                  round
                  dense
                  size="sm"
                  color="primary"
                  :icon="abertos.has(e.id) ? 'sym_r_expand_less' : 'sym_r_expand_more'"
                  :aria-label="abertos.has(e.id) ? 'Esconder os campos' : 'Ver os campos alterados'"
                  @click="alternar(e.id)"
                />
              </q-td>
              <q-td class="text-no-wrap">{{ formatarDataHora(e.ocorridoEm) }}</q-td>
              <q-td class="text-no-wrap">{{ e.usuario }}</q-td>
              <q-td>{{ e.moduloNome }}</q-td>
              <q-td class="text-no-wrap">
                <span class="tipo" :class="`tipo-${e.tipo.toLowerCase()}`">
                  <q-icon :name="ICONES_TIPO[e.tipo]" size="18px" />
                  {{ e.tipoNome }}
                </span>
              </q-td>
              <q-td class="registro">
                {{ e.descricao }}
                <span v-if="e.origem === 'HISTORICO'" class="texto-secundario" title="Recuperado dos registros antigos ao criar a trilha">
                  (histórico)
                </span>
              </q-td>
              <q-td class="motivo">{{ e.motivo }}</q-td>
            </q-tr>
            <q-tr v-if="abertos.has(e.id)" class="detalhe">
              <q-td colspan="7">
                <table class="campos">
                  <thead>
                    <tr><th>Campo</th><th>Antes</th><th>Depois</th></tr>
                  </thead>
                  <tbody>
                    <tr v-for="a in e.alteracoes" :key="a.campo">
                      <td>{{ a.campo }}</td>
                      <td class="antes">{{ a.antes ?? '—' }}</td>
                      <td class="depois">{{ a.depois ?? '—' }}</td>
                    </tr>
                  </tbody>
                </table>
              </q-td>
            </q-tr>
          </template>
        </q-table>

        <nav v-if="totalPaginas > 1" class="row justify-end" aria-label="Paginação">
          <q-pagination v-model="paginaAtual" :max="totalPaginas" :max-pages="7" direction-links boundary-links color="primary" />
        </nav>
      </template>
    </template>
  </section>
</template>

<style scoped>
.filtros { border-radius: 8px; }
.registro { white-space: normal; min-width: 16rem; }
.motivo { white-space: normal; min-width: 12rem; }
.tipo { display: inline-flex; align-items: center; gap: 4px; }
.tipo .q-icon { color: var(--grp-interface); }
.tipo-estorno, .tipo-exclusao_logica, .tipo-exclusao { color: var(--grp-alerta); font-weight: 600; }
.tipo-estorno .q-icon, .tipo-exclusao_logica .q-icon, .tipo-exclusao .q-icon { color: var(--grp-alerta); }
.tipo-acesso { color: var(--grp-primario); font-weight: 600; }
.detalhe td { background: var(--grp-fundo-creme); }
.campos { border-collapse: collapse; table-layout: fixed; width: calc(100% - 32px); max-width: 64rem; margin: 4px 0 8px 32px; }
.campos th:first-child { width: 28%; }
.campos th, .campos td { text-align: left; padding: 4px 8px; border-bottom: 1px solid var(--grp-borda); white-space: normal; vertical-align: top; }
.campos th { font-weight: 600; }
.campos .antes { color: var(--grp-texto-secundario); text-decoration: line-through; text-decoration-color: var(--grp-borda); }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
