<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ErroApi } from '../../api/cliente'
import { useOrdenacao } from '../../componentes/ordenacao'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useAcesso } from '../inicio/usuario'
import { formatarData } from '../receita/formato'
import FormularioUnidade from './FormularioUnidade.vue'
import { opcoesRegional, type Unidade, useMudarUnidade, useUnidades } from './unidades'

/** Lista das Unidades ou, com "regionais", das Regionais. */
const props = defineProps<{ regionais?: boolean }>()
const router = useRouter()
const $q = useQuasar()
const podeEditar = useAcesso('unidades').editar
const lista = useUnidades()
const mudar = useMudarUnidade()

const texto = ref<string | null>('')
const regionalId = ref<number | null>(null)
const tipo = ref<string | null>(null)
const situacao = ref<'EM_USO' | 'FORA' | 'TODAS'>('EM_USO')
/** Filtro do que falta preencher. */
const falta = ref<'REGIONAL' | 'ENDERECO' | null>(null)
const marcadas = ref<number[]>([])
const incluindo = ref(false)

const todas = computed(() => (lista.data.value ?? []).filter((u) => u.regional === (props.regionais === true)))
const opcoesTipo = computed(() =>
  [...new Map(todas.value.filter((u) => u.tipo).map((u) => [u.tipo!, u.tipoNome!])).entries()]
    .map(([value, label]) => ({ value, label }))
    .sort((a, b) => a.label.localeCompare(b.label)),
)
const semRegional = (u: Unidade) => u.regionalId == null
const emUso = computed(() => todas.value.filter((u) => u.situacao === 'EM_USO'))
const faltaRegional = computed(() => emUso.value.filter(semRegional).length)
const faltaEndereco = computed(() => emUso.value.filter((u) => !u.enderecoCompleto).length)

const semAcento = (t: string) => t.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
const filtradas = computed(() => {
  const t = semAcento((texto.value ?? '').trim())
  return todas.value.filter(
    (u) =>
      (!t || semAcento(`${u.nome} ${u.sigla ?? ''} ${u.endereco ?? ''} ${u.superiorNome ?? ''}`).includes(t)) &&
      (regionalId.value == null || u.regionalId === regionalId.value) &&
      (tipo.value == null || u.tipo === tipo.value) &&
      (situacao.value === 'TODAS' || (u.situacao === 'EM_USO') === (situacao.value === 'EM_USO')) &&
      (falta.value !== 'REGIONAL' || semRegional(u)) &&
      (falta.value !== 'ENDERECO' || !u.enderecoCompleto),
  )
})
const { linhas, ordenacao } = useOrdenacao(() => filtradas.value, {
  nome: (u) => u.nome,
  tipo: (u) => u.tipoNome,
  regional: (u) => u.regionalNome,
  endereco: (u) => u.endereco,
  unidades: (u) => quantas(u),
})
const quantas = (r: Unidade) => (lista.data.value ?? []).filter((u) => u.regionalId === r.id && u.situacao === 'EM_USO').length

function alternarFalta(qual: 'REGIONAL' | 'ENDERECO') {
  falta.value = falta.value === qual ? null : qual
}

// ---------- Regional de várias de uma vez ----------
/** Quem fica dentro de outra usa a Regional dela, por isso não é marcada. */
const marcaveis = computed(() => filtradas.value.filter((u) => semRegional(u) && u.superiorId == null && u.situacao === 'EM_USO'))
const comMarcacao = computed(() => podeEditar.value && falta.value === 'REGIONAL')
const regionalDasMarcadas = ref<number | null>(null)
watch([marcaveis, comMarcacao], () => {
  marcadas.value = comMarcacao.value ? marcadas.value.filter((id) => marcaveis.value.some((u) => u.id === id)) : []
})
const todasMarcadas = computed({
  get: () => (marcadas.value.length === 0 ? false : marcadas.value.length === marcaveis.value.length ? true : null),
  set: (v) => (marcadas.value = v ? marcaveis.value.map((u) => u.id) : []),
})
async function definirRegional() {
  const n = marcadas.value.length
  try {
    await mudar.mutateAsync({ tipo: 'definirRegional', ids: marcadas.value, regionalId: regionalDasMarcadas.value! })
    marcadas.value = []
    $q.notify({ message: n === 1 ? 'Regional gravada em 1 Unidade.' : `Regional gravada em ${n} Unidades.`, color: 'primary', icon: 'sym_r_check_circle' })
  } catch (e) {
    $q.notify({ message: e instanceof ErroApi ? e.message : 'Não foi possível salvar.', color: 'negative' })
  }
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between q-gutter-sm">
      <div>
        <p class="sobretitulo">Unidades da Defensoria</p>
        <h1 class="titulo-pagina">{{ regionais ? 'Regionais' : 'Unidades' }}</h1>
      </div>
      <q-btn v-if="podeEditar" unelevated color="primary" no-caps icon="sym_r_add" :label="regionais ? 'Nova Regional' : 'Nova Unidade'" @click="incluindo = true" />
    </header>
    <p class="texto-secundario">
      {{
        regionais
          ? 'Cada Unidade indica a Regional a que pertence. Os Imóveis e a Frota também são agrupados por elas.'
          : 'Cadastro usado em todo o GRP: imóveis, gestores e fiscais de contrato, frota e portal do fornecedor.'
      }}
    </p>

    <div class="row q-col-gutter-md">
      <q-input v-model="texto" class="col-12 col-md-4" label="Nome, sigla ou endereço" outlined dense clearable clear-icon="sym_r_close">
        <template #prepend><q-icon name="sym_r_search" /></template>
      </q-input>
      <template v-if="!regionais">
        <q-select v-model="regionalId" class="col-6 col-md-3" :options="opcoesRegional(lista.data.value)" label="Regional" emit-value map-options clearable clear-icon="sym_r_close" outlined dense />
        <q-select v-model="tipo" class="col-6 col-md-3" :options="opcoesTipo" label="Tipo" emit-value map-options clearable clear-icon="sym_r_close" outlined dense />
      </template>
      <q-select
        v-model="situacao"
        class="col-6 col-md-2"
        :options="[
          { value: 'EM_USO', label: 'Em uso' },
          { value: 'FORA', label: 'Fora de uso' },
          { value: 'TODAS', label: 'Todas' },
        ]"
        label="Situação"
        emit-value
        map-options
        outlined
        dense
      />
    </div>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.isError.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar as Unidades.</p>
    <template v-else>
      <div class="row items-center q-gutter-sm">
        <span class="texto-secundario">Mostrando {{ filtradas.length }} de {{ todas.length }}.</span>
        <q-btn
          v-if="!regionais && faltaRegional"
          :outline="falta !== 'REGIONAL'"
          :unelevated="falta === 'REGIONAL'"
          :aria-pressed="falta === 'REGIONAL'"
          color="primary"
          dense
          no-caps
          class="q-px-sm"
          icon="sym_r_map"
          :label="`${faltaRegional} sem Regional`"
          @click="alternarFalta('REGIONAL')"
        />
        <q-btn
          v-if="faltaEndereco"
          :outline="falta !== 'ENDERECO'"
          :unelevated="falta === 'ENDERECO'"
          :aria-pressed="falta === 'ENDERECO'"
          color="primary"
          dense
          no-caps
          class="q-px-sm"
          icon="sym_r_location_off"
          :label="`${faltaEndereco} com endereço incompleto`"
          @click="alternarFalta('ENDERECO')"
        />
      </div>

      <div v-if="comMarcacao" class="marcacao bg-creme">
        <span>{{ marcadas.length ? `${marcadas.length} marcada${marcadas.length > 1 ? 's' : ''}` : 'Marque as Unidades de uma mesma Regional' }}</span>
        <SelectPesquisavel v-model="regionalDasMarcadas as number | null" class="regional" :opcoes="opcoesRegional(lista.data.value)" rotulo="Regional" vazio="Cadastre primeiro em Regionais" />
        <q-btn unelevated color="primary" no-caps label="Gravar a Regional" :disable="!marcadas.length || !regionalDasMarcadas" :loading="mudar.isPending.value" @click="definirRegional" />
      </div>

      <p v-if="!filtradas.length" class="vazio">{{ todas.length ? 'Nada encontrado com esses filtros.' : regionais ? 'Nenhuma Regional cadastrada.' : 'Nenhuma Unidade cadastrada.' }}</p>
      <q-markup-table v-else flat bordered dense wrap-cells class="tabela-grp">
        <thead>
          <tr>
            <th v-if="comMarcacao" class="marcar"><q-checkbox v-model="todasMarcadas" dense aria-label="Marcar todas" /></th>
            <ThOrdenavel :ordenacao="ordenacao" chave="nome">{{ regionais ? 'Regional' : 'Unidade' }}</ThOrdenavel>
            <template v-if="!regionais">
              <ThOrdenavel :ordenacao="ordenacao" chave="tipo">Tipo</ThOrdenavel>
              <ThOrdenavel :ordenacao="ordenacao" chave="regional">Regional</ThOrdenavel>
            </template>
            <ThOrdenavel :ordenacao="ordenacao" chave="endereco">Endereço</ThOrdenavel>
            <ThOrdenavel v-if="regionais" :ordenacao="ordenacao" chave="unidades" alinhar="right">Unidades</ThOrdenavel>
          </tr>
        </thead>
        <tbody>
          <tr v-for="u in linhas" :key="u.id">
            <td v-if="comMarcacao" class="marcar">
              <q-checkbox v-if="u.superiorId == null && u.situacao === 'EM_USO'" v-model="marcadas" :val="u.id" dense :aria-label="`Marcar ${u.nome}`" />
            </td>
            <td>
              <router-link :to="`/unidades/${u.id}`" class="nome">{{ u.nome }}</router-link>
              <span v-if="u.sigla" class="texto-secundario"> ({{ u.sigla }})</span>
              <q-badge v-if="u.situacao !== 'EM_USO'" color="grey-7" :label="u.situacao === 'FUTURA' ? 'Ainda não começou' : 'Fora de uso'" class="q-ml-xs" />
              <div v-if="u.superiorNome" class="texto-secundario detalhe">dentro de {{ u.superiorNome }}</div>
              <div v-if="u.mudancaMarcada" class="texto-secundario detalhe">mudança marcada para {{ formatarData(u.mudancaMarcada) }}</div>
            </td>
            <template v-if="!regionais">
              <td>{{ u.tipoNome }}</td>
              <td><template v-if="u.regionalNome">{{ u.regionalNome }}</template><span v-else class="texto-secundario">Sem Regional</span></td>
            </template>
            <td>
              {{ u.endereco }}
              <span v-if="!u.enderecoCompleto" class="texto-secundario">{{ u.endereco ? '(incompleto)' : 'Sem endereço' }}</span>
            </td>
            <td v-if="regionais" class="text-right">{{ quantas(u) }}</td>
          </tr>
        </tbody>
      </q-markup-table>
    </template>

    <q-dialog v-model="incluindo">
      <FormularioUnidade :regional="regionais" @fechar="incluindo = false" @salvo="(id) => router.push(`/unidades/${id}`)" />
    </q-dialog>
  </section>
</template>

<style scoped>
.nome { font-weight: 600; }
.detalhe { font-size: 0.85em; }
.marcar { width: 40px; }
.marcacao { display: flex; flex-wrap: wrap; align-items: center; gap: 12px; padding: 12px; border-radius: 8px; }
.regional { width: 320px; max-width: 100%; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
