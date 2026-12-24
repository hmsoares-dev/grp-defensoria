<script setup lang="ts">
import { computed, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useRegistroAberto } from '../../api/registroAberto'
import { useAcesso } from '../inicio/usuario'
import { formatarMoeda, hojeIso, lerValor } from '../receita/formato'
import GraficoCurvaS from './GraficoCurvaS.vue'
import {
  type Cronograma,
  mesesEntre,
  type Obra,
  type ParcelaCronograma,
  rotuloMes,
  somarMeses,
  useCronograma,
  useSalvarCronograma,
} from './obras'

/**
 * Cronograma físico-financeiro (gestão interna, o TCE-SP não pede): quanto de cada etapa da planilha deve ser
 * executado em cada mês, comparado com o medido (medições aprovadas).
 */
const props = defineProps<{ obra: Obra }>()
const podeEditar = useAcesso('obras').editar

const obraId = computed(() => props.obra.id)
const cronograma = useCronograma(obraId)
const salvar = useSalvarCronograma(obraId)

const mesAtual = hojeIso().slice(0, 7)
const primeiroMes = ref(mesAtual)
const quantidade = ref(6)
/** valores digitados, por "etapa|mes" */
const valores = ref<Record<string, string>>({})
const erro = ref<string | null>(null)
const aviso = ref<string | null>(null)

const numero = (v: number) => v.toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
const chave = (etapa: string, mes: string) => `${etapa}|${mes}`

function carregar(c: Cronograma) {
  const meses = [...c.parcelas.map((p) => p.mes), ...c.realizados.map((r) => r.mes)].sort()
  if (meses.length) {
    primeiroMes.value = meses[0]
    quantidade.value = mesesEntre(meses[0], meses[meses.length - 1])
  } else {
    const inicio = props.obra.contrato.dataInicioVigencia ?? props.obra.dataInicioObra
    const fim = props.obra.contrato.dataFinalAtual ?? props.obra.contrato.dataFinal
    primeiroMes.value = inicio ? inicio.slice(0, 7) : mesAtual
    quantidade.value = inicio && fim ? Math.min(Math.max(mesesEntre(inicio.slice(0, 7), fim.slice(0, 7)), 1), 60) : 6
  }
  const v: Record<string, string> = {}
  for (const p of c.parcelas) v[chave(p.etapa, p.mes)] = numero(p.valor)
  valores.value = v
}

const aberto = useRegistroAberto({
  registro: () => cronograma.data.value,
  versao: (c) => c.versao,
  dados: (c) => [c.parcelas, c.realizados],
  preencher: carregar,
  estado: () => [primeiroMes.value, quantidade.value, valores.value],
})

/** "10/2026" na tela, "2026-10" por dentro. */
const primeiroMesTexto = computed({
  get: () => (primeiroMes.value ? `${primeiroMes.value.slice(5, 7)}/${primeiroMes.value.slice(0, 4)}` : ''),
  set: (t: string | null) => {
    const m = /^(\d{2})\/(\d{4})$/.exec(t ?? '')
    if (m && Number(m[1]) >= 1 && Number(m[1]) <= 12) primeiroMes.value = `${m[2]}-${m[1]}`
  },
})

const meses = computed(() => {
  const n = Math.min(Math.max(Number(quantidade.value) || 1, 1), 120)
  return primeiroMes.value ? Array.from({ length: n }, (_, i) => somarMeses(primeiroMes.value, i)) : []
})

function valorDigitado(etapa: string, mes: string): number {
  const t = valores.value[chave(etapa, mes)]
  if (!t) return 0
  const v = lerValor(t)
  return Number.isNaN(v) ? 0 : v
}
const somar = (xs: number[]) => Math.round(xs.reduce((a, b) => a + b, 0) * 100) / 100
const totalEtapa = (etapa: string) => somar(meses.value.map((m) => valorDigitado(etapa, m)))
const totalMes = (mes: string) => somar((cronograma.data.value?.etapas ?? []).map((e) => valorDigitado(e.etapa, mes)))
const realizadoMes = (etapa: string, mes: string) =>
  cronograma.data.value?.realizados.find((r) => r.etapa === etapa && r.mes === mes)?.valor ?? 0
const totalGeral = computed(() => somar(meses.value.map(totalMes)))

/** Valores digitados fora do período escolhido (somem ao salvar). */
const foraDoPeriodo = computed(() =>
  Object.entries(valores.value).filter(([k, t]) => t && !meses.value.includes(k.split('|')[1])).length,
)

const temPlanilha = computed(() => (cronograma.data.value?.etapas.length ?? 0) > 0)
const ultimoMes = computed(() => cronograma.data.value?.meses.at(-1))
const mesHoje = computed(() =>
  cronograma.data.value?.meses.filter((m) => m.mes <= mesAtual).at(-1),
)

function distribuirIgual(etapa: string, valorPlanilha: number) {
  const n = meses.value.length
  const parte = Math.floor((valorPlanilha / n) * 100) / 100
  const novo = { ...valores.value }
  meses.value.forEach((m, i) => {
    const v = i === n - 1 ? Math.round((valorPlanilha - parte * (n - 1)) * 100) / 100 : parte
    novo[chave(etapa, m)] = numero(v)
  })
  valores.value = novo
}

async function gravar() {
  erro.value = null
  aviso.value = null
  const parcelas: ParcelaCronograma[] = []
  for (const e of cronograma.data.value?.etapas ?? []) {
    for (const m of meses.value) {
      const t = valores.value[chave(e.etapa, m)]
      if (!t) continue
      const v = lerValor(t)
      if (Number.isNaN(v)) {
        erro.value = `Valor inválido em ${e.etapa}, ${rotuloMes(m)}: use números como 125.000,00.`
        return
      }
      if (v > 0) parcelas.push({ etapa: e.etapa, mes: m, valor: v })
    }
  }
  try {
    aberto.gravado(await salvar.mutateAsync({ parcelas, versao: aberto.versao.value! }))
    aviso.value = 'Cronograma salvo.'
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar o cronograma.'
  }
}
</script>

<template>
  <section class="q-gutter-y-md">
    <p class="texto-secundario q-my-none">
      Quanto de cada etapa da planilha orçamentária deve ser executado em cada mês. O medido vem das medições
      aprovadas, no mês em que termina o período medido. É controle interno: o TCE-SP não pede o cronograma.
    </p>

    <p v-if="cronograma.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="cronograma.error.value" class="texto-alerta">Não foi possível carregar: {{ cronograma.error.value.message }}</p>
    <p v-else-if="!temPlanilha" class="vazio">
      Importe a planilha orçamentária (aba Planilha orçamentária) para montar o cronograma por etapa.
    </p>

    <template v-else-if="cronograma.data.value">
      <div class="row q-gutter-md">
        <div class="cartao">
          <span class="texto-secundario">Valor da planilha</span><strong>{{ formatarMoeda(cronograma.data.value.valorTotal) }}</strong>
        </div>
        <div v-if="mesHoje" class="cartao">
          <span class="texto-secundario">Previsto até {{ rotuloMes(mesHoje.mes) }}</span>
          <strong>{{ numero(mesHoje.percentualPrevistoAcumulado) }}%</strong>
        </div>
        <div v-if="ultimoMes" class="cartao">
          <span class="texto-secundario">Medido (aprovado)</span>
          <strong>{{ formatarMoeda(ultimoMes.realizadoAcumulado) }} · {{ numero(ultimoMes.percentualRealizadoAcumulado) }}%</strong>
        </div>
      </div>

      <ul v-if="cronograma.data.value.avisos.length" class="avisos" aria-label="Conferência do cronograma">
        <li v-for="a in cronograma.data.value.avisos" :key="a"><q-icon name="sym_r_warning" color="warning" /> {{ a }}</li>
      </ul>

      <GraficoCurvaS v-if="cronograma.data.value.meses.length" :meses="cronograma.data.value.meses" :mes-atual="mesAtual" />

      <div class="row q-col-gutter-md items-end">
        <q-input v-model="primeiroMesTexto" class="col-6 col-sm-3 col-md-2" mask="##/####" fill-mask="_" label="Primeiro mês (mm/aaaa)" outlined dense />
        <q-input v-model.number="quantidade" class="col-6 col-sm-3 col-md-2" type="number" min="1" max="120" label="Meses" outlined dense />
        <p v-if="foraDoPeriodo" class="col-12 col-md texto-alerta q-my-none">
          Há {{ foraDoPeriodo }} valor(es) fora do período escolhido: eles serão apagados ao salvar.
        </p>
      </div>

      <div class="tabela-rolagem">
        <q-markup-table flat bordered dense class="tabela-grp tabela-cronograma">
          <thead>
            <tr>
              <th class="text-left fixa">Etapa</th>
              <th v-for="m in meses" :key="m" class="text-right">{{ rotuloMes(m) }}</th>
              <th class="text-right">Total previsto</th>
              <th class="text-right">Valor na planilha</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="e in cronograma.data.value.etapas" :key="e.etapa">
              <td class="fixa">
                {{ e.etapa }}
                <q-btn
                  v-if="podeEditar"
                  flat
                  dense
                  round
                  size="sm"
                  color="primary"
                  icon="sym_r_horizontal_distribute"
                  :aria-label="`Distribuir ${e.etapa} igualmente nos meses`"
                >
                  <q-tooltip>Distribuir igualmente nos meses</q-tooltip>
                  <q-menu>
                    <q-list dense>
                      <q-item v-close-popup clickable @click="distribuirIgual(e.etapa, e.valorPlanilha)">
                        <q-item-section>Distribuir {{ formatarMoeda(e.valorPlanilha) }} igualmente</q-item-section>
                      </q-item>
                    </q-list>
                  </q-menu>
                </q-btn>
              </td>
              <td v-for="m in meses" :key="m" class="text-right celula">
                <input
                  v-if="podeEditar"
                  v-model="valores[`${e.etapa}|${m}`]"
                  class="entrada codigo"
                  inputmode="decimal"
                  :aria-label="`${e.etapa}, ${rotuloMes(m)}`"
                />
                <span v-else class="codigo">{{ valores[`${e.etapa}|${m}`] ?? '' }}</span>
                <div v-if="realizadoMes(e.etapa, m)" class="medido codigo">medido {{ numero(realizadoMes(e.etapa, m)) }}</div>
              </td>
              <td class="text-right codigo" :class="{ diferente: totalEtapa(e.etapa) !== e.valorPlanilha }">
                {{ numero(totalEtapa(e.etapa)) }}
              </td>
              <td class="text-right codigo">{{ numero(e.valorPlanilha) }}</td>
            </tr>
            <tr class="linha-total">
              <td class="fixa">Total previsto</td>
              <td v-for="m in meses" :key="m" class="text-right codigo">{{ numero(totalMes(m)) }}</td>
              <td class="text-right codigo">{{ numero(totalGeral) }}</td>
              <td class="text-right codigo">{{ numero(cronograma.data.value.valorTotal) }}</td>
            </tr>
          </tbody>
        </q-markup-table>
      </div>

      <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" />{{ aviso }}</p>
      <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
      <div v-if="podeEditar" class="row q-gutter-sm">
        <q-btn unelevated color="primary" no-caps icon="sym_r_save" label="Salvar cronograma" :loading="salvar.isPending.value" @click="gravar" />
        <q-btn outline color="primary" no-caps label="Desfazer alterações" @click="carregar(cronograma.data.value)" />
      </div>
    </template>
  </section>
</template>

<style scoped>
.cartao {
  display: flex;
  flex-direction: column;
  padding: 0.5rem 1rem;
  border: 1px solid var(--grp-interface);
  border-radius: 8px;
  min-width: 180px;
}
.avisos { margin: 0; padding-left: 0; list-style: none; }
.avisos li { margin: 0.25rem 0; }
.tabela-rolagem { overflow-x: auto; }
.fixa { position: sticky; left: 0; background: #fff; z-index: 1; min-width: 220px; white-space: normal; }
.celula { min-width: 120px; }
.entrada {
  width: 110px;
  text-align: right;
  border: 1px solid var(--grp-interface);
  border-radius: 4px;
  padding: 2px 6px;
  font: inherit;
}
.entrada:focus { outline: 2px solid var(--q-primary); outline-offset: 1px; }
.medido { font-size: 0.75rem; color: var(--grp-texto-verde, #3E6B1F); }
.diferente { color: var(--grp-alerta, #A1260D); font-weight: 600; }
.linha-total td { font-weight: 700; border-top: 2px solid var(--grp-interface); }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
