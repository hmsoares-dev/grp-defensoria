<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { computed, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useAcesso } from '../inicio/usuario'
import { formatarMoeda } from '../receita/formato'
import {
  COMBUSTIVEIS_VEICULO,
  type DadosVeiculo,
  type Propriedade,
  useEmpresasFrota,
  useSalvarVeiculo,
  useUnidadesFrota,
  useVeiculos,
  type Veiculo,
  veiculoVazio,
} from './frota'

/** Frota › Veículos: veículos próprios e locados, a unidade onde estão e o cartão combustível. */
/** Cadastros do DIM: exigem acesso completo à Frota. */
const podeEditar = useAcesso('frota').completo
const lista = useVeiculos()
const unidades = useUnidadesFrota()
const empresas = useEmpresasFrota()
const salvar = useSalvarVeiculo()

const filtro = ref('')
const propriedade = ref<Propriedade | null>(null)
const veiculos = computed(() => {
  const t = filtro.value.trim().toLowerCase()
  return (lista.data.value ?? [])
    .filter((v) => !propriedade.value || v.propriedade === propriedade.value)
    .filter((v) => !t || `${v.placa} ${v.prefixo ?? ''} ${v.marcaModelo} ${v.unidade}`.toLowerCase().includes(t))
})
const opcoesUnidade = computed(() => (unidades.data.value ?? []).filter((u) => u.ativa).map((u) => ({ value: u.id, label: u.nome })))
const opcoesLocadora = computed(() =>
  (empresas.data.value ?? []).filter((e) => e.servico === 'LOCACAO').map((e) => ({ value: e.id, label: e.nome })),
)
const custoMensal = computed(() =>
  (lista.data.value ?? []).filter((v) => v.ativo && v.propriedade === 'LOCADO').reduce((s, v) => s + (v.valorMensal ?? 0), 0),
)

const dialogo = ref(false)
const editando = ref<number | null>(null)
const editandoVersao = ref<string | null>(null)
const form = ref<DadosVeiculo>(veiculoVazio())
const erro = ref<string | null>(null)

function abrir(v: Veiculo | null) {
  editando.value = v?.id ?? null
  editandoVersao.value = v?.versao ?? null
  if (v) {
    const { id: _i, unidade: _u, locadora: _l, ...dados } = v
    form.value = dados
  } else {
    form.value = veiculoVazio()
    if (opcoesLocadora.value.length === 1) form.value.locadoraId = Number(opcoesLocadora.value[0]!.value)
  }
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
        anoFabricacao: n(f.anoFabricacao),
        anoModelo: n(f.anoModelo),
        valorMensal: f.propriedade === 'LOCADO' ? n(f.valorMensal) : null,
        locadoraId: f.propriedade === 'LOCADO' ? f.locadoraId : null,
        kmAtual: n(f.kmAtual),
      },
    })
    dialogo.value = false
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

const { linhas: veiculosOrdenados, ordenacao } = useOrdenacao(() => veiculos.value, {
  placa: (v) => v.placa,
  veiculo: (v) => v.marcaModelo,
  tipo: (v) => (v.propriedade === 'PROPRIO' ? 'Próprio' : `Locado (${v.locadora ?? ''})`),
  unidade: (v) => v.unidade,
  cartao: (v) => v.cartaoCombustivel,
  km: (v) => v.kmAtual,
  valor: (v) => v.valorMensal,
})
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Frota</p>
        <h1 class="titulo-pagina">Veículos</h1>
        <p class="texto-secundario q-my-none">
          Locados entram sozinhos no atestado mensal da unidade; veículos com cartão aparecem no atestado de combustível.
        </p>
      </div>
      <q-btn v-if="podeEditar" unelevated color="primary" no-caps icon="sym_r_add" label="Novo veículo" @click="abrir(null)" />
    </header>

    <div class="row items-center q-col-gutter-md">
      <q-input v-model="filtro" class="col-12 col-md-4" label="Placa, prefixo, modelo ou unidade" outlined dense clearable>
        <template #prepend><q-icon name="sym_r_search" /></template>
      </q-input>
      <q-btn-toggle
        v-model="propriedade"
        class="col-auto"
        no-caps
        unelevated
        toggle-color="primary"
        :options="[{ label: 'Todos', value: null }, { label: 'Próprios', value: 'PROPRIO' }, { label: 'Locados', value: 'LOCADO' }]"
      />
      <div class="col texto-secundario">Locação dos veículos ativos: <strong>{{ formatarMoeda(custoMensal) }}</strong> por mês</div>
    </div>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="!veiculos.length" class="vazio">Nenhum veículo encontrado.</p>
    <q-markup-table v-else flat bordered dense class="tabela-grp">
      <thead>
        <tr>
          <ThOrdenavel :ordenacao="ordenacao" chave="placa">Placa</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="veiculo">Veículo</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="tipo">Tipo</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="unidade">Unidade</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="cartao">Cartão combustível</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="km" alinhar="right">Km</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="valor" alinhar="right">Valor mensal</ThOrdenavel>
          <th></th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="v in veiculosOrdenados" :key="v.id" :class="{ inativo: !v.ativo }">
          <td class="codigo"><strong>{{ v.placa }}</strong><div v-if="v.prefixo" class="texto-secundario pequeno">{{ v.prefixo }}</div></td>
          <td>
            {{ v.marcaModelo }}<span v-if="v.anoModelo" class="texto-secundario"> {{ v.anoFabricacao }}/{{ v.anoModelo }}</span>
            <q-badge v-if="v.comMotorista" color="info" label="Com motorista" class="q-ml-xs" />
            <q-badge v-if="!v.ativo" color="grey-7" label="Inativo" class="q-ml-xs" />
          </td>
          <td>{{ v.propriedade === 'PROPRIO' ? 'Próprio' : `Locado (${v.locadora ?? '—'})` }}</td>
          <td>{{ v.unidade }}</td>
          <td class="codigo">{{ v.cartaoCombustivel ?? '—' }}</td>
          <td class="text-right codigo">{{ v.kmAtual?.toLocaleString('pt-BR') ?? '—' }}</td>
          <td class="text-right codigo">{{ v.valorMensal != null ? formatarMoeda(v.valorMensal) : '—' }}</td>
          <td class="text-right"><q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_edit" label="Editar" @click="abrir(v)" /></td>
        </tr>
      </tbody>
    </q-markup-table>

    <q-dialog v-model="dialogo">
      <q-card class="dialogo">
        <q-card-section><h2 class="titulo-dialogo">{{ editando ? 'Editar veículo' : 'Novo veículo' }}</h2></q-card-section>
        <q-card-section class="q-pt-none">
          <q-btn-toggle
            v-model="form.propriedade"
            no-caps
            unelevated
            toggle-color="primary"
            :options="[{ label: 'Locado', value: 'LOCADO' }, { label: 'Próprio', value: 'PROPRIO' }]"
          />
          <div class="row q-col-gutter-md q-mt-xs">
            <q-input v-model="form.placa" class="col-6 col-sm-3" label="Placa *" maxlength="8" outlined dense />
            <q-input v-model="form.prefixo" class="col-6 col-sm-3" label="Prefixo (ex.: DPE001)" maxlength="20" outlined dense />
            <q-input v-model="form.marcaModelo" class="col-12 col-sm-6" label="Marca/modelo *" maxlength="100" outlined dense />
            <q-input v-model.number="form.anoFabricacao" class="col-4 col-sm-2" type="number" label="Ano fab." outlined dense />
            <q-input v-model.number="form.anoModelo" class="col-4 col-sm-2" type="number" label="Ano mod." outlined dense />
            <q-input v-model="form.cor" class="col-4 col-sm-2" label="Cor" maxlength="30" outlined dense />
            <q-select v-model="form.combustivel" class="col-12 col-sm-6" :options="COMBUSTIVEIS_VEICULO" emit-value map-options label="Combustível *" outlined dense />
            <SelectPesquisavel v-model="form.unidadeId" class="col-12 col-sm-6" :opcoes="opcoesUnidade" rotulo="Unidade *" />
            <q-input v-model="form.renavam" class="col-12 col-sm-6" label="RENAVAM" maxlength="11" outlined dense />
            <template v-if="form.propriedade === 'LOCADO'">
              <q-select v-model="form.locadoraId" class="col-12 col-sm-6" :options="opcoesLocadora" emit-value map-options label="Locadora *" outlined dense />
              <q-input v-model.number="form.valorMensal" class="col-12 col-sm-6" type="number" min="0" step="0.01" label="Valor mensal da locação (R$)" outlined dense />
              <div class="col-12 col-sm-6 row items-center"><q-toggle v-model="form.comMotorista" color="primary" label="Locado com motorista" /></div>
            </template>
            <q-input v-model="form.cartaoCombustivel" class="col-12 col-sm-6" label="Nº do cartão combustível" maxlength="40" outlined dense />
            <q-input v-model.number="form.kmAtual" class="col-12 col-sm-6" type="number" min="0" label="Km atual" outlined dense />
            <q-input v-model="form.observacao" class="col-12" label="Observação" maxlength="1000" outlined dense />
            <div class="col-12"><q-toggle v-model="form.ativo" color="primary" label="Veículo ativo (em uso)" /></div>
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
.inativo td { opacity: 0.6; }
.pequeno { font-size: 0.75rem; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
