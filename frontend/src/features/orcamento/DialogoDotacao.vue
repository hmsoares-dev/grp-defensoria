<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { fontesAtivas, opcoes, useFontes, useUnidadesGestoras } from '../receita/arrecadacao'
import { formatarMoeda, lerValor } from '../receita/formato'
import { useClassificacoesDespesa, useIncluirDotacao } from './orcamento'

const props = defineProps<{ exercicio: number }>()
const aberto = defineModel<boolean>({ required: true })
const emit = defineEmits<{ salvo: [mensagem: string] }>()

const unidades = useUnidadesGestoras('orcamento')
const fontes = useFontes()
const funcoes = useClassificacoesDespesa('FUNCAO')
const subfuncoes = useClassificacoesDespesa('SUBFUNCAO')
const programas = useClassificacoesDespesa('PROGRAMA')
const acoes = useClassificacoesDespesa('ACAO')
const naturezas = useClassificacoesDespesa('NATUREZA')
const incluir = useIncluirDotacao()

const texto = (i: { descricao: string }) => i.descricao
const opcoesUg = computed(() => opcoes(unidades.data.value, (u) => u.nome))
const opcoesFonte = computed(() => opcoes(fontesAtivas(fontes.data.value), texto))
const opcoesFuncao = computed(() => opcoes(funcoes.data.value, texto))
const opcoesSubfuncao = computed(() => opcoes(subfuncoes.data.value, texto))
const opcoesPrograma = computed(() => opcoes(programas.data.value, texto))
const opcoesAcao = computed(() => opcoes(acoes.data.value, texto))
const opcoesNatureza = computed(() => opcoes(naturezas.data.value, texto))

type Campo = 'unidadeGestoraId' | 'funcaoId' | 'subfuncaoId' | 'programaId' | 'acaoId' | 'naturezaId' | 'fonteId'
const vazio = () => ({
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
const continuar = ref(false)

const OBRIGATORIOS: [Campo, string][] = [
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
  erros.value = {}
  erroGeral.value = null
}

async function salvar() {
  erroGeral.value = null
  const e: Record<string, string> = {}
  for (const [campo, msg] of OBRIGATORIOS) if (!form[campo]) e[campo] = msg
  const valor = lerValor(form.valor)
  if (Number.isNaN(valor) || valor <= 0) e.valor = 'Informe um valor maior que zero (ex.: 1.234,56)'
  erros.value = e
  if (Object.keys(e).length) return
  try {
    const criada = await incluir.mutateAsync({
      exercicio: props.exercicio,
      nova: {
        unidadeGestoraId: form.unidadeGestoraId!,
        funcaoId: form.funcaoId!,
        subfuncaoId: form.subfuncaoId!,
        programaId: form.programaId!,
        acaoId: form.acaoId!,
        naturezaId: form.naturezaId!,
        fonteId: form.fonteId!,
        valor,
      },
    })
    emit('salvo', `Dotação ${criada.programaTrabalho} · ${criada.natureza.codigo} de ${formatarMoeda(criada.valor)} incluída.`)
    if (continuar.value) {
      // mantém UG e programa de trabalho para lançar a próxima natureza mais rápido
      Object.assign(form, { naturezaId: null, fonteId: null, valor: '' })
    } else {
      aberto.value = false
    }
  } catch (err) {
    erroGeral.value = err instanceof ErroApi ? err.message : 'Não foi possível salvar. Tente novamente.'
    if (err instanceof ErroApi) erros.value = { ...err.campos }
  }
}
</script>

<template>
  <q-dialog v-model="aberto" @before-show="limpar">
    <q-card class="dialogo" role="dialog" aria-labelledby="titulo-dotacao">
      <q-form novalidate @submit.prevent="salvar">
        <q-card-section>
          <h2 id="titulo-dotacao" class="titulo-dialogo">Adicionar dotação · LOA {{ exercicio }}</h2>
          <p class="texto-secundario q-mb-none q-mt-sm">
            Programa de trabalho = função . subfunção . programa . ação. Falta algum código? Cadastre em Orçamento &gt; Cadastros.
          </p>
        </q-card-section>
        <q-card-section class="q-gutter-y-sm">
          <SelectPesquisavel
            v-model="form.unidadeGestoraId"
            rotulo="Unidade Gestora *"
            :opcoes="opcoesUg"
            :error="!!erros.unidadeGestoraId"
            :error-message="erros.unidadeGestoraId"
          />
          <div class="row q-col-gutter-md">
            <SelectPesquisavel
              v-model="form.funcaoId"
              class="col-12 col-sm-6"
              rotulo="Função *"
              :opcoes="opcoesFuncao"
              :error="!!erros.funcaoId"
              :error-message="erros.funcaoId"
            />
            <SelectPesquisavel
              v-model="form.subfuncaoId"
              class="col-12 col-sm-6"
              rotulo="Subfunção *"
              :opcoes="opcoesSubfuncao"
              :error="!!erros.subfuncaoId"
              :error-message="erros.subfuncaoId"
            />
            <SelectPesquisavel
              v-model="form.programaId"
              class="col-12 col-sm-6"
              rotulo="Programa *"
              :opcoes="opcoesPrograma"
              vazio="Nenhum programa cadastrado"
              :error="!!erros.programaId"
              :error-message="erros.programaId"
            />
            <SelectPesquisavel
              v-model="form.acaoId"
              class="col-12 col-sm-6"
              rotulo="Ação *"
              :opcoes="opcoesAcao"
              vazio="Nenhuma ação cadastrada"
              :error="!!erros.acaoId"
              :error-message="erros.acaoId"
            />
          </div>
          <SelectPesquisavel
            v-model="form.naturezaId"
            rotulo="Natureza da despesa *"
            :opcoes="opcoesNatureza"
            :error="!!erros.naturezaId"
            :error-message="erros.naturezaId"
          />
          <SelectPesquisavel
            v-model="form.fonteId"
            rotulo="Fonte de recurso *"
            :opcoes="opcoesFonte"
            :error="!!erros.fonteId"
            :error-message="erros.fonteId"
          />
          <q-input
            v-model="form.valor"
            label="Valor fixado (R$) *"
            outlined
            dense
            input-class="codigo text-right"
            placeholder="0,00"
            inputmode="decimal"
            :error="!!erros.valor"
            :error-message="erros.valor"
          />
          <q-checkbox v-model="continuar" label="Continuar adicionando (mantém UG e programa de trabalho)" />
          <p v-if="erroGeral" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroGeral }}</p>
        </q-card-section>
        <q-card-actions align="right" class="q-pa-md">
          <q-btn v-close-popup outline color="primary" label="Fechar" />
          <q-btn type="submit" unelevated color="primary" label="Salvar dotação" :loading="incluir.isPending.value" />
        </q-card-actions>
      </q-form>
    </q-card>
  </q-dialog>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 720px; }
</style>
