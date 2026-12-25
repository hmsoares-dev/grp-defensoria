<script setup lang="ts">
import { computed, ref } from 'vue'
import { formatarMoeda, lerValor, MESES } from '../receita/formato'
import { useAdministradorGeral } from '../inicio/usuario'
import { distribuir } from './previsao'

/** Grade com os 12 valores mensais (texto, no formato 1.234,56). Meses fechados ficam travados (o Administrador Geral pode mexer neles). */
const props = defineProps<{ fechados?: number[]; erro?: string | null; fundo?: string }>()
const geral = useAdministradorGeral()
const valores = defineModel<string[]>({ required: true })

const total = computed(() =>
  valores.value.reduce((s, v) => {
    const n = lerValor(v)
    return Number.isNaN(n) ? s : s + n
  }, 0),
)
const invalidos = computed(() => valores.value.map((v) => v.trim() !== '' && Number.isNaN(lerValor(v))))
const fechado = (mes: number) => (props.fechados ?? []).includes(mes)

const totalParaDistribuir = ref('')
function aplicarDistribuicao() {
  const t = lerValor(totalParaDistribuir.value)
  if (Number.isNaN(t)) return
  const atuais = valores.value.map((v) => (Number.isNaN(lerValor(v)) ? 0 : lerValor(v)))
  const travado = (props.fechados ?? []).reduce((s, m) => s + (atuais[m - 1] ?? 0), 0)
  const novos = distribuir(Math.max(0, t - travado), props.fechados ?? [])
  valores.value = novos.map((n, i) => (fechado(i + 1) ? valores.value[i]! : formatarNumero(n)))
  totalParaDistribuir.value = ''
}

function formatarNumero(n: number) {
  return n.toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

function atualizar(i: number, v: string | number | null) {
  const copia = [...valores.value]
  copia[i] = String(v ?? '')
  valores.value = copia
}
</script>

<template>
  <div class="grade">
    <div class="grade__meses">
      <q-input
        v-for="(nome, i) in MESES"
        :key="nome"
        :model-value="valores[i]"
        :label="nome"
        :aria-label="`Valor de ${nome}`"
        inputmode="decimal"
        placeholder="0,00"
        input-class="text-right codigo"
        outlined
        dense
        :bg-color="fechado(i + 1) && !geral ? undefined : (fundo ?? 'white')"
        :disable="fechado(i + 1) && !geral"
        :error="invalidos[i]"
        :hint="fechado(i + 1) ? 'Mês fechado' : undefined"
        hide-bottom-space
        @update:model-value="atualizar(i, $event)"
      >
        <template v-if="fechado(i + 1)" #prepend><q-icon name="sym_r_lock" size="xs" /></template>
      </q-input>
    </div>
    <div class="grade__rodape row items-center justify-between q-mt-sm q-gutter-y-sm">
      <div class="row items-center q-gutter-sm">
        <q-input
          v-model="totalParaDistribuir"
          dense
          outlined
          :bg-color="fundo ?? 'white'"
          label="Total do ano"
          inputmode="decimal"
          input-class="text-right codigo"
          class="grade__total-input"
          @keydown.enter.prevent="aplicarDistribuicao"
        />
        <q-btn
          flat
          dense
          no-caps
          color="primary"
          icon="sym_r_calendar_view_month"
          label="Dividir igualmente pelos meses abertos"
          :disable="Number.isNaN(lerValor(totalParaDistribuir))"
          @click="aplicarDistribuicao"
        />
      </div>
      <p class="q-mb-none">Total do ano: <strong class="codigo">{{ formatarMoeda(total) }}</strong></p>
    </div>
    <p v-if="erro" role="alert" class="texto-alerta q-mb-none q-mt-xs grade__erro">{{ erro }}</p>
  </div>
</template>

<style scoped>
.grade__meses { display: grid; grid-template-columns: repeat(auto-fill, minmax(150px, 1fr)); gap: 0.6rem; }
.grade__total-input { width: 180px; }
.grade__erro { font-size: 0.8rem; }
</style>
