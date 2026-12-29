<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useAcesso } from '../inicio/usuario'
import { formatarData, hojeIso } from '../receita/formato'
import { opcoesUnidade, useUnidades } from '../unidades/unidades'
import {
  type DadosResponsavel,
  opcoesApoio,
  PAPEIS,
  PAPEIS_AJUDA,
  type PapelResponsavel,
  type Responsavel,
  useExcluirResponsavel,
  useItensApoio,
  useResponsaveis,
  useSalvarResponsavel,
} from './contratos'

const props = defineProps<{ contratoId: number }>()
const $q = useQuasar()
const { editar: podeEditar, completo: podeExcluir } = useAcesso('contratos')

const lista = useResponsaveis(() => props.contratoId)
const centros = useItensApoio('CENTRO_CUSTO')
const unidades = useUnidades()
const salvar = useSalvarResponsavel(() => props.contratoId)
const excluir = useExcluirResponsavel(() => props.contratoId)

const ORDEM: PapelResponsavel[] = ['GESTOR', 'FISCAL_TECNICO', 'FISCAL_ADMINISTRATIVO', 'FISCAL_SETORIAL']
const ordenar = (a: Responsavel, b: Responsavel) =>
  ORDEM.indexOf(a.papel) - ORDEM.indexOf(b.papel) ||
  Number(a.substituto) - Number(b.substituto) ||
  (b.dataInicio ?? '').localeCompare(a.dataInicio ?? '')
const vigentes = computed(() => (lista.data.value ?? []).filter((r) => r.vigente).sort(ordenar))
const anteriores = computed(() => (lista.data.value ?? []).filter((r) => !r.vigente).sort(ordenar))
const mostrarHistorico = ref(false)

/** Avisos de designação que faltam hoje (não bloqueiam). */
const faltando = computed(() => {
  if (!lista.data.value) return []
  const f: string[] = []
  if (!vigentes.value.some((r) => r.papel === 'GESTOR' && !r.substituto)) f.push('gestor')
  if (!vigentes.value.some((r) => r.papel !== 'GESTOR')) f.push('fiscal')
  return f
})

/** Mesma pessoa como gestor e fiscal ao mesmo tempo (segregação de funções, art. 7º, §1º): só aviso. */
const acumulos = computed(() => {
  const porPessoa = new Map<string, Set<string>>()
  for (const r of vigentes.value) {
    const chave = (r.identificacao || r.nome).trim().toLowerCase()
    porPessoa.set(chave, (porPessoa.get(chave) ?? new Set()).add(r.papel === 'GESTOR' ? 'gestor' : 'fiscal'))
  }
  return vigentes.value
    .filter((r) => (porPessoa.get((r.identificacao || r.nome).trim().toLowerCase())?.size ?? 0) > 1)
    .map((r) => r.nome)
    .filter((n, i, a) => a.indexOf(n) === i)
})

const aberto = ref(false)
const editandoId = ref<number | null>(null)
const editandoVersao = ref<string | null>(null)
const form = reactive<DadosResponsavel>({
  papel: 'GESTOR',
  substituto: false,
  nome: '',
  identificacao: null,
  centroCustoId: null,
  unidadeId: null,
  atoDesignacao: null,
  dataInicio: null,
  dataPublicacao: null,
  dataFim: null,
})
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

function abrir(r: Responsavel | null) {
  editandoId.value = r?.id ?? null
  editandoVersao.value = r?.versao ?? null
  Object.assign(form, {
    papel: r?.papel ?? 'GESTOR',
    substituto: r?.substituto ?? false,
    nome: r?.nome ?? '',
    identificacao: r?.identificacao ?? null,
    centroCustoId: r?.centroCusto?.id ?? null,
    unidadeId: r?.unidadeId ?? null,
    atoDesignacao: r?.atoDesignacao ?? null,
    dataInicio: r?.dataInicio ?? r?.dataPublicacao ?? (r ? null : hojeIso()),
    dataPublicacao: r?.dataPublicacao ?? null,
    dataFim: r?.dataFim ?? null,
  })
  erros.value = {}
  erroGeral.value = null
  aberto.value = true
}

async function enviar() {
  const e: Record<string, string> = {}
  if (!form.nome.trim()) e.nome = 'Informe o nome'
  if (!form.dataInicio) e.dataInicio = 'Informe o início da designação'
  if (form.dataInicio && form.dataFim && form.dataFim < form.dataInicio) e.dataFim = 'Não pode ser anterior ao início'
  erros.value = e
  if (Object.keys(e).length) return
  try {
    await salvar.mutateAsync({ id: editandoId.value, versao: editandoVersao.value, dados: { ...form, nome: form.nome.trim() } })
    aberto.value = false
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar. Tente novamente.'
  }
}

function confirmarExclusao(r: Responsavel) {
  $q.dialog({
    title: `Retirar ${r.descricaoPapel.toLowerCase()}?`,
    message:
      `${r.nome} deixará de constar deste contrato, inclusive no histórico. Se a pessoa só deixou a função, ` +
      'use "Alterar" e informe o fim da designação.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Retirar', unelevated: true, color: 'negative' },
  }).onOk(() =>
    excluir.mutate(r.id, {
      onError: (err) => $q.notify({ type: 'negative', message: err instanceof ErroApi ? err.message : 'Não foi possível retirar.' }),
    }),
  )
}

const colunas = colunasOrdenaveis([
  { name: 'papel', label: 'Função', field: 'descricaoPapel', align: 'left' as const },
  { name: 'nome', label: 'Servidor', field: 'nome', align: 'left' as const },
  { name: 'ato', label: 'Ato de designação', field: 'atoDesignacao', align: 'left' as const },
  { name: 'periodo', label: 'Período da designação', field: 'dataInicio', align: 'left' as const },
  { name: 'unidade', label: 'Unidade', field: 'unidade', align: 'left' as const },
  { name: 'centro', label: 'Centro de custo', field: (r: Responsavel) => r.centroCusto?.descricao, align: 'left' as const },
  { name: 'alterado', label: 'Alterado por/data', field: 'alteradoEm', align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])

function periodo(r: Responsavel) {
  const de = r.dataInicio ? formatarData(r.dataInicio) : 'sem início'
  return r.dataFim ? `${de} a ${formatarData(r.dataFim)}` : `desde ${de}`
}
</script>

<template>
  <div class="q-gutter-y-md">
    <div class="row justify-between items-center q-col-gutter-sm">
      <p class="texto-secundario q-mb-none col">
        Gestor e fiscais designados para o contrato, cada um com o período da designação. Para trocar alguém, informe
        o fim da designação atual e inclua o novo servidor: o anterior fica no histórico.
      </p>
      <q-btn v-if="podeEditar" unelevated color="primary" icon="sym_r_add" label="Designar gestor/fiscal" @click="abrir(null)" />
    </div>

    <p v-if="faltando.length" role="status" class="aviso aviso--alerta">
      <q-icon name="sym_r_warning" />Sem {{ faltando.join(' nem ') }} designado hoje. A Lei 14.133/2021 (art. 117) exige
      acompanhamento e fiscalização por servidores designados.
    </p>
    <p v-if="acumulos.length" role="status" class="aviso">
      <q-icon name="sym_r_info" />{{ acumulos.join(', ') }} aparece como gestor e fiscal ao mesmo tempo. Confira a
      segregação de funções (art. 7º, §1º).
    </p>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.data.value?.length === 0" class="texto-secundario">Nenhum gestor ou fiscal designado.</p>
    <template v-else-if="lista.data.value">
      <h2 class="titulo-secao">Designados hoje</h2>
      <p v-if="!vigentes.length" class="texto-secundario">Nenhuma designação vale hoje.</p>
      <q-table
        v-else
        class="tabela-grp"
        flat
        bordered
        dense
        :rows="vigentes"
        :columns="colunas"
        row-key="id"
        hide-bottom
        :pagination="{ rowsPerPage: 0 }"
      >
        <template #body="{ row: r }: { row: Responsavel }">
          <q-tr>
            <q-td>{{ r.descricaoPapel }}</q-td>
            <q-td>
              {{ r.nome }} <span v-if="r.identificacao" class="texto-secundario codigo">{{ r.identificacao }}</span>
            </q-td>
            <q-td>{{ r.atoDesignacao ?? '—' }}</q-td>
            <q-td>{{ periodo(r) }}</q-td>
            <q-td class="quebra">{{ r.unidade ?? '—' }}</q-td>
            <q-td>{{ r.centroCusto?.descricao ?? '—' }}</q-td>
            <q-td class="texto-secundario">{{ r.alteradoPor }} · {{ formatarData(r.alteradoEm.slice(0, 10)) }}</q-td>
            <q-td class="text-right">
              <q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_edit" label="Alterar" @click="abrir(r)" />
              <q-btn
                v-if="podeExcluir"
                flat
                dense
                no-caps
                color="primary"
                icon="sym_r_person_remove"
                label="Retirar"
                @click="confirmarExclusao(r)"
              />
            </q-td>
          </q-tr>
        </template>
      </q-table>

      <div v-if="anteriores.length">
        <q-btn
          flat
          dense
          no-caps
          color="primary"
          :icon="mostrarHistorico ? 'sym_r_expand_less' : 'sym_r_history'"
          :label="`${mostrarHistorico ? 'Esconder' : 'Ver'} designações anteriores ou futuras (${anteriores.length})`"
          @click="mostrarHistorico = !mostrarHistorico"
        />
        <q-table
          v-if="mostrarHistorico"
          class="tabela-grp q-mt-sm"
          flat
          bordered
          dense
          :rows="anteriores"
          :columns="colunas"
          row-key="id"
          hide-bottom
          :pagination="{ rowsPerPage: 0 }"
        >
          <template #body="{ row: r }: { row: Responsavel }">
            <q-tr class="texto-secundario">
              <q-td>{{ r.descricaoPapel }}</q-td>
              <q-td>{{ r.nome }}</q-td>
              <q-td>{{ r.atoDesignacao ?? '—' }}</q-td>
              <q-td>{{ periodo(r) }}</q-td>
              <q-td class="quebra">{{ r.unidade ?? '—' }}</q-td>
            <q-td>{{ r.centroCusto?.descricao ?? '—' }}</q-td>
              <q-td>{{ r.alteradoPor }} · {{ formatarData(r.alteradoEm.slice(0, 10)) }}</q-td>
              <q-td class="text-right">
                <q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_edit" label="Alterar" @click="abrir(r)" />
              </q-td>
            </q-tr>
          </template>
        </q-table>
      </div>
    </template>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-responsavel">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 id="titulo-responsavel" class="titulo-dialogo">{{ editandoId ? 'Alterar designação' : 'Designar gestor ou fiscal' }}</h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <q-select
              v-model="form.papel"
              class="col-12 col-sm-8"
              label="Função *"
              outlined
              dense
              emit-value
              map-options
              :options="ORDEM.map((p) => ({ value: p, label: PAPEIS[p] }))"
              :hint="PAPEIS_AJUDA[form.papel]"
            />
            <q-checkbox v-model="form.substituto" class="col-12 col-sm-4" label="Substituto" />
            <q-input
              v-model="form.nome"
              class="col-12 col-sm-8"
              label="Nome do servidor *"
              outlined
              dense
              maxlength="200"
              :error="!!erros.nome"
              :error-message="erros.nome"
            />
            <q-input v-model="form.identificacao" class="col-12 col-sm-4" label="Matrícula ou login" outlined dense maxlength="50" />
            <q-input
              v-model="form.atoDesignacao"
              class="col-12 col-sm-8"
              label="Ato de designação (portaria)"
              outlined
              dense
              maxlength="100"
            />
            <q-input v-model="form.dataPublicacao" class="col-12 col-sm-4" type="date" stack-label label="Publicação no DOE/PNCP" outlined dense />
            <q-input
              v-model="form.dataInicio"
              class="col-6"
              type="date"
              stack-label
              label="Início da designação *"
              outlined
              dense
              :error="!!erros.dataInicio"
              :error-message="erros.dataInicio"
            />
            <q-input
              v-model="form.dataFim"
              class="col-6"
              type="date"
              stack-label
              label="Fim da designação"
              hint="Vazio enquanto continuar na função"
              outlined
              dense
              :error="!!erros.dataFim"
              :error-message="erros.dataFim"
            />
            <SelectPesquisavel
              v-model="form.unidadeId"
              class="col-12"
              :opcoes="opcoesUnidade(unidades.data.value, form.unidadeId)"
              rotulo="Unidade em que trabalha"
              vazio="Não encontrada em Unidades da Defensoria"
            />
            <SelectPesquisavel
              v-model="form.centroCustoId"
              class="col-12"
              :opcoes="opcoesApoio(centros.data.value, [form.centroCustoId])"
              rotulo="Centro de custo"
            />
            <p v-if="erroGeral" role="alert" class="col-12 aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGeral }}</p>
          </q-card-section>
          <q-card-actions align="right" class="q-pa-md">
            <q-btn v-close-popup outline color="primary" label="Cancelar" />
            <q-btn type="submit" unelevated color="primary" label="Salvar" :loading="salvar.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>
  </div>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 640px; }
.titulo-secao { font-size: 1.05rem; margin: 0.5rem 0 0; color: var(--grp-primario); }
</style>
