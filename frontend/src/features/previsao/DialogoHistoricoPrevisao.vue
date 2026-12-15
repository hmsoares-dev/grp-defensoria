<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { z } from 'zod'
import { ErroApi } from '../../api/cliente'
import { validar } from '../../componentes/validacao'
import { formatarData, formatarMoeda, hojeIso, lerValor } from '../receita/formato'
import { usePrevisao, useRevisarPrevisao } from './previsao'

const props = defineProps<{ previsaoId: number | null }>()
const emit = defineEmits<{ fechar: [] }>()

const id = computed(() => props.previsaoId)
const detalhe = usePrevisao(id)
const revisar = useRevisarPrevisao()

const aberto = computed({
  get: () => props.previsaoId !== null,
  set: (v) => {
    if (!v) emit('fechar')
  },
})

const esquema = z
  .object({
    dataRevisao: z.string().min(1, 'Informe a data da revisão'),
    valorRevisado: z.string().trim().min(1, 'Informe o novo valor previsto'),
    ato: z.string().max(120, 'Máximo de 120 caracteres'),
    justificativa: z.string().trim().min(1, 'Informe a justificativa').max(500, 'Máximo de 500 caracteres'),
  })
  .superRefine((d, ctx) => {
    if (d.valorRevisado.trim() && Number.isNaN(lerValor(d.valorRevisado))) {
      ctx.addIssue({ code: 'custom', path: ['valorRevisado'], message: 'Valor inválido. Use o formato 1.234,56' })
    }
  })

const vazio = () => ({ dataRevisao: hojeIso(), valorRevisado: '', ato: '', justificativa: '' })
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

const valorDigitado = computed(() => lerValor(form.valorRevisado))
const ajudaValor = computed(() => {
  const p = detalhe.data.value?.previsao
  if (Number.isNaN(valorDigitado.value) || !p) return 'Informe o novo total previsto (não a diferença)'
  const dif = valorDigitado.value - p.valorAtual
  return `${formatarMoeda(valorDigitado.value)} (${dif >= 0 ? '+' : ''}${formatarMoeda(dif)} sobre a previsão atual)`
})

function sinal(v: number) {
  return v > 0 ? `+${formatarMoeda(v)}` : formatarMoeda(v)
}

async function salvar() {
  if (props.previsaoId === null) return
  erroGeral.value = null
  erros.value = validar(esquema, form)
  if (Object.keys(erros.value).length) return
  try {
    await revisar.mutateAsync({
      id: props.previsaoId,
      revisao: {
        dataRevisao: form.dataRevisao,
        valorRevisado: lerValor(form.valorRevisado),
        ato: form.ato.trim() || null,
        justificativa: form.justificativa.trim(),
      },
    })
    Object.assign(form, vazio())
    revisando.value = false
    salvoAgora.value = true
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
  <q-dialog v-model="aberto">
    <q-card class="dialogo" role="dialog" aria-labelledby="titulo-historico">
      <q-card-section class="row items-start justify-between no-wrap">
        <div>
          <p class="sobretitulo">Receita prevista</p>
          <h2 id="titulo-historico" class="titulo-dialogo">Histórico da previsão</h2>
        </div>
        <q-btn v-close-popup flat round dense icon="sym_r_close" aria-label="Fechar" />
      </q-card-section>

      <q-card-section v-if="detalhe.isPending.value" class="texto-secundario">Carregando…</q-card-section>
      <q-card-section v-else-if="detalhe.error.value" class="texto-alerta">
        Não foi possível carregar: {{ detalhe.error.value.message }}
      </q-card-section>

      <template v-else-if="detalhe.data.value">
        <q-card-section class="q-pt-none">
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
        </q-card-section>

        <q-card-section class="q-pt-none">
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
          <p v-if="salvoAgora" role="status" class="aviso q-mt-md q-mb-none">
            <q-icon name="sym_r_check_circle" class="icone-interface" />Revisão registrada.
          </p>
        </q-card-section>

        <q-card-section v-if="!revisando" class="q-pt-none">
          <q-btn outline color="primary" icon="sym_r_edit_note" label="Registrar revisão" @click="revisando = true" />
        </q-card-section>

        <q-form v-if="revisando" novalidate class="revisao bg-creme q-ma-md q-pa-md" @submit.prevent="salvar">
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
            <q-input
              v-model="form.valorRevisado"
              class="col-12 col-sm-8"
              label="Nova previsão (R$) *"
              inputmode="decimal"
              placeholder="0,00"
              input-class="text-right codigo"
              outlined
              dense
              bg-color="white"
              :hint="ajudaValor"
              :error="!!erros.valorRevisado"
              :error-message="erros.valorRevisado"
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
    </q-card>
  </q-dialog>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 820px; }
.resumo { display: grid; grid-template-columns: 1fr 1fr; gap: 0.5rem 1.5rem; margin: 0; }
.resumo dt { font-size: 0.75rem; color: var(--grp-texto-secundario); }
.resumo dd { margin: 0; font-size: 0.9rem; }
.historico { width: 100%; border-collapse: collapse; }
.historico th, .historico td { padding: 0.45rem 0.5rem; border-bottom: 1px solid var(--grp-borda); vertical-align: top; }
.historico tfoot td { border-bottom: none; border-top: 2px solid var(--grp-interface); }
.revisao { border: 1px solid var(--grp-borda); border-radius: 8px; }
.titulo-secao { font-size: 1rem; margin: 0 0 0.75rem; }
</style>
