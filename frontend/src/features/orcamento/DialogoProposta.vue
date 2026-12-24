<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { fontesAtivas, opcoes, useFontes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarMoeda, lerValor } from '../receita/formato'
import { useClassificacoesDespesa } from './orcamento'
import { type EtapaCadastro, type LinhaProposta, useSalvarEtapa, useSalvarProposta } from './propostas'

/**
 * Inclui uma dotação na POS/PLOA (sem "linha") ou altera os valores de uma que já está na tabela.
 * Com "etapa", cuida só daquela etapa (telas POS e PLOA) e não mexe no valor da outra.
 */
const props = defineProps<{ exercicio: number; linha: LinhaProposta | null; etapa?: EtapaCadastro }>()
const aberto = defineModel<boolean>({ required: true })
const emit = defineEmits<{ salvo: [mensagem: string] }>()

const unidades = useUnidadesGestoras('orcamento')
const fontes = useFontes()
const funcoes = useClassificacoesDespesa('FUNCAO')
const subfuncoes = useClassificacoesDespesa('SUBFUNCAO')
const programas = useClassificacoesDespesa('PROGRAMA')
const acoes = useClassificacoesDespesa('ACAO')
const naturezas = useClassificacoesDespesa('NATUREZA')
const salvarProposta = useSalvarProposta()
const salvarEtapa = useSalvarEtapa()
const salvando = computed(() => salvarProposta.isPending.value || salvarEtapa.isPending.value)
const SIGLA = { pos: 'POS', ploa: 'PLOA' } as const

const texto = (i: { descricao: string }) => i.descricao
const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const opcoesFonte = computed(() => opcoes(fontesAtivas(fontes.data.value), texto))
const opcoesFuncao = computed(() => opcoes(funcoes.data.value, texto))
const opcoesSubfuncao = computed(() => opcoes(subfuncoes.data.value, texto))
const opcoesPrograma = computed(() => opcoes(programas.data.value, texto))
const opcoesAcao = computed(() => opcoes(acoes.data.value, texto))
const opcoesNatureza = computed(() => opcoes(naturezas.data.value, texto))

type Campo = 'unidadeGestoraId' | 'funcaoId' | 'subfuncaoId' | 'programaId' | 'acaoId' | 'naturezaId' | 'fonteId'
const OBRIGATORIOS: [Campo, string][] = [
  ['unidadeGestoraId', 'Informe a Unidade Gestora'],
  ['funcaoId', 'Informe a função'],
  ['subfuncaoId', 'Informe a subfunção'],
  ['programaId', 'Informe o programa'],
  ['acaoId', 'Informe a ação'],
  ['naturezaId', 'Informe a natureza da despesa'],
  ['fonteId', 'Informe a fonte de recurso'],
]

const numero = new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
const paraTexto = (v: number | null) => (v === null ? '' : numero.format(v))

const form = reactive({
  unidadeGestoraId: null as number | null,
  funcaoId: null as number | null,
  subfuncaoId: null as number | null,
  programaId: null as number | null,
  acaoId: null as number | null,
  naturezaId: null as number | null,
  fonteId: null as number | null,
  pos: '',
  ploa: '',
})
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)
const editando = computed(() => props.linha !== null)
const titulo = computed(() => {
  const sigla = props.etapa ? SIGLA[props.etapa] : 'POS e PLOA'
  return editando.value ? `${sigla} da dotação` : `Adicionar dotação à ${props.etapa ? sigla : 'POS/PLOA'}`
})
/** Pode apagar: na tela de uma etapa, se ela tem valor; na tela geral, se há POS ou PLOA gravada. */
const podeApagar = computed(() => {
  const l = props.linha
  if (!l) return false
  return props.etapa ? l[props.etapa] !== null : l.propostaId !== null
})

let versao: string | null = null
function preparar() {
  const l = props.linha
  versao = l?.versao ?? null
  Object.assign(form, {
    unidadeGestoraId: l?.unidadeGestora.id ?? null,
    funcaoId: l?.funcao.id ?? null,
    subfuncaoId: l?.subfuncao.id ?? null,
    programaId: l?.programa.id ?? null,
    acaoId: l?.acao.id ?? null,
    naturezaId: l?.natureza.id ?? null,
    fonteId: l?.fonte.id ?? null,
    pos: paraTexto(l?.pos ?? null),
    ploa: paraTexto(l?.ploa ?? null),
  })
  erros.value = {}
  erroGeral.value = null
}

/** Campo vazio = não informado (null); senão um número maior ou igual a zero. */
function ler(campo: 'pos' | 'ploa', e: Record<string, string>): number | null {
  const t = form[campo].trim()
  if (!t) return null
  const v = lerValor(t)
  if (Number.isNaN(v) || v < 0) e[campo] = 'Valor inválido (ex.: 1.234,56). Deixe vazio se não houver.'
  return v
}

async function salvar(apagar = false) {
  erroGeral.value = null
  const e: Record<string, string> = {}
  for (const [campo, msg] of OBRIGATORIOS) if (!form[campo]) e[campo] = msg
  const etapa = props.etapa
  const pos = apagar || etapa === 'ploa' ? null : ler('pos', e)
  const ploa = apagar || etapa === 'pos' ? null : ler('ploa', e)
  if (!apagar) {
    if (etapa && (etapa === 'pos' ? pos : ploa) === null && !e[etapa]) e[etapa] = `Informe o valor da ${SIGLA[etapa]} (0 se não houver)`
    if (!etapa && pos === null && ploa === null && !e.pos && !e.ploa) e.pos = 'Informe a POS, a PLOA ou as duas'
  }
  erros.value = e
  if (Object.keys(e).length) return
  const chave = {
    unidadeGestoraId: form.unidadeGestoraId!,
    funcaoId: form.funcaoId!,
    subfuncaoId: form.subfuncaoId!,
    programaId: form.programaId!,
    acaoId: form.acaoId!,
    naturezaId: form.naturezaId!,
    fonteId: form.fonteId!,
  }
  try {
    if (etapa) {
      await salvarEtapa.mutateAsync({ exercicio: props.exercicio, etapa, versao, chave, valor: etapa === 'pos' ? pos : ploa })
    } else {
      await salvarProposta.mutateAsync({ exercicio: props.exercicio, versao, valores: { ...chave, pos, ploa } })
    }
    const l = props.linha
    const descricao = l ? `${l.programaTrabalho} · ${l.natureza.codigo}` : 'Dotação'
    const sigla = etapa ? SIGLA[etapa] : 'POS e PLOA'
    const plural = etapa ? '' : 's'
    emit('salvo', apagar ? `${sigla} de ${descricao} apagada${plural}.` : `${sigla} de ${descricao} salva${plural}.`)
    aberto.value = false
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar. Tente novamente.'
    if (err instanceof ErroApi) erros.value = { ...err.campos }
  }
}
</script>

<template>
  <q-dialog v-model="aberto" @before-show="preparar">
    <q-card class="dialogo" role="dialog" aria-labelledby="titulo-proposta">
      <q-form novalidate @submit.prevent="salvar()">
        <q-card-section>
          <h2 id="titulo-proposta" class="titulo-dialogo">
            {{ titulo }} · {{ exercicio }}
          </h2>
          <p class="texto-secundario q-mb-none q-mt-sm">
            <template v-if="etapa">Use 0 quando a {{ SIGLA[etapa] }} não previu nada para a dotação.</template>
            <template v-else>Deixe vazio o valor que ainda não tem. Use 0 quando a etapa não previu nada para a dotação.</template>
          </p>
        </q-card-section>

        <q-card-section class="q-gutter-y-sm">
          <dl v-if="linha" class="chave">
            <div><dt>UG</dt><dd class="codigo">{{ linha.unidadeGestora.codigo }} · {{ linha.unidadeGestora.descricao }}</dd></div>
            <div><dt>Programa de trabalho</dt><dd><span class="codigo">{{ linha.programaTrabalho }}</span> · {{ linha.acao.descricao }}</dd></div>
            <div><dt>Natureza</dt><dd><span class="codigo">{{ linha.natureza.codigo }}</span> · {{ linha.natureza.descricao }}</dd></div>
            <div><dt>Fonte</dt><dd><span class="codigo">{{ linha.fonte.codigo }}</span> · {{ linha.fonte.descricao }}</dd></div>
            <div v-if="etapa === 'ploa'"><dt>POS (Defensoria)</dt><dd class="codigo">{{ linha.pos === null ? 'não informada' : formatarMoeda(linha.pos) }}</dd></div>
            <div><dt>LOA aprovada</dt><dd class="codigo">{{ linha.loa === null ? 'não está na LOA' : formatarMoeda(linha.loa) }}</dd></div>
          </dl>
          <template v-else>
            <SelectPesquisavel v-model="form.unidadeGestoraId" rotulo="Unidade Gestora *" :opcoes="opcoesUg" :error="!!erros.unidadeGestoraId" :error-message="erros.unidadeGestoraId" />
            <div class="row q-col-gutter-md">
              <SelectPesquisavel v-model="form.funcaoId" class="col-12 col-sm-6" rotulo="Função *" :opcoes="opcoesFuncao" :error="!!erros.funcaoId" :error-message="erros.funcaoId" />
              <SelectPesquisavel v-model="form.subfuncaoId" class="col-12 col-sm-6" rotulo="Subfunção *" :opcoes="opcoesSubfuncao" :error="!!erros.subfuncaoId" :error-message="erros.subfuncaoId" />
              <SelectPesquisavel v-model="form.programaId" class="col-12 col-sm-6" rotulo="Programa *" :opcoes="opcoesPrograma" vazio="Nenhum programa cadastrado" :error="!!erros.programaId" :error-message="erros.programaId" />
              <SelectPesquisavel v-model="form.acaoId" class="col-12 col-sm-6" rotulo="Ação *" :opcoes="opcoesAcao" vazio="Nenhuma ação cadastrada" :error="!!erros.acaoId" :error-message="erros.acaoId" />
            </div>
            <SelectPesquisavel v-model="form.naturezaId" rotulo="Natureza da despesa *" :opcoes="opcoesNatureza" :error="!!erros.naturezaId" :error-message="erros.naturezaId" />
            <SelectPesquisavel v-model="form.fonteId" rotulo="Fonte de recurso *" :opcoes="opcoesFonte" :error="!!erros.fonteId" :error-message="erros.fonteId" />
          </template>

          <div class="row q-col-gutter-md">
            <q-input
              v-if="etapa !== 'ploa'"
              v-model="form.pos"
              class="col-12"
              :class="{ 'col-sm-6': !etapa }"
              label="POS (R$)"
              hint="Proposta da Defensoria"
              outlined
              dense
              input-class="codigo text-right"
              placeholder="0,00"
              inputmode="decimal"
              :error="!!erros.pos"
              :error-message="erros.pos"
            />
            <q-input
              v-if="etapa !== 'pos'"
              v-model="form.ploa"
              class="col-12"
              :class="{ 'col-sm-6': !etapa }"
              label="PLOA (R$)"
              hint="Enviado pelo Governo à ALESP"
              outlined
              dense
              input-class="codigo text-right"
              placeholder="0,00"
              inputmode="decimal"
              :error="!!erros.ploa"
              :error-message="erros.ploa"
            />
          </div>
          <p v-if="erroGeral" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGeral }}</p>
        </q-card-section>

        <q-card-actions align="right" class="q-pa-md">
          <q-btn
            v-if="podeApagar"
            flat
            color="negative"
            icon="sym_r_delete"
            :label="etapa ? `Apagar ${SIGLA[etapa]}` : 'Apagar POS e PLOA'"
            class="q-mr-auto"
            :loading="salvando"
            @click="salvar(true)"
          />
          <q-btn v-close-popup outline color="primary" label="Fechar" />
          <q-btn type="submit" unelevated color="primary" label="Salvar" :loading="salvando" />
        </q-card-actions>
      </q-form>
    </q-card>
  </q-dialog>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 720px; }
.chave { margin: 0; display: grid; gap: 0.35rem; }
.chave div { display: grid; grid-template-columns: 170px 1fr; gap: 0.5rem; }
.chave dt { color: var(--grp-texto-secundario); font-size: 0.85rem; }
.chave dd { margin: 0; }
</style>
