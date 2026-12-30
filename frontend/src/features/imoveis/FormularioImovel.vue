<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useRegistroAberto } from '../../api/registroAberto'
import { useAcesso } from '../inicio/usuario'
import { opcoesRegional, opcoesUnidade, useUnidades } from '../unidades/unidades'
import AvisoDaConsulta from '../consultas/AvisoDaConsulta.vue'
import { usePreenchimento } from '../consultas/preenchimento'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import {
  dadosDoImovel,
  type DadosImovel,
  type Imovel,
  imovelVazio,
  opcoesApoio,
  useApoioImoveis,
  useSalvarImovel,
} from './imoveis'

/** Cadastro do imóvel (Unidade): identificação, endereço, posse, dados físicos e as características das Tabelas. */
const props = defineProps<{ imovel?: Imovel | null }>()
const emit = defineEmits<{ salvo: [imovel: Imovel]; cancelar: [] }>()

const podeEditar = useAcesso('imoveis').editar
const regionais = useUnidades()
const tipos = useApoioImoveis('TIPO_IMOVEL')
const caracteristicas = useApoioImoveis('CARACTERISTICA')
const salvar = useSalvarImovel()

const form = reactive<DadosImovel>(props.imovel ? dadosDoImovel(props.imovel) : imovelVazio())
const { iniciar, peloCep, avisoCep, consultandoCep } = usePreenchimento(form)
iniciar()
const aberto = useRegistroAberto({
  registro: () => props.imovel,
  versao: (r) => r.versao,
  dados: dadosDoImovel,
  preencher: (r) => {
    Object.assign(form, dadosDoImovel(r))
    iniciar()
  },
  estado: () => form,
})
const erro = ref<string | null>(null)

const listaRegionais = computed(() => opcoesRegional(regionais.data.value, props.imovel?.regionalId))
/** Unidades que ainda podem ser ligadas ao imóvel. */
const listaUnidades = computed(() => opcoesUnidade(regionais.data.value).filter((o) => !form.unidades.includes(o.value)))
const ligadas = computed(() => form.unidades.map((id) => ({ id, unidade: regionais.data.value?.find((u) => u.id === id) })))
function ligar(id: number | string | null) {
  if (typeof id === 'number') form.unidades = [...form.unidades, id]
}
/** Quando todas as Unidades são de uma Regional só, o imóvel é dessa Regional. */
const regionalDasUnidades = computed(() => {
  const r = new Map(ligadas.value.filter((l) => l.unidade?.regionalId).map((l) => [l.unidade!.regionalId!, l.unidade!.regionalNome!]))
  return r.size === 1 ? [...r.values()][0] : null
})
/** Características ativas e as já respondidas (mesmo que desativadas depois). */
const listaCaracteristicas = computed(() =>
  (caracteristicas.data.value ?? []).filter((c) => c.ativo || form.caracteristicas[c.id] != null),
)
const opcoesTipo = computed(() => opcoesApoio(tipos.data.value, props.imovel?.tipoImovelId))
/** Como o tipo escolhido funciona (próprio, cedido ou alugado): decide os campos de posse. */
const ocupacao = computed(() => tipos.data.value?.find((t) => t.id === form.tipoImovelId)?.natureza ?? null)
const opcoesSimNao = [
  { value: 'SIM', label: 'Sim' },
  { value: 'NAO', label: 'Não' },
]

const QUANTIDADES = [
  ['pisos', 'Pisos'],
  ['elevadores', 'Elevadores'],
  ['vagasServidores', 'Vagas servidores/defensores'],
  ['vagasVisitantes', 'Vagas visitantes'],
  ['vagasPcd', 'Vagas PCD'],
  ['acessosEntrada', 'Acessos de entrada'],
] as const

function numeroOuNulo(v: unknown): number | null {
  if (v === '' || v == null) return null
  const n = Number(v)
  return Number.isNaN(n) ? null : n
}

async function gravar() {
  erro.value = null
  const dados: DadosImovel = { ...form, caracteristicas: {} }
  for (const k of ['valorImovel', 'areaTerreno', 'areaConstruida', ...QUANTIDADES.map((q) => q[0])] as const) {
    ;(dados as unknown as Record<string, unknown>)[k] = numeroOuNulo(form[k])
  }
  for (const [id, v] of Object.entries(form.caracteristicas)) {
    if (v != null && String(v).trim() !== '') dados.caracteristicas[id] = String(v)
  }
  try {
    const salvo = await salvar.mutateAsync({ id: props.imovel?.id ?? null, versao: aberto.versao.value, dados })
    if (props.imovel) aberto.gravado(salvo)
    emit('salvo', salvo)
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}
</script>

<template>
  <form class="q-gutter-y-lg" @submit.prevent="gravar">
    <fieldset :disabled="!podeEditar" class="sem-borda q-gutter-y-lg">
      <section>
        <h2 class="titulo-secao">Identificação</h2>
        <div class="row q-col-gutter-md">
          <q-input v-model="form.nome" class="col-12 col-md-6" label="Nome do imóvel *" maxlength="150" outlined dense />
          <q-input v-model="form.sigla" class="col-6 col-md-2" label="Sigla" maxlength="20" outlined dense />
          <q-input v-if="regionalDasUnidades" :model-value="regionalDasUnidades" class="col-6 col-md-4" label="Regional" readonly outlined dense hint="É a Regional das Unidades do imóvel" />
          <q-select
            v-else
            v-model="form.regionalId"
            class="col-6 col-md-4"
            :options="listaRegionais"
            emit-value
            map-options
            clearable
            clear-icon="sym_r_close"
            label="Regional"
            outlined
            dense
            :hint="listaRegionais.length ? undefined : 'Cadastre as Regionais em Unidades da Defensoria'"
          />
          <q-select
            v-model="form.tipoImovelId"
            class="col-12 col-md-4"
            :options="opcoesTipo"
            emit-value
            map-options
            label="Tipo do imóvel *"
            outlined
            dense
            hint="Os tipos são cadastrados em Tabelas › Imóveis › Tipos de imóvel"
          />
          <q-input v-model="form.dataOcupacao" class="col-6 col-md-3" type="date" stack-label label="Ocupado desde" outlined dense />
          <q-input v-model="form.dataDesocupacao" class="col-6 col-md-3" type="date" stack-label label="Desocupado em" outlined dense />
          <div class="col-12 col-md-2 flex items-center">
            <q-toggle v-model="form.ativo" color="primary" label="Em uso" />
          </div>
          <div class="col-12">
            <SelectPesquisavel :model-value="null" :opcoes="listaUnidades" rotulo="Unidades da Defensoria que ficam neste imóvel: procure e escolha" @update:model-value="ligar" />
            <div v-if="ligadas.length" class="q-mt-sm">
              <q-chip
                v-for="l in ligadas"
                :key="l.id"
                :removable="podeEditar"
                icon-remove="sym_r_close"
                :remove-aria-label="`Tirar ${l.unidade?.nome}`"
                @remove="form.unidades = form.unidades.filter((id) => id !== l.id)"
              >
                {{ l.unidade?.nome ?? '…' }}
              </q-chip>
            </div>
          </div>
        </div>
      </section>

      <section>
        <h2 class="titulo-secao">Endereço</h2>
        <div class="row q-col-gutter-md">
          <q-input v-model="form.cep" class="col-6 col-md-2" label="CEP" mask="#####-###" unmasked-value outlined dense :loading="consultandoCep" @update:model-value="peloCep" />
          <q-input v-model="form.logradouro" class="col-12 col-md-6" label="Logradouro" maxlength="200" outlined dense />
          <q-input v-model="form.numero" class="col-6 col-md-2" label="Número" maxlength="20" outlined dense />
          <q-input v-model="form.complemento" class="col-6 col-md-2" label="Complemento" maxlength="100" outlined dense />
          <q-input v-model="form.bairro" class="col-12 col-md-4" label="Bairro" maxlength="100" outlined dense />
          <q-input v-model="form.municipio" class="col-9 col-md-6" label="Município *" maxlength="100" outlined dense />
          <q-input v-model="form.uf" class="col-3 col-md-2" label="UF" maxlength="2" outlined dense />
          <AvisoDaConsulta :aviso="avisoCep" />
        </div>
      </section>

      <section>
        <h2 class="titulo-secao">Posse e registro</h2>
        <div class="row q-col-gutter-md">
          <q-input
            v-if="ocupacao === 'CEDIDO' || ocupacao === 'ALUGADO'"
            v-model="form.proprietario"
            class="col-12 col-md-6"
            :label="ocupacao === 'ALUGADO' ? 'Locador (proprietário)' : 'Órgão cedente'"
            maxlength="200"
            outlined
            dense
          />
          <template v-if="ocupacao === 'CEDIDO'">
            <q-input v-model="form.instrumentoCessao" class="col-6 col-md-3" label="Termo de cessão" maxlength="100" outlined dense />
            <q-input v-model="form.cessaoFim" class="col-6 col-md-3" type="date" stack-label label="Cessão vale até" outlined dense />
          </template>
          <q-input
            v-if="ocupacao === 'PROPRIO'"
            v-model.number="form.valorImovel"
            class="col-12 col-md-4"
            type="number"
            min="0"
            step="0.01"
            label="Valor do imóvel (aquisição ou avaliação, R$)"
            outlined
            dense
          />
          <q-input v-model="form.matricula" class="col-6 col-md-3" label="Matrícula" maxlength="50" outlined dense />
          <q-input v-model="form.cartorio" class="col-6 col-md-5" label="Cartório de registro" maxlength="150" outlined dense />
          <q-input v-model="form.inscricaoIptu" class="col-12 col-md-4" label="Inscrição do IPTU" maxlength="50" outlined dense />
        </div>
        <p v-if="ocupacao === 'ALUGADO'" class="texto-secundario q-mt-sm q-mb-none">
          Ligue o contrato de locação na aba Contratos: o valor e os reajustes vêm do módulo de Contratos.
        </p>
      </section>

      <section>
        <h2 class="titulo-secao">Dados físicos</h2>
        <div class="row q-col-gutter-md">
          <q-input v-model.number="form.areaTerreno" class="col-6 col-md-3" type="number" min="0" step="0.01" label="Metragem total (m²)" outlined dense />
          <q-input v-model.number="form.areaConstruida" class="col-6 col-md-3" type="number" min="0" step="0.01" label="Área construída (m²)" outlined dense />
          <q-input
            v-for="[campo, rotulo] in QUANTIDADES"
            :key="campo"
            v-model.number="form[campo]"
            class="col-6 col-md-2"
            type="number"
            min="0"
            step="1"
            :label="rotulo"
            outlined
            dense
          />
        </div>
      </section>

      <section>
        <h2 class="titulo-secao">Outras características</h2>
        <p v-if="!listaCaracteristicas.length" class="texto-secundario">
          Nenhuma característica cadastrada. O Administrador inclui em Tabelas › Imóveis › Características do imóvel.
        </p>
        <div v-else class="row q-col-gutter-md">
          <template v-for="c in listaCaracteristicas" :key="c.id">
            <q-select
              v-if="c.tipoResposta === 'SIM_NAO'"
              v-model="form.caracteristicas[c.id]"
              class="col-12 col-sm-6 col-md-3"
              :options="opcoesSimNao"
              emit-value
              map-options
              clearable
              clear-icon="sym_r_close"
              :label="c.descricao"
              outlined
              dense
            />
            <q-input
              v-else
              v-model="form.caracteristicas[c.id]"
              class="col-12 col-sm-6 col-md-3"
              :type="c.tipoResposta === 'NUMERO' ? 'number' : 'text'"
              :min="c.tipoResposta === 'NUMERO' ? 0 : undefined"
              :maxlength="c.tipoResposta === 'TEXTO' ? 200 : undefined"
              :label="c.descricao"
              :suffix="c.unidadeMedida ?? undefined"
              outlined
              dense
            />
          </template>
        </div>
      </section>

      <q-input v-model="form.observacao" type="textarea" autogrow label="Observação" maxlength="2000" outlined dense />
    </fieldset>

    <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
    <div v-if="podeEditar" class="row q-gutter-sm">
      <q-btn type="submit" unelevated color="primary" no-caps icon="sym_r_save" label="Salvar" :loading="salvar.isPending.value" />
      <q-btn outline color="primary" no-caps label="Cancelar" @click="emit('cancelar')" />
    </div>
  </form>
</template>

<style scoped>
.sem-borda { border: 0; padding: 0; margin: 0; min-width: 0; }
.titulo-secao { font-size: 1.05rem; font-weight: 600; margin: 0 0 0.75rem; color: var(--grp-primario); }
</style>
