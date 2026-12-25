<script setup lang="ts">
import { computed, nextTick, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { z } from 'zod'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useAcesso } from '../inicio/usuario'
import { validar } from '../../componentes/validacao'
import {
  opcoes,
  TIPOS_DOCUMENTO,
  TIPOS_LANCAMENTO,
  type TipoLancamento,
  type TipoDocumento,
  fontesAtivas,
  useFontes,
  useNaturezas,
  useRegistrarArrecadacao,
  useUnidadesGestoras,
} from './arrecadacao'
import { formatarMoeda, hojeIso, lerValor, MESES } from './formato'

const obrigatorio = (msg: string) => z.number({ error: msg }).nullable().refine((v) => v !== null, msg)

const esquema = z
  .object({
    tipo: z.string(),
    unidadeGestoraId: obrigatorio('Informe a Unidade Gestora'),
    dataCredito: z.string().min(1, 'Informe a data do crédito'),
    competencia: obrigatorio('Informe o mês de competência'),
    naturezaId: z.number().nullable(),
    fonteId: obrigatorio('Informe a fonte de recurso'),
    valor: z.string().min(1, 'Informe o valor'),
    tipoDocumento: z.string().min(1, 'Informe o tipo de documento'),
    numeroDocumento: z.string().max(60, 'Máximo de 60 caracteres'),
    historico: z.string().max(500, 'Máximo de 500 caracteres'),
  })
  .superRefine((d, ctx) => {
    if (d.tipo === 'RECEITA' && d.naturezaId === null) {
      ctx.addIssue({ code: 'custom', path: ['naturezaId'], message: 'Informe a natureza de receita' })
    }
    const valor = lerValor(d.valor)
    if (d.valor && (Number.isNaN(valor) || valor <= 0)) {
      ctx.addIssue({ code: 'custom', path: ['valor'], message: 'Valor inválido. Use o formato 1.234,56' })
    }
    if (d.dataCredito && d.dataCredito > hojeIso()) {
      ctx.addIssue({ code: 'custom', path: ['dataCredito'], message: 'A data do crédito não pode ser futura' })
    }
  })

const router = useRouter()
const podePrever = useAcesso('receita').completo
const unidades = useUnidadesGestoras('receita')
const naturezas = useNaturezas()
const fontes = useFontes()
const registrar = useRegistrarArrecadacao()
const hoje = hojeIso()

const form = reactive({
  tipo: 'RECEITA' as TipoLancamento,
  unidadeGestoraId: null as number | null,
  dataCredito: hoje,
  competencia: Number(hoje.slice(5, 7)) as number | null,
  naturezaId: null as number | null,
  fonteId: null as number | null,
  valor: '',
  tipoDocumento: 'DEPOSITO' as TipoDocumento,
  numeroDocumento: '',
  historico: '',
})
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)
const salvoAgora = ref<number | null>(null)
const salvando = ref(false)
/** Aviso de receita parecida já gravada, à espera da decisão da pessoa. */
const repetida = ref<{ mensagem: string; continuar: boolean } | null>(null)
const avisoAberto = computed({
  get: () => repetida.value !== null,
  set: (v) => {
    if (!v) repetida.value = null
  },
})
const campoValor = ref<{ focus: () => void } | null>(null)

const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const opcoesNatureza = computed(() => opcoes(naturezas.data.value, (n) => n.descricao))
const opcoesFonte = computed(() => opcoes(fontesAtivas(fontes.data.value), (f) => f.descricao))
const opcoesMes = MESES.map((label, i) => ({ value: i + 1, label }))
const transferencia = computed(() => form.tipo === 'TRANSFERENCIA_TESOURO')
const opcoesLancamento = Object.entries(TIPOS_LANCAMENTO).map(([value, label]) => ({ value, label }))
const opcoesTipo = Object.entries(TIPOS_DOCUMENTO).map(([value, label]) => ({ value, label }))

const valorDigitado = computed(() => lerValor(form.valor ?? ''))
const ajudaValor = computed(() =>
  !Number.isNaN(valorDigitado.value) && valorDigitado.value > 0 ? formatarMoeda(valorDigitado.value) : 'Ex.: 1.234,56',
)

function aoMudarData(valor: string | number | null) {
  const mes = Number(String(valor ?? '').slice(5, 7))
  if (mes) form.competencia = mes
}

async function salvar(continuar: boolean, confirmarRepetida = false) {
  repetida.value = null
  erroGeral.value = null
  erros.value = validar(esquema, form)
  if (Object.keys(erros.value).length) return
  salvando.value = true
  try {
    const salva = await registrar.mutateAsync({
      tipo: form.tipo,
      unidadeGestoraId: form.unidadeGestoraId!,
      dataCredito: form.dataCredito,
      competencia: form.competencia!,
      naturezaId: transferencia.value ? null : form.naturezaId,
      fonteId: form.fonteId!,
      valor: lerValor(form.valor),
      tipoDocumento: form.tipoDocumento,
      numeroDocumento: form.numeroDocumento,
      historico: form.historico,
      ...(confirmarRepetida ? { confirmarRepetida } : {}),
    })
    if (continuar) {
      // mantém UG, data, competência, natureza e fonte para agilizar lançamentos em sequência
      salvoAgora.value = salva.valor
      form.valor = ''
      form.numeroDocumento = ''
      form.historico = ''
      await nextTick()
      campoValor.value?.focus()
    } else {
      await router.push({ path: '/receitas', query: { salvo: '1' } })
    }
  } catch (e) {
    const erro = e instanceof ErroApi ? e : new ErroApi(0, 'Não foi possível salvar. Tente de novo.')
    if (erro.confirmar) {
      repetida.value = { mensagem: erro.message, continuar }
      return
    }
    erros.value = { ...erro.campos }
    erroGeral.value = erro.message
  } finally {
    salvando.value = false
  }
}
</script>

<template>
  <section class="formulario q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Execução · Receitas arrecadadas</p>
        <h1 class="titulo-pagina">Nova receita</h1>
      </div>
      <q-btn v-if="podePrever" outline color="primary" icon="sym_r_edit_calendar" label="Previsão de Receita" to="/previsoes/cadastro" />
    </header>

    <p v-if="salvoAgora !== null" role="status" class="aviso">
      <q-icon name="sym_r_check_circle" class="icone-interface" />Lançamento de {{ formatarMoeda(salvoAgora) }} salvo. Preencha a próxima.
    </p>
    <p v-if="erroGeral" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGeral }}</p>

    <q-form novalidate class="row q-col-gutter-md" @submit.prevent="salvar(false)">
      <div class="col-12">
        <q-option-group v-model="form.tipo" :options="opcoesLancamento" inline color="primary" aria-label="Tipo de lançamento" />
        <p v-if="transferencia" class="aviso q-mb-none">
          <q-icon name="sym_r_info" />
          <span>
            Repasse do Estado. Não tem natureza de receita e não entra no Previsto x realizado: aparece em um total à
            parte.
          </span>
        </p>
      </div>

      <SelectPesquisavel
        v-model="form.unidadeGestoraId"
        class="col-12"
        rotulo="Unidade Gestora *"
        :opcoes="opcoesUg"
        :error="!!erros.unidadeGestoraId"
        :error-message="erros.unidadeGestoraId"
      />

      <q-input
        v-model="form.dataCredito"
        class="col-12 col-sm-6"
        type="date"
        label="Data do crédito *"
        stack-label
        outlined
        dense
        :max="hoje"
        :error="!!erros.dataCredito"
        :error-message="erros.dataCredito"
        @update:model-value="aoMudarData"
      />

      <q-select
        v-model="form.competencia"
        class="col-12 col-sm-6"
        label="Mês de competência *"
        :options="opcoesMes"
        emit-value
        map-options
        outlined
        dense
        hint="Preenchido pela data do crédito; altere se for de outro mês"
        :error="!!erros.competencia"
        :error-message="erros.competencia"
      />

      <SelectPesquisavel
        v-if="!transferencia"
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

      <q-select
        v-model="form.tipoDocumento"
        class="col-12 col-sm-6"
        label="Tipo de documento *"
        :options="opcoesTipo"
        emit-value
        map-options
        outlined
        dense
        :error="!!erros.tipoDocumento"
        :error-message="erros.tipoDocumento"
      />

      <q-input
        v-model="form.numeroDocumento"
        class="col-12 col-sm-6"
        label="Número do documento"
        outlined
        dense
        hint="O mesmo documento não pode ser lançado duas vezes na UG no mesmo ano"
        :error="!!erros.numeroDocumento"
        :error-message="erros.numeroDocumento"
      />

      <q-input
        ref="campoValor"
        v-model="form.valor"
        class="col-12 col-sm-6"
        label="Valor (R$) *"
        inputmode="decimal"
        placeholder="0,00"
        input-class="text-right codigo"
        outlined
        dense
        :hint="ajudaValor"
        :error="!!erros.valor"
        :error-message="erros.valor"
      />

      <q-input
        v-model="form.historico"
        class="col-12"
        type="textarea"
        rows="3"
        label="Histórico"
        outlined
        dense
        :error="!!erros.historico"
        :error-message="erros.historico"
      />

      <div class="col-12 row q-gutter-sm">
        <q-btn type="submit" unelevated color="primary" icon="sym_r_save" label="Salvar" :loading="salvando" />
        <q-btn outline color="primary" label="Salvar e lançar outra" :disable="salvando" @click="salvar(true)" />
        <q-space />
        <q-btn flat color="primary" label="Cancelar" to="/receitas" />
      </div>
    </q-form>

    <q-dialog v-model="avisoAberto">
      <q-card v-if="repetida" class="dialogo" role="dialog" aria-labelledby="titulo-repetida">
        <q-card-section>
          <h2 id="titulo-repetida" class="titulo-dialogo">{{ transferencia ? 'Transferência' : 'Receita' }} parecida já lançada</h2>
        </q-card-section>
        <q-card-section>
          <p class="q-mb-none">{{ repetida.mensagem }}</p>
        </q-card-section>
        <q-card-actions align="right" class="q-pa-md">
          <q-btn v-close-popup outline color="primary" label="Voltar e conferir" autofocus />
          <q-btn unelevated color="primary" label="Gravar assim mesmo" @click="salvar(repetida.continuar, true)" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.formulario { max-width: 860px; }
.dialogo { width: 100%; max-width: 480px; }
</style>
