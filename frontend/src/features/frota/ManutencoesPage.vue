<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useAcesso } from '../inicio/usuario'
import { formatarData, formatarMoeda, hojeIso } from '../receita/formato'
import {
  type DadosManutencao,
  type Manutencao,
  SITUACOES_MANUTENCAO,
  useExcluirManutencao,
  useManutencoes,
  useSalvarManutencao,
  useVeiculos,
} from './frota'

/** Frota › Revisões e reparos: acompanhamento da manutenção dos veículos próprios (sem atestado). */
const $q = useQuasar()
const { editar: podeEditar, completo: podeExcluir } = useAcesso('frota')
const lista = useManutencoes()
const veiculos = useVeiculos()
const salvar = useSalvarManutencao()
const excluirM = useExcluirManutencao()

const veiculoId = ref<number | null>(null)
const opcoesProprios = computed(() =>
  (veiculos.data.value ?? [])
    .filter((v) => v.propriedade === 'PROPRIO')
    .map((v) => ({ value: v.id, label: `${v.placa} - ${v.marcaModelo} (${v.unidade})` })),
)
const manutencoes = computed(() => (lista.data.value ?? []).filter((m) => !veiculoId.value || m.veiculoId === veiculoId.value))
const situacao = (s: string) => SITUACOES_MANUTENCAO.find((x) => x.value === s)!
const totalAno = computed(() => {
  const ano = String(new Date().getFullYear())
  return (lista.data.value ?? [])
    .filter((m) => m.situacao === 'CONCLUIDA' && m.dataSaida?.startsWith(ano))
    .reduce((s, m) => s + (m.valor ?? 0), 0)
})

const dialogo = ref(false)
const editando = ref<number | null>(null)
const editandoVersao = ref<string | null>(null)
const vazio = (): DadosManutencao => ({
  veiculoId: veiculoId.value,
  tipo: 'REVISAO',
  situacao: 'CONCLUIDA',
  dataEntrada: hojeIso(),
  dataSaida: hojeIso(),
  km: null,
  oficina: null,
  descricao: '',
  documento: null,
  valor: null,
  proximaRevisaoData: null,
  proximaRevisaoKm: null,
})
const form = ref<DadosManutencao>(vazio())
const erro = ref<string | null>(null)
const erroLista = ref<string | null>(null)

function abrir(m: Manutencao | null) {
  editando.value = m?.id ?? null
  editandoVersao.value = m?.versao ?? null
  if (m) {
    const { id: _i, veiculo: _v, unidade: _u, criadoPor: _c, ...dados } = m
    form.value = dados
  } else form.value = vazio()
  erro.value = null
  dialogo.value = true
}

async function gravar() {
  erro.value = null
  const n = (x: number | null | string) => (x === '' || x == null ? null : Number(x))
  const f = form.value
  try {
    await salvar.mutateAsync({
      id: editando.value,
      versao: editandoVersao.value,
      dados: {
        ...f,
        dataSaida: f.situacao === 'CONCLUIDA' ? f.dataSaida || null : null,
        km: n(f.km),
        valor: n(f.valor),
        proximaRevisaoKm: n(f.proximaRevisaoKm),
        proximaRevisaoData: f.proximaRevisaoData || null,
      },
    })
    dialogo.value = false
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

function excluir(m: Manutencao) {
  $q.dialog({
    title: 'Excluir este registro?',
    message: `${m.tipo === 'REVISAO' ? 'Revisão' : 'Reparo'} de ${formatarData(m.dataEntrada)} do veículo ${m.veiculo}.`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluirM.mutateAsync(m.id)
    } catch (e) {
      erroLista.value = e instanceof ErroApi ? e.message : 'Não foi possível excluir.'
    }
  })
}

const { linhas: manutencoesOrdenadas, ordenacao } = useOrdenacao(() => manutencoes.value, {
  veiculo: (m) => m.veiculo,
  tipo: (m) => (m.tipo === 'REVISAO' ? 'Revisão' : 'Reparo'),
  situacao: (m) => situacao(m.situacao).label,
  entrada: (m) => m.dataEntrada,
  servico: (m) => m.descricao,
  valor: (m) => m.valor,
  proxima: (m) => m.proximaRevisaoData ?? m.proximaRevisaoKm,
})
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Frota</p>
        <h1 class="titulo-pagina">Revisões e reparos</h1>
        <p class="texto-secundario q-my-none">Veículos próprios não têm atestado: aqui fica o histórico de oficina e a próxima revisão.</p>
      </div>
      <q-btn v-if="podeEditar" unelevated color="primary" no-caps icon="sym_r_add" label="Registrar revisão ou reparo" @click="abrir(null)" />
    </header>

    <div class="row items-center q-col-gutter-md">
      <SelectPesquisavel v-model="veiculoId" class="col-12 col-md-5" :opcoes="opcoesProprios" rotulo="Veículo próprio" />
      <div class="col texto-secundario">Gasto com manutenção concluída neste ano: <strong>{{ formatarMoeda(totalAno) }}</strong></div>
    </div>

    <p v-if="erroLista" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroLista }}</p>
    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="!manutencoes.length" class="vazio">Nenhuma revisão ou reparo registrado.</p>
    <q-markup-table v-else flat bordered dense class="tabela-grp">
      <thead>
        <tr>
          <ThOrdenavel :ordenacao="ordenacao" chave="veiculo">Veículo</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="tipo">Tipo</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="situacao">Situação</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="entrada">Entrada / saída</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="servico">Serviço</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="valor" alinhar="right">Valor</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="proxima">Próxima revisão</ThOrdenavel>
          <th></th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="m in manutencoesOrdenadas" :key="m.id">
          <td>{{ m.veiculo }}<div class="texto-secundario pequeno">{{ m.unidade }}</div></td>
          <td>{{ m.tipo === 'REVISAO' ? 'Revisão' : 'Reparo' }}</td>
          <td><q-badge :color="situacao(m.situacao).cor" :label="situacao(m.situacao).label" /></td>
          <td>{{ formatarData(m.dataEntrada) }}<template v-if="m.dataSaida"> a {{ formatarData(m.dataSaida) }}</template>
            <div v-if="m.km" class="texto-secundario pequeno">{{ m.km.toLocaleString('pt-BR') }} km</div></td>
          <td class="quebra">{{ m.descricao }}<div v-if="m.oficina" class="texto-secundario pequeno">{{ m.oficina }}<template v-if="m.documento"> · {{ m.documento }}</template></div></td>
          <td class="text-right codigo">{{ m.valor != null ? formatarMoeda(m.valor) : '—' }}</td>
          <td class="pequeno">
            <div v-if="m.proximaRevisaoData">{{ formatarData(m.proximaRevisaoData) }}</div>
            <div v-if="m.proximaRevisaoKm">{{ m.proximaRevisaoKm.toLocaleString('pt-BR') }} km</div>
            <span v-if="!m.proximaRevisaoData && !m.proximaRevisaoKm" class="texto-secundario">—</span>
          </td>
          <td class="text-right">
            <q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_edit" label="Editar" @click="abrir(m)" />
            <q-btn v-if="podeExcluir" flat dense round color="negative" icon="sym_r_delete" aria-label="Excluir" @click="excluir(m)" />
          </td>
        </tr>
      </tbody>
    </q-markup-table>

    <q-dialog v-model="dialogo">
      <q-card class="dialogo">
        <q-card-section><h2 class="titulo-dialogo">{{ editando ? 'Editar revisão ou reparo' : 'Registrar revisão ou reparo' }}</h2></q-card-section>
        <q-card-section class="q-pt-none">
          <div class="row q-col-gutter-md">
            <SelectPesquisavel v-model="form.veiculoId" class="col-12" :opcoes="opcoesProprios" rotulo="Veículo próprio *" vazio="Nenhum veículo próprio cadastrado" />
            <q-select v-model="form.tipo" class="col-6" :options="[{ value: 'REVISAO', label: 'Revisão' }, { value: 'REPARO', label: 'Reparo' }]" emit-value map-options label="Tipo *" outlined dense />
            <q-select v-model="form.situacao" class="col-6" :options="SITUACOES_MANUTENCAO" emit-value map-options label="Situação *" outlined dense />
            <q-input v-model="form.dataEntrada" class="col-6 col-sm-4" type="date" stack-label :label="form.situacao === 'AGENDADA' ? 'Data agendada *' : 'Entrada na oficina *'" outlined dense />
            <q-input v-if="form.situacao === 'CONCLUIDA'" v-model="form.dataSaida" class="col-6 col-sm-4" type="date" stack-label label="Saída *" outlined dense :max="hojeIso()" />
            <q-input v-model.number="form.km" class="col-6 col-sm-4" type="number" min="0" label="Km do veículo" outlined dense />
            <q-input v-model="form.oficina" class="col-12 col-sm-8" label="Oficina / concessionária" maxlength="200" outlined dense />
            <q-input v-model="form.documento" class="col-12 col-sm-4" label="OS / nota fiscal" maxlength="50" outlined dense />
            <q-input v-model="form.descricao" class="col-12" type="textarea" autogrow label="Serviço realizado *" maxlength="2000" outlined dense />
            <q-input v-model.number="form.valor" class="col-12 col-sm-4" type="number" min="0" step="0.01" label="Valor (R$)" outlined dense />
            <q-input v-model="form.proximaRevisaoData" class="col-6 col-sm-4" type="date" stack-label label="Próxima revisão em" outlined dense />
            <q-input v-model.number="form.proximaRevisaoKm" class="col-6 col-sm-4" type="number" min="0" label="ou aos (km)" outlined dense />
          </div>
          <p v-if="erro" role="alert" class="aviso aviso--alerta q-mt-md"><q-icon name="sym_r_error" />{{ erro }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn outline color="primary" no-caps label="Cancelar" @click="dialogo = false" />
          <q-btn unelevated color="primary" no-caps label="Salvar" :loading="salvar.isPending.value" @click="gravar" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.dialogo { width: 720px; max-width: 95vw; }
.quebra { white-space: normal; min-width: 220px; }
.pequeno { font-size: 0.75rem; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
