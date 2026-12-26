<script setup lang="ts">
import { useQuasar } from 'quasar'
import { reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useRegistroAberto } from '../../api/registroAberto'
import { useAcesso } from '../inicio/usuario'
import {
  type DadosIndicador,
  descreverFaixa,
  formatarPercentual,
  type Indicador,
  lerNumero,
  useExcluirIndicador,
  useImr,
  useSalvarGlosaMaxima,
  useSalvarIndicador,
} from './fiscalizacao'

const props = defineProps<{ contratoId: number }>()
const $q = useQuasar()
const { editar: podeEditar, completo: podeExcluir } = useAcesso('contratos')

const imr = useImr(() => props.contratoId)
const salvar = useSalvarIndicador(() => props.contratoId)
const excluir = useExcluirIndicador(() => props.contratoId)
const salvarMaxima = useSalvarGlosaMaxima(() => props.contratoId)

// ---- Glosa máxima ----
const maximaTexto = ref('')
const erroMaxima = ref<string | null>(null)
const maximaAberta = useRegistroAberto({
  registro: () => imr.data.value,
  versao: (i) => i.versao,
  dados: (i) => i.glosaMaximaPercentual,
  preencher: (i) => (maximaTexto.value = i.glosaMaximaPercentual === null ? '' : String(i.glosaMaximaPercentual).replace('.', ',')),
  estado: () => maximaTexto.value,
})
async function gravarMaxima() {
  erroMaxima.value = null
  if (!maximaAberta.versao.value) return
  const v = maximaTexto.value.trim() ? lerNumero(maximaTexto.value) : null
  if (v !== null && (Number.isNaN(v) || v <= 0 || v > 100)) {
    erroMaxima.value = 'Informe um percentual entre 0 e 100, ou deixe vazio para não limitar.'
    return
  }
  try {
    maximaAberta.gravado(await salvarMaxima.mutateAsync({ glosaMaximaPercentual: v, versao: maximaAberta.versao.value }))
    $q.notify({ type: 'positive', message: 'Glosa máxima salva.' })
  } catch (err) {
    erroMaxima.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar.'
  }
}

// ---- Indicador ----
interface FaixaTexto { de: string; ate: string; glosa: string }
const aberto = ref(false)
const editandoId = ref<number | null>(null)
const editandoVersao = ref<string | null>(null)
const form = reactive<Omit<DadosIndicador, 'faixas'>>({
  nome: '', finalidade: null, meta: '', formaAfericao: null, unidadeMedida: null, ativo: true,
})
const faixas = ref<FaixaTexto[]>([])
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

const num = (v: number | null) => (v === null ? '' : String(v).replace('.', ','))

function abrir(i: Indicador | null) {
  editandoId.value = i?.id ?? null
  editandoVersao.value = i?.versao ?? null
  Object.assign(form, {
    nome: i?.nome ?? '', finalidade: i?.finalidade ?? null, meta: i?.meta ?? '', formaAfericao: i?.formaAfericao ?? null,
    unidadeMedida: i?.unidadeMedida ?? '%', ativo: i?.ativo ?? true,
  })
  faixas.value = i
    ? i.faixas.map((f) => ({ de: num(f.de), ate: num(f.ate), glosa: num(f.percentualGlosa) }))
    : [
        { de: '95', ate: '', glosa: '0' },
        { de: '90', ate: '94,99', glosa: '2' },
        { de: '', ate: '89,99', glosa: '5' },
      ]
  erros.value = {}
  erroGeral.value = null
  aberto.value = true
}

async function enviar() {
  const e: Record<string, string> = {}
  if (!form.nome.trim()) e.nome = 'Informe o nome'
  if (!form.meta.trim()) e.meta = 'Informe a meta'
  const convertidas = faixas.value.map((f, i) => {
    const de = f.de.trim() ? lerNumero(f.de) : null
    const ate = f.ate.trim() ? lerNumero(f.ate) : null
    const glosa = lerNumero(f.glosa)
    if ((de !== null && Number.isNaN(de)) || (ate !== null && Number.isNaN(ate))) e[`faixa${i}`] = 'Número inválido'
    else if (Number.isNaN(glosa) || glosa < 0 || glosa > 100) e[`faixa${i}`] = 'Glosa entre 0 e 100%'
    return { de, ate, percentualGlosa: glosa }
  })
  if (!convertidas.length) e.faixas = 'Inclua ao menos uma faixa'
  erros.value = e
  if (Object.keys(e).length) return
  try {
    await salvar.mutateAsync({
      id: editandoId.value,
      versao: editandoVersao.value,
      dados: { ...form, nome: form.nome.trim(), meta: form.meta.trim(), faixas: convertidas },
    })
    aberto.value = false
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar. Tente novamente.'
  }
}

function confirmarExclusao(i: Indicador) {
  $q.dialog({
    title: 'Excluir indicador?',
    message: `"${i.nome}" sai do IMR deste contrato.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(() =>
    excluir.mutate(i.id, {
      onError: (err) => $q.notify({ type: 'negative', message: err instanceof ErroApi ? err.message : 'Não foi possível excluir.' }),
    }),
  )
}
</script>

<template>
  <div class="q-gutter-y-md">
    <p class="texto-secundario q-mb-none">
      Instrumento de Medição de Resultado (IMR) ou Acordo de Nível de Serviço (ANS) previsto no contrato. Cada indicador
      tem uma meta e faixas: o resultado medido no mês define o percentual de glosa da fatura, aplicado no ateste.
    </p>

    <div class="row items-start q-col-gutter-md">
      <q-input
        v-model="maximaTexto"
        class="col-12 col-sm-4"
        label="Glosa máxima por fatura (%)"
        hint="Soma das glosas do IMR não passa deste limite. Vazio = sem limite."
        outlined
        dense
        inputmode="decimal"
        :readonly="!podeEditar"
        :error="!!erroMaxima"
        :error-message="erroMaxima ?? undefined"
      />
      <div v-if="podeEditar" class="col-auto">
        <q-btn outline color="primary" no-caps label="Salvar limite" :loading="salvarMaxima.isPending.value" @click="gravarMaxima" />
      </div>
      <div class="col text-right">
        <q-btn v-if="podeEditar" unelevated color="primary" icon="sym_r_add" label="Incluir indicador" @click="abrir(null)" />
      </div>
    </div>

    <p v-if="imr.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="imr.data.value?.indicadores.length === 0" class="texto-secundario">
      Nenhum indicador cadastrado. Sem indicadores, o ateste só tem glosa adicional (com motivo).
    </p>
    <div v-else-if="imr.data.value" class="row q-col-gutter-md">
      <div v-for="i in imr.data.value.indicadores" :key="i.id" class="col-12 col-md-6">
        <q-card flat bordered class="cartao" :class="{ inativo: !i.ativo }">
          <q-card-section>
            <div class="row items-start justify-between no-wrap">
              <div>
                <h3 class="nome">{{ i.nome }}</h3>
                <p class="q-mb-xs"><span class="texto-secundario">Meta:</span> {{ i.meta }}</p>
                <p v-if="i.formaAfericao" class="q-mb-xs texto-secundario">Aferição: {{ i.formaAfericao }}</p>
                <span v-if="!i.ativo" class="situacao">Inativo</span>
              </div>
              <div class="acoes">
                <q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_edit" label="Alterar" @click="abrir(i)" />
                <q-btn v-if="podeExcluir" flat dense no-caps color="primary" icon="sym_r_delete" label="Excluir" @click="confirmarExclusao(i)" />
              </div>
            </div>
            <table class="faixas q-mt-sm">
              <thead><tr><th>Resultado no mês</th><th>Glosa na fatura</th></tr></thead>
              <tbody>
                <tr v-for="(f, k) in i.faixas" :key="k">
                  <td>{{ descreverFaixa(f, i.unidadeMedida) }}</td>
                  <td class="codigo">{{ formatarPercentual(f.percentualGlosa) }}</td>
                </tr>
              </tbody>
            </table>
          </q-card-section>
        </q-card>
      </div>
    </div>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-indicador">
        <q-form novalidate @submit.prevent="enviar">
          <q-card-section>
            <h2 id="titulo-indicador" class="titulo-dialogo">{{ editandoId ? 'Alterar indicador' : 'Incluir indicador do IMR' }}</h2>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <q-input
              v-model="form.nome"
              class="col-12 col-sm-8"
              label="Indicador *"
              placeholder="Ex.: Postos de trabalho cobertos"
              outlined
              dense
              maxlength="200"
              :error="!!erros.nome"
              :error-message="erros.nome"
            />
            <q-input v-model="form.unidadeMedida" class="col-12 col-sm-4" label="Unidade do resultado" placeholder="%, horas…" outlined dense maxlength="30" />
            <q-input
              v-model="form.meta"
              class="col-12"
              label="Meta *"
              placeholder="Ex.: ao menos 95% das horas contratadas"
              outlined
              dense
              maxlength="500"
              :error="!!erros.meta"
              :error-message="erros.meta"
            />
            <q-input v-model="form.finalidade" class="col-12" label="Finalidade" outlined dense maxlength="1000" />
            <q-input v-model="form.formaAfericao" class="col-12" type="textarea" autogrow label="Forma de aferição" outlined dense maxlength="1000" />
            <div class="col-12">
              <p class="q-mb-xs"><strong>Faixas</strong> <span class="texto-secundario">(deixe "de" ou "até" vazio para não limitar)</span></p>
              <div v-for="(f, k) in faixas" :key="k" class="row q-col-gutter-sm items-start">
                <q-input v-model="f.de" class="col-3" :label="`De (faixa ${k + 1})`" outlined dense inputmode="decimal" />
                <q-input v-model="f.ate" class="col-3" label="Até" outlined dense inputmode="decimal" />
                <q-input
                  v-model="f.glosa"
                  class="col-4"
                  label="Glosa (%) *"
                  outlined
                  dense
                  inputmode="decimal"
                  :error="!!erros[`faixa${k}`]"
                  :error-message="erros[`faixa${k}`]"
                />
                <div class="col-2">
                  <q-btn flat dense round color="primary" icon="sym_r_close" :aria-label="`Tirar faixa ${k + 1}`" @click="faixas.splice(k, 1)" />
                </div>
              </div>
              <q-btn flat dense no-caps color="primary" icon="sym_r_add" label="Incluir faixa" @click="faixas.push({ de: '', ate: '', glosa: '' })" />
              <p v-if="erros.faixas" class="texto-alerta">{{ erros.faixas }}</p>
            </div>
            <q-checkbox v-model="form.ativo" class="col-12" label="Ativo (pedido no ateste)" />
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
.dialogo { width: 100%; max-width: 680px; }
.cartao { border-color: var(--grp-interface); height: 100%; }
.cartao.inativo { opacity: 0.7; border-style: dashed; }
.nome { font-size: 1rem; margin: 0 0 0.25rem; color: var(--grp-primario); }
.acoes { white-space: nowrap; }
.faixas { border-collapse: collapse; width: 100%; font-size: 0.9rem; }
.faixas th { text-align: left; font-weight: 600; border-bottom: 2px solid var(--grp-interface); padding: 0.2rem 0.4rem; }
.faixas td { border-bottom: 1px solid var(--grp-divisoria); padding: 0.2rem 0.4rem; }
</style>
