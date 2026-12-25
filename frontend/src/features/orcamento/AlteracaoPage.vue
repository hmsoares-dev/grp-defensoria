<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { criarOrdenacao, ordenarLista } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ErroApi } from '../../api/cliente'
import { useRegistroAberto } from '../../api/registroAberto'
import { useAcesso, useAdministradorGeral } from '../inicio/usuario'
import { formatarData, formatarMoeda, lerValor } from '../receita/formato'
import DialogoItemAlteracao from './DialogoItemAlteracao.vue'
import {
  type Alteracao,
  type DadosAlteracao,
  descricaoDotacao,
  type ItemAlteracao,
  type OperacaoAlteracao,
  RECURSOS,
  type RecursoAlteracao,
  SITUACOES_ALTERACAO,
  TIPOS_ALTERACAO,
  TIPOS_ATO,
  type TipoAlteracao,
  useAlteracao,
  useAlterarItem,
  useCriarAlteracao,
  useEfetivarAlteracao,
  useExcluirAlteracao,
  useExcluirItem,
  useReabrirAlteracao,
  useSalvarAlteracao,
} from './execucao'

const props = defineProps<{ id?: number; exercicioNovo?: number }>()
const $q = useQuasar()
const router = useRouter()

const alteracao = useAlteracao(() => props.id ?? null)
const podeEfetivar = useAcesso('orcamento.publicacao').editar
const { editar: podeEditar, completo: podeExcluir } = useAcesso('orcamento')
const geral = useAdministradorGeral()

const a = computed(() => alteracao.data.value)
const exercicio = computed(() => a.value?.exercicio ?? props.exercicioNovo ?? null)
const rascunho = computed(() => !props.id || a.value?.situacao === 'RASCUNHO')
const editavel = computed(() => rascunho.value && podeEditar.value)

const form = reactive({
  tipo: 'SUPLEMENTAR' as TipoAlteracao,
  recurso: null as RecursoAlteracao | null,
  tipoAto: 'Decreto' as string | null,
  numeroAto: '',
  dataAto: '',
  dataPublicacao: '',
  justificativa: '',
})
const dadosDaLeitura = (v: Alteracao) => ({
  tipo: v.tipo,
  recurso: v.recurso,
  tipoAto: v.tipoAto,
  numeroAto: v.numeroAto ?? '',
  dataAto: v.dataAto ?? '',
  dataPublicacao: v.dataPublicacao ?? '',
  justificativa: v.justificativa ?? '',
})
const aberto = useRegistroAberto({
  registro: () => a.value,
  chave: (v) => v.id,
  versao: (v) => v.versao,
  dados: dadosDaLeitura,
  preencher: (v) => Object.assign(form, dadosDaLeitura(v)),
  estado: () => form,
})

const opcoesTipo = Object.entries(TIPOS_ALTERACAO).map(([value, t]) => ({ value, label: t.nome }))
const opcoesRecurso = Object.entries(RECURSOS).map(([value, label]) => ({ value, label }))
const temReducoes = computed(() => form.tipo === 'REMANEJAMENTO' || form.recurso === 'ANULACAO_DOTACOES')

const aviso = ref<string | null>(null)
const erro = ref<string | null>(null)
const erros = ref<Record<string, string>>({})
function avisar(m: string) {
  aviso.value = m
  erro.value = null
}
function mostrarErro(e: unknown) {
  erro.value = e instanceof ErroApi ? e.message : 'Não foi possível concluir. Tente novamente.'
  if (e instanceof ErroApi) erros.value = { ...e.campos }
  aviso.value = null
}

const criar = useCriarAlteracao()
const salvar = useSalvarAlteracao()
const excluir = useExcluirAlteracao()
const efetivar = useEfetivarAlteracao()
const reabrir = useReabrirAlteracao()
const alterarItem = useAlterarItem()
const excluirItem = useExcluirItem()

function dados(): DadosAlteracao {
  return {
    tipo: form.tipo,
    recurso: form.tipo === 'REMANEJAMENTO' ? null : form.recurso,
    tipoAto: form.tipoAto || null,
    numeroAto: form.numeroAto.trim() || null,
    dataAto: form.dataAto || null,
    dataPublicacao: form.dataPublicacao || null,
    justificativa: form.justificativa.trim() || null,
  }
}

async function gravar() {
  erros.value = {}
  if (form.dataAto && form.dataPublicacao && form.dataPublicacao < form.dataAto) {
    erros.value.dataPublicacao = 'Não pode ser anterior à data do ato'
    return
  }
  try {
    if (props.id) {
      aberto.gravado(await salvar.mutateAsync({ id: props.id, versao: aberto.versao.value, dados: dados() }))
      avisar('Dados da alteração salvos.')
    } else if (exercicio.value) {
      const nova = await criar.mutateAsync({ exercicio: exercicio.value, dados: dados() })
      router.replace(`/orcamento/alteracoes/${nova.id}`)
    }
  } catch (e) {
    mostrarErro(e)
  }
}

function confirmarExclusao() {
  $q.dialog({
    title: 'Excluir o rascunho?',
    message: 'A alteração e todos os seus itens serão apagados. Nada muda no saldo das dotações.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync(props.id!)
      router.replace('/orcamento/alteracoes')
    } catch (e) {
      mostrarErro(e)
    }
  })
}

function confirmarEfetivacao() {
  $q.dialog({
    title: `Efetivar a alteração nº ${a.value?.numero}/${a.value?.exercicio}?`,
    message:
      'Os valores passam a valer no saldo das dotações e a alteração fica travada. ' +
      'Para desfazer depois, será preciso cadastrar outra alteração em sentido contrário.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Efetivar', unelevated: true, color: 'primary' },
    persistent: true,
  }).onOk(() => tentarEfetivar(null))
}

/** Só o Administrador Geral; a pergunta com a consequência e a justificativa vem da própria gravação. */
async function reabrirAlteracao() {
  try {
    await reabrir.mutateAsync(props.id!)
    avisar('Alteração reaberta: voltou a rascunho e saiu do saldo das dotações.')
  } catch (e) {
    mostrarErro(e)
  }
}

async function tentarEfetivar(justificativaFontes: string | null) {
  try {
    await efetivar.mutateAsync({ id: props.id!, justificativaFontes })
    avisar('Alteração efetivada. O saldo das dotações já está atualizado.')
  } catch (e) {
    if (e instanceof ErroApi && e.confirmar) pedirJustificativaFontes(e.message)
    else mostrarErro(e)
  }
}

/** A alteração tira de uma fonte de recurso e põe em outra: só com uma explicação, que fica guardada. */
function pedirJustificativaFontes(mensagem: string) {
  $q.dialog({
    title: 'Trocar a fonte de recurso?',
    message: mensagem,
    prompt: {
      model: '',
      type: 'textarea',
      label: 'Justificativa (norma que autoriza a troca) *',
      outlined: true,
      maxlength: 500,
      isValid: (t: string) => t.trim().length >= 10,
    },
    cancel: { label: 'Voltar e corrigir', outline: true, color: 'primary' },
    ok: { label: 'Efetivar com justificativa', unelevated: true, color: 'primary' },
    persistent: true,
  }).onOk((texto: string) => tentarEfetivar(texto.trim()))
}

// ---------- Itens ----------

const incluindo = ref<OperacaoAlteracao | null>(null)
const dialogoItem = computed({
  get: () => incluindo.value !== null,
  set: (v) => {
    if (!v) incluindo.value = null
  },
})
const acrescimos = computed(() => (a.value?.itens ?? []).filter((i) => i.operacao === 'ACRESCIMO'))
const reducoes = computed(() => (a.value?.itens ?? []).filter((i) => i.operacao === 'REDUCAO'))
// Ordenação pelo cabeçalho (vale para as duas tabelas: acréscimos e reduções)
const ordenacao = criarOrdenacao()
type ItemDaAlteracao = (typeof acrescimos.value)[number]
const chavesOrdenacao = {
  ug: (i: ItemDaAlteracao) => i.dotacao.unidadeGestora.codigo,
  pt: (i: ItemDaAlteracao) => i.dotacao.programaTrabalho,
  natureza: (i: ItemDaAlteracao) => i.dotacao.natureza.codigo,
  fonte: (i: ItemDaAlteracao) => i.dotacao.fonte.codigo,
  saldo: (i: ItemDaAlteracao) => i.saldoAtual?.disponivel,
  valor: (i: ItemDaAlteracao) => i.valor,
}
const itensDoGrupo = (grupo: string) => ordenarLista(grupo === 'ACRESCIMO' ? acrescimos.value : reducoes.value, ordenacao, chavesOrdenacao)
const diferenca = computed(() => (a.value ? a.value.totalAcrescimos - a.value.totalReducoes : 0))
const dotacoesNaAlteracao = computed(() => (a.value?.itens ?? []).map((i) => i.dotacao.id).filter((x): x is number => !!x))

function editarValor(i: ItemAlteracao) {
  const versao = a.value!.versao
  $q.dialog({
    title: i.operacao === 'ACRESCIMO' ? 'Alterar valor do acréscimo' : 'Alterar valor da redução',
    message: descricaoDotacao(i.dotacao),
    prompt: { model: i.valor.toLocaleString('pt-BR', { minimumFractionDigits: 2 }), type: 'text', outlined: true, dense: true },
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Salvar', unelevated: true, color: 'primary' },
  }).onOk(async (texto: string) => {
    const valor = lerValor(texto)
    if (Number.isNaN(valor) || valor <= 0) {
      mostrarErro(new ErroApi(400, 'Valor inválido. Informe um valor maior que zero (ex.: 1.234,56).'))
      return
    }
    try {
      await alterarItem.mutateAsync({ id: props.id!, versao, itemId: i.id, valor })
      avisar(`Valor alterado para ${formatarMoeda(valor)}.`)
    } catch (e) {
      mostrarErro(e)
    }
  })
}

function confirmarExclusaoItem(i: ItemAlteracao) {
  $q.dialog({
    title: 'Retirar o item?',
    message: `${descricaoDotacao(i.dotacao)} · ${formatarMoeda(i.valor)}`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Retirar', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluirItem.mutateAsync({ id: props.id!, itemId: i.id })
      avisar('Item retirado.')
    } catch (e) {
      mostrarErro(e)
    }
  })
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between q-col-gutter-md">
      <div>
        <p class="sobretitulo"><router-link to="/orcamento/alteracoes">Orçamento · Alterações orçamentárias</router-link></p>
        <h1 class="titulo-pagina row items-center q-gutter-x-sm">
          <span v-if="a">Alteração nº {{ a.numero }}/{{ a.exercicio }}</span>
          <span v-else-if="!id">Nova alteração · {{ exercicio }}</span>
          <span v-if="a" class="situacao" :class="`situacao--${a.situacao.toLowerCase()}`">
            <q-icon v-if="a.situacao === 'EFETIVADA'" name="sym_r_lock" />{{ SITUACOES_ALTERACAO[a.situacao] }}
          </span>
        </h1>
      </div>
      <div v-if="a && rascunho" class="row q-gutter-sm">
        <q-btn v-if="podeExcluir" outline color="negative" icon="sym_r_delete" label="Excluir rascunho" @click="confirmarExclusao" />
        <q-btn
          v-if="podeEfetivar"
          unelevated
          color="primary"
          icon="sym_r_verified"
          label="Efetivar"
          :loading="efetivar.isPending.value"
          @click="confirmarEfetivacao"
        />
      </div>
      <q-btn v-else-if="a && geral" outline color="negative" icon="sym_r_lock_open" label="Reabrir" :loading="reabrir.isPending.value" @click="reabrirAlteracao" />
    </header>

    <p v-if="!id && !exercicio" class="texto-alerta">
      Escolha o exercício em <router-link to="/orcamento/alteracoes">Alterações orçamentárias</router-link>.
    </p>
    <p v-if="id && alteracao.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="alteracao.error.value" class="texto-alerta">{{ alteracao.error.value.message }}</p>

    <template v-if="exercicio && (!id || a)">
      <p v-if="a && !rascunho" class="aviso">
        <q-icon name="sym_r_lock" class="icone-interface" />
        Efetivada por {{ a.efetivadaPor }} em {{ new Date(a.efetivadaEm!).toLocaleString('pt-BR') }}. Os valores já
        estão no saldo das dotações e não podem mais mudar.
      </p>
      <p v-else-if="a && !podeEfetivar" class="texto-secundario q-mb-none">
        Rascunho: ainda não muda o saldo das dotações. Quem efetiva é o Administrador.
      </p>
      <p v-if="a?.justificativaFontes" class="aviso">
        <q-icon name="sym_r_swap_horiz" class="icone-interface" />
        Efetivada com troca de fonte de recurso. Justificativa: {{ a.justificativaFontes }}
      </p>

      <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" class="icone-interface" />{{ aviso }}</p>
      <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>

      <q-form class="bloco q-pa-md" novalidate @submit.prevent="gravar">
        <div class="row q-col-gutter-md">
          <div class="col-12 col-md-6">
            <q-select
              v-model="form.tipo"
              :options="opcoesTipo"
              label="Tipo de alteração *"
              emit-value
              map-options
              outlined
              dense
              :readonly="!editavel"
            />
            <p class="texto-secundario ajuda">{{ TIPOS_ALTERACAO[form.tipo].ajuda }}</p>
          </div>
          <div v-if="form.tipo !== 'REMANEJAMENTO'" class="col-12 col-md-6">
            <q-select
              v-model="form.recurso"
              :options="opcoesRecurso"
              :label="form.tipo === 'EXTRAORDINARIO' ? 'Recurso (opcional)' : 'Recurso que cobre o crédito *'"
              emit-value
              map-options
              outlined
              dense
              clearable
              clear-icon="sym_r_close"
              :readonly="!editavel"
            />
            <p v-if="form.recurso === 'ANULACAO_DOTACOES'" class="texto-secundario ajuda">
              Informe também as dotações anuladas (reduções), no mesmo total dos acréscimos.
            </p>
          </div>
          <q-select
            v-model="form.tipoAto"
            class="col-12 col-sm-6 col-md-3"
            :options="TIPOS_ATO"
            label="Tipo do ato"
            outlined
            dense
            :readonly="!editavel"
          />
          <q-input v-model="form.numeroAto" class="col-12 col-sm-6 col-md-3" label="Número do ato" outlined dense maxlength="30" :readonly="!editavel" />
          <q-input v-model="form.dataAto" class="col-6 col-md-3" label="Data do ato" type="date" stack-label outlined dense :readonly="!editavel" />
          <q-input
            v-model="form.dataPublicacao"
            class="col-6 col-md-3"
            label="Publicação no DOE"
            type="date"
            stack-label
            outlined
            dense
            :readonly="!editavel"
            :error="!!erros.dataPublicacao"
            :error-message="erros.dataPublicacao"
          />
          <q-input
            v-model="form.justificativa"
            class="col-12"
            label="Justificativa"
            type="textarea"
            autogrow
            outlined
            dense
            maxlength="2000"
            :readonly="!editavel"
          />
        </div>
        <p v-if="editavel" class="texto-secundario q-mt-sm q-mb-none">
          O ato (número e data) pode ser preenchido depois, mas é obrigatório para efetivar.
        </p>
        <div v-if="editavel" class="row justify-end q-mt-sm">
          <q-btn
            type="submit"
            unelevated
            color="primary"
            :icon="id ? 'sym_r_save' : 'sym_r_arrow_forward'"
            :label="id ? 'Salvar dados' : 'Criar rascunho e incluir dotações'"
            :loading="criar.isPending.value || salvar.isPending.value"
          />
        </div>
      </q-form>

      <template v-if="a">
        <div v-for="grupo in (temReducoes || reducoes.length ? ['REDUCAO', 'ACRESCIMO'] : ['ACRESCIMO']) as OperacaoAlteracao[]" :key="grupo">
          <div class="row items-center justify-between q-mb-sm">
            <h2 class="subtitulo">
              <q-icon :name="grupo === 'ACRESCIMO' ? 'sym_r_add_circle' : 'sym_r_do_not_disturb_on'" class="icone-interface" />
              {{ grupo === 'ACRESCIMO' ? 'Acréscimos (dotações que recebem)' : 'Reduções (de onde sai o valor)' }}
            </h2>
            <q-btn
              v-if="editavel"
              outline
              color="primary"
              icon="sym_r_add"
              :label="grupo === 'ACRESCIMO' ? 'Adicionar acréscimo' : 'Adicionar redução'"
              @click="incluindo = grupo"
            />
          </div>
          <p v-if="!(grupo === 'ACRESCIMO' ? acrescimos : reducoes).length" class="vazio">
            Nenhuma dotação {{ grupo === 'ACRESCIMO' ? 'acrescida' : 'reduzida' }}.
          </p>
          <q-markup-table v-else flat bordered dense class="tabela-grp">
            <thead>
              <tr>
                <ThOrdenavel :ordenacao="ordenacao" chave="ug">UG</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacao" chave="pt">Programa de trabalho</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacao" chave="natureza">Natureza</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacao" chave="fonte">Fonte</ThOrdenavel>
                <ThOrdenavel v-if="rascunho" :ordenacao="ordenacao" chave="saldo" alinhar="right">Saldo disponível hoje</ThOrdenavel>
                <ThOrdenavel :ordenacao="ordenacao" chave="valor" alinhar="right">Valor</ThOrdenavel>
                <th v-if="editavel"><span class="sr-only">Ações</span></th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="i in itensDoGrupo(grupo)" :key="i.id">
                <td class="codigo" :title="i.dotacao.unidadeGestora.descricao">{{ i.dotacao.unidadeGestora.codigo }}</td>
                <td>
                  <span class="codigo">{{ i.dotacao.programaTrabalho }}</span>
                  <span v-if="i.dotacaoNova" class="marca">dotação nova</span>
                  <div class="detalhe">{{ i.dotacao.acao.descricao }}</div>
                </td>
                <td>
                  <span class="codigo">{{ i.dotacao.natureza.codigo }}</span>
                  <div class="detalhe">{{ i.dotacao.natureza.descricao }}</div>
                </td>
                <td class="codigo" :title="i.dotacao.fonte.descricao">{{ i.dotacao.fonte.codigo }}</td>
                <td v-if="rascunho" class="text-right codigo" :class="{ 'texto-alerta': i.operacao === 'REDUCAO' && i.saldoAtual && i.valor > i.saldoAtual.disponivel }">
                  {{ i.saldoAtual ? formatarMoeda(i.saldoAtual.disponivel) : '—' }}
                </td>
                <td class="text-right codigo text-weight-bold">{{ formatarMoeda(i.valor) }}</td>
                <td v-if="editavel" class="text-right">
                  <q-btn flat dense round color="primary" icon="sym_r_edit" :aria-label="`Alterar valor de ${i.dotacao.programaTrabalho}`" @click="editarValor(i)">
                    <q-tooltip>Alterar valor</q-tooltip>
                  </q-btn>
                  <q-btn flat dense round color="primary" icon="sym_r_delete" :aria-label="`Retirar ${i.dotacao.programaTrabalho}`" @click="confirmarExclusaoItem(i)">
                    <q-tooltip>Retirar</q-tooltip>
                  </q-btn>
                </td>
              </tr>
            </tbody>
          </q-markup-table>
        </div>

        <div class="conferencia row q-col-gutter-md">
          <div class="col-4">
            <p class="rotulo">Total acrescido</p>
            <p class="valor codigo">{{ formatarMoeda(a.totalAcrescimos) }}</p>
          </div>
          <div v-if="temReducoes || reducoes.length" class="col-4">
            <p class="rotulo">Total reduzido</p>
            <p class="valor codigo">{{ formatarMoeda(a.totalReducoes) }}</p>
          </div>
          <div v-if="temReducoes || reducoes.length" class="col-4">
            <p class="rotulo">Diferença (precisa ser zero)</p>
            <p class="valor codigo" :class="{ 'texto-alerta': diferenca !== 0 }">{{ formatarMoeda(diferenca) }}</p>
          </div>
        </div>
        <p class="texto-secundario q-mb-none">
          Criado por {{ a.criadoPor }} em {{ new Date(a.criadoEm).toLocaleString('pt-BR') }}<template v-if="a.dataAto">
          · Ato de {{ formatarData(a.dataAto) }}</template>.
        </p>

        <DialogoItemAlteracao
          v-model="dialogoItem"
          :alteracao="a"
          :operacao="incluindo ?? 'ACRESCIMO'"
          :ja-incluidas="dotacoesNaAlteracao"
          @salvo="avisar"
        />
      </template>
    </template>
  </section>
</template>

<style scoped>
.bloco { border: 1px solid var(--grp-borda); border-radius: 8px; background: var(--grp-fundo); }
.ajuda { font-size: 0.8rem; margin: 0.25rem 0 0; }
.subtitulo { font-size: 1.05rem; margin: 0; display: flex; align-items: center; gap: 0.35rem; }
.detalhe { font-size: 0.78rem; color: var(--grp-texto-secundario); white-space: normal; max-width: 320px; }
.marca {
  margin-left: 0.4rem;
  font-size: 0.72rem;
  padding: 0 0.4rem;
  border: 1px solid var(--grp-interface);
  border-radius: 999px;
  color: var(--grp-texto-verde);
}
.conferencia { border: 1px solid var(--grp-borda); border-left: 4px solid var(--grp-interface); border-radius: 8px; margin: 1rem 0 0; padding-bottom: 0.75rem; }
.conferencia .rotulo { font-size: 0.8rem; color: var(--grp-texto-secundario); margin: 0; }
.conferencia .valor { font-size: 1.2rem; font-weight: 700; color: var(--grp-primario); margin: 0; }
.conferencia .valor.texto-alerta { color: var(--grp-alerta); }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 1.25rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
