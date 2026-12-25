<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import {
  type Arrecadacao,
  opcoes,
  TIPOS_DOCUMENTO,
  type TipoDocumento,
  useAlterarArrecadacao,
  useFontes,
  useNaturezas,
  useUnidadesGestoras,
} from './arrecadacao'
import { hojeIso, lerValor, MESES } from './formato'

/** Correção de receita já lançada: só o Administrador Geral, com justificativa pedida ao gravar. */
const props = defineProps<{ receita: Arrecadacao | null }>()
const emit = defineEmits<{ fechar: []; alterada: [] }>()

const unidades = useUnidadesGestoras()
const naturezas = useNaturezas()
const fontes = useFontes()
const alterar = useAlterarArrecadacao()

const form = reactive({
  unidadeGestoraId: null as number | null,
  dataCredito: '',
  competencia: 1,
  naturezaId: null as number | null,
  fonteId: null as number | null,
  valor: '',
  tipoDocumento: 'DEPOSITO' as TipoDocumento,
  numeroDocumento: '',
  historico: '',
})
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)
/** Aviso de receita parecida já gravada, à espera da decisão da pessoa. */
const repetida = ref<string | null>(null)

const transferencia = computed(() => props.receita?.tipo === 'TRANSFERENCIA_TESOURO')

const aberto = computed({
  get: () => props.receita !== null,
  set: (v) => {
    if (!v) emit('fechar')
  },
})
watch(
  () => props.receita,
  (r) => {
    erros.value = {}
    erroGeral.value = null
    repetida.value = null
    if (!r) return
    Object.assign(form, {
      unidadeGestoraId: r.unidadeGestora.id,
      dataCredito: r.dataCredito,
      competencia: r.competencia,
      naturezaId: r.natureza?.id ?? null,
      fonteId: r.fonte.id,
      valor: r.valor.toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 }),
      tipoDocumento: r.tipoDocumento,
      numeroDocumento: r.numeroDocumento ?? '',
      historico: r.historico ?? '',
    })
  },
  { immediate: true },
)

const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const opcoesNatureza = computed(() => opcoes(naturezas.data.value, (n) => n.descricao))
const opcoesFonte = computed(() => opcoes(fontes.data.value, (f) => f.descricao))
const opcoesMes = MESES.map((label, i) => ({ value: i + 1, label }))
const opcoesTipo = Object.entries(TIPOS_DOCUMENTO).map(([value, label]) => ({ value, label }))

function conferir(): Record<string, string> {
  const e: Record<string, string> = {}
  const valor = lerValor(form.valor)
  if (!form.unidadeGestoraId) e.unidadeGestoraId = 'Informe a Unidade Gestora'
  if (!form.dataCredito) e.dataCredito = 'Informe a data do crédito'
  if (!transferencia.value && !form.naturezaId) e.naturezaId = 'Informe a natureza de receita'
  if (!form.fonteId) e.fonteId = 'Informe a fonte de recurso'
  if (Number.isNaN(valor) || valor <= 0) e.valor = 'Valor inválido. Use o formato 1.234,56'
  return e
}

async function salvar(confirmarRepetida = false) {
  if (!props.receita) return
  repetida.value = null
  erroGeral.value = null
  erros.value = conferir()
  if (Object.keys(erros.value).length) return
  try {
    await alterar.mutateAsync({
      id: props.receita.id,
      versao: props.receita.versao,
      dados: {
        ...form,
        unidadeGestoraId: form.unidadeGestoraId!,
        tipo: props.receita.tipo,
        naturezaId: form.naturezaId,
        fonteId: form.fonteId!,
        valor: lerValor(form.valor),
        ...(confirmarRepetida ? { confirmarRepetida } : {}),
      },
    })
    emit('alterada')
    emit('fechar')
  } catch (e) {
    const erro = e instanceof ErroApi ? e : new ErroApi(0, 'Não foi possível salvar. Tente de novo.')
    if (erro.confirmar) {
      repetida.value = erro.message
      return
    }
    erros.value = { ...erro.campos }
    erroGeral.value = erro.message
  }
}
</script>

<template>
  <q-dialog v-model="aberto" persistent>
    <q-card v-if="receita" class="dialogo" role="dialog" aria-labelledby="titulo-alteracao">
      <q-form novalidate @submit.prevent="salvar()">
        <q-card-section>
          <p class="sobretitulo">Administrador Geral</p>
          <h2 id="titulo-alteracao" class="titulo-dialogo">{{ transferencia ? 'Alterar transferência lançada' : 'Alterar receita lançada' }}</h2>
        </q-card-section>
        <q-card-section class="row q-col-gutter-md q-pt-none">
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
            class="col-12 col-sm-4"
            type="date"
            label="Data do crédito *"
            stack-label
            outlined
            dense
            :max="hojeIso()"
            :error="!!erros.dataCredito"
            :error-message="erros.dataCredito"
          />
          <q-select
            v-model="form.competencia"
            class="col-12 col-sm-4"
            label="Mês de competência *"
            :options="opcoesMes"
            emit-value
            map-options
            outlined
            dense
            :error="!!erros.competencia"
            :error-message="erros.competencia"
          />
          <q-input
            v-model="form.valor"
            class="col-12 col-sm-4"
            label="Valor (R$) *"
            inputmode="decimal"
            input-class="text-right codigo"
            outlined
            dense
            :error="!!erros.valor"
            :error-message="erros.valor"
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
          />
          <q-input
            v-model="form.numeroDocumento"
            class="col-12 col-sm-6"
            label="Número do documento"
            maxlength="60"
            outlined
            dense
            :error="!!erros.numeroDocumento"
            :error-message="erros.numeroDocumento"
          />
          <q-input v-model="form.historico" class="col-12" type="textarea" rows="2" maxlength="500" label="Histórico" outlined dense />
          <p v-if="erroGeral" role="alert" class="col-12 aviso aviso--alerta q-mb-none"><q-icon name="sym_r_error" />{{ erroGeral }}</p>
          <p v-if="repetida" role="alert" class="col-12 aviso aviso--alerta q-mb-none"><q-icon name="sym_r_warning" />{{ repetida }}</p>
        </q-card-section>
        <q-card-actions align="right" class="q-pa-md">
          <q-btn v-close-popup outline color="primary" label="Cancelar" />
          <q-btn v-if="repetida" unelevated color="primary" label="Gravar assim mesmo" :loading="alterar.isPending.value" @click="salvar(true)" />
          <q-btn v-else type="submit" unelevated color="primary" label="Salvar alteração" :loading="alterar.isPending.value" />
        </q-card-actions>
      </q-form>
    </q-card>
  </q-dialog>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 720px; }
</style>
