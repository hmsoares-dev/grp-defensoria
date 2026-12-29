<script setup lang="ts">
import { useQuasar } from 'quasar'
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAcesso } from '../inicio/usuario'
import { formatarData, hojeIso } from '../receita/formato'
import { encerrada, type Gravacao, type Providencia, SITUACOES, type SituacaoRegistro, useGravar, useRegistro } from './controleInterno'
import FormularioRegistro from './FormularioRegistro.vue'
import ListaArquivos from './ListaArquivos.vue'
import PrazoTexto from './PrazoTexto.vue'

/** Página do apontamento ou do pedido: o texto do Tribunal, as providências, os arquivos e o histórico. */
const props = defineProps<{ id: number }>()
const router = useRouter()
const $q = useQuasar()
const { editar: podeEditar, completo: podeExcluir } = useAcesso('controle-interno')
const hoje = hojeIso()
const consulta = useRegistro(() => props.id)
const { gravar, gravando } = useGravar()

const detalhe = computed(() => consulta.data.value)
const r = computed(() => detalhe.value?.registro)
const pedido = computed(() => r.value?.especie === 'PEDIDO')
const volta = computed(() => (pedido.value ? '/controle-interno/pedidos' : '/controle-interno'))
const aberto = computed(() => !!r.value && !encerrada(r.value.situacao))
const alterando = ref(false)

// ---------- Situação ----------
const mudando = ref(false)
const erroSituacao = ref<string | null>(null)
const nova = reactive<{ situacao: SituacaoRegistro | null; data: string; observacao: string; versao: string }>({ situacao: null, data: hoje, observacao: '', versao: '' })
const situacoes = computed(() =>
  Object.entries(SITUACOES)
    .filter(([s]) => s !== r.value?.situacao)
    .map(([value, label]) => ({ value, label })),
)
const rotuloObservacao = computed(() => {
  if (!aberto.value) return 'Por que foi reaberto? *'
  if (nova.situacao === 'RESPONDIDO') return 'Documento ou protocolo da resposta *'
  if (nova.situacao === 'ATENDIDO' || nova.situacao === 'ENCERRADO') return 'Como foi resolvido? *'
  return 'Observação'
})
function abrirSituacao() {
  Object.assign(nova, { situacao: null, data: hoje, observacao: '', versao: detalhe.value!.versao })
  erroSituacao.value = null
  mudando.value = true
}
async function salvarSituacao() {
  if (!nova.situacao) return void (erroSituacao.value = 'Escolha a situação.')
  const { versao, ...dados } = nova
  erroSituacao.value = (await gravar({ metodo: 'PUT', caminho: `/registros/${props.id}/situacao`, dados, versao })).erro
  if (!erroSituacao.value) mudando.value = false
}

// ---------- Providências ----------
const editando = ref(false)
const erroProvidencia = ref<string | null>(null)
const p = reactive({ id: 0, versao: '', descricao: '', responsavel: null as string | null, prazo: null as string | null, concluidaEm: null as string | null })
function abrirProvidencia(x?: Providencia) {
  Object.assign(p, x ?? { id: 0, versao: '', descricao: '', responsavel: r.value?.responsavel ?? null, prazo: null, concluidaEm: null })
  erroProvidencia.value = null
  editando.value = true
}
async function salvarProvidencia() {
  if (!p.descricao.trim()) return void (erroProvidencia.value = 'Descreva a providência.')
  const dados = { descricao: p.descricao, responsavel: p.responsavel, prazo: p.prazo || null, concluidaEm: p.concluidaEm || null }
  const caminho = `/registros/${props.id}/providencias`
  const g: Gravacao = p.id ? { metodo: 'PUT', caminho: `${caminho}/${p.id}`, dados, versao: p.versao } : { metodo: 'POST', caminho, dados }
  erroProvidencia.value = (await gravar(g)).erro
  if (!erroProvidencia.value) editando.value = false
}

function confirmar(title: string, message: string, caminho: string, sair?: string) {
  $q.dialog({
    title,
    message,
    cancel: { label: 'Cancelar', outline: true, color: 'primary' },
    ok: { label: 'Excluir', unelevated: true, color: 'negative' },
  }).onOk(async () => {
    const { erro } = await gravar({ metodo: 'DELETE', caminho }, !!sair)
    if (erro) $q.notify({ message: erro, color: 'negative' })
    else if (sair) void router.push(sair)
  })
}
const excluir = () =>
  confirmar(
    `Excluir “${r.value?.titulo}”?`,
    'Só para cadastro feito por engano: as providências e os arquivos também são excluídos. Para o que já foi resolvido, mude a situação.',
    `/registros/${props.id}`,
    volta.value,
  )
</script>

<template>
  <section class="q-gutter-y-md">
    <header>
      <q-btn flat dense no-caps color="primary" icon="sym_r_arrow_back" :label="pedido ? 'Pedidos extraordinários' : 'Apontamentos'" :to="volta" />
      <p class="sobretitulo q-mt-sm">{{ pedido ? 'Pedido extraordinário' : 'Apontamento do TCE-SP' }}</p>
      <div class="cabecalho">
        <h1 class="titulo-pagina">{{ r?.titulo ?? 'Controle Interno' }}</h1>
        <div v-if="r" class="botoes">
          <q-btn v-if="podeExcluir" flat no-caps color="negative" icon="sym_r_delete" label="Excluir" @click="excluir" />
          <template v-if="podeEditar">
            <q-btn outline no-caps color="primary" icon="sym_r_edit" label="Alterar" @click="alterando = true" />
            <q-btn unelevated no-caps color="primary" label="Mudar a situação" @click="abrirSituacao" />
          </template>
        </div>
      </div>
    </header>

    <p v-if="consulta.isPending.value" class="texto-secundario">Carregando…</p>
    <p v-else-if="consulta.error.value" role="alert" class="aviso aviso--alerta">
      <q-icon name="sym_r_error" />Não foi possível carregar: {{ consulta.error.value.message }}
    </p>

    <template v-else-if="r && detalhe">
      <dl class="dados bg-creme">
        <div><dt>Situação</dt><dd><strong>{{ SITUACOES[r.situacao] }}</strong></dd></div>
        <div><dt>Prazo para responder</dt><dd><PrazoTexto :prazo="r.prazo" :situacao="r.situacaoPrazo" /></dd></div>
        <div><dt>Responsável</dt><dd>{{ r.responsavel ?? 'Sem responsável' }}</dd></div>
        <div v-if="r.unidadeNome"><dt>Unidade</dt><dd>{{ r.unidadeNome }}</dd></div>
        <div v-if="r.processoInterno"><dt>Processo interno (SEI)</dt><dd>{{ r.processoInterno }}</dd></div>
        <div v-if="pedido"><dt>Quem pediu</dt><dd>{{ r.orgaoNome }}</dd></div>
        <div v-if="r.processoId">
          <dt>Processo do Tribunal</dt>
          <dd><router-link :to="`/controle-interno/processos/${r.processoId}`">{{ r.processoNumero }}</router-link>{{ r.exercicio ? ` (${r.exercicio})` : '' }}</dd>
        </div>
        <div><dt>Tipo</dt><dd>{{ r.tipoNome }}</dd></div>
        <div><dt>Assunto</dt><dd>{{ r.assuntoNome }}</dd></div>
        <div>
          <dt>Documento</dt>
          <dd>{{ [r.documentoNome, r.numeroDocumento].filter(Boolean).join(', ') || 'Sem número' }}, de {{ formatarData(r.dataDocumento) }}</dd>
        </div>
        <div v-if="r.dataCiencia"><dt>{{ pedido ? 'Recebido em' : 'Ciência em' }}</dt><dd>{{ formatarData(r.dataCiencia) }}</dd></div>
        <div class="largo"><dt>{{ pedido ? 'O que foi pedido' : 'O que o Tribunal apontou' }}</dt><dd class="texto-livre">{{ r.descricao }}</dd></div>
      </dl>

      <p v-if="detalhe.repete" class="aviso">
        <q-icon name="sym_r_repeat" />
        <span>Repete o apontamento <router-link :to="`/controle-interno/registros/${detalhe.repete.id}`">{{ detalhe.repete.titulo }}</router-link> ({{ detalhe.repete.exercicio ?? formatarData(detalhe.repete.dataDocumento) }}). Deixar de cumprir de novo uma determinação pode levar a contas irregulares (Lei Complementar 709/1993, art. 33, § 1º).</span>
      </p>
      <p v-for="x in detalhe.repetidoPor" :key="x.id" class="aviso">
        <q-icon name="sym_r_repeat" />
        <span>O Tribunal voltou a apontar em <router-link :to="`/controle-interno/registros/${x.id}`">{{ x.titulo }}</router-link> ({{ x.exercicio ?? formatarData(x.dataDocumento) }}).</span>
      </p>

      <section>
        <div class="cabecalho">
          <h2 class="titulo-secao">Providências ({{ detalhe.providencias.length }})</h2>
          <q-btn v-if="podeEditar && aberto" outline no-caps dense class="q-px-sm" color="primary" icon="sym_r_add" label="Nova providência" @click="abrirProvidencia()" />
        </div>
        <p v-if="!detalhe.providencias.length" class="texto-secundario">Nenhuma.</p>
        <q-markup-table v-else flat bordered dense wrap-cells class="tabela-grp">
          <thead><tr><th class="text-left">Providência</th><th class="text-left">Responsável</th><th class="text-left">Prazo</th><th class="text-left">Concluída em</th><th v-if="podeEditar && aberto" aria-label="Ações"></th></tr></thead>
          <tbody>
            <tr v-for="x in detalhe.providencias" :key="x.id">
              <td class="texto-livre">{{ x.descricao }}</td>
              <td>{{ x.responsavel }}</td>
              <td><PrazoTexto :prazo="x.prazo" :situacao="x.situacaoPrazo" /></td>
              <td>{{ x.concluidaEm ? formatarData(x.concluidaEm) : 'Não concluída' }}</td>
              <td v-if="podeEditar && aberto" class="text-right text-no-wrap">
                <q-btn flat dense round color="primary" icon="sym_r_edit" :aria-label="`Alterar ${x.descricao}`" @click="abrirProvidencia(x)" />
                <q-btn v-if="podeExcluir" flat dense round color="primary" icon="sym_r_delete" :aria-label="`Excluir ${x.descricao}`" @click="confirmar('Excluir a providência?', x.descricao, `/registros/${id}/providencias/${x.id}`)" />
              </td>
            </tr>
          </tbody>
        </q-markup-table>
      </section>

      <section>
        <h2 class="titulo-secao">Arquivos ({{ detalhe.arquivos.length }})</h2>
        <ListaArquivos :arquivos="detalhe.arquivos" dono="REGISTRO" :dono-id="id" :incluir="podeEditar" :excluir="podeExcluir" />
      </section>

      <section>
        <h2 class="titulo-secao">Histórico</h2>
        <q-markup-table flat bordered dense wrap-cells class="tabela-grp">
          <thead><tr><th class="text-left">Data</th><th class="text-left">Situação</th><th class="text-left">Observação</th><th class="text-left">Registrado por</th></tr></thead>
          <tbody>
            <tr v-for="h in detalhe.historico" :key="h.id">
              <td>{{ formatarData(h.data) }}</td><td>{{ SITUACOES[h.situacao] }}</td><td class="texto-livre">{{ h.observacao }}</td><td>{{ h.criadoPor }}</td>
            </tr>
          </tbody>
        </q-markup-table>
      </section>
    </template>

    <q-dialog v-model="alterando">
      <FormularioRegistro v-if="r && detalhe" :especie="r.especie" :detalhe="detalhe" @fechar="alterando = false" @salvo="alterando = false" />
    </q-dialog>
    <q-dialog v-model="mudando">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-situacao">
        <q-card-section><h2 id="titulo-situacao" class="titulo-dialogo">Mudar a situação</h2></q-card-section>
        <q-card-section class="q-pt-none q-gutter-y-md">
          <q-select v-model="nova.situacao" :options="situacoes" label="Nova situação *" emit-value map-options outlined dense />
          <q-input v-model="nova.data" type="date" stack-label label="Data *" :max="hoje" outlined dense />
          <q-input v-model="nova.observacao" type="textarea" :label="rotuloObservacao" maxlength="2000" outlined dense />
          <p v-if="erroSituacao" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroSituacao }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn outline color="primary" no-caps label="Cancelar" @click="mudando = false" />
          <q-btn unelevated color="primary" no-caps label="Salvar" :loading="gravando" @click="salvarSituacao" />
        </q-card-actions>
      </q-card>
    </q-dialog>
    <q-dialog v-model="editando">
      <q-card class="dialogo" role="dialog" aria-labelledby="titulo-providencia">
        <q-card-section><h2 id="titulo-providencia" class="titulo-dialogo">{{ p.id ? 'Alterar providência' : 'Nova providência' }}</h2></q-card-section>
        <q-card-section class="q-pt-none q-gutter-y-md">
          <q-input v-model="p.descricao" type="textarea" label="O que será feito *" maxlength="2000" outlined dense />
          <q-input v-model="p.responsavel" label="Responsável" maxlength="150" outlined dense />
          <div class="row q-col-gutter-md">
            <q-input v-model="p.prazo" class="col-6" type="date" stack-label label="Prazo interno" outlined dense />
            <q-input v-model="p.concluidaEm" class="col-6" type="date" stack-label label="Concluída em" :max="hoje" outlined dense />
          </div>
          <p v-if="erroProvidencia" role="alert" class="aviso aviso--alerta"><q-icon name="sym_r_error" />{{ erroProvidencia }}</p>
        </q-card-section>
        <q-card-actions align="right">
          <q-btn outline color="primary" no-caps label="Cancelar" @click="editando = false" />
          <q-btn unelevated color="primary" no-caps label="Salvar" :loading="gravando" @click="salvarProvidencia" />
        </q-card-actions>
      </q-card>
    </q-dialog>
  </section>
</template>

<style scoped>
.botoes { display: flex; flex-wrap: wrap; gap: 8px; }
.cabecalho { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 8px; }
.titulo-secao { font-size: 1.05rem; line-height: 1.5rem; font-weight: 600; margin: 8px 0; }
.dialogo { width: 560px; max-width: 95vw; }
.dados { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 16px; margin: 12px 0 0; padding: 16px; border-radius: 8px; }
.dados .largo { grid-column: 1 / -1; }
.dados dt { color: var(--grp-texto-secundario); font-size: 0.85em; }
.dados dd { margin: 0; }
.texto-livre { white-space: pre-line; }
</style>
