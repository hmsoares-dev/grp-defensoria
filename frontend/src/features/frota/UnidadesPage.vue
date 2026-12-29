<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { computed, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import { useAcesso } from '../inicio/usuario'
import { opcoesUnidade, useUnidades } from '../unidades/unidades'
import { type DadosUnidade, SERVICOS, type Unidade, useSalvarUnidade, useUnidadesFrota } from './frota'

/** Frota › Unidades e serviços: quais unidades dispõem de cada serviço de transporte (define quem deve atestar). */
/** Cadastros do DIM: exigem acesso completo à Frota. */
const podeEditar = useAcesso('frota').completo
const lista = useUnidadesFrota()
const salvar = useSalvarUnidade()
const filtro = ref('')

const unidades = computed(() => {
  const t = filtro.value.trim().toLowerCase()
  const l = lista.data.value ?? []
  return t ? l.filter((u) => `${u.nome} ${u.sigla ?? ''} ${u.regional ?? ''}`.toLowerCase().includes(t)) : l
})
const conta = (campo: keyof DadosUnidade) => (lista.data.value ?? []).filter((u) => u.ativa && u[campo]).length

const dialogo = ref(false)
const editando = ref<number | null>(null)
const editandoVersao = ref<string | null>(null)
const vazio = (): DadosUnidade => ({
  unidadeDefensoriaId: null,
  ativa: true,
  usaVeiculoProprio: false,
  usaLocacao: false,
  usaAplicativo: false,
  usaCombustivel: false,
})
const form = ref<DadosUnidade>(vazio())
const escolhida = ref<Unidade | null>(null)
function dadosDaTela(u: Unidade): DadosUnidade {
  const d = vazio()
  for (const k of Object.keys(d) as (keyof DadosUnidade)[]) (d as unknown as Record<string, unknown>)[k] = u[k]
  return d
}
/** Unidades do cadastro que ainda não estão na Frota. */
const cadastro = useUnidades()
const opcoes = computed(() => {
  const naFrota = new Set((lista.data.value ?? []).map((u) => u.unidadeDefensoriaId))
  return opcoesUnidade(cadastro.data.value).filter((o) => !naFrota.has(o.value))
})
const erro = ref<string | null>(null)
const aviso = ref<string | null>(null)

function abrir(u: Unidade | null) {
  editando.value = u?.id ?? null
  editandoVersao.value = u?.versao ?? null
  form.value = u ? dadosDaTela(u) : vazio()
  escolhida.value = u
  erro.value = null
  dialogo.value = true
}

async function gravar() {
  erro.value = null
  if (editando.value == null && !form.value.unidadeDefensoriaId) return void (erro.value = 'Escolha a Unidade.')
  try {
    const u = await salvar.mutateAsync({ id: editando.value, versao: editandoVersao.value, dados: form.value })
    dialogo.value = false
    aviso.value = `Unidade ${u.nome} salva.`
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

const { linhas: unidadesOrdenadas, ordenacao } = useOrdenacao(() => unidades.value, {
  unidade: (u) => u.nome,
  regional: (u) => u.regional,
  proprio: (u) => u.usaVeiculoProprio,
  locacao: (u) => u.usaLocacao,
  aplicativo: (u) => u.usaAplicativo,
  combustivel: (u) => u.usaCombustivel,
  veiculos: (u) => u.veiculos,
})
</script>

<template>
  <section class="q-gutter-y-md">
    <header class="row items-end justify-between">
      <div>
        <p class="sobretitulo">Frota</p>
        <h1 class="titulo-pagina">Unidades e serviços</h1>
        <p class="texto-secundario q-my-none">
          Marque de quais serviços cada Unidade dispõe. Só as Unidades marcadas precisam enviar o atestado daquele serviço.
        </p>
      </div>
      <q-btn v-if="podeEditar" unelevated color="primary" no-caps icon="sym_r_add" label="Incluir Unidade" @click="abrir(null)" />
    </header>

    <div class="row items-center q-col-gutter-md">
      <q-input v-model="filtro" class="col-12 col-md-5" label="Procurar unidade ou regional" outlined dense clearable>
        <template #prepend><q-icon name="sym_r_search" /></template>
      </q-input>
      <div class="col texto-secundario">
        Unidades ativas com: locação {{ conta('usaLocacao') }} · aplicativo {{ conta('usaAplicativo') }} ·
        cartão combustível {{ conta('usaCombustivel') }} · veículo próprio {{ conta('usaVeiculoProprio') }}
      </div>
    </div>

    <p v-if="aviso" role="status" class="aviso"><q-icon name="sym_r_check_circle" />{{ aviso }}</p>
    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="!unidades.length" class="vazio">Nenhuma unidade cadastrada.</p>
    <q-markup-table v-else flat bordered dense class="tabela-grp">
      <thead>
        <tr>
          <ThOrdenavel :ordenacao="ordenacao" chave="unidade">Unidade</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="regional">Regional</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="proprio" alinhar="center">Veículo próprio</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="locacao" alinhar="center">Locação</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="aplicativo" alinhar="center">Aplicativo</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="combustivel" alinhar="center">Cartão combustível</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="veiculos" alinhar="right">Veículos</ThOrdenavel>
          <th></th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="u in unidadesOrdenadas" :key="u.id" :class="{ inativa: !u.ativa }">
          <td>
            <strong>{{ u.nome }}</strong> <span v-if="u.sigla" class="texto-secundario">({{ u.sigla }})</span>
            <q-badge v-if="!u.ativa" color="grey-7" label="Inativa" class="q-ml-xs" />
          </td>
          <td>{{ u.regional ?? '—' }}</td>
          <td v-for="c in (['usaVeiculoProprio', 'usaLocacao', 'usaAplicativo', 'usaCombustivel'] as const)" :key="c" class="text-center">
            <q-icon v-if="u[c]" name="sym_r_check_circle" color="primary" size="sm" aria-label="Sim" />
            <span v-else class="texto-secundario" aria-label="Não">—</span>
          </td>
          <td class="text-right">{{ u.veiculos }}</td>
          <td class="text-right">
            <q-btn v-if="podeEditar" flat dense no-caps color="primary" icon="sym_r_edit" label="Editar" @click="abrir(u)" />
          </td>
        </tr>
      </tbody>
    </q-markup-table>

    <q-dialog v-model="dialogo">
      <q-card class="dialogo">
        <q-card-section><h2 class="titulo-dialogo">{{ editando ? 'Serviços da Unidade' : 'Incluir Unidade na Frota' }}</h2></q-card-section>
        <q-card-section class="q-pt-none">
          <div v-if="escolhida">
            <strong>{{ escolhida.nome }}</strong>
            <div class="texto-secundario">{{ escolhida.endereco ?? 'Sem endereço' }}</div>
            <router-link :to="`/unidades/${escolhida.unidadeDefensoriaId}`">Nome, Regional e endereço se alteram em Unidades da Defensoria</router-link>
          </div>
          <SelectPesquisavel
            v-else
            v-model="form.unidadeDefensoriaId as number | null"
            :opcoes="opcoes"
            rotulo="Unidade *"
            vazio="Não encontrada. Cadastre primeiro em Unidades da Defensoria."
          />
          <p class="q-mt-md q-mb-xs"><strong>Serviços de que a unidade dispõe</strong></p>
          <div class="column">
            <q-checkbox v-model="form.usaLocacao" color="primary" :label="SERVICOS.LOCACAO.rotulo + ' (atestado mensal)'" />
            <q-checkbox v-model="form.usaAplicativo" color="primary" :label="SERVICOS.APLICATIVO.rotulo + ' (atestado mensal)'" />
            <q-checkbox v-model="form.usaCombustivel" color="primary" :label="SERVICOS.COMBUSTIVEL.rotulo + ' (atestado quinzenal)'" />
            <q-checkbox v-model="form.usaVeiculoProprio" color="primary" label="Veículo próprio (sem atestado; revisões e reparos)" />
          </div>
          <q-toggle v-model="form.ativa" class="q-mt-sm" color="primary" label="Usa a Frota hoje" />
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
.dialogo { width: 640px; max-width: 95vw; }
.inativa td { opacity: 0.6; }
.vazio {
  border: 1px dashed var(--grp-interface);
  border-radius: 8px;
  padding: 2rem;
  text-align: center;
  color: var(--grp-texto-secundario);
}
</style>
