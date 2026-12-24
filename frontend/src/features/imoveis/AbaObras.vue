<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { chaveNumeroAno, useOrdenacao } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso } from '../inicio/usuario'
import { formatarData, formatarMoeda } from '../receita/formato'
import { type Imovel, type ObraDoImovel, useExcluirRegistro, useObrasDisponiveis, useObrasDoImovel, useSalvarRegistro } from './imoveis'

/** Obras feitas na Unidade (módulo de Obras). O que foi pago no contrato da obra entra como investimento. */
const props = defineProps<{ imovel: Imovel }>()
const $q = useQuasar()
const acesso = useAcesso('imoveis')
const lista = useObrasDoImovel(() => props.imovel.id)
const salvar = useSalvarRegistro(() => props.imovel.id)
const excluir = useExcluirRegistro(() => props.imovel.id)

const aberto = ref(false)
const termo = ref('')
const disponiveis = useObrasDisponiveis(termo)
const escolhida = ref<number | null>(null)
const observacao = ref('')
const erro = ref<string | null>(null)
const jaLigadas = computed(() => new Set((lista.data.value ?? []).map((o) => o.obraId)))

function abrir() {
  termo.value = ''
  escolhida.value = null
  observacao.value = ''
  erro.value = null
  aberto.value = true
}

async function gravar() {
  erro.value = null
  try {
    await salvar.mutateAsync({ base: 'obras', id: null, versao: null, dados: { obraId: escolhida.value, observacao: observacao.value } })
    aberto.value = false
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível ligar a obra.'
  }
}

function desligar(o: ObraDoImovel) {
  $q.dialog({
    title: `Tirar a obra “${o.nome}” desta Unidade?`,
    message: 'A obra continua no módulo de Obras; só deixa de entrar no histórico desta Unidade.',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Tirar', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync({ base: 'obras', id: o.vinculoId })
    } catch (e) {
      $q.notify({ message: e instanceof ErroApi ? e.message : 'Não foi possível tirar.', color: 'negative' })
    }
  })
}

const { linhas: obras, ordenacao } = useOrdenacao(() => lista.data.value, {
  obra: (o) => o.nome,
  contrato: (o) => chaveNumeroAno(o.contrato?.numeroAno),
  situacao: (o) => o.situacaoDescricao,
  inicio: (o) => o.dataInicio,
  recebimento: (o) => o.recebimentoDefinitivo,
  valor: (o) => o.contrato?.valorAtual,
})
</script>

<template>
  <section class="q-gutter-y-md">
    <div class="row items-center justify-between">
      <p class="texto-secundario q-my-none">
        Construção, reformas e serviços de engenharia feitos na Unidade. O que foi pago no contrato da obra entra no custo como investimento.
      </p>
      <q-btn v-if="acesso.editar.value" unelevated color="primary" no-caps icon="sym_r_link" label="Ligar obra" @click="abrir" />
    </div>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="!lista.data.value?.length" class="vazio">Nenhuma obra ligada a esta Unidade.</p>
    <q-markup-table v-else flat bordered dense class="tabela-grp">
      <thead>
        <tr>
          <ThOrdenavel :ordenacao="ordenacao" chave="obra">Obra</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="contrato">Contrato</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="situacao">Situação</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="inicio">Início</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="recebimento">Recebimento definitivo</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="valor" alinhar="right">Valor atualizado</ThOrdenavel>
          <th></th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="o in obras" :key="o.vinculoId">
          <td><strong>{{ o.nome }}</strong><div v-if="o.observacao" class="texto-secundario">{{ o.observacao }}</div></td>
          <td>{{ o.contrato?.numeroAno ?? '—' }}</td>
          <td>{{ o.situacaoDescricao ?? 'Sem situação registrada' }}</td>
          <td>{{ o.dataInicio ? formatarData(o.dataInicio) : '—' }}</td>
          <td>{{ o.recebimentoDefinitivo ? formatarData(o.recebimentoDefinitivo) : '—' }}</td>
          <td class="text-right codigo">{{ o.contrato ? formatarMoeda(o.contrato.valorAtual) : '—' }}</td>
          <td class="text-right acoes">
            <q-btn flat dense round color="primary" icon="sym_r_open_in_new" aria-label="Abrir obra" :to="`/obras/${o.obraId}`"><q-tooltip>Abrir obra</q-tooltip></q-btn>
            <q-btn v-if="acesso.completo.value" flat dense round color="negative" icon="sym_r_link_off" aria-label="Tirar da Unidade" @click="desligar(o)"><q-tooltip>Tirar da Unidade</q-tooltip></q-btn>
          </td>
        </tr>
      </tbody>
    </q-markup-table>

    <q-dialog v-model="aberto">
      <q-card class="dialogo">
        <q-card-section><h2 class="titulo-dialogo">Ligar obra à Unidade</h2></q-card-section>
        <q-card-section class="q-pt-none q-gutter-y-md">
          <q-input v-model="termo" label="Procurar por nome da obra, contrato ou objeto" outlined dense debounce="300" autofocus>
            <template #prepend><q-icon name="sym_r_search" /></template>
          </q-input>
          <q-option-group
            v-if="disponiveis.data.value?.length"
            v-model="escolhida"
            :options="disponiveis.data.value.filter((o) => !jaLigadas.has(o.id)).map((o) => ({
              value: o.id,
              label: `${o.nome}${o.contrato ? ` · contrato ${o.contrato}` : ''}${o.situacao ? ` · ${o.situacao}` : ''}`,
            }))"
            color="primary"
            class="lista-obras"
          />
          <p v-else class="texto-secundario">Nenhuma obra encontrada. As obras são cadastradas no módulo de Obras.</p>
          <q-input v-model="observacao" label="Observação" maxlength="1000" outlined dense />
          <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn outline color="primary" no-caps label="Cancelar" @click="aberto = false" />
          <q-btn unelevated color="primary" no-caps label="Ligar" :disable="!escolhida" :loading="salvar.isPending.value" @click="gravar" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.dialogo { width: 640px; max-width: 95vw; }
.lista-obras { max-height: 260px; overflow-y: auto; }
.acoes { white-space: nowrap; }
.vazio { border: 1px dashed var(--grp-interface); border-radius: 8px; padding: 2rem; text-align: center; color: var(--grp-texto-secundario); }
</style>
