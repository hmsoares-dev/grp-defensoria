<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { z } from 'zod'
import { ErroApi } from '../../api/cliente'
import { validar } from '../../componentes/validacao'
import { formatarData, formatarMoeda, hojeIso, lerValor, MESES } from '../receita/formato'
import { useAcesso, useAdministradorGeral } from '../inicio/usuario'
import GradeMeses from './GradeMeses.vue'
import { useExcluirPrevisao, useMeses, usePrevisao, useRevisarPrevisao } from './previsao'

const props = defineProps<{ previsaoId: number; mostrarResumo?: boolean }>()
const emit = defineEmits<{ revisado: []; excluida: [] }>()

const id = computed(() => props.previsaoId)
const detalhe = usePrevisao(id)
/** Revisar exige acesso completo à Receita. */
const podeRevisar = useAcesso('receita').completo
const revisar = useRevisarPrevisao()
const geral = useAdministradorGeral()
const excluir = useExcluirPrevisao()
const erroExclusao = ref<string | null>(null)

/** A própria API explica a consequência e a tela pede a justificativa antes de excluir. */
async function excluirPrevisao() {
  erroExclusao.value = null
  try {
    await excluir.mutateAsync(props.previsaoId)
    emit('excluida')
  } catch (e) {
    erroExclusao.value = e instanceof ErroApi ? e.message : 'Não foi possível excluir. Tente novamente.'
  }
}

const esquema = z
  .object({
    dataRevisao: z.string().min(1, 'Informe a data da revisão'),
    valoresMensais: z.array(z.string()),
    ato: z.string().max(120, 'Máximo de 120 caracteres'),
    justificativa: z.string().trim().min(1, 'Informe a justificativa').max(500, 'Máximo de 500 caracteres'),
  })
  .superRefine((d, ctx) => {
    if (d.valoresMensais.some((v) => v.trim() !== '' && Number.isNaN(lerValor(v)))) {
      ctx.addIssue({ code: 'custom', path: ['valoresMensais'], message: 'Há meses com valor inválido. Use o formato 1.234,56' })
    }
  })

const vazio = () => ({ dataRevisao: hojeIso(), valoresMensais: Array<string>(12).fill(''), ato: '', justificativa: '' })
const form = reactive(vazio())
const revisando = ref(false)
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)
const salvoAgora = ref(false)

watch(id, () => {
  Object.assign(form, vazio())
  revisando.value = false
  salvoAgora.value = false
  erros.value = {}
  erroGeral.value = null
})

const exercicio = computed(() => detalhe.data.value?.previsao.exercicio ?? null)
const situacaoMeses = useMeses(exercicio)
const fechados = computed(() => (situacaoMeses.data.value ?? []).filter((m) => m.fechado).map((m) => m.mes))
const mesAMes = ref(false)

const numero = (n: number) => n.toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })

/** Abre a revisão já com os valores atuais de cada mês, para alterar só o que mudou. */
function iniciarRevisao() {
  const atuais = detalhe.data.value?.previsao.mesesAtuais ?? []
  form.valoresMensais = atuais.map(numero)
  revisando.value = true
}

const novoTotal = computed(() =>
  form.valoresMensais.reduce((s, v) => (v.trim() && !Number.isNaN(lerValor(v)) ? s + lerValor(v) : s), 0),
)
const diferencaNova = computed(() => novoTotal.value - (detalhe.data.value?.previsao.valorAtual ?? 0))

function sinal(v: number) {
  return v > 0 ? `+${formatarMoeda(v)}` : formatarMoeda(v)
}

async function salvar() {
  erroGeral.value = null
  erros.value = validar(esquema, form)
  if (Object.keys(erros.value).length) return
  try {
    await revisar.mutateAsync({
      id: props.previsaoId,
      revisao: {
        dataRevisao: form.dataRevisao,
        valoresMensais: form.valoresMensais.map((v) => (v.trim() ? lerValor(v) : 0)),
        ato: form.ato.trim() || null,
        justificativa: form.justificativa.trim(),
      },
    })
    Object.assign(form, vazio())
    revisando.value = false
    salvoAgora.value = true
    emit('revisado')
  } catch (e) {
    if (e instanceof ErroApi) {
      erros.value = { ...e.campos }
      erroGeral.value = e.message
    } else {
      erroGeral.value = 'Não foi possível salvar. Tente novamente.'
    }
  }
}
</script>

<template>
  <div>
    <p v-if="detalhe.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="detalhe.error.value" class="texto-alerta">Não foi possível carregar: {{ detalhe.error.value.message }}</p>
    <template v-else-if="detalhe.data.value">
        <div v-if="mostrarResumo" class="q-mb-md">
          <dl class="resumo">
            <div><dt>Exercício</dt><dd>{{ detalhe.data.value.previsao.exercicio }}</dd></div>
            <div>
              <dt>UG</dt>
              <dd>{{ detalhe.data.value.previsao.unidadeGestora.codigo }} - {{ detalhe.data.value.previsao.unidadeGestora.descricao }}</dd>
            </div>
            <div>
              <dt>Natureza</dt>
              <dd>{{ detalhe.data.value.previsao.natureza.codigo }} - {{ detalhe.data.value.previsao.natureza.descricao }}</dd>
            </div>
            <div>
              <dt>Fonte</dt>
              <dd>{{ detalhe.data.value.previsao.fonte.codigo }} - {{ detalhe.data.value.previsao.fonte.descricao }}</dd>
            </div>
          </dl>
        </div>

        <div>
          <table class="historico tabela-grp">
            <thead>
              <tr>
                <th class="text-left">Registro</th>
                <th class="text-left">Data</th>
                <th class="text-left">Ato / justificativa</th>
                <th class="text-right">Diferença</th>
                <th class="text-right">Previsão</th>
              </tr>
            </thead>
            <tbody>
              <tr>
                <td>Previsão inicial (LOA)</td>
                <td>{{ formatarData(detalhe.data.value.previsao.criadoEm.slice(0, 10)) }}</td>
                <td>{{ detalhe.data.value.previsao.atoLoa ?? '—' }}</td>
                <td class="text-right">—</td>
                <td class="text-right codigo">{{ formatarMoeda(detalhe.data.value.previsao.valorInicial) }}</td>
              </tr>
              <tr v-for="r in detalhe.data.value.revisoes" :key="r.id">
                <td>{{ r.numero }}ª revisão</td>
                <td>{{ formatarData(r.dataRevisao) }}</td>
                <td>
                  <span v-if="r.ato">{{ r.ato }}<br /></span>
                  <span class="texto-secundario">{{ r.justificativa }}</span>
                </td>
                <td class="text-right codigo">{{ sinal(r.diferenca) }}</td>
                <td class="text-right codigo">{{ formatarMoeda(r.valorRevisado) }}</td>
              </tr>
            </tbody>
            <tfoot>
              <tr>
                <td colspan="4"><strong>Previsão atualizada</strong></td>
                <td class="text-right codigo"><strong>{{ formatarMoeda(detalhe.data.value.previsao.valorAtual) }}</strong></td>
              </tr>
            </tfoot>
          </table>
          <q-toggle v-model="mesAMes" label="Ver mês a mês" class="q-mt-sm" />
          <div v-if="mesAMes" class="matriz-rolagem">
            <table class="matriz tabela-grp">
              <thead>
                <tr>
                  <th class="text-left">Registro</th>
                  <th v-for="m in MESES" :key="m" class="text-right">{{ m.slice(0, 3) }}</th>
                </tr>
              </thead>
              <tbody>
                <tr>
                  <td>LOA</td>
                  <td v-for="(v, i) in detalhe.data.value.previsao.mesesIniciais" :key="i" class="text-right codigo">{{ numero(v) }}</td>
                </tr>
                <tr v-for="r in detalhe.data.value.revisoes" :key="r.id">
                  <td>{{ r.numero }}ª rev.</td>
                  <td v-for="(v, i) in r.meses" :key="i" class="text-right codigo">{{ numero(v) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-if="salvoAgora" role="status" class="aviso q-mt-md q-mb-none">
            <q-icon name="sym_r_check_circle" class="icone-interface" />Revisão registrada.
          </p>
        </div>

        <div v-if="podeRevisar && !revisando" class="q-mt-md row q-gutter-sm">
          <q-btn outline color="primary" icon="sym_r_edit_note" label="Registrar revisão" @click="iniciarRevisao" />
          <q-btn
            v-if="geral"
            flat
            color="negative"
            icon="sym_r_delete"
            label="Excluir previsão"
            :loading="excluir.isPending.value"
            @click="excluirPrevisao"
          />
        </div>
        <p v-if="erroExclusao" role="alert" class="aviso aviso--alerta q-mt-md q-mb-none"><q-icon name="sym_r_error" />{{ erroExclusao }}</p>

        <q-form v-if="revisando" novalidate class="revisao bg-creme q-mt-md q-pa-md" @submit.prevent="salvar">
          <h3 class="titulo-secao">Nova revisão</h3>
          <div class="row q-col-gutter-md">
            <q-input
              v-model="form.dataRevisao"
              class="col-12 col-sm-4"
              type="date"
              label="Data da revisão *"
              stack-label
              outlined
              dense
              bg-color="white"
              :error="!!erros.dataRevisao"
              :error-message="erros.dataRevisao"
            />
            <div class="col-12 col-sm-8 self-center texto-secundario">
              Novo total: <strong class="codigo">{{ formatarMoeda(novoTotal) }}</strong>
              ({{ sinal(diferencaNova) }} sobre a previsão atual)
            </div>
            <GradeMeses
              v-model="form.valoresMensais"
              class="col-12"
              :fechados="fechados"
              :erro="erros.valoresMensais"
            />
            <q-input
              v-model="form.ato"
              class="col-12"
              label="Ato da revisão"
              placeholder="Ex.: Decreto, resolução ou processo SEI"
              outlined
              dense
              bg-color="white"
              :error="!!erros.ato"
              :error-message="erros.ato"
            />
            <q-input
              v-model="form.justificativa"
              class="col-12"
              type="textarea"
              rows="2"
              label="Justificativa *"
              outlined
              dense
              bg-color="white"
              :error="!!erros.justificativa"
              :error-message="erros.justificativa"
            />
            <p v-if="erroGeral" role="alert" class="col-12 aviso aviso--alerta q-mb-none">
              <q-icon name="sym_r_error" />{{ erroGeral }}
            </p>
            <div class="col-12 row justify-end q-gutter-sm">
              <q-btn outline color="primary" label="Cancelar" @click="revisando = false" />
              <q-btn type="submit" unelevated color="primary" label="Salvar revisão" :loading="revisar.isPending.value" />
            </div>
          </div>
        </q-form>
      </template>
  </div>
</template>

<style scoped>
.resumo { display: grid; grid-template-columns: 1fr 1fr; gap: 0.5rem 1.5rem; margin: 0; }
.resumo dt { font-size: 0.75rem; color: var(--grp-texto-secundario); }
.resumo dd { margin: 0; font-size: 0.9rem; }
.historico { width: 100%; border-collapse: collapse; }
.historico th, .historico td { padding: 0.45rem 0.5rem; border-bottom: 1px solid var(--grp-borda); vertical-align: top; }
.historico tfoot td { border-bottom: none; border-top: 2px solid var(--grp-interface); }
.revisao { border: 1px solid var(--grp-borda); border-radius: 8px; }
.titulo-secao { font-size: 1rem; margin: 0 0 0.75rem; }
.matriz-rolagem { overflow-x: auto; margin-top: 0.5rem; }
.matriz { border-collapse: collapse; font-size: 0.8rem; white-space: nowrap; }
.matriz th, .matriz td { padding: 0.3rem 0.45rem; border-bottom: 1px solid var(--grp-borda); }
</style>
