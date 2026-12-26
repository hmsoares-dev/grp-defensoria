<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useOrdenacao } from '../../componentes/ordenacao'
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { ErroApi } from '../../api/cliente'
import { useAcesso } from '../inicio/usuario'
import { formatarData, hojeIso } from '../receita/formato'
import { useNumeroRegra } from '../tabelas/regras'
import {
  type DadosDocumento,
  type DocumentoImovel,
  type Imovel,
  opcoesApoio,
  SITUACOES_DOCUMENTO,
  useApoioImoveis,
  useDocumentos,
  useExcluirRegistro,
  useSalvarRegistro,
} from './imoveis'

/** AVCB, CLCB, alvarás, habite-se e laudos da Unidade, com a validade. Vale o mais recente de cada tipo. */
const props = defineProps<{ imovel: Imovel }>()
const $q = useQuasar()
const acesso = useAcesso('imoveis')
const lista = useDocumentos(() => props.imovel.id)
const tipos = useApoioImoveis('TIPO_DOCUMENTO')
const salvar = useSalvarRegistro(() => props.imovel.id)
const excluir = useExcluirRegistro(() => props.imovel.id)
const verAntigos = ref(false)
const hoje = hojeIso()
const diasAviso = useNumeroRegra('IMOVEL_AVISO_DOCUMENTO', hoje)

const exibidos = computed(() => (lista.data.value ?? []).filter((d) => verAntigos.value || !d.substituido))
const antigos = computed(() => (lista.data.value ?? []).filter((d) => d.substituido).length)

const aberto = ref(false)
const editando = ref<DocumentoImovel | null>(null)
const form = reactive<DadosDocumento>({ tipoDocumentoId: null, numero: null, orgaoEmissor: null, dataEmissao: null, dataValidade: null, observacao: null })
const erro = ref<string | null>(null)

function abrir(d: DocumentoImovel | null, renovar = false) {
  editando.value = renovar ? null : d
  Object.assign(form, d && !renovar
    ? { ...d }
    : { tipoDocumentoId: d?.tipoDocumentoId ?? null, numero: null, orgaoEmissor: d?.orgaoEmissor ?? null, dataEmissao: null, dataValidade: null, observacao: null })
  erro.value = null
  aberto.value = true
}

async function gravar() {
  erro.value = null
  try {
    await salvar.mutateAsync({ base: 'documentos', id: editando.value?.id ?? null, versao: editando.value?.versao ?? null, dados: { ...form } })
    aberto.value = false
  } catch (e) {
    erro.value = e instanceof ErroApi ? e.message : 'Não foi possível salvar.'
  }
}

function confirmarExclusao(d: DocumentoImovel) {
  $q.dialog({
    title: `Excluir ${d.tipoDocumento}${d.numero ? ` nº ${d.numero}` : ''}?`,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    try {
      await excluir.mutateAsync({ base: 'documentos', id: d.id })
    } catch (e) {
      $q.notify({ message: e instanceof ErroApi ? e.message : 'Não foi possível excluir.', color: 'negative' })
    }
  })
}

const { linhas: documentos, ordenacao } = useOrdenacao(() => exibidos.value, {
  documento: (d) => d.tipoDocumento,
  numero: (d) => d.numero,
  emissor: (d) => d.orgaoEmissor,
  emissao: (d) => d.dataEmissao,
  validade: (d) => d.dataValidade,
  situacao: (d) => (d.substituido ? 'Substituído' : SITUACOES_DOCUMENTO[d.situacao].rotulo),
})
</script>

<template>
  <section class="q-gutter-y-md">
    <div class="row items-center justify-between">
      <p class="texto-secundario q-my-none">
        Ao renovar, cadastre o novo documento: o anterior fica no histórico. 
        <template v-if="diasAviso !== null">O GRP avisa {{ diasAviso }} dias antes do vencimento.</template>
      </p>
      <q-btn v-if="acesso.editar.value" unelevated color="primary" no-caps icon="sym_r_add" label="Novo documento" @click="abrir(null)" />
    </div>

    <p v-if="lista.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="!lista.data.value?.length" class="vazio">Nenhum documento cadastrado (AVCB, alvarás, habite-se, laudos).</p>
    <template v-else>
      <q-markup-table flat bordered dense class="tabela-grp">
        <thead>
          <tr>
            <ThOrdenavel :ordenacao="ordenacao" chave="documento">Documento</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="numero">Número</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="emissor">Emitido por</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="emissao">Emissão</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="validade">Validade</ThOrdenavel>
            <ThOrdenavel :ordenacao="ordenacao" chave="situacao">Situação</ThOrdenavel>
            <th></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="d in documentos" :key="d.id" :class="{ 'linha-estornada': d.substituido }">
            <td>{{ d.tipoDocumento }}<div v-if="d.observacao" class="texto-secundario">{{ d.observacao }}</div></td>
            <td class="codigo">{{ d.numero ?? '—' }}</td>
            <td>{{ d.orgaoEmissor ?? '—' }}</td>
            <td>{{ formatarData(d.dataEmissao!) }}</td>
            <td>{{ d.dataValidade ? formatarData(d.dataValidade) : '—' }}</td>
            <td>
              <span v-if="d.substituido" class="texto-secundario">Substituído</span>
              <q-chip
                v-else
                dense
                square
                outline
                class="q-ma-none"
                :color="SITUACOES_DOCUMENTO[d.situacao].cor"
                :icon="SITUACOES_DOCUMENTO[d.situacao].icone"
                :label="SITUACOES_DOCUMENTO[d.situacao].rotulo"
              />
            </td>
            <td class="text-right acoes">
              <q-btn
                v-if="acesso.editar.value && !d.substituido && (d.situacao === 'VENCIDO' || d.situacao === 'VENCE_EM_BREVE')"
                flat
                dense
                round
                color="primary"
                icon="sym_r_autorenew"
                aria-label="Renovar (cadastrar o novo documento)"
                @click="abrir(d, true)"
              ><q-tooltip>Renovar (cadastrar o novo documento)</q-tooltip></q-btn>
              <q-btn v-if="acesso.editar.value" flat dense round color="primary" icon="sym_r_edit" aria-label="Alterar" @click="abrir(d)" />
              <q-btn v-if="acesso.completo.value" flat dense round color="negative" icon="sym_r_delete" aria-label="Excluir" @click="confirmarExclusao(d)" />
            </td>
          </tr>
        </tbody>
      </q-markup-table>
      <q-toggle v-if="antigos" v-model="verAntigos" color="primary" :label="`Mostrar documentos substituídos (${antigos})`" />
    </template>

    <q-dialog v-model="aberto">
      <q-card class="dialogo">
        <q-card-section><h2 class="titulo-dialogo">{{ editando ? 'Alterar documento' : 'Novo documento' }}</h2></q-card-section>
        <q-card-section class="q-pt-none">
          <div class="row q-col-gutter-md">
            <q-select v-model="form.tipoDocumentoId" class="col-12" :options="opcoesApoio(tipos.data.value, editando?.tipoDocumentoId)" emit-value map-options label="Documento *" outlined dense />
            <q-input v-model="form.numero" class="col-6" label="Número" maxlength="50" outlined dense />
            <q-input v-model="form.orgaoEmissor" class="col-6" label="Emitido por" maxlength="150" outlined dense />
            <q-input v-model="form.dataEmissao" class="col-6" type="date" stack-label label="Emissão *" :max="hoje" outlined dense />
            <q-input v-model="form.dataValidade" class="col-6" type="date" stack-label label="Validade" hint="Vazio quando não vence" outlined dense />
            <q-input v-model="form.observacao" class="col-12" label="Observação" maxlength="2000" outlined dense />
          </div>
          <p v-if="erro" role="alert" class="aviso aviso--alerta q-mt-md"><q-icon name="sym_r_error" />{{ erro }}</p>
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
.dialogo { width: 560px; max-width: 95vw; }
.acoes { white-space: nowrap; }
.vazio { border: 1px dashed var(--grp-interface); border-radius: 8px; padding: 2rem; text-align: center; color: var(--grp-texto-secundario); }
</style>
