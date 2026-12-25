<script setup lang="ts">
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref, watch } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { moduloDaBase, useAcesso, useAdministradorGeral } from '../inicio/usuario'
import { formatarData, formatarMoeda } from '../receita/formato'
import MovimentosDocumento from './MovimentosDocumento.vue'
import {
  type DadosProgramacao,
  type Execucao,
  type OrigemExecucao,
  lerNumeroOuNulo,
  type ProgramacaoDesembolso,
  textoValor,
  useExcluirExecucao,
  useSalvarExecucao,
  valorOriginal,
} from './execucao'

/** Programações de desembolso (PD): cada uma programa o pagamento de parte de uma nota de lançamento. */
const props = defineProps<{ origem: OrigemExecucao; execucao: Execucao }>()
const $q = useQuasar()
const podeExcluir = useAcesso(() => moduloDaBase(props.origem.base)).completo
const geral = useAdministradorGeral()
const salvar = useSalvarExecucao<DadosProgramacao>('programacao')
const excluir = useExcluirExecucao('programacao')

const aberto = ref(false)
const editando = ref<ProgramacaoDesembolso | null>(null)
const notaId = ref<number | null>(null)
const form = reactive<DadosProgramacao>({ ano: null, numero: '', data: null, valor: null, observacao: null })
const valorTexto = ref('')
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

const saldoNota = (id: number) => {
  const n = props.execucao.notas.find((x) => x.id === id)
  return n ? n.valor - n.programado : 0
}
const opcoesNota = computed(() =>
  props.execucao.notas.filter((n) => n.valor > n.programado).map((n) => ({ value: n.id, label: `${n.numeroFormatado} (${n.empenho}) · saldo ${formatarMoeda(n.valor - n.programado)}` })),
)
watch(notaId, (id) => {
  if (id && !editando.value && !valorTexto.value) valorTexto.value = textoValor(saldoNota(id))
})

function abrir(p: ProgramacaoDesembolso | null) {
  editando.value = p
  valorTexto.value = textoValor(p?.valor)
  notaId.value = p?.notaLancamentoId ?? null
  Object.assign(form, { ano: p?.ano ?? new Date().getFullYear(), numero: p?.numero ?? '', data: p?.data ?? null, observacao: p?.observacao ?? null })
  erros.value = {}
  erroGeral.value = null
  aberto.value = true
}

async function enviar() {
  const e: Record<string, string> = {}
  if (!notaId.value) e.nota = 'Escolha a nota de lançamento'
  if (!form.ano || form.ano < 2000) e.ano = 'Informe o ano'
  if (!form.numero.trim()) e.numero = 'Informe o número'
  if (!form.data) e.data = 'Informe a data'
  const v = lerNumeroOuNulo(valorTexto.value)
  if (v == null || Number.isNaN(v) || v <= 0) e.valor = 'Informe o valor'
  erros.value = e
  if (Object.keys(e).length) return
  try {
    await salvar.mutateAsync({ id: editando.value?.id ?? null, versao: editando.value?.versao ?? null, paiId: notaId.value, dados: { ...form, valor: v } })
    aberto.value = false
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar. Tente novamente.'
  }
}

function confirmarExclusao(p: ProgramacaoDesembolso) {
  $q.dialog({
    title: `Excluir a programação ${p.numeroFormatado}?`,
    message: geral.value ? 'Se houver documentos ligados a este, eles também serão excluídos, depois da sua justificativa.' : 'Só é possível excluir programação sem pagamento.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(() => excluir.mutate(p.id, { onError: (err) => $q.notify({ type: 'negative', message: err.message }) }))
}

const colunas = colunasOrdenaveis([
  { name: 'numero', label: 'Programação de desembolso', field: 'numeroFormatado', align: 'left' as const },
  { name: 'nota', label: 'Nota de lançamento', field: 'notaLancamento', align: 'left' as const },
  { name: 'valor', label: 'Valor', field: 'valor', align: 'right' as const },
  { name: 'pago', label: 'Pago', field: 'pago', align: 'right' as const },
  { name: 'alterado', label: 'Alterado por/data', field: 'alteradoEm', align: 'left' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
</script>

<template>
  <div class="q-gutter-y-md">
    <div class="row justify-end">
      <q-btn unelevated color="primary" icon="sym_r_add" label="Incluir programação de desembolso" :disable="execucao.notas.length === 0" @click="abrir(null)" />
    </div>
    <p v-if="execucao.programacoes.length === 0" class="texto-secundario">
      Nenhuma programação de desembolso.<template v-if="execucao.notas.length === 0"> Inclua uma nota de lançamento antes.</template>
    </p>
    <q-table v-else class="tabela-grp" flat bordered dense :rows="execucao.programacoes" :columns="colunas" row-key="id" hide-bottom :pagination="{ rowsPerPage: 0 }">
      <template #body="{ row: p }: { row: ProgramacaoDesembolso }">
        <q-tr>
          <q-td><span class="codigo text-weight-medium">{{ p.numeroFormatado }}</span><div class="texto-secundario">{{ formatarData(p.data) }}</div></q-td>
          <q-td><span class="codigo">{{ p.notaLancamento }}</span><div class="texto-secundario codigo">{{ p.empenho }}</div></q-td>
          <q-td class="text-right">
            <span class="codigo">{{ formatarMoeda(p.valor) }}</span>
            <div v-if="p.movimentos.length" class="texto-secundario pequeno">original {{ formatarMoeda(valorOriginal(p.valor, p.movimentos)) }}</div>
          </q-td>
          <q-td class="text-right codigo">{{ formatarMoeda(p.pago) }}</q-td>
          <q-td class="texto-secundario">{{ p.alteradoPor }} · {{ formatarData(p.alteradoEm.slice(0, 10)) }}</q-td>
          <q-td class="text-right acoes">
            <MovimentosDocumento
              item="programacao"
              :base="origem.base"
              :documento="{ id: p.id, nome: `programação de desembolso ${p.numeroFormatado}`, data: p.data, valor: p.valor }"
              :movimentos="p.movimentos"
              :saldo="p.valor - p.pago"
              aviso-saldo="Para devolver mais, estorne antes o pagamento."
            />
            <q-btn v-if="geral || !p.movimentos.length" flat dense round color="primary" icon="sym_r_edit" :aria-label="`Alterar ${p.numeroFormatado}`" @click="abrir(p)"><q-tooltip>Alterar</q-tooltip></q-btn>
            <q-btn v-if="podeExcluir && (geral || !p.movimentos.length)" flat dense round color="primary" icon="sym_r_delete" :aria-label="`Excluir ${p.numeroFormatado}`" @click="confirmarExclusao(p)"><q-tooltip>Excluir</q-tooltip></q-btn>
          </q-td>
        </q-tr>
      </template>
    </q-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-pd">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 id="titulo-pd" class="titulo-dialogo">{{ editando ? 'Alterar' : 'Incluir' }} programação de desembolso</h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <div class="col-12">
              <SelectPesquisavel v-if="!editando" v-model="notaId" :opcoes="opcoesNota" rotulo="Nota de lançamento *" />
              <p v-else>Nota de lançamento <span class="codigo">{{ editando.notaLancamento }}</span></p>
              <p v-if="erros.nota" class="texto-alerta erro-campo">{{ erros.nota }}</p>
            </div>
            <q-input v-model.number="form.ano" class="col-4" type="number" label="Ano *" outlined dense :error="!!erros.ano" :error-message="erros.ano" />
            <q-input v-model="form.numero" class="col-8" label="Número *" prefix="PD" outlined dense maxlength="20" :error="!!erros.numero" :error-message="erros.numero" />
            <q-input v-model="form.data" class="col-6" type="date" stack-label label="Data *" outlined dense :error="!!erros.data" :error-message="erros.data" />
            <q-input v-model="valorTexto" class="col-6" label="Valor (R$) *" inputmode="decimal" outlined dense :error="!!erros.valor" :error-message="erros.valor" />
            <q-input v-model="form.observacao" class="col-12" type="textarea" autogrow label="Observação" outlined dense maxlength="2000" />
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
.dialogo { width: 100%; max-width: 560px; }
.erro-campo { margin: 0.2rem 0 0; font-size: 0.8rem; }
.acoes { white-space: nowrap; }
.pequeno { font-size: 0.75rem; }
</style>
