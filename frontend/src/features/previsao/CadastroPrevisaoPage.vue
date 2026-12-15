<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { z } from 'zod'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { validar } from '../../componentes/validacao'
import { opcoes, useFontes, useNaturezas, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarMoeda, lerValor } from '../receita/formato'
import PainelHistoricoPrevisao from './PainelHistoricoPrevisao.vue'
import { exercicios, useIncluirPrevisao, usePrevisoes } from './previsao'

const unidades = useUnidadesGestoras()
const naturezas = useNaturezas()
const fontes = useFontes()
const incluir = useIncluirPrevisao()

const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const opcoesNatureza = computed(() => opcoes(naturezas.data.value, (n) => n.descricao))
const opcoesFonte = computed(() => opcoes(fontes.data.value, (f) => f.descricao))

// 1. Identificação: qual previsão (exercício + UG + natureza + fonte)
const chave = reactive({
  exercicio: new Date().getFullYear() as number | null,
  unidadeGestoraId: null as number | null,
  naturezaId: null as number | null,
  fonteId: null as number | null,
})
const completa = computed(() => !!(chave.exercicio && chave.unidadeGestoraId && chave.naturezaId && chave.fonteId))

const doExercicio = usePrevisoes(
  () => ({ exercicio: chave.exercicio ?? 0, unidadeGestoraId: chave.unidadeGestoraId }),
  () => !!(chave.exercicio && chave.unidadeGestoraId),
)
const existente = computed(() =>
  completa.value
    ? (doExercicio.data.value?.itens.find((p) => p.natureza.id === chave.naturezaId && p.fonte.id === chave.fonteId) ??
      null)
    : null,
)
const carregando = computed(() => completa.value && doExercicio.isPending.value)

// 2. Previsão inicial (LOA), quando ainda não existe
const esquemaLoa = z
  .object({
    valorInicial: z.string().trim().min(1, 'Informe o valor previsto na LOA'),
    atoLoa: z.string().max(120, 'Máximo de 120 caracteres'),
  })
  .superRefine((d, ctx) => {
    if (d.valorInicial.trim() && Number.isNaN(lerValor(d.valorInicial))) {
      ctx.addIssue({ code: 'custom', path: ['valorInicial'], message: 'Valor inválido. Use o formato 1.234,56' })
    }
  })
const loa = reactive({ valorInicial: '', atoLoa: '' })
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)
const loaSalva = ref(false)

watch(chave, () => {
  erros.value = {}
  erroGeral.value = null
  loaSalva.value = false
})

const valorDigitado = computed(() => lerValor(loa.valorInicial))
const ajudaValor = computed(() => (Number.isNaN(valorDigitado.value) ? 'Ex.: 1.234,56' : formatarMoeda(valorDigitado.value)))

async function salvarLoa() {
  erroGeral.value = null
  erros.value = validar(esquemaLoa, loa)
  if (Object.keys(erros.value).length || !completa.value) return
  try {
    await incluir.mutateAsync({
      unidadeGestoraId: chave.unidadeGestoraId!,
      exercicio: chave.exercicio!,
      naturezaId: chave.naturezaId!,
      fonteId: chave.fonteId!,
      valorInicial: lerValor(loa.valorInicial),
      atoLoa: loa.atoLoa.trim() || null,
    })
    Object.assign(loa, { valorInicial: '', atoLoa: '' })
    loaSalva.value = true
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
  <section class="formulario q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Cadastros</p>
        <h1 class="titulo-pagina">Cadastro da receita prevista</h1>
      </div>
      <q-btn outline color="primary" icon="sym_r_list" label="Ver previsões do exercício" to="/previsoes" />
    </header>

    <p class="texto-secundario q-mb-none">
      Escolha o exercício, a UG, a natureza e a fonte. Se ainda não houver previsão, cadastre o valor da LOA.
      Se já houver, registre as revisões do ano. O valor da LOA e cada revisão ficam guardados separadamente.
    </p>

    <fieldset class="etapa bg-creme">
      <legend class="etapa__titulo">1. Identificação</legend>
      <div class="row q-col-gutter-md">
        <q-select
          v-model="chave.exercicio"
          class="col-12 col-sm-3"
          :options="exercicios()"
          label="Exercício *"
          outlined
          dense
          bg-color="white"
        />
        <SelectPesquisavel v-model="chave.unidadeGestoraId" class="col-12 col-sm-9" rotulo="Unidade Gestora *" :opcoes="opcoesUg" bg-color="white" />
        <SelectPesquisavel v-model="chave.naturezaId" class="col-12" rotulo="Natureza de receita *" :opcoes="opcoesNatureza" bg-color="white" />
        <SelectPesquisavel v-model="chave.fonteId" class="col-12" rotulo="Fonte de recurso *" :opcoes="opcoesFonte" bg-color="white" />
      </div>
    </fieldset>

    <p v-if="!completa" class="vazio">Preencha os quatro campos acima para cadastrar a LOA ou as revisões.</p>
    <p v-else-if="carregando" class="texto-secundario">Procurando previsão…</p>
    <p v-else-if="doExercicio.error.value" class="texto-alerta">
      Não foi possível consultar: {{ doExercicio.error.value.message }}
    </p>

    <q-form v-else-if="!existente" novalidate class="etapa" @submit.prevent="salvarLoa">
      <h2 class="etapa__titulo">2. Previsão inicial (LOA)</h2>
      <p class="texto-secundario">
        Ainda não há previsão para esta combinação em {{ chave.exercicio }}. Informe o valor da LOA. Depois de salvo ele
        não muda: as alterações do ano entram como revisões.
      </p>
      <div class="row q-col-gutter-md">
        <q-input
          v-model="loa.valorInicial"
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
          v-model="loa.atoLoa"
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
        <div class="col-12 row justify-end">
          <q-btn type="submit" unelevated color="primary" icon="sym_r_save" label="Salvar LOA" :loading="incluir.isPending.value" />
        </div>
      </div>
    </q-form>

    <div v-else class="etapa">
      <h2 class="etapa__titulo">2. LOA e revisões</h2>
      <p v-if="loaSalva" role="status" class="aviso">
        <q-icon name="sym_r_check_circle" class="icone-interface" />LOA salva. Quando houver revisão, registre aqui.
      </p>
      <PainelHistoricoPrevisao :previsao-id="existente.id" />
    </div>
  </section>
</template>

<style scoped>
.formulario { max-width: 900px; }
.etapa { border: 1px solid var(--grp-borda); border-radius: 8px; padding: 1rem 1.25rem 1.25rem; margin-left: 0; margin-right: 0; }
.etapa__titulo { font-size: 1.05rem; font-weight: 700; color: var(--grp-primario); margin: 0 0 0.75rem; padding: 0 0.25rem; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 1.5rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
