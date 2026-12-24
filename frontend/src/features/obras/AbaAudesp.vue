<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso } from '../inicio/usuario'
import { formatarData, hojeIso } from '../receita/formato'
import {
  baixarArquivo,
  type DadosTermo,
  type DocumentoConferencia,
  type Envio,
  type Obra,
  ROTULOS_DOCUMENTO,
  rotuloReferencia,
  urlArquivoAudesp,
  useConferenciaAudesp,
  useEnvios,
  useExcluirEnvio,
  useRegistrarEnvio,
  useSalvarTermo,
  useTermos,
} from './obras'

/**
 * Envio ao TCE-SP: confere cada documento do Audesp (Ajuste, Dados Adicionais, Empenhos e Atualizações Semestrais),
 * mostra o que falta, gera o arquivo JSON e guarda o registro do envio (data e protocolo).
 */
const props = defineProps<{ obra: Obra }>()
const $q = useQuasar()
const { editar: podeEditar, completo: podeExcluir } = useAcesso('obras')

const obraId = computed(() => props.obra.id)
const conferencia = useConferenciaAudesp(obraId)
const envios = useEnvios(obraId)
const registrar = useRegistrarEnvio(obraId)
const excluir = useExcluirEnvio(obraId)
const termos = useTermos(obraId)
const salvarTermo = useSalvarTermo(obraId)

const erro = ref<string | null>(null)
const baixando = ref<string | null>(null)

const chave = (d: { documento: string; referencia: string }) => `${d.documento}|${d.referencia}`
const prontos = computed(() => (conferencia.data.value ?? []).filter((d) => d.pendencias.length === 0).length)

// ---------- Dados do termo aditivo (Audesp) ----------
const termoAberto = ref(false)
const termoId = ref<number | null>(null)
const termoTitulo = ref('')
let termoVersao: string | null = null
const formTermo = reactive<DadosTermo>({
  codigoTermoAudesp: null,
  numeroTermo: null,
  alteraFornecedor: false,
  alteraValorUnitario: false,
  fundamentoLegal: null,
})
const erroTermo = ref<string | null>(null)

function abrirTermo(d: DocumentoConferencia) {
  const t = (termos.data.value ?? []).find((x) => String(x.aditivoId) === d.referencia)
  termoId.value = Number(d.referencia)
  termoTitulo.value = d.titulo
  termoVersao = t?.versao ?? null
  Object.assign(formTermo, {
    codigoTermoAudesp: t?.codigoTermoAudesp ?? null,
    numeroTermo: t?.numeroTermo ?? (t ? String(t.sequencia) : null),
    alteraFornecedor: t?.alteraFornecedor ?? false,
    alteraValorUnitario: t?.alteraValorUnitario ?? false,
    fundamentoLegal: t?.fundamentoLegal ?? null,
  })
  erroTermo.value = null
  termoAberto.value = true
}

async function salvarDadosTermo() {
  if (termoId.value == null) return
  try {
    await salvarTermo.mutateAsync({ aditivoId: termoId.value, versao: termoVersao, dados: { ...formTermo } })
    termoAberto.value = false
  } catch (e) {
    erroTermo.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

async function baixar(d: DocumentoConferencia) {
  erro.value = null
  baixando.value = chave(d)
  try {
    await baixarArquivo(urlArquivoAudesp(props.obra.id, d.documento, d.referencia), 'audesp.json')
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível gerar o arquivo.'
  } finally {
    baixando.value = null
  }
}

async function baixarEnviado(e: Envio) {
  erro.value = null
  try {
    await baixarArquivo(`/obras/${props.obra.id}/envios/${e.id}/arquivo`, 'audesp-enviado.json')
  } catch (err) {
    erro.value = err instanceof ErroApi ? err.message : 'Não foi possível baixar o arquivo.'
  }
}

// ---------- Registrar envio ----------
const aberto = ref(false)
const documentoEnvio = ref<DocumentoConferencia | null>(null)
const form = reactive({ dataEnvio: hojeIso() as string | null, protocolo: '' })
const erroEnvio = ref<string | null>(null)

function abrirEnvio(d: DocumentoConferencia) {
  documentoEnvio.value = d
  form.dataEnvio = hojeIso()
  form.protocolo = ''
  erroEnvio.value = null
  aberto.value = true
}

async function salvarEnvio() {
  const d = documentoEnvio.value
  if (!d) return
  if (!form.dataEnvio) return void (erroEnvio.value = 'Informe a data do envio.')
  try {
    await registrar.mutateAsync({
      documento: d.documento,
      referencia: d.referencia,
      dataEnvio: form.dataEnvio,
      protocolo: form.protocolo.trim() || null,
    })
    aberto.value = false
  } catch (e) {
    erroEnvio.value = e instanceof ErroApi ? e.message : 'Não foi possível registrar o envio.'
  }
}

function confirmarExclusao(e: Envio) {
  $q.dialog({
    title: 'Excluir o registro deste envio?',
    message:
      'Use só se o envio foi registrado por engano. O arquivo guardado será apagado do GRP (no TCE-SP nada muda).',
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync(e.id)
    } catch (err) {
      erro.value = err instanceof ErroApi ? err.message : 'Não foi possível excluir.'
    }
  })
}

const { linhas: enviosOrdenados, ordenacao } = useOrdenacao(() => envios.data.value, {
  data: (e) => e.dataEnvio,
  documento: (e) => ROTULOS_DOCUMENTO[e.documento],
  protocolo: (e) => e.protocolo,
  registrado: (e) => e.registradoPor,
})
</script>

<template>
  <section class="q-gutter-y-md">
    <p class="texto-secundario q-my-none">
      O GRP gera os arquivos no formato JSON da Nova Fase IV do Audesp e a planilha do Excel do FARO. Baixe o arquivo,
      envie pelo sistema do TCE-SP e depois registre aqui a data e o protocolo. Se gerar de novo um documento já enviado, o arquivo sai como
      retificação.
    </p>
    <p v-if="!obra.contrato.ugComCodigosAudesp" class="aviso aviso--alerta">
      <q-icon name="sym_r_warning" />A UG {{ obra.contrato.unidadeGestoraCodigo }} ainda não tem os códigos do Audesp
      (município e entidade). Um Administrador cadastra em Tabelas › Unidades Gestoras.
    </p>
    <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>

    <p v-if="conferencia.isPending.value" class="texto-secundario">Conferindo os dados…</p>
    <p v-else-if="conferencia.error.value" class="texto-alerta">
      Não foi possível conferir: {{ conferencia.error.value.message }}
    </p>
    <template v-else-if="conferencia.data.value">
      <p class="q-my-none" aria-live="polite">
        <strong>{{ prontos }}</strong> de {{ conferencia.data.value.length }} documento(s) pronto(s) para gerar.
      </p>
      <q-list bordered separator class="documentos">
        <q-item v-for="d in conferencia.data.value" :key="chave(d)" class="q-py-md">
          <q-item-section avatar>
            <q-icon
              :name="d.pendencias.length ? 'sym_r_error' : d.ultimoEnvio ? 'sym_r_cloud_done' : 'sym_r_check_circle'"
              :color="d.pendencias.length ? 'negative' : 'primary'"
              size="md"
            />
          </q-item-section>
          <q-item-section>
            <q-item-label class="text-weight-bold">{{ d.titulo }}</q-item-label>
            <q-item-label caption>
              {{ ROTULOS_DOCUMENTO[d.documento] }}<template v-if="d.referencia && d.documento === 'ATUALIZACAO_SEMESTRAL'">
                · {{ rotuloReferencia(d.referencia) }}</template
              >
            </q-item-label>
            <ul v-if="d.pendencias.length" class="pendencias texto-alerta">
              <li v-for="p in d.pendencias" :key="p">{{ p }}</li>
            </ul>
            <ul v-if="d.avisos.length" class="pendencias avisos-doc">
              <li v-for="a in d.avisos" :key="a">{{ a }}</li>
            </ul>
            <q-item-label v-else-if="d.ultimoEnvio" caption class="texto-verde">
              Enviado em {{ formatarData(d.ultimoEnvio.dataEnvio) }}
              <template v-if="d.ultimoEnvio.protocolo"> · protocolo {{ d.ultimoEnvio.protocolo }}</template>
              <template v-if="d.ultimoEnvio.retificacao"> · retificação</template>
            </q-item-label>
            <q-item-label v-else caption>Pronto para gerar. Ainda não enviado.</q-item-label>
          </q-item-section>
          <q-item-section side class="acoes">
            <q-btn
              v-if="d.documento === 'TERMO_ADITIVO' && podeEditar"
              flat
              color="primary"
              no-caps
              icon="sym_r_edit_note"
              label="Dados do termo"
              :aria-label="`Dados do termo: ${d.titulo}`"
              @click="abrirTermo(d)"
            />
            <q-btn
              v-if="d.documento === 'FARO' && d.pendencias.some((p) => p.startsWith('Importe'))"
              flat
              color="primary"
              no-caps
              icon="sym_r_table_view"
              label="Ir para a planilha"
              :to="`/obras/${obra.id}?aba=planilha`"
            />
            <q-btn
              outline
              color="primary"
              no-caps
              icon="sym_r_download"
              :label="d.ultimoEnvio ? 'Gerar retificação' : 'Gerar arquivo'"
              :disable="d.pendencias.length > 0"
              :loading="baixando === chave(d)"
              :aria-label="`Gerar arquivo: ${d.titulo}`"
              @click="baixar(d)"
            />
            <q-btn
              v-if="podeEditar"
              flat
              color="primary"
              no-caps
              icon="sym_r_send"
              label="Registrar envio"
              :disable="d.pendencias.length > 0"
              :aria-label="`Registrar envio: ${d.titulo}`"
              @click="abrirEnvio(d)"
            />
          </q-item-section>
        </q-item>
      </q-list>
    </template>

    <h2 class="titulo-secao">Envios registrados</h2>
    <p v-if="(envios.data.value ?? []).length === 0" class="texto-secundario">Nenhum envio registrado.</p>
    <q-markup-table v-else flat bordered dense class="tabela-grp">
      <thead>
        <tr>
          <ThOrdenavel :ordenacao="ordenacao" chave="data">Data do envio</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="documento">Documento</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="protocolo">Protocolo</ThOrdenavel>
          <ThOrdenavel :ordenacao="ordenacao" chave="registrado">Registrado por</ThOrdenavel>
          <th aria-label="Ações"></th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="e in enviosOrdenados" :key="e.id">
          <td class="codigo">{{ formatarData(e.dataEnvio) }}</td>
          <td>
            {{ ROTULOS_DOCUMENTO[e.documento] }}
            <template v-if="e.referencia"> · {{ e.documento === 'ATUALIZACAO_SEMESTRAL' ? rotuloReferencia(e.referencia) : e.referencia }}</template>
            <q-badge v-if="e.retificacao" outline color="primary" class="q-ml-sm">retificação</q-badge>
          </td>
          <td>{{ e.protocolo ?? '—' }}</td>
          <td class="texto-secundario">{{ e.registradoPor }} · {{ formatarData(e.registradoEm.slice(0, 10)) }}</td>
          <td class="text-right no-wrap">
            <q-btn flat dense no-caps color="primary" icon="sym_r_download" label="Arquivo enviado" @click="baixarEnviado(e)" />
            <q-btn
              v-if="podeExcluir"
              flat
              dense
              no-caps
              color="primary"
              icon="sym_r_delete"
              label="Excluir"
              @click="confirmarExclusao(e)"
            />
          </td>
        </tr>
      </tbody>
    </q-markup-table>

    <q-dialog v-model="termoAberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-termo">
        <q-form novalidate @submit.prevent="salvarDadosTermo">
          <q-card-section>
            <h2 id="titulo-termo" class="titulo-dialogo">Dados do termo aditivo para o TCE-SP</h2>
            <p class="texto-secundario q-mb-none">{{ termoTitulo }}</p>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <q-input
              v-model="formTermo.codigoTermoAudesp"
              class="col-12"
              label="Código do termo no Audesp/PNCP *"
              hint="Número de controle do termo aditivo no PNCP (até 30 caracteres)"
              maxlength="30"
              counter
              outlined
              dense
            />
            <q-input v-model="formTermo.numeroTermo" class="col-12 col-sm-5" label="Número do termo" maxlength="50" outlined dense />
            <q-input
              v-model="formTermo.fundamentoLegal"
              class="col-12 col-sm-7"
              label="Fundamento legal"
              maxlength="500"
              outlined
              dense
            />
            <div class="col-12 column">
              <q-checkbox v-model="formTermo.alteraFornecedor" label="O termo altera o fornecedor" />
              <q-checkbox v-model="formTermo.alteraValorUnitario" label="O termo altera o valor unitário dos itens" />
            </div>
            <p class="col-12 texto-secundario q-my-none">
              Valor, vigência e observação vêm do aditivo cadastrado no módulo Contratos.
            </p>
            <p v-if="erroTermo" role="alert" class="col-12 aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroTermo }}</p>
          </q-card-section>
          <q-card-actions align="right" class="q-pa-md">
            <q-btn v-close-popup outline color="primary" label="Cancelar" />
            <q-btn type="submit" unelevated color="primary" label="Salvar" :loading="salvarTermo.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-envio">
        <q-form novalidate @submit.prevent="salvarEnvio">
          <q-card-section>
            <h2 id="titulo-envio" class="titulo-dialogo">Registrar envio ao TCE-SP</h2>
            <p class="texto-secundario q-mb-none">{{ documentoEnvio?.titulo }}</p>
          </q-card-section>
          <q-card-section class="row q-col-gutter-md">
            <q-input
              v-model="form.dataEnvio"
              class="col-12 col-sm-5"
              type="date"
              stack-label
              label="Data do envio *"
              outlined
              dense
              :max="hojeIso()"
            />
            <q-input v-model="form.protocolo" class="col-12 col-sm-7" label="Protocolo do Audesp" maxlength="60" outlined dense />
            <p class="col-12 texto-secundario q-my-none">
              O GRP guarda uma cópia do arquivo gerado agora, para consulta.
            </p>
            <p v-if="erroEnvio" role="alert" class="col-12 aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroEnvio }}</p>
          </q-card-section>
          <q-card-actions align="right" class="q-pa-md">
            <q-btn v-close-popup outline color="primary" label="Cancelar" />
            <q-btn type="submit" unelevated color="primary" label="Registrar" :loading="registrar.isPending.value" />
          </q-card-actions>
        </q-form>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.documentos { border-radius: 8px; }
.pendencias { margin: 0.25rem 0 0; padding-left: 1.2rem; font-size: 0.85rem; }
.acoes { flex-direction: row; flex-wrap: wrap; gap: 0.5rem; align-items: center; justify-content: flex-end; }
.avisos-doc { color: var(--grp-texto-secundario); }
.dialogo { width: 100%; max-width: 560px; }
.titulo-secao { font-size: 1.1rem; font-weight: 600; margin: 1.5rem 0 0.5rem; color: var(--grp-primario); }
</style>
