<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { formatarDocumento } from '../../componentes/documento'
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { useAcesso } from '../inicio/usuario'
import { formatarData, formatarMoeda } from '../receita/formato'
import { formatarInstante, formatarMes, SITUACOES } from './comum'
import { type EnvioRecebido, linkDoArquivo, type SituacaoEnvio, useAnalisarEnvio, useEnvios } from './portalFornecedor'

/** Portal do fornecedor › Notas recebidas: conferir o que o fornecedor enviou ou devolver com o motivo. */
const $q = useQuasar()
const podeEditar = useAcesso('portal').editar
const situacao = ref<SituacaoEnvio | null>('ENVIADA')
const opcoes = [
  ...(Object.keys(SITUACOES) as SituacaoEnvio[]).map((s) => ({ value: s, label: SITUACOES[s].rotulo + (s === 'ENVIADA' ? '' : 's') })),
  { value: null, label: 'Todas' },
]
const lista = useEnvios(situacao)
const termo = ref('')
const filtrados = computed(() => {
  const t = termo.value?.trim().toLowerCase()
  if (!t) return lista.data.value
  return lista.data.value?.filter((r) =>
    [r.fornecedor, r.documento, formatarDocumento(r.documento), r.envio.numeroNota, r.envio.unidade, r.envio.protocolo].some((v) => v.toLowerCase().includes(t)),
  )
})
const { linhas, ordenacao } = useOrdenacao(() => filtrados.value, {
  enviada: (r) => r.envio.enviadoEm,
  fornecedor: (r) => r.fornecedor,
  nota: (r) => r.envio.numeroNota,
  referencia: (r) => r.envio.mesReferencia,
  unidade: (r) => r.envio.unidade,
  valor: (r) => r.envio.valorTotal,
  situacao: (r) => r.envio.situacao,
})

const aberto = ref<EnvioRecebido | null>(null)
const dialogo = ref(false)
const devolvendo = ref(false)
const motivo = ref('')
const erro = ref<string | null>(null)
const analisar = useAnalisarEnvio()

function abrir(r: EnvioRecebido) {
  aberto.value = r
  devolvendo.value = false
  motivo.value = ''
  erro.value = null
  dialogo.value = true
}

async function concluir(devolver: boolean) {
  erro.value = null
  if (devolver && !motivo.value.trim()) return void (erro.value = 'Informe o motivo. O fornecedor vai ler este texto.')
  try {
    await analisar.mutateAsync({ id: aberto.value!.envio.id, motivo: devolver ? motivo.value : undefined })
    dialogo.value = false
    $q.notify({ type: 'positive', message: devolver ? 'Nota devolvida ao fornecedor.' : 'Nota conferida.' })
  } catch (e) {
    erro.value = e instanceof Error ? e.message : 'Não foi possível gravar.'
  }
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <p class="sobretitulo">Portal do fornecedor</p>
      <h1 class="titulo-pagina">Notas recebidas</h1>
      <p class="texto-secundario q-my-none">Notas fiscais e certidões que os fornecedores enviaram pelo portal.</p>
    </header>
    <div><div class="row q-col-gutter-md">
      <q-select v-model="situacao" class="col-12 col-sm-3" :options="opcoes" emit-value map-options label="Situação" outlined dense />
      <q-input v-model="termo" class="col-12 col-sm-6" label="Fornecedor, CNPJ, nota, Unidade ou protocolo" outlined dense clearable clear-icon="sym_r_close" />
    </div></div>
    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.error.value" class="texto-alerta">Não foi possível carregar: {{ lista.error.value.message }}</p>
    <p v-else-if="!linhas?.length" class="vazio">
      {{ situacao === 'ENVIADA' && !termo ? 'Nenhuma nota esperando conferência.' : 'Nenhuma nota encontrada.' }}
    </p>
    <q-markup-table v-else flat bordered dense class="tabela-grp">
      <thead>
        <tr>
          <ThOrdenavel :ordenacao="ordenacao" chave="enviada">Enviada em</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="fornecedor">Fornecedor</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="nota">Nota</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="referencia">Referência</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="unidade">Unidade</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="valor" alinhar="right">Valor</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="situacao">Situação</ThOrdenavel>
        </tr>
      </thead>
      <tbody>
        <tr v-for="r in linhas" :key="r.envio.id" class="cursor-pointer" tabindex="0" @click="abrir(r)" @keyup.enter="abrir(r)">
          <td>{{ formatarInstante(r.envio.enviadoEm) }}</td>
          <td>{{ r.fornecedor }}<div class="texto-secundario codigo">{{ formatarDocumento(r.documento) }}</div></td>
          <td class="codigo">{{ r.envio.numeroNota }}</td>
          <td>{{ formatarMes(r.envio.mesReferencia) }}</td>
          <td class="unidade">{{ r.envio.unidade }}</td>
          <td class="text-right codigo">{{ formatarMoeda(r.envio.valorTotal) }}</td>
          <td><q-badge :color="SITUACOES[r.envio.situacao].cor" :label="SITUACOES[r.envio.situacao].rotulo" /></td>
        </tr>
      </tbody>
    </q-markup-table>

    <q-dialog v-model="dialogo">
      <q-card v-if="aberto" class="dialogo">
        <q-card-section>
          <h2 class="titulo-dialogo">Nota {{ aberto.envio.numeroNota }}</h2>
          <p class="texto-secundario q-my-none">{{ aberto.fornecedor }} · {{ formatarDocumento(aberto.documento) }}</p>
        </q-card-section>
        <q-card-section class="q-pt-none">
          <dl class="dados">
            <div><dt>Emissão</dt><dd>{{ formatarData(aberto.envio.dataEmissao) }}</dd></div>
            <div><dt>Valor total</dt><dd>{{ formatarMoeda(aberto.envio.valorTotal) }}</dd></div>
            <div><dt>Mês de referência</dt><dd>{{ formatarMes(aberto.envio.mesReferencia) }}</dd></div>
            <div><dt>Unidade</dt><dd>{{ aberto.envio.unidade }}</dd></div>
            <div><dt>Protocolo</dt><dd>{{ aberto.envio.protocolo }}</dd></div>
            <div><dt>Enviada por</dt><dd>{{ aberto.enviadoPor }}, em {{ formatarInstante(aberto.envio.enviadoEm) }}</dd></div>
            <div v-if="aberto.envio.analisadoEm">
              <dt>{{ SITUACOES[aberto.envio.situacao].rotulo }} por</dt>
              <dd>{{ aberto.analisadoPor }}, em {{ formatarInstante(aberto.envio.analisadoEm) }}</dd>
            </div>
          </dl>
          <p v-if="aberto.envio.motivoDevolucao" class="aviso aviso--alerta">Motivo: {{ aberto.envio.motivoDevolucao }}</p>
          <h3 class="subtitulo">Arquivos</h3>
          <ul class="arquivos">
            <li v-for="a in aberto.envio.arquivos" :key="a.id">
              <a :href="linkDoArquivo(a.id)" target="_blank" rel="noopener"><q-icon name="sym_r_picture_as_pdf" /> {{ a.certidao ?? 'Nota fiscal' }}</a>
              <span class="texto-secundario q-ml-sm">{{ a.nome }}</span>
            </li>
          </ul>
          <q-input v-if="devolvendo" v-model="motivo" class="q-mt-md" type="textarea" rows="3" label="Motivo da devolução (o fornecedor vai ler) *" maxlength="1000" outlined autofocus />
          <p v-if="erro" role="alert" class="aviso aviso--alerta q-mt-md"><q-icon name="sym_r_error" />{{ erro }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <template v-if="podeEditar && aberto.envio.situacao === 'ENVIADA' && devolvendo">
            <q-btn outline color="primary" label="Voltar" @click="devolvendo = false" />
            <q-btn unelevated color="negative" label="Devolver ao fornecedor" :loading="analisar.isPending.value" @click="concluir(true)" />
          </template>
          <template v-else>
            <q-btn outline color="primary" label="Fechar" @click="dialogo = false" />
            <template v-if="podeEditar && aberto.envio.situacao === 'ENVIADA'">
              <q-btn outline color="negative" label="Devolver" @click="devolvendo = true" />
              <q-btn unelevated color="primary" label="Marcar como conferida" :loading="analisar.isPending.value" @click="concluir(false)" />
            </template>
          </template>
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.dialogo { width: 680px; max-width: 95vw; }
.dados { display: grid; grid-template-columns: repeat(auto-fit, minmax(190px, 1fr)); gap: 0.75rem 1rem; margin: 0 0 1rem; }
.dados dt { color: var(--grp-texto-secundario); font-size: 0.8rem; }
.dados dd { margin: 0; overflow-wrap: anywhere; }
.subtitulo { font-size: 1rem; line-height: 1.5rem; margin: 0; }
.arquivos { margin: 0.25rem 0 0; padding: 0; list-style: none; overflow-wrap: anywhere; }
.unidade { white-space: normal; min-width: 160px; }
.vazio { border: 1px dashed var(--grp-interface); border-radius: 8px; padding: 2rem; text-align: center; color: var(--grp-texto-secundario); }
</style>
