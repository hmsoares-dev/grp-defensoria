<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { colunasOrdenaveis } from '../../componentes/ordenacao'
import { formatarData, hojeIso, lerValor } from '../receita/formato'
import { numeroComUnidade, opcaoDe, type RegraSistema, useCancelarMudanca, useMudarRegra, useRegrasSistema, type VigenciaRegra, vigenteEm } from './regras'

/** Regras do GRP que o Administrador muda aqui, sem alterar o código. A regra anterior fica no histórico. */
const $q = useQuasar()
const consulta = useRegrasSistema()
const mudar = useMudarRegra()
const cancelar = useCancelarMudanca()

const hoje = hojeIso()
const regras = computed(() =>
  (consulta.data.value?.regras ?? []).map((r) => {
    const vigente = vigenteEm(r, hoje)
    const marcada = r.vigencias.find((v) => v.inicio > hoje)
    return { regra: r, vigente, marcada, opcao: opcaoDe(r, vigente?.valor) }
  }),
)
/** Regras do mesmo módulo juntas, na ordem em que a API manda. */
const grupos = computed(() => {
  const nomes = [...new Set(regras.value.map((r) => r.regra.modulo))]
  return nomes.map((nome) => ({ nome, regras: regras.value.filter((r) => r.regra.modulo === nome) }))
})
const podeAlterar = computed(() => consulta.data.value?.podeAlterar === true)

const editando = ref<RegraSistema | null>(null)
const aberto = computed({ get: () => editando.value !== null, set: (v) => { if (!v) editando.value = null } })
const form = reactive({ valor: '', inicio: '', motivo: '' })
const erro = ref<string | null>(null)

function abrir(r: RegraSistema, atual: string | undefined) {
  editando.value = r
  Object.assign(form, { valor: r.numero && atual ? Number(atual).toLocaleString('pt-BR', { useGrouping: r.numero.casas > 0, minimumFractionDigits: r.numero.unidade === 'REAIS' ? 2 : 0, maximumFractionDigits: r.numero.casas }) : (atual ?? ''), inicio: hoje, motivo: '' })
  erro.value = null
}

/** Unidade que vem antes do número; as outras vêm depois. */
const PREFIXOS: Record<string, string | undefined> = { REAIS: 'R$', DIA_DO_MES: 'dia' }

const faixa = (r: RegraSistema) => (r.numero ? `de ${numeroComUnidade(r.numero, r.numero.minimo)} a ${numeroComUnidade(r.numero, r.numero.maximo)}` : '')

async function salvar() {
  const r = editando.value
  if (!r) return
  if (!form.inicio || !form.motivo.trim()) {
    erro.value = 'Informe a data de início e o motivo.'
    return
  }
  let valor = form.valor
  if (r.numero) {
    const n = lerValor(valor)
    if (Number.isNaN(n) || n < r.numero.minimo || n > r.numero.maximo || (r.numero.casas === 0 && !Number.isInteger(n))) {
      erro.value = `Informe um número${r.numero.casas === 0 ? ' inteiro' : ''} ${faixa(r)}.`
      return
    }
    valor = String(n)
  }
  try {
    await mudar.mutateAsync({ codigo: r.codigo, dados: { valor, inicio: form.inicio, motivo: form.motivo.trim() } })
    editando.value = null
    $q.notify({ message: 'Regra salva.', color: 'primary', icon: 'sym_r_check_circle', timeout: 2000 })
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

async function desistir(r: RegraSistema) {
  try {
    await cancelar.mutateAsync(r.codigo)
    $q.notify({ message: 'Mudança cancelada. A regra atual continua.', color: 'primary', icon: 'sym_r_check_circle', timeout: 2500 })
  } catch (e) {
    $q.notify({ message: e instanceof ErroApi ? e.message : 'Não foi possível cancelar.', color: 'negative' })
  }
}

const colunas = (r: RegraSistema) =>
  colunasOrdenaveis([
    { name: 'inicio', label: 'Início', field: 'inicio', align: 'left' as const },
    { name: 'fim', label: 'Fim', field: (v: VigenciaRegra) => v.fim ?? '9999', align: 'left' as const },
    { name: 'opcao', label: 'Regra', field: (v: VigenciaRegra) => opcaoDe(r, v.valor).nome, align: 'left' as const },
    { name: 'motivo', label: 'Motivo', field: 'motivo', align: 'left' as const },
    { name: 'registro', label: 'Registrada por', field: 'registradoPor', align: 'left' as const },
  ])
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <p class="sobretitulo">Tabelas</p>
      <h1 class="titulo-pagina">Regras do sistema</h1>
    </header>
    <p class="texto-secundario q-mb-none">
      Como o GRP se comporta em cada situação. A mudança vale a partir da data escolhida, e o que já foi lançado não muda.
      <template v-if="consulta.data.value && !podeAlterar">Só o Administrador e o Administrador Geral podem mudar.</template>
    </p>

    <p v-if="consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="consulta.isError.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar as regras.</p>

    <q-expansion-item
      v-for="(g, i) in grupos"
      :key="g.nome"
      :label="g.nome"
      :caption="g.regras.length === 1 ? '1 regra' : `${g.regras.length} regras`"
      :default-opened="i === 0"
      header-class="grupo bg-creme"
    >
      <div class="q-gutter-y-md q-pt-md">
        <q-card v-for="{ regra, vigente, marcada, opcao } in g.regras" :key="regra.codigo" flat bordered>
          <q-card-section class="row items-start justify-between q-col-gutter-md">
            <div class="col-12 col-sm">
              <h3 class="titulo-regra">{{ regra.nome }}</h3>
              <p class="texto-secundario q-mb-sm">{{ regra.descricao }}</p>
              <p class="q-mb-none"><strong>{{ opcao.nome }}</strong><template v-if="vigente">, desde {{ formatarData(vigente.inicio) }}</template></p>
              <p v-if="opcao.explicacao" class="q-mb-none">{{ opcao.explicacao }}</p>
            </div>
            <div v-if="podeAlterar && !marcada" class="col-auto">
              <q-btn outline color="primary" icon="sym_r_edit" label="Mudar regra" :aria-label="`Mudar regra: ${regra.nome}`" @click="abrir(regra, vigente?.valor)" />
            </div>
          </q-card-section>
          <q-card-section v-if="marcada" class="q-pt-none">
            <div class="aviso">
              <q-icon name="sym_r_event" />
              <span class="col">A partir de {{ formatarData(marcada.inicio) }}: <strong>{{ opcaoDe(regra, marcada.valor).nome }}</strong></span>
              <q-btn v-if="podeAlterar" flat dense no-caps color="primary" label="Cancelar mudança" :loading="cancelar.isPending.value" @click="desistir(regra)" />
            </div>
          </q-card-section>
          <q-expansion-item :label="`Histórico (${regra.vigencias.length})`" header-class="texto-secundario" dense>
            <q-table class="tabela-grp" flat dense :rows="regra.vigencias" :columns="colunas(regra)" row-key="id" hide-bottom :pagination="{ rowsPerPage: 0 }">
              <template #body="{ row: v }: { row: VigenciaRegra }">
                <q-tr>
                  <q-td class="text-no-wrap">{{ formatarData(v.inicio) }}</q-td>
                  <q-td class="text-no-wrap">{{ v.fim ? formatarData(v.fim) : 'Sem fim' }}</q-td>
                  <q-td class="quebra">{{ opcaoDe(regra, v.valor).nome }}</q-td>
                  <q-td class="quebra">{{ v.motivo }}</q-td>
                  <q-td>{{ v.registradoPor === 'migracao' ? 'Instalação do GRP' : v.registradoPor }}</q-td>
                </q-tr>
              </template>
            </q-table>
          </q-expansion-item>
        </q-card>
      </div>
    </q-expansion-item>

    <q-dialog v-model="aberto">
      <q-card v-if="editando" class="dialogo" role="dialog" aria-labelledby="titulo-regra">
        <q-form novalidate @submit.prevent="salvar">
          <q-card-section>
            <h2 id="titulo-regra" class="titulo-dialogo">{{ editando.nome }}</h2>
            <p class="texto-secundario q-mb-none">{{ editando.descricao }}</p>
          </q-card-section>
          <q-card-section class="q-pt-none">
            <q-input
              v-if="editando.numero"
              v-model="form.valor"
              label="Novo valor *"
              inputmode="decimal"
              :prefix="PREFIXOS[editando.numero.unidade]"
              :suffix="PREFIXOS[editando.numero.unidade] ? undefined : editando.numero.textoUnidade"
              :hint="`Aceita ${faixa(editando)}`"
              outlined
              dense
            />
            <q-list v-else role="radiogroup" aria-label="Regra">
              <q-item v-for="o in editando.opcoes" :key="o.valor" tag="label" class="q-px-none">
                <q-item-section avatar top><q-radio v-model="form.valor" :val="o.valor" :aria-label="o.nome" color="primary" /></q-item-section>
                <q-item-section>
                  <q-item-label>{{ o.nome }}</q-item-label>
                  <q-item-label class="texto-secundario">{{ o.explicacao }}</q-item-label>
                </q-item-section>
              </q-item>
            </q-list>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md q-pt-none">
            <q-input v-model="form.inicio" class="col-12 col-sm-6" type="date" label="Vale a partir de *" stack-label outlined dense :min="hoje" />
            <q-input v-model="form.motivo" class="col-12" type="textarea" rows="2" label="Motivo *" maxlength="500" outlined dense />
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
.dialogo { width: 100%; max-width: 620px; }
.titulo-regra { font-size: 1rem; font-weight: 700; margin: 0; color: var(--grp-primario); }
:deep(.grupo) { border: 1px solid var(--grp-borda); border-radius: 8px; font-weight: 700; }
.quebra { white-space: normal; overflow-wrap: anywhere; }
</style>
