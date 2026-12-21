<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { fontesAtivas, opcoes, useFontes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarMoeda, lerValor } from '../receita/formato'
import { type Alteracao, descricaoDotacao, type OperacaoAlteracao, useIncluirItem, useSaldos } from './execucao'
import { useClassificacoesDespesa } from './orcamento'

const props = defineProps<{ alteracao: Alteracao; operacao: OperacaoAlteracao; jaIncluidas: number[] }>()
const aberto = defineModel<boolean>({ required: true })
const emit = defineEmits<{ salvo: [mensagem: string] }>()

const saldos = useSaldos(() => props.alteracao.exercicio, { unidadeGestoraId: null, naturezaId: null, fonteId: null })
const incluir = useIncluirItem()

/** Dotação nova só em acréscimo e fora do crédito suplementar; no crédito especial é a única opção. */
const permiteNova = computed(() => props.operacao === 'ACRESCIMO' && props.alteracao.tipo !== 'SUPLEMENTAR')
const soNova = computed(() => props.operacao === 'ACRESCIMO' && props.alteracao.tipo === 'ESPECIAL')
const modo = ref<'existente' | 'nova'>('existente')
const nova = computed(() => soNova.value || (permiteNova.value && modo.value === 'nova'))

const opcoesDotacao = computed(() =>
  (saldos.data.value?.itens ?? [])
    .filter((s) => s.dotacao.id && !props.jaIncluidas.includes(s.dotacao.id))
    .map((s) => ({
      value: s.dotacao.id!,
      label: `${descricaoDotacao(s.dotacao)} — disponível ${formatarMoeda(s.valores.disponivel)}`,
    })),
)
const escolhida = computed(() => saldos.data.value?.itens.find((s) => s.dotacao.id === form.dotacaoId))

const unidades = useUnidadesGestoras('orcamento')
const fontes = useFontes()
const funcoes = useClassificacoesDespesa('FUNCAO')
const subfuncoes = useClassificacoesDespesa('SUBFUNCAO')
const programas = useClassificacoesDespesa('PROGRAMA')
const acoes = useClassificacoesDespesa('ACAO')
const naturezas = useClassificacoesDespesa('NATUREZA')
const texto = (i: { descricao: string }) => i.descricao
const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const opcoesFonte = computed(() => opcoes(fontesAtivas(fontes.data.value), texto))
const opcoesFuncao = computed(() => opcoes(funcoes.data.value, texto))
const opcoesSubfuncao = computed(() => opcoes(subfuncoes.data.value, texto))
const opcoesPrograma = computed(() => opcoes(programas.data.value, texto))
const opcoesAcao = computed(() => opcoes(acoes.data.value, texto))
const opcoesNatureza = computed(() => opcoes(naturezas.data.value, texto))

const vazio = () => ({
  dotacaoId: null as number | null,
  unidadeGestoraId: null as number | null,
  funcaoId: null as number | null,
  subfuncaoId: null as number | null,
  programaId: null as number | null,
  acaoId: null as number | null,
  naturezaId: null as number | null,
  fonteId: null as number | null,
  valor: '',
})
const form = reactive(vazio())
const erros = ref<Record<string, string>>({})
const erroGeral = ref<string | null>(null)

type CampoNova = 'unidadeGestoraId' | 'funcaoId' | 'subfuncaoId' | 'programaId' | 'acaoId' | 'naturezaId' | 'fonteId'
const OBRIGATORIOS_NOVA: [CampoNova, string][] = [
  ['unidadeGestoraId', 'Informe a Unidade Gestora'],
  ['funcaoId', 'Informe a função'],
  ['subfuncaoId', 'Informe a subfunção'],
  ['programaId', 'Informe o programa'],
  ['acaoId', 'Informe a ação'],
  ['naturezaId', 'Informe a natureza da despesa'],
  ['fonteId', 'Informe a fonte de recurso'],
]

function limpar() {
  Object.assign(form, vazio())
  modo.value = 'existente'
  erros.value = {}
  erroGeral.value = null
}

async function salvar() {
  erroGeral.value = null
  const e: Record<string, string> = {}
  if (nova.value) {
    for (const [campo, msg] of OBRIGATORIOS_NOVA) if (!form[campo]) e[campo] = msg
  } else if (!form.dotacaoId) {
    e.dotacaoId = 'Escolha a dotação'
  }
  const valor = lerValor(form.valor)
  if (Number.isNaN(valor) || valor <= 0) e.valor = 'Informe um valor maior que zero (ex.: 1.234,56)'
  else if (props.operacao === 'REDUCAO' && escolhida.value && valor > escolhida.value.valores.disponivel) {
    e.valor = `A dotação tem só ${formatarMoeda(escolhida.value.valores.disponivel)} disponível`
  }
  erros.value = e
  if (Object.keys(e).length) return
  try {
    const item = nova.value
      ? {
          operacao: props.operacao,
          unidadeGestoraId: form.unidadeGestoraId!,
          funcaoId: form.funcaoId!,
          subfuncaoId: form.subfuncaoId!,
          programaId: form.programaId!,
          acaoId: form.acaoId!,
          naturezaId: form.naturezaId!,
          fonteId: form.fonteId!,
          valor,
        }
      : { operacao: props.operacao, dotacaoId: form.dotacaoId!, valor }
    await incluir.mutateAsync({ id: props.alteracao.id, item })
    emit('salvo', `${props.operacao === 'ACRESCIMO' ? 'Acréscimo' : 'Redução'} de ${formatarMoeda(valor)} incluído.`)
    aberto.value = false
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar. Tente novamente.'
    if (err instanceof ErroApi) erros.value = { ...err.campos }
  }
}
</script>

<template>
  <q-dialog v-model="aberto" @before-show="limpar">
    <q-card class="dialogo" role="dialog" aria-labelledby="titulo-item-alteracao">
      <q-form novalidate @submit.prevent="salvar">
        <q-card-section>
          <h2 id="titulo-item-alteracao" class="titulo-dialogo">
            {{ operacao === 'ACRESCIMO' ? 'Adicionar acréscimo' : 'Adicionar redução' }}
          </h2>
          <p class="texto-secundario q-mb-none q-mt-sm">
            <template v-if="soNova">Crédito especial: informe a classificação da dotação nova (que não existe na LOA).</template>
            <template v-else-if="operacao === 'REDUCAO'">
              A redução não pode passar do saldo disponível (dotação atualizada − empenhado).
            </template>
            <template v-else>Escolha a dotação que recebe o valor.</template>
          </p>
        </q-card-section>
        <q-card-section class="q-gutter-y-sm">
          <q-btn-toggle
            v-if="permiteNova && !soNova"
            v-model="modo"
            no-caps
            unelevated
            toggle-color="primary"
            color="white"
            text-color="primary"
            class="alternador"
            :options="[
              { label: 'Dotação existente', value: 'existente' },
              { label: 'Dotação nova', value: 'nova' },
            ]"
          />

          <template v-if="!nova">
            <SelectPesquisavel
              v-model="form.dotacaoId"
              rotulo="Dotação (UG · programa de trabalho · natureza · fonte) *"
              :opcoes="opcoesDotacao"
              vazio="Nenhuma dotação disponível"
            />
            <p v-if="erros.dotacaoId" class="texto-alerta erro-campo">{{ erros.dotacaoId }}</p>
            <p v-if="escolhida" class="texto-secundario q-mb-none">
              {{ escolhida.dotacao.acao.descricao }} · {{ escolhida.dotacao.natureza.descricao }} · atualizada
              {{ formatarMoeda(escolhida.valores.atualizada) }} · empenhado {{ formatarMoeda(escolhida.valores.empenhado) }}
            </p>
          </template>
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

          <q-input
            v-model="form.valor"
            :label="operacao === 'ACRESCIMO' ? 'Valor acrescido (R$) *' : 'Valor reduzido (R$) *'"
            outlined
            dense
            input-class="codigo text-right"
            placeholder="0,00"
            inputmode="decimal"
            :error="!!erros.valor"
            :error-message="erros.valor"
          />
          <p v-if="erroGeral" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGeral }}</p>
        </q-card-section>
        <q-card-actions align="right" class="q-pa-md">
          <q-btn v-close-popup outline color="primary" label="Fechar" />
          <q-btn type="submit" unelevated color="primary" label="Incluir" :loading="incluir.isPending.value" />
        </q-card-actions>
      </q-form>
    </q-card>
  </q-dialog>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 760px; }
.alternador { border: 1px solid var(--grp-primario); }
.erro-campo { font-size: 0.75rem; margin: 0; }
</style>
