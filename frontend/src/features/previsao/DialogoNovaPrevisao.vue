<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { z } from 'zod'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { validar } from '../../componentes/validacao'
import { opcoes, useFontes, useNaturezas, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarMoeda, lerValor } from '../receita/formato'
import { exercicios, useIncluirPrevisao } from './previsao'

const props = defineProps<{ exercicio: number; unidadeGestoraId?: number | null }>()
const aberto = defineModel<boolean>({ required: true })

const obrigatorio = (msg: string) => z.number({ error: msg }).nullable().refine((v) => v !== null, msg)
const esquema = z
  .object({
    unidadeGestoraId: obrigatorio('Informe a Unidade Gestora'),
    exercicio: obrigatorio('Informe o exercício'),
    naturezaId: obrigatorio('Informe a natureza de receita'),
    fonteId: obrigatorio('Informe a fonte de recurso'),
    valorInicial: z.string().trim().min(1, 'Informe o valor previsto na LOA'),
    atoLoa: z.string().max(120, 'Máximo de 120 caracteres'),
  })
  .superRefine((d, ctx) => {
    if (d.valorInicial.trim() && Number.isNaN(lerValor(d.valorInicial))) {
      ctx.addIssue({ code: 'custom', path: ['valorInicial'], message: 'Valor inválido. Use o formato 1.234,56' })
    }
  })

const unidades = useUnidadesGestoras()
const naturezas = useNaturezas()
const fontes = useFontes()
const incluir = useIncluirPrevisao()

const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const opcoesNatureza = computed(() => opcoes(naturezas.data.value, (n) => n.descricao))
const opcoesFonte = computed(() => opcoes(fontes.data.value, (f) => f.descricao))

const vazio = () => ({
  unidadeGestoraId: props.unidadeGestoraId ?? null,
  exercicio: props.exercicio as number | null,
  naturezaId: null as number | null,
  fonteId: null as number | null,
  valorInicial: '',
  atoLoa: '',
})
const form = reactive(vazio())
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

const valorDigitado = computed(() => lerValor(form.valorInicial))
const ajudaValor = computed(() =>
  Number.isNaN(valorDigitado.value) ? 'Ex.: 1.234,56' : formatarMoeda(valorDigitado.value),
)

function limpar() {
  Object.assign(form, vazio())
  erros.value = {}
  erroGeral.value = null
}

async function salvar() {
  erroGeral.value = null
  erros.value = validar(esquema, form)
  if (Object.keys(erros.value).length) return
  try {
    await incluir.mutateAsync({
      unidadeGestoraId: form.unidadeGestoraId!,
      exercicio: form.exercicio!,
      naturezaId: form.naturezaId!,
      fonteId: form.fonteId!,
      valorInicial: lerValor(form.valorInicial),
      atoLoa: form.atoLoa.trim() || null,
    })
    aberto.value = false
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
  <q-dialog v-model="aberto" @before-show="limpar">
    <q-card class="dialogo" role="dialog" aria-labelledby="titulo-nova-previsao">
      <q-form novalidate @submit.prevent="salvar">
        <q-card-section>
          <h2 id="titulo-nova-previsao" class="titulo-dialogo">Nova previsão (LOA)</h2>
          <p class="texto-secundario q-mb-none q-mt-xs">
            Valor inicialmente previsto na LOA. Depois de salvo, ele não muda: alterações ao longo do ano
            entram como revisões, e todas ficam no histórico.
          </p>
        </q-card-section>

        <q-card-section class="row q-col-gutter-md">
          <q-select
            v-model="form.exercicio"
            class="col-12 col-sm-4"
            :options="exercicios()"
            label="Exercício *"
            outlined
            dense
            :error="!!erros.exercicio"
            :error-message="erros.exercicio"
          />
          <SelectPesquisavel
            v-model="form.unidadeGestoraId"
            class="col-12 col-sm-8"
            rotulo="Unidade Gestora *"
            :opcoes="opcoesUg"
            :error="!!erros.unidadeGestoraId"
            :error-message="erros.unidadeGestoraId"
          />
          <SelectPesquisavel
            v-model="form.naturezaId"
            class="col-12"
            rotulo="Natureza de receita *"
            :opcoes="opcoesNatureza"
            :error="!!erros.naturezaId"
            :error-message="erros.naturezaId"
          />
          <SelectPesquisavel
            v-model="form.fonteId"
            class="col-12"
            rotulo="Fonte de recurso *"
            :opcoes="opcoesFonte"
            :error="!!erros.fonteId"
            :error-message="erros.fonteId"
          />
          <q-input
            v-model="form.valorInicial"
            class="col-12 col-sm-6"
            label="Valor previsto na LOA (R$) *"
            inputmode="decimal"
            placeholder="0,00"
            input-class="text-right codigo"
            outlined
            dense
            :hint="ajudaValor"
            :error="!!erros.valorInicial"
            :error-message="erros.valorInicial"
          />
          <q-input
            v-model="form.atoLoa"
            class="col-12 col-sm-6"
            label="Lei da LOA"
            placeholder="Ex.: Lei nº 18.000/2026"
            outlined
            dense
            :error="!!erros.atoLoa"
            :error-message="erros.atoLoa"
          />
          <p v-if="erroGeral" role="alert" class="col-12 aviso aviso--alerta q-mb-none">
            <q-icon name="sym_r_error" />{{ erroGeral }}
          </p>
        </q-card-section>

        <q-card-actions align="right" class="q-pa-md">
          <q-btn v-close-popup outline color="primary" label="Cancelar" />
          <q-btn type="submit" unelevated color="primary" label="Salvar" :loading="incluir.isPending.value" />
        </q-card-actions>
      </q-form>
    </q-card>
  </q-dialog>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 600px; }
</style>
