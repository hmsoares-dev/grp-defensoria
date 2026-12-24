<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { chaveNumeroAno, useOrdenacao } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso } from '../inicio/usuario'
import { formatarData, formatarMoeda } from '../receita/formato'
import {
  type ContratoResumo,
  formatarNumero,
  type Imovel,
  opcoesApoio,
  useApoioImoveis,
  useContratosDisponiveis,
  useContratosDoImovel,
  useExcluirRegistro,
  useSalvarRegistro,
  type VinculoContrato,
} from './imoveis'

/** Contratos da Unidade (locação e demais), vindos do módulo de Contratos, com rateio, aditivos e reajustes. */
const props = defineProps<{ imovel: Imovel }>()
const $q = useQuasar()
const acesso = useAcesso('imoveis')
const lista = useContratosDoImovel(() => props.imovel.id)
const tipos = useApoioImoveis('TIPO_CONTRATO')
const salvar = useSalvarRegistro(() => props.imovel.id)
const excluir = useExcluirRegistro(() => props.imovel.id)

const SITUACOES: Record<string, string> = {
  AGUARDANDO_ORDEM_SERVICO: 'Aguardando ordem de serviço',
  EM_EXECUCAO: 'Em execução',
  ENCERRADO: 'Encerrado',
  ENCERRADO_COM_SANCIONATORIO: 'Encerrado com sancionatório',
  RESCINDIDO: 'Rescindido',
}

const hoje = new Date().toISOString().slice(0, 10)
const aberto = ref(false)
const editando = ref<VinculoContrato | null>(null)
const termo = ref('')
const disponiveis = useContratosDisponiveis(termo)
const escolhido = ref<ContratoResumo | null>(null)
const form = reactive({ tipoContratoId: null as number | null, percentualRateio: 100 as number | null, observacao: '' })
const erro = ref<string | null>(null)
const expandido = ref<number | null>(null)

const jaLigados = computed(() => new Set((lista.data.value ?? []).map((v) => v.contrato.id)))
const opcoesContrato = computed(() => (disponiveis.data.value ?? []).filter((c) => !jaLigados.value.has(c.id)))

function abrir(v: VinculoContrato | null) {
  editando.value = v
  escolhido.value = v?.contrato ?? null
  termo.value = ''
  Object.assign(form, {
    tipoContratoId: v?.tipoContratoId ?? (props.imovel.ocupacao === 'ALUGADO' && !(lista.data.value ?? []).some((x) => x.locacao)
      ? (tipos.data.value ?? []).find((t) => t.codigo === 'LOCACAO')?.id ?? null
      : null),
    percentualRateio: v?.percentualRateio ?? 100,
    observacao: v?.observacao ?? '',
  })
  erro.value = null
  aberto.value = true
}

async function gravar() {
  erro.value = null
  if (!escolhido.value) {
    erro.value = 'Escolha o contrato.'
    return
  }
  try {
    await salvar.mutateAsync({
      base: 'contratos',
      id: editando.value?.id ?? null,
      versao: editando.value?.versao ?? null,
      dados: { contratoId: escolhido.value.id, ...form },
    })
    aberto.value = false
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

function desligar(v: VinculoContrato) {
  $q.dialog({
    title: `Tirar o contrato ${v.contrato.numeroAno} desta Unidade?`,
    message: 'O contrato continua no módulo de Contratos; só deixa de entrar no custo desta Unidade.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Tirar', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync({ base: 'contratos', id: v.id })
    } catch (e) {
      $q.notify({ message: e instanceof ErroApi ? e.message : 'Não foi possível tirar.', color: 'negative' })
    }
  })
}

const reajusteProximo = (v: VinculoContrato) => {
  if (!v.proximoReajuste) return null
  return v.proximoReajuste <= hoje ? 'pendente' : 'previsto'
}

const { linhas: vinculos, ordenacao } = useOrdenacao(() => lista.data.value, {
  contrato: (v) => chaveNumeroAno(v.contrato.numeroAno),
  fornecedor: (v) => v.contrato.fornecedores.join(', '),
  vigencia: (v) => v.contrato.dataFinal,
  valor: (v) => v.contrato.valorAtual,
  rateio: (v) => v.percentualRateio,
  reajuste: (v) => v.proximoReajuste,
})
</script>

<template>
  <section class="q-gutter-y-md">
    <div class="row items-center justify-between">
      <p class="texto-secundario q-my-none">
        Contratos de locação e os demais contratos da Unidade. O que foi pago entra no custo da Unidade na parte indicada (rateio).
      </p>
      <q-btn v-if="acesso.editar.value" unelevated color="primary" no-caps icon="sym_r_link" label="Ligar contrato" @click="abrir(null)" />
    </div>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="!lista.data.value?.length" class="vazio">Nenhum contrato ligado a esta Unidade.</p>
    <q-markup-table v-else flat bordered dense class="tabela-grp">
      <thead>
        <tr>
          <ThOrdenavel :ordenacao="ordenacao" chave="contrato">Contrato</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="fornecedor">Fornecedor</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="vigencia">Vigência</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="valor" alinhar="right">Valor atualizado</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="rateio" alinhar="right">Parte da Unidade</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="reajuste">Reajuste</ThOrdenavel>
          <th></th>
        </tr>
      </thead>
      <tbody>
        <template v-for="v in vinculos" :key="v.id">
          <tr>
            <td>
              <strong>{{ v.contrato.numeroAno }}</strong>
              <span class="q-ml-sm"><q-icon v-if="v.locacao" name="sym_r_key" color="primary" class="q-mr-xs" />{{ v.tipoContrato }}</span>
              <div class="texto-secundario objeto">{{ v.contrato.objeto }}</div>
              <div class="texto-secundario">{{ SITUACOES[v.contrato.situacao] ?? v.contrato.situacao }}</div>
            </td>
            <td class="quebra">{{ v.contrato.fornecedores.join(', ') || '—' }}</td>
            <td>
              {{ formatarData(v.contrato.dataInicioVigencia) }} a
              <span :class="{ 'texto-alerta': v.contrato.dataFinal && v.contrato.dataFinal < hoje }">
                {{ v.contrato.dataFinal ? formatarData(v.contrato.dataFinal) : '—' }}
              </span>
            </td>
            <td class="text-right codigo">{{ formatarMoeda(v.contrato.valorAtual) }}</td>
            <td class="text-right">{{ formatarNumero(v.percentualRateio, '%') }}</td>
            <td>
              <template v-if="v.comReajuste">
                <div>{{ v.indiceReajuste ?? 'Com reajuste' }}</div>
                <div v-if="v.proximoReajuste" :class="reajusteProximo(v) === 'pendente' ? 'texto-alerta' : 'texto-secundario'">
                  {{ reajusteProximo(v) === 'pendente' ? 'Pendente desde' : 'Próximo em' }} {{ formatarData(v.proximoReajuste) }}
                </div>
              </template>
              <span v-else class="texto-secundario">Sem reajuste</span>
            </td>
            <td class="text-right acoes">
              <q-btn
                flat
                dense
                no-caps
                color="primary"
                :icon="expandido === v.id ? 'sym_r_expand_less' : 'sym_r_expand_more'"
                :label="String(v.alteracoes.length)"
                :aria-label="`Aditivos e reajustes (${v.alteracoes.length})`"
                @click="expandido = expandido === v.id ? null : v.id"
              ><q-tooltip>Aditivos e reajustes</q-tooltip></q-btn>
              <q-btn flat dense round color="primary" icon="sym_r_open_in_new" aria-label="Abrir contrato" :to="`/contratos/${v.contrato.id}`"><q-tooltip>Abrir contrato</q-tooltip></q-btn>
              <q-btn v-if="acesso.editar.value" flat dense round color="primary" icon="sym_r_edit" aria-label="Alterar" @click="abrir(v)"><q-tooltip>Alterar</q-tooltip></q-btn>
              <q-btn v-if="acesso.completo.value" flat dense round color="negative" icon="sym_r_link_off" aria-label="Tirar da Unidade" @click="desligar(v)"><q-tooltip>Tirar da Unidade</q-tooltip></q-btn>
            </td>
          </tr>
          <tr v-if="expandido === v.id">
            <td colspan="7" class="bg-creme">
              <p v-if="!v.alteracoes.length" class="texto-secundario q-my-sm">
                Nenhum aditivo ou reajuste. Eles são registrados no contrato, no módulo de Contratos.
              </p>
              <q-markup-table v-else flat dense class="tabela-grp q-my-sm">
                <thead>
                  <tr>
                    <th class="text-left">Espécie</th>
                    <th class="text-left">Nome</th>
                    <th class="text-left">Tipo / índice</th>
                    <th class="text-left">Vigência a partir de</th>
                    <th class="text-left">Nova data final</th>
                    <th class="text-right">Valor</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="a in v.alteracoes" :key="a.id">
                    <td>{{ a.especie === 'REAJUSTE' ? 'Reajuste' : 'Aditivo' }}</td>
                    <td>{{ a.nome }}</td>
                    <td>{{ a.especie === 'REAJUSTE' ? [a.indice, a.percentual != null ? formatarNumero(a.percentual, '%') : null].filter(Boolean).join(' · ') : (a.tipo ?? '—') }}</td>
                    <td>{{ a.dataInicioVigencia ? formatarData(a.dataInicioVigencia) : a.dataAssinatura ? formatarData(a.dataAssinatura) : '—' }}</td>
                    <td>{{ a.dataFinal ? formatarData(a.dataFinal) : '—' }}</td>
                    <td class="text-right codigo">{{ formatarMoeda(a.valor) }}</td>
                  </tr>
                </tbody>
              </q-markup-table>
            </td>
          </tr>
        </template>
      </tbody>
    </q-markup-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo">
        <q-card-section>
          <h2 class="titulo-dialogo">{{ editando ? `Contrato ${editando.contrato.numeroAno}` : 'Ligar contrato à Unidade' }}</h2>
        </q-card-section>
        <q-card-section class="q-pt-none q-gutter-y-md">
          <template v-if="!editando">
            <q-input v-model="termo" label="Procurar por número, processo, objeto ou fornecedor" outlined dense debounce="300" autofocus>
              <template #prepend><q-icon name="sym_r_search" /></template>
            </q-input>
            <q-list bordered separator class="lista-contratos">
              <q-item
                v-for="c in opcoesContrato"
                :key="c.id"
                v-ripple
                clickable
                :active="escolhido?.id === c.id"
                active-class="item-escolhido"
                @click="escolhido = c"
              >
                <q-item-section>
                  <q-item-label><strong>{{ c.numeroAno }}</strong> · {{ c.fornecedores.join(', ') }}</q-item-label>
                  <q-item-label caption lines="2">{{ c.objeto }}</q-item-label>
                </q-item-section>
                <q-item-section side>{{ formatarMoeda(c.valorAtual) }}</q-item-section>
              </q-item>
              <q-item v-if="!opcoesContrato.length">
                <q-item-section class="texto-secundario">Nenhum contrato encontrado.</q-item-section>
              </q-item>
            </q-list>
          </template>
          <q-select
            v-model="form.tipoContratoId"
            :options="opcoesApoio(tipos.data.value, editando?.tipoContratoId)"
            emit-value
            map-options
            label="Tipo de contrato na Unidade *"
            outlined
            dense
          />
          <q-input
            v-model.number="form.percentualRateio"
            type="number"
            min="0.01"
            max="100"
            step="0.01"
            label="Parte desta Unidade no contrato (%)"
            hint="Use menos de 100% quando o contrato atende mais de uma Unidade."
            outlined
            dense
          />
          <q-input v-model="form.observacao" type="textarea" autogrow label="Observação" maxlength="1000" outlined dense />
          <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn outline color="primary" no-caps label="Cancelar" @click="aberto = false" />
          <q-btn unelevated color="primary" no-caps label="Salvar" :loading="salvar.isPending.value" @click="gravar" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.dialogo { width: 680px; max-width: 95vw; }
.lista-contratos { max-height: 280px; overflow-y: auto; border-radius: 8px; }
.item-escolhido { background: var(--grp-fundo-creme); color: var(--grp-primario); }
.objeto { min-width: 220px; max-width: 320px; white-space: normal; }
.quebra { white-space: normal; max-width: 180px; }
.acoes { white-space: nowrap; }
.vazio { border: 1px dashed var(--grp-interface); border-radius: 8px; padding: 2rem; text-align: center; color: var(--grp-texto-secundario); }
</style>
