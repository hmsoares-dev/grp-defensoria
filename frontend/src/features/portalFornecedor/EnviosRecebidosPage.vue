<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, ref } from 'vue'
import { formatarDocumento } from '../../componentes/documento'
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { useAcesso } from '../inicio/usuario'
import { formatarData, formatarMoeda } from '../receita/formato'
import { formatarInstante, formatarMes, type SituacaoEnvio, SITUACOES, tituloDoEnvio } from './comum'
import { type EnvioRecebido, linkDoArquivo, useAnalisarEnvio, useEnvios } from './portalFornecedor'

/** Portal do fornecedor › Documentos recebidos: conferir cada nota ou documento que o fornecedor enviou ou devolver com o motivo. */
const $q = useQuasar()
const podeEditar = useAcesso('portal').editar
const situacao = ref<SituacaoEnvio | null>('ENVIADA')
const opcoes = [
  ...(Object.keys(SITUACOES) as SituacaoEnvio[]).map((s) => ({ value: s, label: SITUACOES[s].rotulo + (s === 'ENVIADA' ? '' : 's') })),
  { value: null, label: 'Todos' },
]
const lista = useEnvios()
const termo = ref('')
const filtrados = computed(() => {
  const t = termo.value?.trim().toLowerCase()
  const daSituacao = lista.data.value?.filter((r) => !situacao.value || r.envio.situacao === situacao.value)
  if (!t) return daSituacao
  return daSituacao?.filter((r) =>
    [r.fornecedor, r.documento, formatarDocumento(r.documento), tituloDoEnvio(r.envio), r.envio.contrato, ...r.envio.unidades, r.envio.protocolo].some((v) => v.toLowerCase().includes(t)),
  )
})
const { linhas, ordenacao } = useOrdenacao(() => filtrados.value, {
  enviada: (r) => r.envio.enviadoEm,
  fornecedor: (r) => r.fornecedor,
  contrato: (r) => r.envio.contrato,
  documento: (r) => tituloDoEnvio(r.envio),
  referencia: (r) => r.envio.mesReferencia,
  valor: (r) => r.envio.valorTotal,
  situacao: (r) => r.envio.situacao,
})

const aberto = ref<EnvioRecebido | null>(null)
const dialogo = ref(false)
/** O que mais a empresa enviou do mesmo contrato e mês, para conferir junto. */
const doMesmoMes = computed(() => {
  const a = aberto.value
  if (!a) return []
  return (lista.data.value ?? []).filter(
    (r) => r.envio.id !== a.envio.id && r.documento === a.documento && r.envio.contratoId === a.envio.contratoId && r.envio.mesReferencia === a.envio.mesReferencia,
  )
})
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
    $q.notify({ type: 'positive', message: devolver ? 'Devolvido ao fornecedor.' : 'Conferido.' })
  } catch (e) {
    erro.value = e instanceof Error ? e.message : 'Não foi possível gravar.'
  }
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <p class="sobretitulo">Portal do fornecedor</p>
      <h1 class="titulo-pagina">Documentos recebidos</h1>
      <p class="texto-secundario q-my-none">Notas fiscais e demais documentos que os fornecedores enviaram, por contrato e mês.</p>
    </header>
    <div><div class="row q-col-gutter-md">
      <q-select v-model="situacao" class="col-12 col-sm-3" :options="opcoes" emit-value map-options label="Situação" outlined dense />
      <q-input v-model="termo" class="col-12 col-sm-6" label="Fornecedor, CNPJ, contrato, nota, Unidade ou protocolo" outlined dense clearable clear-icon="sym_r_close" />
    </div></div>
    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="lista.error.value" class="texto-alerta">Não foi possível carregar: {{ lista.error.value.message }}</p>
    <p v-else-if="!linhas?.length" class="vazio">
      {{ situacao === 'ENVIADA' && !termo ? 'Nada esperando conferência.' : 'Nada encontrado.' }}
    </p>
    <q-markup-table v-else flat bordered dense class="tabela-grp">
      <thead>
        <tr>
          <ThOrdenavel :ordenacao="ordenacao" chave="enviada">Enviado em</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="fornecedor">Fornecedor</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="contrato">Contrato</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="referencia">Referência</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="documento">Documento</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="valor" alinhar="right">Valor</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="situacao">Situação</ThOrdenavel>
        </tr>
      </thead>
      <tbody>
        <tr v-for="r in linhas" :key="r.envio.id" class="cursor-pointer" tabindex="0" @click="abrir(r)" @keyup.enter="abrir(r)">
          <td>{{ formatarInstante(r.envio.enviadoEm) }}</td>
          <td>{{ r.fornecedor }}<div class="texto-secundario codigo">{{ formatarDocumento(r.documento) }}</div></td>
          <td class="codigo">{{ r.envio.contrato }}</td>
          <td>{{ formatarMes(r.envio.mesReferencia) }}</td>
          <td class="unidade">{{ tituloDoEnvio(r.envio) }}<div v-if="r.envio.unidades.length" class="texto-secundario">{{ r.envio.unidades.join(', ') }}</div><div v-if="r.envio.divergencias.length" class="texto-alerta"><q-icon name="sym_r_warning" /> Diferente do {{ r.envio.xml ? 'XML' : 'PDF' }}</div></td>
          <td class="text-right codigo">{{ r.envio.valorTotal === null ? '—' : formatarMoeda(r.envio.valorTotal) }}</td>
          <td><q-badge :color="SITUACOES[r.envio.situacao].cor" :label="SITUACOES[r.envio.situacao].rotulo" /></td>
        </tr>
      </tbody>
    </q-markup-table>

    <q-dialog v-model="dialogo">
      <q-card v-if="aberto" class="dialogo">
        <q-card-section>
          <h2 class="titulo-dialogo">{{ tituloDoEnvio(aberto.envio) }}</h2>
          <p class="texto-secundario q-my-none">{{ aberto.fornecedor }} · {{ formatarDocumento(aberto.documento) }}</p>
        </q-card-section>
        <q-card-section class="q-pt-none">
          <dl class="dados">
            <div><dt>Contrato</dt><dd>{{ aberto.envio.contrato }}</dd></div>
            <div><dt>Mês de referência</dt><dd>{{ formatarMes(aberto.envio.mesReferencia) }}</dd></div>
            <template v-if="aberto.envio.dataEmissao && aberto.envio.valorTotal !== null">
              <div><dt>Emissão</dt><dd>{{ formatarData(aberto.envio.dataEmissao) }}</dd></div>
              <div><dt>Valor total</dt><dd>{{ formatarMoeda(aberto.envio.valorTotal) }}</dd></div>
              <div><dt>{{ aberto.envio.unidades.length > 1 ? 'Unidades' : 'Unidade' }}</dt><dd>{{ aberto.envio.unidades.join(', ') }}</dd></div>
            </template>
            <div><dt>Protocolo</dt><dd>{{ aberto.envio.protocolo }}</dd></div>
            <div><dt>Enviado por</dt><dd>{{ aberto.enviadoPor }}, em {{ formatarInstante(aberto.envio.enviadoEm) }}</dd></div>
            <div v-if="aberto.envio.analisadoEm">
              <dt>{{ SITUACOES[aberto.envio.situacao].rotulo }} por</dt>
              <dd>{{ aberto.analisadoPor }}, em {{ formatarInstante(aberto.envio.analisadoEm) }}</dd>
            </div>
          </dl>
          <p v-if="aberto.envio.motivoDevolucao" class="aviso aviso--alerta">Motivo: {{ aberto.envio.motivoDevolucao }}</p>
          <p class="q-my-sm">
            <a :href="linkDoArquivo(aberto.envio.arquivo.id)" target="_blank" rel="noopener"><q-icon name="sym_r_picture_as_pdf" /> Abrir o PDF</a>
            <span class="texto-secundario q-ml-sm">{{ aberto.envio.arquivo.nome }}</span>
          </p>
          <p v-if="aberto.envio.xml" class="q-my-sm">
            <a :href="linkDoArquivo(aberto.envio.xml.id)" download><q-icon name="sym_r_code" /> Baixar o XML</a>
            <span class="texto-secundario q-ml-sm">{{ aberto.envio.xml.nome }}</span>
          </p>
          <div v-if="aberto.envio.divergencias.length" role="alert" class="aviso aviso--alerta">
            <q-icon name="sym_r_warning" />
            <div>
              <strong>O {{ aberto.envio.xml ? 'XML' : 'PDF' }} da nota não bate com o que foi informado.</strong>
              <div v-for="d in aberto.envio.divergencias" :key="d">{{ d }}</div>
            </div>
          </div>
          <p v-else-if="aberto.envio.xml" class="aviso"><q-icon name="sym_r_check_circle" />Número, emissão, valor e CNPJ são os mesmos do XML da nota.</p>
          <p v-else-if="aberto.envio.numeroNota" class="texto-secundario">Sem o XML da nota: confira os dados abrindo o PDF.</p>
          <template v-if="doMesmoMes.length">
            <h3 class="subtitulo">Do mesmo contrato e mês</h3>
            <ul class="arquivos">
              <li v-for="r in doMesmoMes" :key="r.envio.id">
                <a :href="linkDoArquivo(r.envio.arquivo.id)" target="_blank" rel="noopener"><q-icon name="sym_r_picture_as_pdf" /> {{ tituloDoEnvio(r.envio) }}</a>
                <span class="texto-secundario q-ml-sm">{{ SITUACOES[r.envio.situacao].rotulo }}</span>
              </li>
            </ul>
          </template>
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
              <q-btn unelevated color="primary" label="Marcar como conferido" :loading="analisar.isPending.value" @click="concluir(false)" />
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
