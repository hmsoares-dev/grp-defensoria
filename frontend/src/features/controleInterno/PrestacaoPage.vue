<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useOrdenacao } from '../../componentes/ordenacao'
import SelectPesquisavel from '../../componentes/SelectPesquisavel.vue'
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { useAcesso } from '../inicio/usuario'
import { formatarData, hojeIso } from '../receita/formato'
import { type ItemPrestacao, SITUACOES_ITEM, type SituacaoItem, useGravar, usePrestacao, useProcessos } from './controleInterno'
import ListaArquivos from './ListaArquivos.vue'
import PrazoTexto from './PrazoTexto.vue'

/** Uma prestação de contas: a lista de documentos, quem faz cada um e o envio ao Tribunal. */
const props = defineProps<{ id: number }>()
const router = useRouter()
const $q = useQuasar()
const { editar: podeEditar, completo: podeExcluir } = useAcesso('controle-interno')
const hoje = hojeIso()
const consulta = usePrestacao(() => props.id)
const processos = useProcessos()
const { gravar, gravando } = useGravar()
const detalhe = computed(() => consulta.data.value)
const p = computed(() => detalhe.value?.prestacao)
const emPreparacao = computed(() => !!p.value && !p.value.enviadaEm)
const base = computed(() => `/prestacoes/${props.id}`)
const opcoesProcesso = computed(() => (processos.data.value ?? []).map((x) => ({ value: x.id, label: `${x.numero} · ${x.assunto}` })))
const { linhas: itens, ordenacao } = useOrdenacao(() => detalhe.value?.itens, {
  nome: (i) => i.nome,
  situacao: (i) => SITUACOES_ITEM[i.situacao],
  responsavel: (i) => i.responsavel,
  prazo: (i) => i.prazo,
  arquivos: (i) => i.arquivos.length,
})
const OPCOES_SITUACAO = Object.entries(SITUACOES_ITEM).map(([value, label]) => ({ value, label }))
const ICONES: Record<SituacaoItem, string> = {
  PENDENTE: 'sym_r_radio_button_unchecked',
  EM_ELABORACAO: 'sym_r_pending',
  PRONTO: 'sym_r_check_circle',
  NAO_SE_APLICA: 'sym_r_do_not_disturb_on',
}

/** Um só diálogo aberto por vez, com o próprio erro. */
const dialogo = ref<'dados' | 'item' | 'novo' | 'envio' | 'reabertura' | null>(null)
const erro = ref<string | null>(null)
const aberto = computed({ get: () => dialogo.value !== null, set: (v) => { if (!v) dialogo.value = null } })
const versao = ref('')
const dados = reactive({ prazo: '', processoId: null as number | null, responsavel: null as string | null, observacao: null as string | null })
const item = reactive({ id: 0, nome: '', situacao: 'PENDENTE' as SituacaoItem, responsavel: null as string | null, prazo: null as string | null, observacao: null as string | null })
const nome = ref('')
const envio = reactive({ data: hoje, protocolo: '' })
const motivo = ref('')
const TITULOS = { dados: 'Alterar prestação de contas', novo: 'Incluir documento', envio: 'Registrar o envio', reabertura: 'Reabrir a prestação de contas' }
const titulo = computed(() => (dialogo.value === 'item' ? item.nome : dialogo.value ? TITULOS[dialogo.value] : ''))
/** O item aberto, relido depois de cada arquivo incluído. */
const itemAtual = computed(() => detalhe.value?.itens.find((i) => i.id === item.id))

function abrir(qual: Exclude<typeof dialogo.value, null | 'item'>) {
  erro.value = null
  versao.value = detalhe.value!.versao
  const { prazo, processoId, responsavel, observacao } = p.value!
  Object.assign(dados, { prazo, processoId, responsavel, observacao })
  nome.value = ''
  motivo.value = ''
  Object.assign(envio, { data: hoje, protocolo: '' })
  dialogo.value = qual
}
function abrirItem(i: ItemPrestacao) {
  erro.value = null
  versao.value = i.versao
  const { id, nome: n, situacao, responsavel, prazo, observacao } = i
  Object.assign(item, { id, nome: n, situacao, responsavel, prazo, observacao })
  dialogo.value = 'item'
}
async function salvar() {
  const put = (caminho: string, corpo: unknown) => gravar({ metodo: 'PUT', caminho: `${base.value}${caminho}`, dados: corpo, versao: versao.value })
  const r = await {
    dados: () => put('', { ...dados, prazo: dados.prazo || null }),
    item: () => put(`/itens/${item.id}`, { situacao: item.situacao, responsavel: item.responsavel, prazo: item.prazo || null, observacao: item.observacao }),
    novo: () => gravar({ metodo: 'POST', caminho: `${base.value}/itens`, dados: { nome: nome.value } }),
    envio: () => put('/envio', { ...envio, data: envio.data || null }),
    reabertura: () => put('/reabertura', { motivo: motivo.value }),
  }[dialogo.value!]()
  erro.value = r.erro
  if (!r.erro) dialogo.value = null
}
function confirmar(title: string, message: string, caminho: string, sair = false) {
  $q.dialog({
    title,
    message,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    const r = await gravar({ metodo: 'DELETE', caminho }, sair)
    if (r.erro) $q.notify({ message: r.erro, color: 'negative' })
    else if (sair) void router.push('/controle-interno/prestacao-contas')
  })
}
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <q-btn flat dense no-caps color="primary" icon="sym_r_arrow_back" label="Prestações de contas" to="/controle-interno/prestacao-contas" />
      <p class="sobretitulo q-mt-sm">{{ p?.unidadeGestora ?? 'Controle Interno' }}</p>
      <div class="cabecalho">
        <h1 class="titulo-pagina">Prestação de contas{{ p ? ` de ${p.exercicio}` : '' }}</h1>
        <div v-if="p && podeEditar" class="botoes">
          <template v-if="emPreparacao">
            <q-btn v-if="podeExcluir" flat no-caps color="negative" icon="sym_r_delete" label="Excluir" @click="confirmar(`Excluir a prestação de contas de ${p.exercicio}?`, 'Os documentos e os arquivos também são excluídos.', base, true)" />
            <q-btn outline no-caps color="primary" icon="sym_r_edit" label="Alterar" @click="abrir('dados')" />
            <q-btn unelevated no-caps color="primary" icon="sym_r_send" label="Registrar o envio" @click="abrir('envio')" />
          </template>
          <template v-else>
            <q-btn outline no-caps color="primary" icon="sym_r_edit" label="Alterar" @click="abrir('dados')" />
            <q-btn outline no-caps color="primary" icon="sym_r_lock_open" label="Reabrir" @click="abrir('reabertura')" />
          </template>
        </div>
      </div>
    </header>
    <p v-if="consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="consulta.error.value" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />Não foi possível carregar: {{ consulta.error.value.message }}</p>
    <template v-else-if="p && detalhe">
      <dl class="dados bg-creme">
        <div><dt>Situação</dt><dd><strong>{{ p.enviadaEm ? `Enviada em ${formatarData(p.enviadaEm)}` : 'Em preparação' }}</strong></dd></div>
        <div><dt>Prazo de entrega</dt><dd><PrazoTexto :prazo="p.prazo" :situacao="p.situacaoPrazo" /></dd></div>
        <div v-if="p.protocolo"><dt>Protocolo</dt><dd>{{ p.protocolo }}</dd></div>
        <div><dt>Responsável</dt><dd>{{ p.responsavel ?? 'Sem responsável' }}</dd></div>
        <div v-if="p.processoId"><dt>Processo do Tribunal</dt><dd><router-link :to="`/controle-interno/processos/${p.processoId}`">{{ p.processoNumero }}</router-link></dd></div>
        <div v-if="p.motivoReabertura && emPreparacao" class="largo"><dt>Reaberta porque</dt><dd class="texto-livre">{{ p.motivoReabertura }}</dd></div>
        <div v-if="p.observacao" class="largo"><dt>Observação</dt><dd class="texto-livre">{{ p.observacao }}</dd></div>
        <div class="largo">
          <dt>Documentos resolvidos: {{ p.resolvidos }} de {{ p.documentos }}</dt>
          <dd><q-linear-progress :value="p.documentos ? p.resolvidos / p.documentos : 0" color="primary" size="8px" rounded aria-label="Documentos resolvidos" /></dd>
        </div>
      </dl>
      <section>
        <div class="cabecalho">
          <h2 class="titulo-secao">Documentos</h2>
          <q-btn v-if="podeEditar && emPreparacao" outline no-caps dense class="q-px-sm" color="primary" icon="sym_r_add" label="Incluir documento" @click="abrir('novo')" />
        </div>
        <q-markup-table flat bordered dense wrap-cells class="tabela-grp">
          <thead>
            <tr>
              <ThOrdenavel :ordenacao="ordenacao" chave="nome">Documento</ThOrdenavel>
              <ThOrdenavel :ordenacao="ordenacao" chave="situacao">Situação</ThOrdenavel>
              <ThOrdenavel :ordenacao="ordenacao" chave="responsavel">Responsável</ThOrdenavel>
              <ThOrdenavel :ordenacao="ordenacao" chave="prazo">Prazo interno</ThOrdenavel>
              <ThOrdenavel :ordenacao="ordenacao" chave="arquivos">Arquivos</ThOrdenavel>
              <th v-if="podeEditar" aria-label="Ações"></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="i in itens" :key="i.id">
              <td>{{ i.nome }}<div v-if="i.observacao" class="texto-secundario detalhe texto-livre">{{ i.observacao }}</div></td>
              <td class="text-no-wrap"><q-icon :name="ICONES[i.situacao]" :color="i.situacao === 'PRONTO' ? 'primary' : undefined" size="sm" class="q-mr-xs" />{{ SITUACOES_ITEM[i.situacao] }}</td>
              <td>{{ i.responsavel }}</td>
              <td><PrazoTexto :prazo="i.prazo" :situacao="i.situacaoPrazo" /></td>
              <td><div v-for="a in i.arquivos" :key="a.id"><a :href="`/api/v1/controle-interno/arquivos/${a.id}`" target="_blank">{{ a.titulo }}</a></div></td>
              <td v-if="podeEditar" class="text-right text-no-wrap">
                <q-btn flat dense round color="primary" :icon="emPreparacao ? 'sym_r_edit' : 'sym_r_attach_file'" :aria-label="`${emPreparacao ? 'Alterar' : 'Anexar em'} ${i.nome}`" @click="abrirItem(i)" />
                <q-btn v-if="podeExcluir && emPreparacao" flat dense round color="primary" icon="sym_r_delete" :aria-label="`Excluir ${i.nome}`" @click="confirmar('Excluir o documento desta prestação?', i.nome, `${base}/itens/${i.id}`)" />
              </td>
            </tr>
          </tbody>
        </q-markup-table>
      </section>
    </template>

    <q-dialog v-model="aberto">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-prestacao">
        <q-card-section><h2 id="titulo-prestacao" class="titulo-dialogo">{{ titulo }}</h2></q-card-section>
        <q-card-section class="q-pt-none q-gutter-y-md corpo">
          <template v-if="dialogo === 'dados'">
            <q-input v-model="dados.prazo" type="date" stack-label label="Prazo de entrega *" outlined dense />
            <q-input v-model="dados.responsavel" label="Responsável" maxlength="150" outlined dense />
            <SelectPesquisavel v-model="dados.processoId as number | null" :opcoes="opcoesProcesso" rotulo="Processo do Tribunal" vazio="Cadastre primeiro em Processos do Tribunal" />
            <q-input v-model="dados.observacao" type="textarea" autogrow label="Observação" maxlength="2000" outlined dense />
          </template>
          <template v-else-if="dialogo === 'item'">
            <template v-if="emPreparacao">
              <q-select v-model="item.situacao" :options="OPCOES_SITUACAO" label="Situação *" emit-value map-options outlined dense />
              <div class="row q-col-gutter-md">
                <q-input v-model="item.responsavel" class="col-12 col-sm-7" label="Responsável" maxlength="150" outlined dense />
                <q-input v-model="item.prazo" class="col-12 col-sm-5" type="date" stack-label label="Prazo interno" outlined dense />
              </div>
              <q-input v-model="item.observacao" type="textarea" autogrow :label="item.situacao === 'NAO_SE_APLICA' ? 'Por que não se aplica? *' : 'Observação'" maxlength="1000" outlined dense />
            </template>
            <h3 class="titulo-secao">Arquivos</h3>
            <ListaArquivos v-if="itemAtual" :arquivos="itemAtual.arquivos" dono="ITEM" :dono-id="item.id" incluir :excluir="podeExcluir && emPreparacao" />
          </template>
          <q-input v-else-if="dialogo === 'novo'" v-model="nome" label="Documento *" maxlength="300" hint="Só para esta prestação. O que vale para todas fica em Tabelas." outlined dense />
          <template v-else-if="dialogo === 'envio'">
            <q-input v-model="envio.data" type="date" stack-label label="Enviada em *" :max="hoje" outlined dense />
            <q-input v-model="envio.protocolo" label="Protocolo ou recibo *" maxlength="200" outlined dense />
          </template>
          <q-input v-else-if="dialogo === 'reabertura'" v-model="motivo" type="textarea" label="Motivo *" maxlength="2000" outlined dense />
          <p v-if="erro" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erro }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn outline color="primary" no-caps :label="dialogo === 'item' && !emPreparacao ? 'Fechar' : 'Cancelar'" @click="dialogo = null" />
          <q-btn v-if="dialogo !== 'item' || emPreparacao" unelevated color="primary" no-caps label="Salvar" :loading="gravando" @click="salvar" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.botoes { display: flex; flex-wrap: wrap; gap: 8px; }
.cabecalho { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 8px; }
.titulo-secao { font-size: 1.05rem; line-height: 1.5rem; font-weight: 600; margin: 8px 0; }
.dialogo { width: 640px; max-width: 95vw; }
.corpo { max-height: 72vh; overflow-x: hidden; overflow-y: auto; }
.detalhe { font-size: 0.85em; }
.dados { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 16px; margin: 12px 0 0; padding: 16px; border-radius: 8px; }
.dados .largo { grid-column: 1 / -1; }
.dados dt { color: var(--grp-texto-secundario); font-size: 0.85em; }
.dados dd { margin: 0; }
.texto-livre { white-space: pre-line; }
</style>
